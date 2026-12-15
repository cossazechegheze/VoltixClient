// Qui descriviamo le "cose" che Cloudflare ci passa (database, segreti, limiti).
// TypeScript usa queste descrizioni per avvisarci se scriviamo qualcosa di sbagliato.

/** Un limite anti-abuso di Cloudflare (può anche mancare: allora usiamo il piano B). */
export interface LimitatoreCloudflare {
  limit(opzioni: { key: string }): Promise<{ success: boolean }>;
}

export interface Ambiente {
  /** Il database D1 */
  DB: D1Database;
  /** Il segreto per firmare i token (impostato con "wrangler secret put SEGRETO_TOKEN") */
  SEGRETO_TOKEN: string;
  /** Limite per /v1/auth/* (10 al minuto) */
  LIMITE_AUTH?: LimitatoreCloudflare;
  /** Limite per tutto il resto (120 al minuto) */
  LIMITE_API?: LimitatoreCloudflare;
  /** "1" solo sul computer di sviluppo: attiva /v1/prova/registra */
  MODALITA_PROVA?: string;
  /** Indirizzo dei server di Mojang (lo cambiamo solo nei test) */
  MOJANG_SESSION_URL?: string;
}

/** Il giocatore che ha fatto la richiesta (letto dal token). */
export interface Giocatore {
  uuid: string;
  nome: string;
}
