// LA PRESENZA: il gioco ogni 2 minuti dice "ci sono!". Così gli amici sanno chi è online.

import type { Ambiente, Giocatore } from "./tipi";
import { json } from "./risposte";

const UN_MINUTO = 60_000;

/** POST /v1/presenza → {"ok":true,"richiesteInArrivo":n} */
export async function aggiornaPresenza(env: Ambiente, io: Giocatore): Promise<Response> {
  const adesso = Date.now();
  const [, conteggio] = await env.DB.batch([
    // Per risparmiare scritture sul database: aggiorniamo SOLO se l'ultima volta
    // è più vecchia di 60 secondi (il piano gratis ha un limite di scritture al giorno).
    env.DB.prepare(
      "UPDATE utenti SET ultima_presenza = ?2 WHERE uuid = ?1 AND (ultima_presenza IS NULL OR ultima_presenza < ?3)",
    ).bind(io.uuid, adesso, adesso - UN_MINUTO),
    env.DB.prepare("SELECT COUNT(*) AS n FROM richieste WHERE a = ?1").bind(io.uuid),
  ]);
  const n = (conteggio.results[0] as { n: number } | undefined)?.n ?? 0;
  return json({ ok: true, richiesteInArrivo: n });
}
