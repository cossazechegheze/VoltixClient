// I LIMITI ANTI-ABUSO: evitano che qualcuno mandi migliaia di richieste e blocchi tutto.
//
// Prima proviamo il limitatore di Cloudflare. Se non c'è (o dà errore),
// usiamo il "piano B": un contatore in memoria. Non è perfetto (ogni copia del server
// ha il suo contatore) ma è meglio di niente. Gli indirizzi IP NON vengono mai salvati
// nel database: restano solo qui, in memoria, per un minuto.

import type { LimitatoreCloudflare } from "./tipi";

interface Contatore {
  inizio: number; // quando è iniziato il minuto
  conteggio: number; // quante richieste in questo minuto
}

const contatori = new Map<string, Contatore>();
const MASSIMO_CHIAVI = 10_000; // per non riempire la memoria

/** Piano B: conta le richieste in finestre di "periodo" secondi. Restituisce true se si può passare. */
export function limiteInMemoria(chiave: string, massimo: number, periodoSecondi: number, adesso = Date.now()): boolean {
  const durata = periodoSecondi * 1000;
  let c = contatori.get(chiave);
  if (!c || adesso - c.inizio >= durata) {
    if (contatori.size >= MASSIMO_CHIAVI) {
      // Facciamo pulizia: togliamo i contatori vecchi.
      for (const [k, v] of contatori) if (adesso - v.inizio >= durata) contatori.delete(k);
      if (contatori.size >= MASSIMO_CHIAVI) contatori.clear();
    }
    c = { inizio: adesso, conteggio: 0 };
    contatori.set(chiave, c);
  }
  c.conteggio++;
  return c.conteggio <= massimo;
}

/** Svuota i contatori (serve solo nei test). */
export function azzeraLimiti(): void {
  contatori.clear();
}

/**
 * Controlla un limite. Restituisce true se la richiesta può passare.
 * "limitatore" può mancare: in quel caso si usa il piano B.
 */
export async function controllaLimite(
  limitatore: LimitatoreCloudflare | undefined,
  chiave: string,
  massimo: number,
  periodoSecondi: number,
): Promise<boolean> {
  if (limitatore && typeof limitatore.limit === "function") {
    try {
      const { success } = await limitatore.limit({ key: chiave });
      return success;
    } catch {
      // Il limitatore di Cloudflare non funziona: passiamo al piano B.
    }
  }
  return limiteInMemoria(chiave, massimo, periodoSecondi);
}
