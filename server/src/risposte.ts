// Funzioni piccole per rispondere sempre nello stesso modo (JSON + CORS).

/** L'unico sito web (oltre alla mod) che può chiamare il server: il launcher Voltix. */
export const ORIGINE_PERMESSA = "https://app.voltix.example";

/** Un errore "previsto" (es. dati sbagliati). Lo lanciamo con throw e diventa una risposta. */
export class ErroreVoltix extends Error {
  constructor(
    public stato: number,
    public codice: string,
    messaggio: string,
    /** Dettaglio tecnico facoltativo per la diagnosi (es. "mojang_http_204"). Mai dati personali. */
    public dettaglio?: string,
  ) {
    super(messaggio);
  }
}

/** Gli errori che usiamo più spesso, già pronti. */
export const errori = {
  richiestaNonValida: (msg = "La richiesta non è valida.") => new ErroreVoltix(400, "richiesta_non_valida", msg),
  nonAutorizzato: () =>
    new ErroreVoltix(401, "non_autorizzato", "Devi fare l'accesso a Voltix (token mancante, sbagliato o scaduto)."),
  nonTrovato: (msg = "Questa pagina non esiste.") => new ErroreVoltix(404, "non_trovato", msg),
  troppeRichieste: (msg = "Troppe richieste! Aspetta un po' e riprova.") =>
    new ErroreVoltix(429, "troppe_richieste", msg),
};

/** Aggiunge le intestazioni CORS, ma solo se la richiesta arriva dal launcher. */
export function aggiungiCors(risposta: Response, origine: string | null): Response {
  const h = risposta.headers;
  h.append("Vary", "Origin");
  if (origine === ORIGINE_PERMESSA) {
    h.set("Access-Control-Allow-Origin", ORIGINE_PERMESSA);
    h.set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
    h.set("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Voltix-Id");
    h.set("Access-Control-Max-Age", "86400");
    // Niente "Allow-Credentials": non usiamo cookie.
  }
  return risposta;
}

/** Crea una risposta JSON. */
export function json(dati: unknown, stato = 200): Response {
  return new Response(JSON.stringify(dati), {
    status: stato,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
  });
}

/** Crea una risposta di errore nel formato {"errore","messaggio"}. */
export function rispostaErrore(errore: ErroreVoltix): Response {
  return json(
    errore.dettaglio
      ? { errore: errore.codice, messaggio: errore.message, dettaglio: errore.dettaglio }
      : { errore: errore.codice, messaggio: errore.message },
    errore.stato,
  );
}

/** Legge il corpo JSON della richiesta (di solito massimo 10 KB) e controlla che sia un oggetto. */
export async function leggiCorpo(richiesta: Request, massimo = 10_000): Promise<Record<string, unknown>> {
  const testo = await richiesta.text();
  if (testo.length > massimo) throw errori.richiestaNonValida("Il corpo della richiesta è troppo grande.");
  if (testo.trim() === "") return {};
  let dati: unknown;
  try {
    dati = JSON.parse(testo);
  } catch {
    throw errori.richiestaNonValida("Il corpo della richiesta non è un JSON valido.");
  }
  if (typeof dati !== "object" || dati === null || Array.isArray(dati)) {
    throw errori.richiestaNonValida("Il corpo della richiesta deve essere un oggetto JSON.");
  }
  return dati as Record<string, unknown>;
}

/** Un nome Minecraft: da 1 a 16 caratteri, solo lettere, numeri e trattino basso. */
const NOME_VALIDO = /^[A-Za-z0-9_]{1,16}$/;

export function controllaNome(valore: unknown): string {
  if (typeof valore !== "string" || !NOME_VALIDO.test(valore)) {
    throw errori.richiestaNonValida("Il nome Minecraft non è valido.");
  }
  return valore;
}

/** Trasforma un UUID (con o senza trattini) nel formato standard: 32 caratteri minuscoli. */
export function normalizzaUuid(valore: unknown): string | null {
  if (typeof valore !== "string") return null;
  const pulito = valore.replace(/-/g, "").toLowerCase();
  return /^[0-9a-f]{32}$/.test(pulito) ? pulito : null;
}

export function controllaUuid(valore: unknown): string {
  const uuid = normalizzaUuid(valore);
  if (!uuid) throw errori.richiestaNonValida("L'UUID non è valido.");
  return uuid;
}
