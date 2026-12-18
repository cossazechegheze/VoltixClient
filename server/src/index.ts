// IL SERVER VOLTIX — il punto di partenza.
//
// Ogni volta che arriva una richiesta, Cloudflare chiama la funzione "fetch" qui sotto.
// Noi guardiamo il "percorso" (es. /v1/amici) e decidiamo quale funzione deve rispondere.
// È come un centralino telefonico che smista le chiamate!

import type { Ambiente, Giocatore, Sviluppatore } from "./tipi";
import { ErroreVoltix, aggiungiCors, errori, json, rispostaErrore } from "./risposte";
import { giocatoreDallaRichiesta, iniziaAccesso, registraProva, verificaAccesso } from "./auth";
import { controllaLimite } from "./limiti";
import { riceviDiagnosi } from "./diagnosi";
import { canaleAggiornamenti, pubblicaVersione } from "./versioni";
import { aggiornaPresenza } from "./presenza";
import { accettaRichiesta, cercaAmici, elencoAmici, mandaRichiesta, rifiutaRichiesta, rimuoviAmico } from "./amici";
import { cambiaCorona, cambiaCosmetici, controllaUtenti, immagineMantello, mostraCosmetici } from "./cosmetici";
import { mostraRegole, regoleSviluppatore, salvaRegole } from "./regole";
import { cambiaNotizia, cancellaNotizia, creaNotizia, elencoNotizie, tutteLeNotizie } from "./notizie";
import {
  VERSIONE_SERVER as VERSIONE,
  aggiungiSviluppatore,
  elencoSviluppatori,
  registroSviluppatori,
  statistiche,
  sviluppatoreDallaRichiesta,
  togliMe,
  verificaSviluppatore,
  collegaSviluppatore,
} from "./sviluppatori";
const TRENTA_GIORNI = 30 * 24 * 60 * 60 * 1000;

/** Una funzione che risponde a una pagina protetta (serve il token). */
type Protetta = (richiesta: Request, env: Ambiente, io: Giocatore, url: URL) => Promise<Response>;
/** Una funzione che risponde a una pagina pubblica. */
type Pubblica = (richiesta: Request, env: Ambiente, url: URL) => Promise<Response> | Response;

// La "rubrica" del centralino: "METODO percorso" → funzione.
const pubbliche: Record<string, Pubblica> = {
  "GET /v1/stato": () => json({ ok: true, versione: VERSIONE }),
  "GET /v1/regole": (_r, env) => mostraRegole(env),
  "GET /v1/notizie": (_r, env) => elencoNotizie(env),
  "GET /v1/cosmetici/mantello.png": () => immagineMantello(),
};

const accesso: Record<string, Pubblica> = {
  "POST /v1/auth/inizia": (r, env) => iniziaAccesso(r, env),
  "POST /v1/auth/verifica": (r, env) => verificaAccesso(r, env),
  "POST /v1/diagnosi": (r) => riceviDiagnosi(r),
};

const protette: Record<string, Protetta> = {
  "POST /v1/presenza": (r, env, io) => aggiornaPresenza(r, env, io),
  "POST /v1/utenti/controlla": (r, env) => controllaUtenti(r, env),
  "GET /v1/amici": (_r, env, io) => elencoAmici(env, io),
  "GET /v1/amici/cerca": (_r, env, io, url) => cercaAmici(url, env, io),
  "POST /v1/amici/richiesta": (r, env, io) => mandaRichiesta(r, env, io),
  "POST /v1/amici/accetta": (r, env, io) => accettaRichiesta(r, env, io),
  "POST /v1/amici/rifiuta": (r, env, io) => rifiutaRichiesta(r, env, io),
  "POST /v1/amici/rimuovi": (r, env, io) => rimuoviAmico(r, env, io),
  "GET /v1/cosmetici": (_r, env, io) => mostraCosmetici(env, io),
  "POST /v1/cosmetici": (r, env, io) => cambiaCosmetici(r, env, io),
  "POST /v1/corona": (r, env, io) => cambiaCorona(r, env, io),
  "GET /v1/canale": (_r, env, io) => canaleAggiornamenti(env, io),
};

/** Una funzione che risponde a una pagina dei developer. "id" c'è solo nei percorsi con ":id". */
type DaSviluppatore = (richiesta: Request, env: Ambiente, io: Sviluppatore, id: number) => Promise<Response>;

// Le pagine dei developer: serve l'ID token Microsoft (intestazione X-Voltix-Id) di un developer.
// ":id" vuol dire "un numero" (es. /v1/dev/notizie/7).
// ATTENZIONE: non esiste (e non deve esistere) una pagina per togliere un ALTRO developer.
const sviluppatori: Record<string, DaSviluppatore> = {
  "POST /v1/dev/verifica": (_r, env, io) => verificaSviluppatore(env, io),
  "POST /v1/dev/collega": (r, env, io) => collegaSviluppatore(r, env, io),
  "GET /v1/dev/sviluppatori": (_r, env, io) => elencoSviluppatori(env, io),
  "POST /v1/dev/sviluppatori": (r, env, io) => aggiungiSviluppatore(r, env, io),
  "POST /v1/dev/sviluppatori/togli-me": (_r, env, io) => togliMe(env, io),
  "GET /v1/dev/registro": (_r, env) => registroSviluppatori(env),
  "GET /v1/dev/statistiche": (_r, env) => statistiche(env),
  "GET /v1/dev/notizie": (_r, env) => tutteLeNotizie(env),
  "POST /v1/dev/notizie": (r, env) => creaNotizia(r, env),
  "PUT /v1/dev/notizie/:id": (r, env, _io, id) => cambiaNotizia(r, env, id),
  "DELETE /v1/dev/notizie/:id": (_r, env, _io, id) => cancellaNotizia(env, id),
  "GET /v1/dev/regole": (_r, env) => regoleSviluppatore(env),
  "PUT /v1/dev/regole": (r, env, io) => salvaRegole(r, env, io),
  "POST /v1/dev/pubblica": (r, env, io) => pubblicaVersione(r, env, io),
};

/**
 * Cerca nella rubrica dei developer. Prima il percorso esatto, poi quelli con ":id"
 * (l'ultimo pezzo del percorso deve essere un numero, es. "PUT /v1/dev/notizie/7").
 */
function trovaSviluppatore(chiave: string): { funzione: DaSviluppatore; id: number } | null {
  const esatta = sviluppatori[chiave];
  if (esatta) return { funzione: esatta, id: 0 };
  const trovato = /^(.+)\/(\d{1,15})$/.exec(chiave);
  if (!trovato) return null;
  const conId = sviluppatori[`${trovato[1]}/:id`];
  return conId ? { funzione: conId, id: Number(trovato[2]) } : null;
}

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

  // 4) Pagine dei developer: prima il limite (per IP), poi il controllo del token Microsoft
  const daSviluppatore = trovaSviluppatore(chiave);
  if (daSviluppatore) {
    if (!(await controllaLimite(env.LIMITE_API, `ip:${ip}`, 120, 60))) throw errori.troppeRichieste();
    const io = await sviluppatoreDallaRichiesta(richiesta, env);
    return daSviluppatore.funzione(richiesta, env, io, daSviluppatore.id);
  }

  // 5) Modalità prova: esiste SOLO se MODALITA_PROVA è "1" (sul computer di sviluppo)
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
    await env.DB.prepare("DELETE FROM sfide WHERE scade < ?1").bind(Date.now()).run();
  },
} satisfies ExportedHandler<Ambiente>;
