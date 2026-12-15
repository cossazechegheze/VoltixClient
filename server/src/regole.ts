// LE REGOLE DEI SERVER: su alcuni server (es. Hypixel) certe funzioni della mod vanno spente.
// Per cambiare le regole basta modificare il file regole.json e rifare il deploy.

import regole from "./regole.json";
import { json } from "./risposte";

/** GET /v1/regole */
export function mostraRegole(): Response {
  const risposta = json(regole);
  risposta.headers.set("Cache-Control", "public, max-age=300"); // i client possono ricordarle per 5 minuti
  return risposta;
}
