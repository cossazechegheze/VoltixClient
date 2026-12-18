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
  /**
   * Chiavi Microsoft finte (JSON di un JWKS) per i test dei developer.
   * Vengono usate SOLO se MODALITA_PROVA è "1": in produzione sono ignorate.
   */
  JWKS_PROVA?: string;
  /** Chiavi Mojang finte (JSON come chiavi-mojang.json) per i test. Usate SOLO se MODALITA_PROVA è "1". */
  CHIAVI_MOJANG_PROVA?: string;
  /** Email del primo developer (segreto Cloudflare, mai nel repository). Usata una volta sola. */
  PRIMO_DEVELOPER?: string;
  /**
   * Chiave GitHub per pubblicare le beta (segreto: "wrangler secret put GITHUB_TOKEN").
   * Fine-grained, SOLO il repository cossazechegheze/VoltixClient, permesso "Contents: Read and write", con scadenza.
   */
  GITHUB_TOKEN?: string;
}

/** Il giocatore che ha fatto la richiesta (letto dal token). */
export interface Giocatore {
  uuid: string;
  nome: string;
}

/** Il developer che ha fatto la richiesta (riconosciuto con l'ID token Microsoft). */
export interface Sviluppatore {
  email: string;
}
