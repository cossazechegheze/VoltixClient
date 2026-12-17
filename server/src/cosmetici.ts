// I COSMETICI: il logo Voltix vicino al nome e il mantello Voltix.

import type { Ambiente, Giocatore } from "./tipi";
import { ErroreVoltix, errori, json, leggiCorpo, normalizzaUuid } from "./risposte";
// L'immagine del mantello, già pronta dentro il server (wrangler la include come dati binari).
import mantelloPng from "../assets/mantello-voltix.png";

const DISPONIBILI = [
  { id: "logo", nome: "Logo Voltix sul nome" },
  { id: "mantello", nome: "Mantello Voltix" },
];

type Scelti = { logo: boolean; mantello: boolean };

async function leggiScelti(env: Ambiente, uuid: string): Promise<Scelti> {
  const riga = await env.DB.prepare("SELECT logo, mantello FROM utenti WHERE uuid = ?1")
    .bind(uuid)
    .first<{ logo: number; mantello: number }>();
  // Nel database 1 = sì e 0 = no. Se il giocatore non c'è, usiamo i valori di partenza.
  return { logo: riga ? riga.logo === 1 : true, mantello: riga ? riga.mantello === 1 : false };
}

/** La corona del developer: null se questo giocatore non è un developer collegato, altrimenti se la mostra. */
async function leggiCorona(env: Ambiente, uuid: string): Promise<boolean | null> {
  const r = await env.DB.prepare("SELECT corona FROM sviluppatori WHERE uuid = ?1").bind(uuid).first<{ corona: number }>();
  return r ? r.corona === 1 : null;
}

/** GET /v1/cosmetici → {"disponibili","scelti","corona"} (corona: null se non sei developer) */
export async function mostraCosmetici(env: Ambiente, io: Giocatore): Promise<Response> {
  return json({ disponibili: DISPONIBILI, scelti: await leggiScelti(env, io.uuid), corona: await leggiCorona(env, io.uuid) });
}

/**
 * POST /v1/corona {"visibile":bool} — "Mostra la mia corona". Cambia SOLO la riga del developer
 * collegato all'UUID del token: nessuno può cambiare la corona di un altro, e chi non è developer
 * riceve 403. Chi ha la corona lo decide solo il server (developer verificati e collegati).
 */
export async function cambiaCorona(richiesta: Request, env: Ambiente, io: Giocatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  if (typeof corpo.visibile !== "boolean") throw errori.richiestaNonValida('"visibile" deve essere true o false.');
  const r = await env.DB.prepare("UPDATE sviluppatori SET corona = ?1 WHERE uuid = ?2").bind(corpo.visibile ? 1 : 0, io.uuid).run();
  if (!r.meta.changes) throw new ErroreVoltix(403, "non_developer", "Solo i developer hanno la corona.");
  return json({ ok: true, corona: corpo.visibile });
}

/** POST /v1/cosmetici {"logo":bool,"mantello":bool} (anche uno solo) */
export async function cambiaCosmetici(richiesta: Request, env: Ambiente, io: Giocatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const cambi: string[] = [];
  const valori: number[] = [];
  for (const nome of ["logo", "mantello"] as const) {
    if (corpo[nome] === undefined) continue;
    if (typeof corpo[nome] !== "boolean") throw errori.richiestaNonValida(`"${nome}" deve essere true o false.`);
    cambi.push(`${nome} = ?${valori.length + 2}`);
    valori.push(corpo[nome] ? 1 : 0);
  }
  if (cambi.length === 0) throw errori.richiestaNonValida('Manda almeno "logo" o "mantello".');
  await env.DB.prepare(`UPDATE utenti SET ${cambi.join(", ")} WHERE uuid = ?1`)
    .bind(io.uuid, ...valori)
    .run();
  return json({ ok: true, scelti: await leggiScelti(env, io.uuid) });
}

/** POST /v1/utenti/controlla {"uuids":[...]} → quali di questi giocatori usano VoltixClient? */
export async function controllaUtenti(richiesta: Request, env: Ambiente): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const lista = corpo.uuids;
  if (!Array.isArray(lista)) throw errori.richiestaNonValida('Manca la lista "uuids".');
  if (lista.length > 100) throw errori.richiestaNonValida("Puoi controllare al massimo 100 giocatori alla volta.");

  // Puliamo gli UUID e togliamo i doppioni (quelli sbagliati li saltiamo).
  const uuids = [...new Set(lista.map(normalizzaUuid).filter((u): u is string => u !== null))];
  const voltix: Record<string, Scelti & { corona: boolean }> = {};
  if (uuids.length > 0) {
    const segnaposti = uuids.map((_, i) => `?${i + 1}`).join(", ");
    const { results } = await env.DB.prepare(`SELECT uuid, logo, mantello FROM utenti WHERE uuid IN (${segnaposti})`)
      .bind(...uuids)
      .all<{ uuid: string; logo: number; mantello: number }>();
    for (const r of results) voltix[r.uuid] = { logo: r.logo === 1, mantello: r.mantello === 1, corona: false };
    // La corona: SOLO developer verificati e collegati che la mostrano (lo decide il server).
    const conCorona = await env.DB.prepare(`SELECT uuid FROM sviluppatori WHERE corona = 1 AND uuid IN (${segnaposti})`)
      .bind(...uuids)
      .all<{ uuid: string }>();
    for (const r of conCorona.results) if (voltix[r.uuid]) voltix[r.uuid].corona = true;
  }
  return json({ voltix });
}

/** GET /v1/cosmetici/mantello.png → l'immagine del mantello */
export function immagineMantello(): Response {
  return new Response(mantelloPng, {
    headers: { "Content-Type": "image/png", "Cache-Control": "public, max-age=86400" },
  });
}
