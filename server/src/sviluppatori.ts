// I DEVELOPER: le persone che possono gestire Voltix dal launcher (notizie, regole, statistiche).
//
// Come li riconosciamo: ogni richiesta porta l'intestazione "X-Voltix-Id" con l'ID token Microsoft.
// Lo controlliamo (vedi microsoft.ts), poi guardiamo se l'email è nella tabella "sviluppatori".
// Per sicurezza leghiamo l'email al primo account Microsoft che la usa (con l'impronta del "sub"):
// se un giorno un altro account avesse la stessa email, NON sarebbe un developer.
//
// Regole importanti:
// - un developer può aggiungere altri developer;
// - un developer può togliere SOLO sé stesso (non esiste una pagina per togliere gli altri);
// - l'ultimo developer non può togliersi (ne resta sempre almeno uno).

import type { Ambiente, Sviluppatore } from "./tipi";
import { giocatoreDallaRichiesta } from "./auth";
import { ErroreVoltix, json, leggiCorpo } from "./risposte";
import { normalizzaEmail, verificaIdToken } from "./microsoft";

export const VERSIONE_SERVER = "2.0.4";
const CINQUE_MINUTI = 5 * 60 * 1000;

function nonDeveloper(): ErroreVoltix {
  return new ErroreVoltix(403, "non_developer", "Questo account non è un developer di Voltix.");
}

/**
 * Il primo developer: se nel registro non c'è ancora la riga "creato", lo inseriamo leggendo
 * l'email dal segreto PRIMO_DEVELOPER. Il controllo costa poco (due istruzioni
 * che non fanno niente se la riga c'è già), quindi lo facciamo a ogni richiesta Developer.
 */
export async function assicuraPrimoDeveloper(env: Ambiente): Promise<void> {
  const email = normalizzaEmail(env.PRIMO_DEVELOPER);
  if (!email) return;
  const adesso = Date.now();
  await env.DB.batch([
    env.DB.prepare(
      "INSERT OR IGNORE INTO sviluppatori (email, sub_hash, aggiunto_da, aggiunto_il) SELECT ?1, NULL, 'sistema', ?2 WHERE NOT EXISTS (SELECT 1 FROM registro_sviluppatori WHERE azione = 'creato')",
    ).bind(email, adesso),
    env.DB.prepare(
      "INSERT INTO registro_sviluppatori (azione, email, da, quando) SELECT 'creato', ?1, 'sistema', ?2 WHERE NOT EXISTS (SELECT 1 FROM registro_sviluppatori WHERE azione = 'creato')",
    ).bind(email, adesso),
  ]);
}

/** Controlla il token Microsoft e che la persona sia un developer. Altrimenti lancia un errore 403. */
export async function sviluppatoreDallaRichiesta(richiesta: Request, env: Ambiente): Promise<Sviluppatore> {
  await assicuraPrimoDeveloper(env);
  const identita = await verificaIdToken(richiesta.headers.get("X-Voltix-Id"), env);
  if (!identita.email) {
    throw new ErroreVoltix(403, "senza_email", "Questo account Microsoft non ha un'email collegata.");
  }
  const email = identita.email;

  const riga = await env.DB.prepare("SELECT sub_hash FROM sviluppatori WHERE email = ?1")
    .bind(email)
    .first<{ sub_hash: string | null }>();
  if (!riga) throw nonDeveloper();

  if (riga.sub_hash === null) {
    // Primo accesso: leghiamo l'email a questo account (solo se nessun altro l'ha fatto nel frattempo).
    const legato = await env.DB.prepare("UPDATE sviluppatori SET sub_hash = ?2 WHERE email = ?1 AND sub_hash IS NULL")
      .bind(email, identita.subHash)
      .run();
    if (!legato.meta.changes) {
      const dopo = await env.DB.prepare("SELECT sub_hash FROM sviluppatori WHERE email = ?1")
        .bind(email)
        .first<{ sub_hash: string | null }>();
      if (!dopo || dopo.sub_hash !== identita.subHash) throw nonDeveloper();
    }
  } else if (riga.sub_hash !== identita.subHash) {
    throw nonDeveloper();
  }
  return { email };
}

async function quantiSviluppatori(env: Ambiente): Promise<number> {
  const r = await env.DB.prepare("SELECT COUNT(*) AS n FROM sviluppatori").first<{ n: number }>();
  return r?.n ?? 0;
}

/** POST /v1/dev/verifica → {"developer":true,"email","ultimo","uuid","nome","corona"} */
export async function verificaSviluppatore(env: Ambiente, io: Sviluppatore): Promise<Response> {
  const totale = await quantiSviluppatori(env);
  const mio = await env.DB.prepare(
    "SELECT s.uuid, s.corona, u.nome FROM sviluppatori s LEFT JOIN utenti u ON u.uuid = s.uuid WHERE s.email = ?1",
  )
    .bind(io.email)
    .first<{ uuid: string | null; corona: number; nome: string | null }>();
  return json({
    developer: true,
    email: io.email,
    ultimo: totale <= 1,
    uuid: mio?.uuid ?? null,
    nome: mio?.uuid ? (mio.nome ?? null) : null,
    corona: (mio?.corona ?? 1) === 1,
  });
}

/**
 * POST /v1/dev/collega — collega l'email del developer al suo account Minecraft.
 * Servono DUE prove nella STESSA richiesta:
 *  - X-Voltix-Id: l'ID token Microsoft (già controllato da sviluppatoreDallaRichiesta → conferma l'email);
 *  - Authorization: Bearer <token Voltix>, che il server dà solo dopo aver verificato le firme di Mojang
 *    con la sfida monouso (→ conferma UUID e nome Minecraft).
 * Il nome non si salva qui: si legge sempre da "utenti", che si aggiorna a ogni accesso a Voltix.
 * Un UUID può essere collegato a un solo developer: se era di un altro, passa a questo.
 */
export async function collegaSviluppatore(richiesta: Request, env: Ambiente, io: Sviluppatore): Promise<Response> {
  const giocatore = await giocatoreDallaRichiesta(richiesta, env);
  const adesso = Date.now();
  await env.DB.batch([
    env.DB.prepare("UPDATE sviluppatori SET uuid = NULL, collegato_il = NULL WHERE uuid = ?1 AND email <> ?2").bind(giocatore.uuid, io.email),
    env.DB.prepare("UPDATE sviluppatori SET uuid = ?1, collegato_il = ?2 WHERE email = ?3").bind(giocatore.uuid, adesso, io.email),
    env.DB.prepare(
      "INSERT INTO registro_sviluppatori (azione, email, da, quando) SELECT 'collegato', ?1, ?1, ?2 WHERE NOT EXISTS (SELECT 1 FROM registro_sviluppatori WHERE azione = 'collegato' AND email = ?1)",
    ).bind(io.email, adesso),
  ]);
  const riga = await env.DB.prepare("SELECT nome FROM utenti WHERE uuid = ?1").bind(giocatore.uuid).first<{ nome: string }>();
  return json({ ok: true, uuid: giocatore.uuid, nome: riga?.nome ?? giocatore.nome });
}

/** GET /v1/dev/sviluppatori → {"sviluppatori":[...],"totale","ultimo"} */
export async function elencoSviluppatori(env: Ambiente, io: Sviluppatore): Promise<Response> {
  const { results } = await env.DB.prepare(
    `SELECT s.email, s.aggiunto_da, s.aggiunto_il, s.uuid, s.corona, u.nome
     FROM sviluppatori s LEFT JOIN utenti u ON u.uuid = s.uuid ORDER BY s.aggiunto_il, s.email`,
  ).all<{ email: string; aggiunto_da: string; aggiunto_il: number; uuid: string | null; corona: number; nome: string | null }>();
  const sviluppatori = results.map((r) => ({
    email: r.email,
    aggiuntoDa: r.aggiunto_da,
    aggiuntoIl: r.aggiunto_il,
    io: r.email === io.email,
    // Nome Minecraft vero (null = "In attesa del primo accesso"): si aggiorna da solo se lo cambia.
    uuid: r.uuid,
    nome: r.uuid ? r.nome : null,
    corona: r.corona === 1,
  }));
  return json({ sviluppatori, totale: sviluppatori.length, ultimo: sviluppatori.length === 1 });
}

/** POST /v1/dev/sviluppatori {"email"} → aggiunge un developer, poi restituisce l'elenco */
export async function aggiungiSviluppatore(richiesta: Request, env: Ambiente, io: Sviluppatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta);
  const email = normalizzaEmail(corpo.email);
  if (!email) throw new ErroreVoltix(400, "email_non_valida", "L'email non è valida.");

  const giaDeveloper = () => new ErroreVoltix(409, "gia_developer", "Questa persona è già un developer.");
  const esiste = await env.DB.prepare("SELECT 1 FROM sviluppatori WHERE email = ?1").bind(email).first();
  if (esiste) throw giaDeveloper();

  const adesso = Date.now();
  try {
    // Tutte e due insieme: o si salvano entrambe, o nessuna.
    await env.DB.batch([
      env.DB.prepare("INSERT INTO sviluppatori (email, sub_hash, aggiunto_da, aggiunto_il) VALUES (?1, NULL, ?2, ?3)").bind(
        email,
        io.email,
        adesso,
      ),
      env.DB.prepare("INSERT INTO registro_sviluppatori (azione, email, da, quando) VALUES ('aggiunto', ?1, ?2, ?3)").bind(
        email,
        io.email,
        adesso,
      ),
    ]);
  } catch (e) {
    // Qualcuno l'ha aggiunto proprio adesso, nello stesso momento
    if (e instanceof Error && /UNIQUE/i.test(e.message)) throw giaDeveloper();
    throw e;
  }
  return elencoSviluppatori(env, io);
}

/** POST /v1/dev/sviluppatori/togli-me → toglie SOLO chi fa la richiesta (mai l'ultimo developer) */
export async function togliMe(env: Ambiente, io: Sviluppatore): Promise<Response> {
  const adesso = Date.now();
  // Tutto in un colpo solo: il DELETE controlla da solo che ci sia più di un developer.
  // Così anche se due developer si tolgono nello stesso istante, ne resta sempre almeno uno.
  const [cancellato] = await env.DB.batch([
    env.DB.prepare("DELETE FROM sviluppatori WHERE email = ?1 AND (SELECT COUNT(*) FROM sviluppatori) > 1").bind(io.email),
    // Scriviamo nel registro solo se la riga è stata davvero tolta.
    env.DB.prepare(
      "INSERT INTO registro_sviluppatori (azione, email, da, quando) SELECT 'tolto', ?1, ?1, ?2 WHERE NOT EXISTS (SELECT 1 FROM sviluppatori WHERE email = ?1)",
    ).bind(io.email, adesso),
  ]);
  if (!cancellato.meta.changes) {
    throw new ErroreVoltix(409, "ultimo_developer", "Sei l'unico developer: aggiungine un altro prima di toglierti");
  }
  return json({ ok: true, email: io.email });
}

/**
 * GET /v1/dev/registro → {"voci":[{"azione","email","da","quando","dettaglio"}]} (le più recenti prima, max 200).
 * "dettaglio" c'è per le pubblicazioni (es. "v2.0.4"), altrimenti è null.
 */
export async function registroSviluppatori(env: Ambiente): Promise<Response> {
  const { results } = await env.DB.prepare(
    "SELECT azione, email, da, quando, dettaglio FROM registro_sviluppatori ORDER BY quando DESC, id DESC LIMIT 200",
  ).all();
  return json({ voci: results });
}

/** GET /v1/dev/statistiche → quanti utenti, quanti online, quali versioni del launcher */
export async function statistiche(env: Ambiente): Promise<Response> {
  try {
    const [utenti, online, versioni] = await env.DB.batch([
      env.DB.prepare("SELECT COUNT(*) AS n FROM utenti"),
      env.DB.prepare("SELECT COUNT(*) AS n FROM utenti WHERE ultima_presenza >= ?1").bind(Date.now() - CINQUE_MINUTI),
      env.DB.prepare(
        "SELECT versione_launcher AS versione, COUNT(*) AS utenti FROM utenti WHERE versione_launcher IS NOT NULL GROUP BY versione_launcher ORDER BY utenti DESC, versione",
      ),
    ]);
    return json({
      utentiRegistrati: (utenti.results[0] as { n: number }).n,
      onlineAdesso: (online.results[0] as { n: number }).n,
      versioniLauncher: versioni.results,
      server: { versione: VERSIONE_SERVER, database: "ok" },
    });
  } catch (e) {
    console.error("Statistiche: errore del database:", e instanceof Error ? e.message : String(e));
    return json({
      utentiRegistrati: 0,
      onlineAdesso: 0,
      versioniLauncher: [],
      server: { versione: VERSIONE_SERVER, database: "errore" },
    });
  }
}
