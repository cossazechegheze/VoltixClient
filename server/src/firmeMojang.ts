// Verifica dell'identità con le FIRME di Mojang, senza contattare Mojang.
//
// Perché: i server di Mojang rispondono 403 a tutte le richieste che arrivano da Cloudflare
// Workers (provato il 2026-12-17: hasJoined, profili, publickeys… tutti 403, mentre da un PC
// normale rispondono 200/204). Quindi "hasJoined" dal Worker non può funzionare.
//
// Come funziona (nessun token arriva mai qui):
//  1. Il launcher (o la mod) chiede a Mojang il suo "certificato giocatore"
//     (POST api.minecraftservices.com/player/certificates: è la stessa chiave che Minecraft usa
//     per firmare la chat). Mojang firma: UUID + scadenza + chiave pubblica del giocatore.
//  2. Con la chiave PRIVATA (che resta sul PC) il launcher firma la nostra sfida (serverId).
//  3. Il launcher prende anche il profilo pubblico firmato da Mojang ("textures"), che contiene
//     UUID e nome attuale.
//  Qui controlliamo le tre firme con le chiavi PUBBLICHE di Mojang (chiavi-mojang.json).
//  Formato dei dati firmati: lo stesso di Minecraft/Velocity (IdentifiedKeyImpl, revisione V2):
//  UUID (16 byte) + scadenza in millisecondi (8 byte, big endian) + chiave pubblica (DER X.509),
//  firmati SHA1withRSA. La sfida è firmata SHA256withRSA, come i messaggi della chat.

import chiaviMojang from "./chiavi-mojang.json";
import { ErroreVoltix } from "./risposte";
import type { Ambiente } from "./tipi";

/** Quello che il launcher manda per farsi riconoscere (tutti testi base64, tranne uuid e scadenza). */
export interface ProvaIdentita {
  uuid: string;
  chiavePubblica: string;
  scadenzaChiave: number;
  firmaMojang: string;
  firmaSfida: string;
  textures: { valore: string; firma: string };
}

/** Il testo che il giocatore firma: diverso da qualsiasi messaggio di chat, quindi non riutilizzabile. */
export function testoSfida(serverId: string, uuid: string): string {
  return `voltix-accesso:${serverId}:${uuid}`;
}

const nonValido = (dettaglio: string, msg = "La verifica dell'account non è riuscita. Riprova.") =>
  new ErroreVoltix(401, "non_verificato", msg, dettaglio);

function daBase64(testo: unknown, campo: string, massimo = 4096): Uint8Array {
  if (typeof testo !== "string" || testo.length === 0 || testo.length > massimo) {
    throw new ErroreVoltix(400, "richiesta_non_valida", `Il campo ${campo} non è valido.`);
  }
  try {
    const binario = atob(testo);
    const byte = new Uint8Array(binario.length);
    for (let i = 0; i < binario.length; i++) byte[i] = binario.charCodeAt(i);
    return byte;
  } catch {
    throw new ErroreVoltix(400, "richiesta_non_valida", `Il campo ${campo} non è valido.`);
  }
}

/** Le chiavi di Mojang. Nei test (SOLO con MODALITA_PROVA="1") si possono usare chiavi finte. */
function chiavi(env: Ambiente): { profilo: string[]; certificati: string[] } {
  if (env.MODALITA_PROVA === "1" && env.CHIAVI_MOJANG_PROVA) {
    const finte = JSON.parse(env.CHIAVI_MOJANG_PROVA) as { profilePropertyKeys: string[]; playerCertificateKeys: string[] };
    return { profilo: finte.profilePropertyKeys, certificati: finte.playerCertificateKeys };
  }
  return { profilo: chiaviMojang.profilePropertyKeys, certificati: chiaviMojang.playerCertificateKeys };
}

async function verificaRsa(chiaveDer: Uint8Array, hash: "SHA-1" | "SHA-256", firma: Uint8Array, dati: Uint8Array): Promise<boolean> {
  try {
    const chiave = await crypto.subtle.importKey("spki", chiaveDer, { name: "RSASSA-PKCS1-v1_5", hash }, false, ["verify"]);
    return await crypto.subtle.verify("RSASSA-PKCS1-v1_5", chiave, firma, dati);
  } catch {
    return false;
  }
}

async function unaChiaveVa(elenco: string[], hash: "SHA-1", firma: Uint8Array, dati: Uint8Array): Promise<boolean> {
  for (const k of elenco) {
    if (await verificaRsa(daBase64(k, "chiave"), hash, firma, dati)) return true;
  }
  return false;
}

/** I byte firmati da Mojang nel certificato: UUID + scadenza + chiave pubblica (come Velocity). */
export function datiCertificato(uuid: string, scadenzaMs: number, chiaveDer: Uint8Array): Uint8Array {
  const dati = new Uint8Array(24 + chiaveDer.length);
  for (let i = 0; i < 16; i++) dati[i] = parseInt(uuid.slice(i * 2, i * 2 + 2), 16);
  new DataView(dati.buffer).setBigInt64(16, BigInt(scadenzaMs), false);
  dati.set(chiaveDer, 24);
  return dati;
}

/**
 * Controlla tutto e restituisce UUID e nome veri. Lancia ErroreVoltix (con un "dettaglio" che dice
 * quale controllo non è passato) se qualcosa non va.
 */
export async function verificaIdentita(
  env: Ambiente,
  prova: ProvaIdentita,
  serverId: string,
  nomeRichiesto: string,
  adesso = Date.now(),
): Promise<{ uuid: string; nome: string }> {
  const uuid = typeof prova.uuid === "string" ? prova.uuid.replace(/-/g, "").toLowerCase() : "";
  if (!/^[0-9a-f]{32}$/.test(uuid)) throw new ErroreVoltix(400, "richiesta_non_valida", "L'UUID non è valido.");
  const scadenza = prova.scadenzaChiave;
  if (typeof scadenza !== "number" || !Number.isSafeInteger(scadenza)) {
    throw new ErroreVoltix(400, "richiesta_non_valida", "La scadenza non è valida.");
  }
  if (scadenza <= adesso) throw nonValido("certificato_scaduto", "Il certificato del tuo account è scaduto: riprova.");

  const { profilo, certificati } = chiavi(env);
  const chiaveDer = daBase64(prova.chiavePubblica, "chiavePubblica");

  // 1) Mojang ha firmato questa chiave per questo UUID?
  const okCertificato = await unaChiaveVa(certificati, "SHA-1", daBase64(prova.firmaMojang, "firmaMojang"), datiCertificato(uuid, scadenza, chiaveDer));
  if (!okCertificato) throw nonValido("firma_certificato");

  // 2) Chi ha mandato la richiesta possiede la chiave privata? (ha firmato la nostra sfida)
  const okSfida = await verificaRsa(chiaveDer, "SHA-256", daBase64(prova.firmaSfida, "firmaSfida"), new TextEncoder().encode(testoSfida(serverId, uuid)));
  if (!okSfida) throw nonValido("firma_sfida");

  // 3) Il nome: dal profilo pubblico firmato da Mojang (textures), che deve essere dello stesso UUID.
  const valore = prova.textures?.valore;
  if (typeof valore !== "string" || valore.length > 8192) throw new ErroreVoltix(400, "richiesta_non_valida", "Il profilo non è valido.");
  const okProfilo = await unaChiaveVa(profilo, "SHA-1", daBase64(prova.textures?.firma, "textures.firma", 8192), new TextEncoder().encode(valore));
  if (!okProfilo) throw nonValido("firma_profilo");
  let contenuto: { profileId?: unknown; profileName?: unknown; timestamp?: unknown };
  try {
    contenuto = JSON.parse(new TextDecoder().decode(daBase64(valore, "textures.valore", 8192)));
  } catch {
    throw nonValido("profilo_illeggibile");
  }
  const idProfilo = typeof contenuto.profileId === "string" ? contenuto.profileId.replace(/-/g, "").toLowerCase() : "";
  const nome = typeof contenuto.profileName === "string" ? contenuto.profileName : "";
  if (idProfilo !== uuid || !/^[A-Za-z0-9_]{1,16}$/.test(nome)) throw nonValido("profilo_diverso");
  // Il profilo deve essere recente (Mojang mette l'ora di quando l'ha dato): massimo 1 giorno.
  const quando = typeof contenuto.timestamp === "number" ? contenuto.timestamp : 0;
  if (quando < adesso - 24 * 3600_000 || quando > adesso + 10 * 60_000) throw nonValido("profilo_vecchio");
  // La sfida era stata chiesta con questo nome (anche se cambia maiuscole/minuscole va bene).
  if (nome.toLowerCase() !== nomeRichiesto.toLowerCase()) throw nonValido("nome_diverso");

  return { uuid, nome };
}
