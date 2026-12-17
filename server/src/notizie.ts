// LE NOTIZIE mostrate nel launcher. I developer le scrivono, cambiano e cancellano dal launcher.

import type { Ambiente } from "./tipi";
import { ErroreVoltix, json, leggiCorpo } from "./risposte";

const COLONNE = "id, titolo, testo, data, link, immagine";

/** GET /v1/notizie → le 10 notizie più recenti */
export async function elencoNotizie(env: Ambiente): Promise<Response> {
  const { results } = await env.DB.prepare(`SELECT ${COLONNE} FROM notizie ORDER BY data DESC, id DESC LIMIT 10`).all();
  return json({ notizie: results });
}

// ---------- Pagine dei developer ----------

interface DatiNotizia {
  titolo: string;
  testo: string;
  link: string | null;
  immagine: string | null;
}

function notiziaNonValida(messaggio: string): ErroreVoltix {
  return new ErroreVoltix(400, "notizia_non_valida", messaggio);
}

function notiziaInesistente(): ErroreVoltix {
  return new ErroreVoltix(404, "notizia_inesistente", "Questa notizia non esiste.");
}

/** Un testo obbligatorio da min a max caratteri (togliamo gli spazi all'inizio e alla fine). */
function testoTra(valore: unknown, min: number, max: number, nome: string): string {
  if (typeof valore !== "string") throw notiziaNonValida(`${nome}: deve essere un testo.`);
  const pulito = valore.trim();
  if (pulito.length < min || pulito.length > max) {
    throw notiziaNonValida(`${nome}: deve avere da ${min} a ${max} caratteri.`);
  }
  return pulito;
}

/** Un indirizzo facoltativo: solo https://, massimo 500 caratteri. */
function indirizzoFacoltativo(valore: unknown, nome: string): string | null {
  if (valore === undefined || valore === null || valore === "") return null;
  if (typeof valore !== "string" || valore.length > 500 || !valore.startsWith("https://") || /\s/.test(valore)) {
    throw notiziaNonValida(`${nome}: deve essere un indirizzo https:// (massimo 500 caratteri).`);
  }
  try {
    if (new URL(valore).protocol !== "https:") throw new Error();
  } catch {
    throw notiziaNonValida(`${nome}: deve essere un indirizzo https:// (massimo 500 caratteri).`);
  }
  return valore;
}

async function leggiNotizia(richiesta: Request): Promise<DatiNotizia> {
  const corpo = await leggiCorpo(richiesta);
  return {
    titolo: testoTra(corpo.titolo, 1, 120, "titolo"),
    testo: testoTra(corpo.testo, 1, 2000, "testo"),
    link: indirizzoFacoltativo(corpo.link, "link"),
    immagine: indirizzoFacoltativo(corpo.immagine, "immagine"),
  };
}

async function notiziaDaId(env: Ambiente, id: number) {
  return env.DB.prepare(`SELECT ${COLONNE} FROM notizie WHERE id = ?1`).bind(id).first();
}

/** GET /v1/dev/notizie → tutte le notizie, le più recenti prima */
export async function tutteLeNotizie(env: Ambiente): Promise<Response> {
  const { results } = await env.DB.prepare(`SELECT ${COLONNE} FROM notizie ORDER BY data DESC, id DESC`).all();
  return json({ notizie: results });
}

/** POST /v1/dev/notizie {"titolo","testo","link"?,"immagine"?} → la notizia creata */
export async function creaNotizia(richiesta: Request, env: Ambiente): Promise<Response> {
  const n = await leggiNotizia(richiesta);
  const creata = await env.DB.prepare(
    `INSERT INTO notizie (titolo, testo, data, link, immagine) VALUES (?1, ?2, ?3, ?4, ?5) RETURNING ${COLONNE}`,
  )
    .bind(n.titolo, n.testo, Date.now(), n.link, n.immagine)
    .first();
  return json({ notizia: creata }, 201);
}

/** PUT /v1/dev/notizie/:id → cambia la notizia (la data resta quella di prima) */
export async function cambiaNotizia(richiesta: Request, env: Ambiente, id: number): Promise<Response> {
  const n = await leggiNotizia(richiesta);
  const r = await env.DB.prepare("UPDATE notizie SET titolo = ?2, testo = ?3, link = ?4, immagine = ?5 WHERE id = ?1")
    .bind(id, n.titolo, n.testo, n.link, n.immagine)
    .run();
  if (!r.meta.changes) throw notiziaInesistente();
  return json({ notizia: await notiziaDaId(env, id) });
}

/** DELETE /v1/dev/notizie/:id */
export async function cancellaNotizia(env: Ambiente, id: number): Promise<Response> {
  const r = await env.DB.prepare("DELETE FROM notizie WHERE id = ?1").bind(id).run();
  if (!r.meta.changes) throw notiziaInesistente();
  return json({ ok: true });
}
