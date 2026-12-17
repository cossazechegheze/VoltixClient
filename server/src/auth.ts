// L'ACCESSO: come facciamo a sapere che sei davvero tu?
//
// Usiamo lo stesso trucco dei server Minecraft:
//  1. Il server inventa una "sfida" (serverId).
//  2. Il gioco dice a Mojang: "sto entrando in un server con questa sfida".
//  3. Il server chiede a Mojang: "questo giocatore ha davvero usato questa sfida?"
//     Se Mojang dice di sì, sei tu! E ti diamo un "token Voltix".
//
// Il token NON viene salvato da nessuna parte: è "firmato" con un segreto (HMAC).
// Se qualcuno lo modifica anche di una sola lettera, la firma non torna più.

import type { Ambiente, Giocatore } from "./tipi";
import { verificaIdentita, type ProvaIdentita } from "./firmeMojang";
import { ErroreVoltix, errori, controllaNome, controllaUuid, json, leggiCorpo } from "./risposte";

const UN_MINUTO = 60_000;
const TRENTA_GIORNI = 30 * 24 * 60 * 60 * 1000;
const codificatore = new TextEncoder();

// ---------- Piccoli attrezzi ----------

/** Prepara la "chiave" HMAC a partire dal segreto. */
async function chiave(segreto: string): Promise<CryptoKey> {
  if (!segreto) throw new Error("Manca il segreto SEGRETO_TOKEN!");
  return crypto.subtle.importKey("raw", codificatore.encode(segreto), { name: "HMAC", hash: "SHA-256" }, false, [
    "sign",
    "verify",
  ]);
}

/** Trasforma dei byte in testo esadecimale (0-9, a-f). */
function inEsadecimale(byte: ArrayBuffer): string {
  return [...new Uint8Array(byte)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Base64 "per URL" (senza + / =), comodo da mettere nelle intestazioni. */
function inBase64Url(byte: Uint8Array): string {
  let testo = "";
  for (const b of byte) testo += String.fromCharCode(b);
  return btoa(testo).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function daBase64Url(testo: string): Uint8Array {
  const normale = testo.replace(/-/g, "+").replace(/_/g, "/");
  const binario = atob(normale + "=".repeat((4 - (normale.length % 4)) % 4));
  return Uint8Array.from(binario, (c) => c.charCodeAt(0));
}

// ---------- La sfida (serverId) ----------

/**
 * Calcola la sfida per un nome in una certa "finestra" di 60 secondi.
 * Stesso nome + stessa finestra = stessa sfida, quindi non serve salvarla!
 */
export async function calcolaServerId(segreto: string, nome: string, finestra: number): Promise<string> {
  const firma = await crypto.subtle.sign("HMAC", await chiave(segreto), codificatore.encode(`sfida:${nome.toLowerCase()}:${finestra}`));
  return inEsadecimale(firma).slice(0, 40); // 40 caratteri esadecimali
}

/** In quale finestra di 60 secondi siamo adesso? */
export function finestraAttuale(adesso = Date.now()): number {
  return Math.floor(adesso / UN_MINUTO);
}

// ---------- Il token Voltix ----------

/** Crea un token firmato che dura 30 giorni. */
export async function creaToken(segreto: string, giocatore: Giocatore, adesso = Date.now()): Promise<string> {
  const contenuto = { u: giocatore.uuid, n: giocatore.nome, s: adesso + TRENTA_GIORNI }; // s = scadenza
  const parteDati = inBase64Url(codificatore.encode(JSON.stringify(contenuto)));
  const firma = await crypto.subtle.sign("HMAC", await chiave(segreto), codificatore.encode(parteDati));
  return `${parteDati}.${inBase64Url(new Uint8Array(firma))}`;
}

/** Controlla un token: se è valido restituisce il giocatore, altrimenti null. */
export async function leggiToken(segreto: string, token: string, adesso = Date.now()): Promise<Giocatore | null> {
  const pezzi = token.split(".");
  if (pezzi.length !== 2 || token.length > 1000) return null;
  const [parteDati, parteFirma] = pezzi;
  try {
    const firma = daBase64Url(parteFirma);
    // L'ultima lettera del Base64 ha dei bit "inutili": accettiamo solo la scrittura esatta,
    // così nessuno può cambiare il token nemmeno di una lettera.
    if (inBase64Url(firma) !== parteFirma) return null;
    // crypto.subtle.verify confronta le firme in modo sicuro (sempre nello stesso tempo).
    const giusto = await crypto.subtle.verify("HMAC", await chiave(segreto), firma, codificatore.encode(parteDati));
    if (!giusto) return null;
    const contenuto = JSON.parse(new TextDecoder().decode(daBase64Url(parteDati)));
    if (typeof contenuto.u !== "string" || typeof contenuto.n !== "string" || typeof contenuto.s !== "number") return null;
    if (contenuto.s < adesso) return null; // scaduto!
    return { uuid: contenuto.u, nome: contenuto.n };
  } catch {
    return null; // qualsiasi cosa strana = token non valido
  }
}

/** Legge "Authorization: Bearer <token>" e restituisce il giocatore (o lancia un errore 401). */
export async function giocatoreDallaRichiesta(richiesta: Request, env: Ambiente): Promise<Giocatore> {
  const intestazione = richiesta.headers.get("Authorization") ?? "";
  const trovato = /^Bearer\s+(\S+)$/i.exec(intestazione);
  if (!trovato) throw errori.nonAutorizzato();
  const giocatore = await leggiToken(env.SEGRETO_TOKEN, trovato[1]);
  if (!giocatore) throw errori.nonAutorizzato();
  return giocatore;
}

// ---------- Le due pagine dell'accesso ----------

/** POST /v1/auth/inizia  {"nome"} → {"serverId","scadeTra"} */
export async function iniziaAccesso(richiesta: Request, env: Ambiente): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const nome = controllaNome(corpo.nome);
  const serverId = await calcolaServerId(env.SEGRETO_TOKEN, nome, finestraAttuale());
  // Vale per la finestra attuale e per quella dopo, quindi da 60 a 120 secondi.
  return json({ serverId, scadeTra: 120 });
}

/** POST /v1/auth/verifica  {"nome","serverId"} → {"token","uuid","nome"} */
export async function verificaAccesso(richiesta: Request, env: Ambiente): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const nome = controllaNome(corpo.nome);
  const serverId = corpo.serverId;
  if (typeof serverId !== "string" || !/^[0-9a-f]{40}$/.test(serverId)) {
    throw errori.richiestaNonValida("Il serverId non è valido.");
  }

  // 1) La sfida è nostra ed è ancora "fresca"? (finestra attuale o quella prima)
  const finestra = finestraAttuale();
  const attuale = await calcolaServerId(env.SEGRETO_TOKEN, nome, finestra);
  const precedente = await calcolaServerId(env.SEGRETO_TOKEN, nome, finestra - 1);
  if (serverId !== attuale && serverId !== precedente) {
    console.log("[auth] verifica: sfida diversa o scaduta");
    throw new ErroreVoltix(401, "sfida_non_valida", "La sfida è sbagliata o scaduta: ricomincia l'accesso.");
  }

  // 2a) Metodo principale (dalla 2.0.3): le firme di Mojang, controllate qui senza chiamare Mojang
  //     (i server di Mojang rispondono 403 ai Worker di Cloudflare). Vedi firmeMojang.ts.
  if (corpo.chiavePubblica !== undefined) {
    const { uuid, nome: nomeVero } = await verificaIdentita(env, corpo as unknown as ProvaIdentita, serverId, nome);
    await salvaGiocatore(env, uuid, nomeVero);
    const token = await creaToken(env.SEGRETO_TOKEN, { uuid, nome: nomeVero });
    console.log("[auth] verifica con firme Mojang: ok");
    return json({ token, uuid, nome: nomeVero, metodo: "firme" });
  }

  // 2b) Metodo vecchio (versioni fino alla 2.0.2): chiediamo a Mojang se il giocatore ha usato la sfida.
  //     Funziona solo se Mojang non blocca la richiesta.
  const base = env.MOJANG_SESSION_URL || "https://sessionserver.mojang.com";
  const indirizzo = `${base}/session/minecraft/hasJoined?username=${encodeURIComponent(nome)}&serverId=${serverId}`;
  let profilo: { id?: unknown; name?: unknown } | null = null;
  let statoMojang = 0;
  try {
    // Mojang rifiuta (403) le richieste senza User-Agent: i Worker non lo mettono da soli.
    const risposta = await fetch(indirizzo, {
      headers: { Accept: "application/json", "User-Agent": "VoltixServer/2.0.3 (+https://github.com/cossazechegheze/VoltixClient)" },
    });
    statoMojang = risposta.status;
    if (risposta.status === 200) profilo = await risposta.json();
  } catch {
    console.log("[auth] hasJoined: Mojang non risponde");
    throw new ErroreVoltix(500, "mojang_non_risponde", "I server di Mojang non rispondono. Riprova tra poco.", "mojang_rete");
  }
  // Nel log solo il codice HTTP di Mojang (niente nome, UUID o IP).
  console.log(`[auth] hasJoined: HTTP ${statoMojang}`);
  const uuid = typeof profilo?.id === "string" ? profilo.id.replace(/-/g, "").toLowerCase() : "";
  const nomeVero = typeof profilo?.name === "string" ? profilo.name : "";
  if (!/^[0-9a-f]{32}$/.test(uuid) || !nomeVero) {
    throw new ErroreVoltix(401, "non_verificato", "Mojang non ha confermato il tuo account. Riprova dal gioco.", `mojang_http_${statoMojang}`);
  }

  // 3) Registriamo il giocatore (o aggiorniamo il nome se l'ha cambiato).
  await salvaGiocatore(env, uuid, nomeVero);
  const token = await creaToken(env.SEGRETO_TOKEN, { uuid, nome: nomeVero });
  return json({ token, uuid, nome: nomeVero });
}

/** Crea il giocatore se è nuovo, altrimenti aggiorna solo il nome. */
export async function salvaGiocatore(env: Ambiente, uuid: string, nome: string): Promise<void> {
  await env.DB.prepare(
    `INSERT INTO utenti (uuid, nome, nome_minuscolo, ultima_presenza, creato) VALUES (?1, ?2, ?3, ?4, ?4)
     ON CONFLICT (uuid) DO UPDATE SET nome = excluded.nome, nome_minuscolo = excluded.nome_minuscolo
     WHERE utenti.nome <> excluded.nome`,
  )
    .bind(uuid, nome, nome.toLowerCase(), Date.now())
    .run();
}

// ---------- Modalità prova (SOLO sul computer di sviluppo) ----------

/** POST /v1/prova/registra {"uuid","nome"} → crea un giocatore finto e restituisce un token. */
export async function registraProva(richiesta: Request, env: Ambiente): Promise<Response> {
  // Doppio controllo: senza MODALITA_PROVA="1" questa pagina "non esiste".
  if (env.MODALITA_PROVA !== "1") throw errori.nonTrovato();
  const corpo = await leggiCorpo(richiesta);
  const nome = controllaNome(corpo.nome);
  const uuid = controllaUuid(corpo.uuid);
  await salvaGiocatore(env, uuid, nome);
  const token = await creaToken(env.SEGRETO_TOKEN, { uuid, nome });
  return json({ token, uuid, nome });
}
