// Attrezzi per i test dei developer: creiamo una "finta Microsoft" con una chiave RSA nostra
// e firmiamo noi gli ID token. Il server la usa solo perché nei test c'è MODALITA_PROVA=1 + JWKS_PROVA.
import { env } from "cloudflare:workers";
import worker from "../src/index";
import type { Ambiente } from "../src/tipi";
import { richiesta, type Opzioni } from "./aiuto";

export const EMITTENTE = "https://login.microsoftonline.com/9188040d-6c67-4c5b-b112-36a304b66dad/v2.0";
export const TENANT = "9188040d-6c67-4c5b-b112-36a304b66dad";
export const ID_APP = "7dcbd44d-c682-414d-9459-9ca83a7dd833";
// Il primo developer dei test (in produzione arriva dal segreto PRIMO_DEVELOPER).
export const PRIMO_DEVELOPER = "primo.developer@esempio.it";

const coppia = (await crypto.subtle.generateKey(
  { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
  true,
  ["sign", "verify"],
)) as CryptoKeyPair;
const pubblica = (await crypto.subtle.exportKey("jwk", coppia.publicKey)) as JsonWebKey;
export const KID = "chiave-prova-1";
export const JWKS = JSON.stringify({ keys: [{ kty: "RSA", use: "sig", kid: KID, n: pubblica.n, e: pubblica.e }] });

/** L'ambiente dei test con la finta Microsoft accesa. */
export const AMBIENTE_PROVA: Partial<Ambiente> = { MODALITA_PROVA: "1", JWKS_PROVA: JWKS };

function base64Url(byte: Uint8Array | string): string {
  const b = typeof byte === "string" ? new TextEncoder().encode(byte) : byte;
  let s = "";
  for (const x of b) s += String.fromCharCode(x);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

/** Il "sub" predefinito di un'email (così la stessa persona ha sempre lo stesso sub). */
export function subDi(email: string): string {
  return "sub-" + email.trim().toLowerCase();
}

/** Crea un ID token firmato. "contenuto" cambia/aggiunge informazioni; con undefined le togli. */
export async function creaIdToken(
  contenuto: Record<string, unknown> = {},
  intestazione: Record<string, unknown> = {},
): Promise<string> {
  const adesso = Math.floor(Date.now() / 1000);
  const email = (contenuto.email ?? PRIMO_DEVELOPER) as string;
  const dati: Record<string, unknown> = {
    iss: EMITTENTE,
    tid: TENANT,
    aud: ID_APP,
    sub: subDi(String(email)),
    email,
    iat: adesso,
    nbf: adesso,
    exp: adesso + 3600,
    ...contenuto,
  };
  const testa = { alg: "RS256", typ: "JWT", kid: KID, ...intestazione };
  const parte = `${base64Url(JSON.stringify(testa))}.${base64Url(JSON.stringify(dati))}`;
  const firma = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", coppia.privateKey, new TextEncoder().encode(parte));
  return `${parte}.${base64Url(new Uint8Array(firma))}`;
}

export interface OpzioniDev extends Opzioni {
  idToken?: string | null;
  ambiente?: Partial<Ambiente>;
}

/** Chiama il server come developer (con l'intestazione X-Voltix-Id). */
export async function chiamaDev(metodo: string, percorso: string, o: OpzioniDev = {}) {
  const req = richiesta(metodo, percorso, o);
  if (o.idToken) req.headers.set("X-Voltix-Id", o.idToken);
  const risposta = await worker.fetch(req, { ...(env as unknown as Ambiente), ...AMBIENTE_PROVA, ...o.ambiente });
  const testo = await risposta.text();
  let dati: any = null;
  try {
    dati = JSON.parse(testo);
  } catch {
    dati = testo;
  }
  return { stato: risposta.status, dati, risposta };
}

/** Come chiamaDev, ma con un token valido per quell'email. */
export async function comeDev(email: string, metodo: string, percorso: string, o: OpzioniDev = {}) {
  return chiamaDev(metodo, percorso, { ...o, idToken: await creaIdToken({ email }) });
}
