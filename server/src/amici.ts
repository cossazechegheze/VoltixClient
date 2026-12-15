// GLI AMICI: cercare giocatori, mandare richieste, accettare, rifiutare, togliere.

import type { Ambiente, Giocatore } from "./tipi";
import { ErroreVoltix, errori, controllaNome, controllaUuid, json, leggiCorpo } from "./risposte";

const TRE_MINUTI = 3 * 60 * 1000;
const UN_GIORNO = 24 * 60 * 60 * 1000;
/** Quante richieste di amicizia si possono mandare al giorno. */
export const RICHIESTE_AL_GIORNO = 30;

/** Nella tabella "amicizie" la coppia va sempre in ordine: prima l'UUID più "piccolo". */
function coppia(x: string, y: string): [string, string] {
  return x < y ? [x, y] : [y, x];
}

/** GET /v1/amici → amici, richieste ricevute e richieste inviate */
export async function elencoAmici(env: Ambiente, io: Giocatore): Promise<Response> {
  const adesso = Date.now();
  // Mandiamo le tre domande al database tutte insieme (più veloce).
  const [amici, ricevute, inviate] = await env.DB.batch([
    env.DB.prepare(
      `SELECT u.uuid, u.nome, u.ultima_presenza FROM amicizie f
       JOIN utenti u ON u.uuid = CASE WHEN f.utente_a = ?1 THEN f.utente_b ELSE f.utente_a END
       WHERE f.utente_a = ?1 OR f.utente_b = ?1 ORDER BY u.nome_minuscolo`,
    ).bind(io.uuid),
    env.DB.prepare(
      `SELECT u.uuid, u.nome, r.creata FROM richieste r JOIN utenti u ON u.uuid = r.da
       WHERE r.a = ?1 ORDER BY r.creata DESC`,
    ).bind(io.uuid),
    env.DB.prepare(
      `SELECT u.uuid, u.nome, r.creata FROM richieste r JOIN utenti u ON u.uuid = r.a
       WHERE r.da = ?1 ORDER BY r.creata DESC`,
    ).bind(io.uuid),
  ]);

  type RigaAmico = { uuid: string; nome: string; ultima_presenza: number | null };
  type RigaRichiesta = { uuid: string; nome: string; creata: number };

  return json({
    amici: (amici.results as RigaAmico[]).map((r) => ({
      uuid: r.uuid,
      nome: r.nome,
      // "online" = ha dato segni di vita negli ultimi 3 minuti
      online: r.ultima_presenza != null && adesso - r.ultima_presenza < TRE_MINUTI,
      ultimaPresenza: r.ultima_presenza,
    })),
    ricevute: (ricevute.results as RigaRichiesta[]).map((r) => ({ uuid: r.uuid, nome: r.nome, data: r.creata })),
    inviate: (inviate.results as RigaRichiesta[]).map((r) => ({ uuid: r.uuid, nome: r.nome, data: r.creata })),
  });
}

/** GET /v1/amici/cerca?nome=abc → al massimo 10 giocatori Voltix il cui nome inizia così */
export async function cercaAmici(url: URL, env: Ambiente, io: Giocatore): Promise<Response> {
  const testo = url.searchParams.get("nome") ?? "";
  if (!/^[A-Za-z0-9_]{2,16}$/.test(testo)) {
    throw errori.richiestaNonValida("Scrivi almeno 2 caratteri (solo lettere, numeri e _).");
  }
  const inizio = testo.toLowerCase();
  // Trucco: i nomi che iniziano con "abc" stanno tra "abc" e "abc~" in ordine alfabetico
  // ("~" viene dopo tutte le lettere, i numeri e "_"). Così il database usa l'indice ed è velocissimo.
  const { results } = await env.DB.prepare(
    `SELECT uuid, nome FROM utenti WHERE nome_minuscolo >= ?1 AND nome_minuscolo < ?2 AND uuid <> ?3
     ORDER BY nome_minuscolo LIMIT 10`,
  )
    .bind(inizio, inizio + "~", io.uuid)
    .all<{ uuid: string; nome: string }>();
  return json({ risultati: results.map((r) => ({ uuid: r.uuid, nome: r.nome })) });
}

/** POST /v1/amici/richiesta {"nome"} → "inviata" oppure "amici" (se l'altro ti aveva già chiesto) */
export async function mandaRichiesta(richiesta: Request, env: Ambiente, io: Giocatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const nome = controllaNome(corpo.nome);

  const altro = await env.DB.prepare("SELECT uuid FROM utenti WHERE nome_minuscolo = ?1")
    .bind(nome.toLowerCase())
    .first<{ uuid: string }>();
  if (!altro) throw new ErroreVoltix(404, "utente_non_trovato", "Nessun giocatore VoltixClient ha questo nome.");
  if (altro.uuid === io.uuid) throw new ErroreVoltix(400, "te_stesso", "Non puoi chiedere l'amicizia a te stesso!");

  const [a, b] = coppia(io.uuid, altro.uuid);
  const adesso = Date.now();
  // Controlliamo tutto in un colpo solo: siete già amici? lui ti ha già chiesto? tu gli hai già chiesto?
  // Quante richieste hai mandato nelle ultime 24 ore?
  const stato = await env.DB.prepare(
    `SELECT
       (SELECT COUNT(*) FROM amicizie WHERE utente_a = ?1 AND utente_b = ?2) AS gia_amici,
       (SELECT COUNT(*) FROM richieste WHERE da = ?4 AND a = ?3) AS lui_ha_chiesto,
       (SELECT COUNT(*) FROM richieste WHERE da = ?3 AND a = ?4) AS io_ho_chiesto,
       (SELECT COUNT(*) FROM richieste WHERE da = ?3 AND creata > ?5) AS oggi`,
  )
    .bind(a, b, io.uuid, altro.uuid, adesso - UN_GIORNO)
    .first<{ gia_amici: number; lui_ha_chiesto: number; io_ho_chiesto: number; oggi: number }>();

  if (stato!.gia_amici > 0) throw new ErroreVoltix(409, "gia_amici", "Siete già amici!");

  if (stato!.lui_ha_chiesto > 0) {
    // Vi siete chiesti l'amicizia a vicenda: diventate amici subito!
    await env.DB.batch([
      env.DB.prepare("DELETE FROM richieste WHERE da = ?1 AND a = ?2").bind(altro.uuid, io.uuid),
      env.DB.prepare("INSERT OR IGNORE INTO amicizie (utente_a, utente_b, creata) VALUES (?1, ?2, ?3)").bind(a, b, adesso),
    ]);
    return json({ ok: true, stato: "amici" });
  }

  // Già inviata prima? Va bene così, non serve rifarla.
  if (stato!.io_ho_chiesto > 0) return json({ ok: true, stato: "inviata" });

  if (stato!.oggi >= RICHIESTE_AL_GIORNO) {
    throw errori.troppeRichieste(`Puoi mandare al massimo ${RICHIESTE_AL_GIORNO} richieste di amicizia al giorno.`);
  }

  await env.DB.prepare("INSERT OR IGNORE INTO richieste (da, a, creata) VALUES (?1, ?2, ?3)")
    .bind(io.uuid, altro.uuid, adesso)
    .run();
  return json({ ok: true, stato: "inviata" });
}

/** POST /v1/amici/accetta {"uuid"} */
export async function accettaRichiesta(richiesta: Request, env: Ambiente, io: Giocatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const altro = controllaUuid(corpo.uuid);
  const [a, b] = coppia(io.uuid, altro);
  // Prima cancelliamo la richiesta: se non c'era, non c'è niente da accettare.
  const cancellata = await env.DB.prepare("DELETE FROM richieste WHERE da = ?1 AND a = ?2").bind(altro, io.uuid).run();
  if (!cancellata.meta.changes) {
    throw new ErroreVoltix(404, "richiesta_non_trovata", "Questa richiesta di amicizia non esiste (forse è stata annullata).");
  }
  await env.DB.prepare("INSERT OR IGNORE INTO amicizie (utente_a, utente_b, creata) VALUES (?1, ?2, ?3)")
    .bind(a, b, Date.now())
    .run();
  return json({ ok: true });
}

/** POST /v1/amici/rifiuta {"uuid"} */
export async function rifiutaRichiesta(richiesta: Request, env: Ambiente, io: Giocatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const altro = controllaUuid(corpo.uuid);
  await env.DB.prepare("DELETE FROM richieste WHERE da = ?1 AND a = ?2").bind(altro, io.uuid).run();
  return json({ ok: true });
}

/** POST /v1/amici/rimuovi {"uuid"} → toglie l'amicizia o annulla una richiesta che avevi mandato */
export async function rimuoviAmico(richiesta: Request, env: Ambiente, io: Giocatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const altro = controllaUuid(corpo.uuid);
  const [a, b] = coppia(io.uuid, altro);
  await env.DB.batch([
    env.DB.prepare("DELETE FROM amicizie WHERE utente_a = ?1 AND utente_b = ?2").bind(a, b),
    env.DB.prepare("DELETE FROM richieste WHERE da = ?1 AND a = ?2").bind(io.uuid, altro),
  ]);
  return json({ ok: true });
}
