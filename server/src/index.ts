// IL SERVER VOLTIX — il punto di partenza.
//
// Ogni volta che arriva una richiesta, Cloudflare chiama la funzione "fetch" qui sotto.
// Noi guardiamo il "percorso" (es. /v1/amici) e decidiamo quale funzione deve rispondere.
// È come un centralino telefonico che smista le chiamate!

import type { Ambiente, Giocatore } from "./tipi";
import { ErroreVoltix, aggiungiCors, errori, json, rispostaErrore } from "./risposte";
import { giocatoreDallaRichiesta, iniziaAccesso, registraProva, verificaAccesso } from "./auth";
import { controllaLimite } from "./limiti";
import { aggiornaPresenza } from "./presenza";
import { accettaRichiesta, cercaAmici, elencoAmici, mandaRichiesta, rifiutaRichiesta, rimuoviAmico } from "./amici";
import { cambiaCosmetici, controllaUtenti, immagineMantello, mostraCosmetici } from "./cosmetici";
import { mostraRegole } from "./regole";
import { elencoNotizie } from "./notizie";

const VERSIONE = "2.0.0"; // (non esportata: il runtime accetta solo gestori come esportazioni)
const TRENTA_GIORNI = 30 * 24 * 60 * 60 * 1000;

/** Una funzione che risponde a una pagina protetta (serve il token). */
type Protetta = (richiesta: Request, env: Ambiente, io: Giocatore, url: URL) => Promise<Response>;
/** Una funzione che risponde a una pagina pubblica. */
type Pubblica = (richiesta: Request, env: Ambiente, url: URL) => Promise<Response> | Response;

// La "rubrica" del centralino: "METODO percorso" → funzione.
const pubbliche: Record<string, Pubblica> = {
  "GET /v1/stato": () => json({ ok: true, versione: VERSIONE }),
  "GET /v1/regole": () => mostraRegole(),
  "GET /v1/notizie": (_r, env) => elencoNotizie(env),
  "GET /v1/cosmetici/mantello.png": () => immagineMantello(),
};

const accesso: Record<string, Pubblica> = {
  "POST /v1/auth/inizia": (r, env) => iniziaAccesso(r, env),
  "POST /v1/auth/verifica": (r, env) => verificaAccesso(r, env),
};

const protette: Record<string, Protetta> = {
  "POST /v1/presenza": (_r, env, io) => aggiornaPresenza(env, io),
  "POST /v1/utenti/controlla": (r, env) => controllaUtenti(r, env),
  "GET /v1/amici": (_r, env, io) => elencoAmici(env, io),
  "GET /v1/amici/cerca": (_r, env, io, url) => cercaAmici(url, env, io),
  "POST /v1/amici/richiesta": (r, env, io) => mandaRichiesta(r, env, io),
  "POST /v1/amici/accetta": (r, env, io) => accettaRichiesta(r, env, io),
  "POST /v1/amici/rifiuta": (r, env, io) => rifiutaRichiesta(r, env, io),
  "POST /v1/amici/rimuovi": (r, env, io) => rimuoviAmico(r, env, io),
  "GET /v1/cosmetici": (_r, env, io) => mostraCosmetici(env, io),
  "POST /v1/cosmetici": (r, env, io) => cambiaCosmetici(r, env, io),
};

/** Smista la richiesta alla funzione giusta. */
async function smista(richiesta: Request, env: Ambiente): Promise<Response> {
  const url = new URL(richiesta.url);
  const chiave = `${richiesta.method} ${url.pathname}`;
  // L'IP serve SOLO qui, in memoria, per i limiti. Non lo salviamo mai.
  const ip = richiesta.headers.get("CF-Connecting-IP") ?? "sconosciuto";

  // 1) Accesso: 10 richieste al minuto per IP
  const funzioneAccesso = accesso[chiave];
  if (funzioneAccesso) {
    if (!(await controllaLimite(env.LIMITE_AUTH, `auth:${ip}`, 10, 60))) throw errori.troppeRichieste();
    return funzioneAccesso(richiesta, env, url);
  }

  // 2) Pagine pubbliche: 120 al minuto per IP
  const funzionePubblica = pubbliche[chiave];
  if (funzionePubblica) {
    if (!(await controllaLimite(env.LIMITE_API, `ip:${ip}`, 120, 60))) throw errori.troppeRichieste();
    return funzionePubblica(richiesta, env, url);
  }

  // 3) Pagine protette: prima controlliamo il token, poi 120 al minuto per giocatore
  const funzioneProtetta = protette[chiave];
  if (funzioneProtetta) {
    const io = await giocatoreDallaRichiesta(richiesta, env);
    if (!(await controllaLimite(env.LIMITE_API, `utente:${io.uuid}`, 120, 60))) throw errori.troppeRichieste();
    return funzioneProtetta(richiesta, env, io, url);
  }

  // 4) Modalità prova: esiste SOLO se MODALITA_PROVA è "1" (sul computer di sviluppo)
  if (chiave === "POST /v1/prova/registra" && env.MODALITA_PROVA === "1") {
    return registraProva(richiesta, env);
  }

  // Nessuno risponde a questo numero!
  throw errori.nonTrovato();
}

export default {
  async fetch(richiesta: Request, env: Ambiente): Promise<Response> {
    const origine = richiesta.headers.get("Origin");

    // Il browser (il launcher) a volte chiede prima "posso?" con OPTIONS: rispondiamo di sì.
    if (richiesta.method === "OPTIONS") {
      return aggiungiCors(new Response(null, { status: 204 }), origine);
    }

    let risposta: Response;
    try {
      risposta = await smista(richiesta, env);
    } catch (e) {
      if (e instanceof ErroreVoltix) {
        risposta = rispostaErrore(e);
      } else {
        // Un errore che non ci aspettavamo: lo scriviamo nei log (senza dati personali).
        console.error("Errore interno:", e instanceof Error ? e.message : String(e));
        risposta = rispostaErrore(new ErroreVoltix(500, "errore_interno", "Qualcosa è andato storto nel server. Riprova."));
      }
    }
    return aggiungiCors(risposta, origine);
  },

  // Ogni notte (vedi "crons" in wrangler.jsonc): cancelliamo le richieste di amicizia più vecchie di 30 giorni.
  async scheduled(_controllo: ScheduledController, env: Ambiente): Promise<void> {
    await env.DB.prepare("DELETE FROM richieste WHERE creata < ?1").bind(Date.now() - TRENTA_GIORNI).run();
  },
} satisfies ExportedHandler<Ambiente>;
