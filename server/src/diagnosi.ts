// Diagnosi dell'accesso dalla mod (dalla 2.0.4).
// Quando la mod nel gioco non riesce a collegarsi, ci manda SOLO il passo che non è andato
// e un motivo corto (es. "Mojang HTTP 401"). Niente nome, UUID, token o IP: lo scriviamo
// soltanto nel log del Worker (che Cloudflare tiene per pochi giorni) e non salviamo niente.
import { json, leggiCorpo } from "./risposte";

/** Tiene solo lettere, numeri e pochi simboli, e taglia i testi lunghi. */
function pulisci(valore: unknown, massimo: number): string {
  return String(valore ?? "").replace(/[^A-Za-z0-9 _:.()/-]/g, "").slice(0, massimo);
}

export async function riceviDiagnosi(richiesta: Request): Promise<Response> {
  const corpo = await leggiCorpo(richiesta, 1_000);
  const passo = pulisci(corpo.passo, 30);
  const motivo = pulisci(corpo.motivo, 80);
  const versione = pulisci(corpo.versione, 20);
  const java = pulisci(corpo.java, 20);
  console.log(`[diagnosi mod] versione=${versione} java=${java} passo=${passo} motivo=${motivo}`);
  return json({ ok: true });
}
