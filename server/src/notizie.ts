// LE NOTIZIE mostrate nel launcher. Si aggiungono a mano con un comando (vedi README).

import type { Ambiente } from "./tipi";
import { json } from "./risposte";

/** GET /v1/notizie → le 10 notizie più recenti */
export async function elencoNotizie(env: Ambiente): Promise<Response> {
  const { results } = await env.DB.prepare(
    "SELECT id, titolo, testo, data, link, immagine FROM notizie ORDER BY data DESC, id DESC LIMIT 10",
  ).all();
  return json({ notizie: results });
}
