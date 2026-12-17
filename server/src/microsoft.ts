// IL CONTROLLO DEL "BIGLIETTO" MICROSOFT (ID token) dei developer.
//
// Il launcher fa l'accesso con Microsoft e riceve un "ID token": un testo firmato da Microsoft
// che dice "questa persona è proprio lei". Noi controlliamo la firma con le chiavi pubbliche
// di Microsoft e alcune informazioni dentro il biglietto (chi l'ha fatto, per quale app, se è scaduto).
//
// IMPORTANTE: il token NON viene mai salvato e mai scritto nei log. Lo controlliamo e lo buttiamo.

import type { Ambiente } from "./tipi";
import { ErroreVoltix } from "./risposte";

/** Le chiavi pubbliche ufficiali di Microsoft per gli account personali. */
export const URL_CHIAVI = "https://login.microsoftonline.com/consumers/discovery/v2.0/keys";
/** L'ID dei "tenant" degli account Microsoft personali (sempre uguale). */
const TENANT_PERSONALI = "9188040d-6c67-4c5b-b112-36a304b66dad";
const EMITTENTE = `https://login.microsoftonline.com/${TENANT_PERSONALI}/v2.0`;
/** L'ID della nostra app (il launcher Voltix) registrata su Microsoft. */
const ID_APP = "7dcbd44d-c682-414d-9459-9ca83a7dd833";

const TOLLERANZA = 5 * 60; // 5 minuti: gli orologi dei computer non sono mai perfetti
const LUNGHEZZA_MASSIMA = 16 * 1024; // 16 KB
const UN_ORA = 60 * 60 * 1000;
const UN_MINUTO = 60 * 1000;

/** Quello che ci serve sapere dal token (già controllato). */
export interface IdentitaMicrosoft {
  /** L'email (in minuscolo) oppure null se l'account non ne ha una */
  email: string | null;
  /** SHA-256 esadecimale del "sub" (l'ID dell'account, che non cambia mai). Il "sub" vero non lo teniamo. */
  subHash: string;
}

interface ChiaveJwk {
  kty?: string;
  kid?: string;
  n?: string;
  e?: string;
  alg?: string;
}

// ---------- Le chiavi di Microsoft, ricordate in memoria ----------

let chiaviInMemoria: ChiaveJwk[] = [];
let scaricateIl = 0; // quando le abbiamo scaricate l'ultima volta (0 = mai)

/** Svuota la memoria delle chiavi (serve solo nei test). */
export function dimenticaChiavi(): void {
  chiaviInMemoria = [];
  scaricateIl = 0;
}

async function scaricaChiavi(): Promise<void> {
  scaricateIl = Date.now(); // anche se fallisce: così non riproviamo subito
  const risposta = await fetch(URL_CHIAVI, { headers: { Accept: "application/json" } });
  if (!risposta.ok) throw new Error(`chiavi Microsoft: stato ${risposta.status}`);
  const dati = (await risposta.json()) as { keys?: unknown };
  if (!Array.isArray(dati.keys)) throw new Error("chiavi Microsoft: formato strano");
  chiaviInMemoria = dati.keys as ChiaveJwk[];
}

/** Trova la chiave con quel "kid". Usa la memoria; se manca, riscarica (al massimo una volta al minuto). */
async function trovaChiave(kid: string, env: Ambiente): Promise<ChiaveJwk | undefined> {
  // Nei test possiamo usare chiavi finte, ma SOLO in modalità prova.
  if (env.MODALITA_PROVA === "1" && env.JWKS_PROVA) {
    const finte = JSON.parse(env.JWKS_PROVA) as { keys?: ChiaveJwk[] };
    return (finte.keys ?? []).find((k) => k.kid === kid);
  }

  const adesso = Date.now();
  try {
    if (scaricateIl === 0 || adesso - scaricateIl > UN_ORA) await scaricaChiavi();
    let chiave = chiaviInMemoria.find((k) => k.kid === kid);
    // Chiave sconosciuta: forse Microsoft ha cambiato chiavi. Riscarichiamo, ma non più di una volta al minuto.
    if (!chiave && adesso - scaricateIl > UN_MINUTO) {
      await scaricaChiavi();
      chiave = chiaviInMemoria.find((k) => k.kid === kid);
    }
    return chiave;
  } catch (e) {
    console.error("Non riesco a scaricare le chiavi Microsoft:", e instanceof Error ? e.message : String(e));
    return undefined;
  }
}

// ---------- Piccoli attrezzi ----------

function tokenNonValido(): ErroreVoltix {
  return new ErroreVoltix(403, "token_non_valido", "L'accesso Microsoft non è valido o è scaduto. Rifai l'accesso.");
}

/** Decodifica il "base64url" (il base64 dei token, con - e _ al posto di + e /). */
function daBase64Url(testo: string): Uint8Array<ArrayBuffer> {
  const normale = testo.replace(/-/g, "+").replace(/_/g, "/");
  const binario = atob(normale + "=".repeat((4 - (normale.length % 4)) % 4));
  const byte = new Uint8Array(binario.length);
  for (let i = 0; i < binario.length; i++) byte[i] = binario.charCodeAt(i);
  return byte;
}

function leggiJson(parte: string): Record<string, unknown> {
  const dati: unknown = JSON.parse(new TextDecoder().decode(daBase64Url(parte)));
  if (typeof dati !== "object" || dati === null || Array.isArray(dati)) throw new Error("non è un oggetto");
  return dati as Record<string, unknown>;
}

/** SHA-256 di un testo, in esadecimale. */
export async function sha256Esadecimale(testo: string): Promise<string> {
  const impronta = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(testo));
  return [...new Uint8Array(impronta)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Pulisce un'email (spazi, maiuscole) e controlla che abbia una forma sensata. null = non valida. */
export function normalizzaEmail(valore: unknown): string | null {
  if (typeof valore !== "string") return null;
  const email = valore.trim().toLowerCase();
  if (email.length === 0 || email.length > 254) return null;
  // Una sola @, niente spazi, e dopo la @ un dominio con almeno un punto (es. gmail.com)
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return null;
  const dominio = email.slice(email.indexOf("@") + 1);
  if (dominio.startsWith(".") || dominio.endsWith(".") || dominio.includes("..")) return null;
  return email;
}

// ---------- Il controllo vero e proprio ----------

/**
 * Controlla l'ID token Microsoft. Se qualcosa non va lancia 403 "token_non_valido".
 * Restituisce l'email (o null) e l'impronta del "sub".
 */
export async function verificaIdToken(token: string | null, env: Ambiente): Promise<IdentitaMicrosoft> {
  if (!token || token.length > LUNGHEZZA_MASSIMA) throw tokenNonValido();
  const parti = token.split(".");
  if (parti.length !== 3 || parti.some((p) => !/^[A-Za-z0-9_-]+$/.test(p))) throw tokenNonValido();

  let intestazione: Record<string, unknown>;
  let contenuto: Record<string, unknown>;
  try {
    intestazione = leggiJson(parti[0]);
    contenuto = leggiJson(parti[1]);
  } catch {
    throw tokenNonValido();
  }

  // 1) Solo RS256 (niente "none", niente HS256 o altri trucchi)
  if (intestazione.alg !== "RS256" || typeof intestazione.kid !== "string") throw tokenNonValido();

  // 2) La firma: deve essere fatta da una chiave di Microsoft
  const jwk = await trovaChiave(intestazione.kid, env);
  if (!jwk || jwk.kty !== "RSA" || typeof jwk.n !== "string" || typeof jwk.e !== "string") throw tokenNonValido();
  if (jwk.alg !== undefined && jwk.alg !== "RS256") throw tokenNonValido();
  let firmaGiusta = false;
  try {
    // Usiamo solo i pezzi che servono della chiave (n ed e).
    const chiave = await crypto.subtle.importKey(
      "jwk",
      { kty: "RSA", n: jwk.n, e: jwk.e, alg: "RS256", ext: true },
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"],
    );
    firmaGiusta = await crypto.subtle.verify(
      "RSASSA-PKCS1-v1_5",
      chiave,
      daBase64Url(parti[2]),
      new TextEncoder().encode(`${parti[0]}.${parti[1]}`),
    );
  } catch {
    firmaGiusta = false;
  }
  if (!firmaGiusta) throw tokenNonValido();

  // 3) Chi l'ha fatto e per chi: Microsoft (account personali) per la NOSTRA app
  if (contenuto.iss !== EMITTENTE) throw tokenNonValido();
  if (contenuto.tid !== TENANT_PERSONALI) throw tokenNonValido();
  if (contenuto.aud !== ID_APP) throw tokenNonValido();

  // 4) Le date (in secondi): non scaduto, e non "dal futuro"
  const adesso = Math.floor(Date.now() / 1000);
  const { exp, iat, nbf } = contenuto;
  if (typeof exp !== "number" || adesso > exp + TOLLERANZA) throw tokenNonValido();
  if (typeof iat !== "number" || iat > adesso + TOLLERANZA) throw tokenNonValido();
  if (nbf !== undefined && (typeof nbf !== "number" || nbf > adesso + TOLLERANZA)) throw tokenNonValido();

  // 5) Il "sub" (ID dell'account): ne teniamo solo l'impronta
  if (typeof contenuto.sub !== "string" || contenuto.sub.length === 0) throw tokenNonValido();
  const subHash = await sha256Esadecimale(contenuto.sub);

  // 6) L'email: può mancare (allora null). Se c'è ma è strana, non può essere un developer.
  if (contenuto.email === undefined || contenuto.email === null) return { email: null, subHash };
  const email = normalizzaEmail(contenuto.email);
  if (!email) throw new ErroreVoltix(403, "non_developer", "Questo account non è un developer di Voltix.");
  return { email, subHash };
}
