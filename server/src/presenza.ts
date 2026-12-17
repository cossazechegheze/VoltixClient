// LA PRESENZA: il gioco ogni 2 minuti dice "ci sono!". Così gli amici sanno chi è online.
// Il launcher può anche dire quale versione usa (es. {"versioneLauncher":"2.0.1"}): serve per le statistiche.

import type { Ambiente, Giocatore } from "./tipi";
import { json } from "./risposte";

const UN_MINUTO = 60_000;
const VERSIONE_VALIDA = /^\d{1,3}\.\d{1,3}\.\d{1,3}$/;

/**
 * Legge la versione del launcher dal corpo, se c'è ed è giusta. Altrimenti null.
 * Un corpo vuoto, strano o sbagliato NON è un errore: la presenza funziona lo stesso.
 */
async function versioneDalCorpo(richiesta: Request): Promise<string | null> {
  try {
    const testo = await richiesta.text();
    if (testo.length === 0 || testo.length > 10_000) return null;
    const dati: unknown = JSON.parse(testo);
    if (typeof dati !== "object" || dati === null) return null;
    const versione = (dati as Record<string, unknown>).versioneLauncher;
    return typeof versione === "string" && VERSIONE_VALIDA.test(versione) ? versione : null;
  } catch {
    return null;
  }
}

/** POST /v1/presenza → {"ok":true,"richiesteInArrivo":n} */
export async function aggiornaPresenza(richiesta: Request, env: Ambiente, io: Giocatore): Promise<Response> {
  const adesso = Date.now();
  const versione = await versioneDalCorpo(richiesta);
  const [, conteggio] = await env.DB.batch([
    // Per risparmiare scritture sul database: aggiorniamo SOLO se l'ultima volta
    // è più vecchia di 60 secondi (il piano gratis ha un limite di scritture al giorno).
    // La versione del launcher si aggiorna insieme (se non c'è, resta quella di prima).
    env.DB.prepare(
      "UPDATE utenti SET ultima_presenza = ?2, versione_launcher = COALESCE(?4, versione_launcher) WHERE uuid = ?1 AND (ultima_presenza IS NULL OR ultima_presenza < ?3)",
    ).bind(io.uuid, adesso, adesso - UN_MINUTO, versione),
    env.DB.prepare("SELECT COUNT(*) AS n FROM richieste WHERE a = ?1").bind(io.uuid),
  ]);
  const n = (conteggio.results[0] as { n: number } | undefined)?.n ?? 0;
  return json({ ok: true, richiesteInArrivo: n });
}
