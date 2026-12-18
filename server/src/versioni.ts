// Versioni beta e pubblicazione (dalla 2.0.4).
//
// - Ogni nuova versione viene pubblicata su GitHub come "pre-release" (beta).
// - GET /v1/canale: il launcher chiede "questo account è un developer?". Solo i developer
//   (verificati dal server) ricevono le beta in automatico; gli altri solo le versioni normali.
// - POST /v1/dev/pubblica: un developer (ID token Microsoft) trasforma una beta in versione normale.
//   La chiave GitHub sta SOLO qui, come segreto del Worker (wrangler secret put GITHUB_TOKEN):
//   il launcher non ne ha nessuna. Ogni pubblicazione finisce nel registro dei developer.
import { ErroreVoltix, json, leggiCorpo } from "./risposte";
import type { Ambiente, Giocatore, Sviluppatore } from "./tipi";

/** Il repository delle versioni (l'unico a cui la chiave GitHub può accedere). */
export const REPOSITORY = "cossazechegheze/VoltixClient";
const API_GITHUB = "https://api.github.com";

/** GET /v1/canale → {"beta": true} se il mio account Minecraft è collegato a un developer. */
export async function canaleAggiornamenti(env: Ambiente, io: Giocatore): Promise<Response> {
  const riga = await env.DB.prepare("SELECT 1 AS si FROM sviluppatori WHERE uuid = ?1").bind(io.uuid).first();
  return json({ beta: riga !== null });
}

const chiaveMancante = () =>
  new ErroreVoltix(
    503,
    "chiave_github_mancante",
    "Sul server Voltix manca la chiave GitHub per pubblicare: non è stato pubblicato niente. Va aggiunta con \"wrangler secret put GITHUB_TOKEN\".",
  );
const chiaveNonValida = (stato: number) =>
  new ErroreVoltix(
    503,
    "chiave_github_non_valida",
    "La chiave GitHub del server è scaduta o non ha il permesso giusto: non è stato pubblicato niente. Creane una nuova (vedi docs/CHIAVE-GITHUB.md).",
    `github_http_${stato}`,
  );

async function github(env: Ambiente, metodo: string, percorso: string, corpo?: unknown): Promise<Response> {
  return fetch(`${API_GITHUB}/repos/${REPOSITORY}${percorso}`, {
    method: metodo,
    headers: {
      Authorization: `Bearer ${env.GITHUB_TOKEN}`,
      Accept: "application/vnd.github+json",
      "X-GitHub-Api-Version": "2022-11-28",
      "User-Agent": "VoltixServer",
      ...(corpo ? { "Content-Type": "application/json" } : {}),
    },
    body: corpo ? JSON.stringify(corpo) : undefined,
  });
}

/**
 * POST /v1/dev/pubblica {"versione":"2.0.4"} → la pre-release v2.0.4 diventa una versione normale
 * e "l'ultima" (latest). Se la chiave manca o non va, risponde con un errore chiaro e non cambia niente.
 */
export async function pubblicaVersione(richiesta: Request, env: Ambiente, io: Sviluppatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta, 1_000);
  const versione = typeof corpo.versione === "string" ? corpo.versione.trim().replace(/^v/i, "") : "";
  if (!/^\d{1,3}\.\d{1,3}\.\d{1,3}$/.test(versione)) {
    throw new ErroreVoltix(400, "versione_non_valida", "Versione non valida (deve essere tipo 2.0.4).");
  }
  if (!env.GITHUB_TOKEN) throw chiaveMancante();

  const trovata = await github(env, "GET", `/releases/tags/v${versione}`);
  if (trovata.status === 401 || trovata.status === 403) throw chiaveNonValida(trovata.status);
  if (trovata.status === 404) {
    throw new ErroreVoltix(404, "versione_non_trovata", `La versione ${versione} non esiste su GitHub.`);
  }
  if (!trovata.ok) {
    throw new ErroreVoltix(502, "github_non_risponde", "GitHub non risponde: riprova tra poco.", `github_http_${trovata.status}`);
  }
  const release = (await trovata.json()) as { id?: number; prerelease?: boolean; draft?: boolean };
  if (typeof release.id !== "number") {
    throw new ErroreVoltix(502, "github_non_risponde", "Risposta strana da GitHub: riprova tra poco.");
  }
  if (release.draft) {
    throw new ErroreVoltix(409, "versione_bozza", `La versione ${versione} è ancora una bozza su GitHub.`);
  }
  if (!release.prerelease) {
    throw new ErroreVoltix(409, "gia_pubblicata", `La versione ${versione} è già pubblicata per tutti.`);
  }

  const cambiata = await github(env, "PATCH", `/releases/${release.id}`, { prerelease: false, make_latest: "true", name: `VoltixClient ${versione}` });
  if (cambiata.status === 401 || cambiata.status === 403 || cambiata.status === 404) throw chiaveNonValida(cambiata.status);
  if (!cambiata.ok) {
    throw new ErroreVoltix(502, "github_non_risponde", "GitHub non ha accettato la modifica: riprova tra poco.", `github_http_${cambiata.status}`);
  }

  const quando = Date.now();
  await env.DB.prepare(
    "INSERT INTO registro_sviluppatori (azione, email, da, quando, dettaglio) VALUES ('pubblicata', ?1, ?1, ?2, ?3)",
  )
    .bind(io.email, quando, `v${versione}`)
    .run();
  console.log(`[pubblica] v${versione} pubblicata per tutti`);
  return json({ ok: true, versione, quando });
}
