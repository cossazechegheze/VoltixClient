// LE REGOLE DEI SERVER: su alcuni server (es. Hypixel) certe funzioni della mod vanno spente.
//
// Le regole stanno nel database (tabella "configurazione", chiave 'regole') e i developer
// le cambiano dal launcher. Se nel database non ci sono, usiamo quelle "predefinite" del file regole.json.

import predefinite from "./regole.json";
import type { Ambiente, Sviluppatore } from "./tipi";
import { ErroreVoltix, json, leggiCorpo } from "./risposte";

/** Tutti i moduli della mod che si possono bloccare. */
export const MODULI_CONOSCIUTI = new Set([
  "fps", "cps", "ping", "keystrokes", "armatura", "orologio", "coordinate", "pozioni",
  "contatore_oggetti", "contatore_pozioni", "saturazione", "combo", "tempo_gioco", "indirizzo_server",
  "zoom", "mirino", "evidenziazione", "fullbright", "freelook",
  "hurt_cam", "colore_colpo", "motion_blur",
  "particelle", "fisica_oggetti", "tnt_countdown", "pozioni_lucenti", "skin_3d", "colore_incantesimo",
  "mantelli_pesanti", "nametag", "waypoints", "chat", "tab",
]);

/** Un dominio in minuscolo: lettere, numeri, punti e trattini, con almeno un punto. Niente https://, /, :porta. */
const DOMINIO = /^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/;

interface RegolaServer {
  nome: string;
  domini: string[];
  bloccate: string[];
  motivo: string;
}
export interface Regole {
  versione: number;
  server: RegolaServer[];
}

interface RegoleSalvate {
  regole: unknown;
  origine: "database" | "predefinite";
  aggiornatoIl: number | null;
  aggiornatoDa: string | null;
}

/** Legge le regole: prima dal database, altrimenti quelle del file. */
async function leggiRegole(env: Ambiente): Promise<RegoleSalvate> {
  const riga = await env.DB.prepare("SELECT valore, aggiornato_il, aggiornato_da FROM configurazione WHERE chiave = 'regole'").first<{
    valore: string;
    aggiornato_il: number | null;
    aggiornato_da: string | null;
  }>();
  if (riga) {
    try {
      return { regole: JSON.parse(riga.valore), origine: "database", aggiornatoIl: riga.aggiornato_il, aggiornatoDa: riga.aggiornato_da };
    } catch {
      console.error("Le regole salvate nel database non sono un JSON valido: uso quelle predefinite.");
    }
  }
  return { regole: predefinite, origine: "predefinite", aggiornatoIl: null, aggiornatoDa: null };
}

/** GET /v1/regole (pubblica) */
export async function mostraRegole(env: Ambiente): Promise<Response> {
  let regole: unknown = predefinite;
  try {
    regole = (await leggiRegole(env)).regole;
  } catch (e) {
    // Se il database non risponde, le regole predefinite sono meglio di niente.
    console.error("Regole: errore del database:", e instanceof Error ? e.message : String(e));
  }
  const risposta = json(regole);
  risposta.headers.set("Cache-Control", "public, max-age=300"); // i client possono ricordarle per 5 minuti
  return risposta;
}

// ---------- Il controllo delle regole (molto severo) ----------

function eOggetto(x: unknown): x is Record<string, unknown> {
  return typeof x === "object" && x !== null && !Array.isArray(x);
}

/** Controlla che l'oggetto abbia esattamente quelle chiavi (né di più né di meno). */
function controllaChiavi(oggetto: Record<string, unknown>, chiavi: string[], dove: string): string | null {
  for (const k of Object.keys(oggetto)) {
    if (!chiavi.includes(k)) return `${dove}: chiave sconosciuta "${k}"`;
  }
  for (const k of chiavi) {
    if (!(k in oggetto)) return `${dove}: manca "${k}"`;
  }
  return null;
}

function controllaServer(s: unknown, dove: string): string | null {
  if (!eOggetto(s)) return `${dove}: deve essere un oggetto`;
  const chiavi = controllaChiavi(s, ["nome", "domini", "bloccate", "motivo"], dove);
  if (chiavi) return chiavi;

  if (typeof s.nome !== "string" || s.nome.length < 1 || s.nome.length > 60) {
    return `${dove}.nome: deve essere un testo da 1 a 60 caratteri`;
  }
  if (!Array.isArray(s.domini) || s.domini.length < 1 || s.domini.length > 20) {
    return `${dove}.domini: deve essere una lista da 1 a 20 domini`;
  }
  for (let j = 0; j < s.domini.length; j++) {
    const d = s.domini[j];
    if (typeof d !== "string" || !DOMINIO.test(d)) return `${dove}.domini[${j}]: dominio non valido`;
  }
  if (!Array.isArray(s.bloccate)) return `${dove}.bloccate: deve essere una lista`;
  const visti = new Set<string>();
  for (let j = 0; j < s.bloccate.length; j++) {
    const m = s.bloccate[j];
    if (typeof m !== "string") return `${dove}.bloccate[${j}]: deve essere un testo`;
    if (!MODULI_CONOSCIUTI.has(m)) return `${dove}.bloccate[${j}]: modulo sconosciuto "${m.slice(0, 40)}"`;
    if (visti.has(m)) return `${dove}.bloccate[${j}]: modulo ripetuto "${m}"`;
    visti.add(m);
  }
  if (typeof s.motivo !== "string" || s.motivo.length > 200) {
    return `${dove}.motivo: deve essere un testo da 0 a 200 caratteri`;
  }
  return null;
}

/** Controlla le regole. Restituisce null se vanno bene, altrimenti un messaggio che dice cosa non va. */
export function erroreNelleRegole(regole: unknown): string | null {
  if (!eOggetto(regole)) return "regole: deve essere un oggetto";
  const chiavi = controllaChiavi(regole, ["versione", "server"], "regole");
  if (chiavi) return chiavi;
  if (typeof regole.versione !== "number" || !Number.isSafeInteger(regole.versione) || regole.versione < 1) {
    return "versione: deve essere un numero intero da 1 in su";
  }
  if (!Array.isArray(regole.server)) return "server: deve essere una lista";
  if (regole.server.length > 50) return "server: massimo 50 server";
  for (let i = 0; i < regole.server.length; i++) {
    const errore = controllaServer(regole.server[i], `server[${i}]`);
    if (errore) return errore;
  }
  return null;
}

/** Ricostruisce le regole già controllate, con le chiavi sempre nello stesso ordine. */
function pulisci(regole: Regole): Regole {
  return {
    versione: regole.versione,
    server: regole.server.map((s) => ({ nome: s.nome, domini: [...s.domini], bloccate: [...s.bloccate], motivo: s.motivo })),
  };
}

// ---------- Pagine dei developer ----------

/** GET /v1/dev/regole → {"regole","origine","aggiornatoIl","aggiornatoDa"} */
export async function regoleSviluppatore(env: Ambiente): Promise<Response> {
  return json(await leggiRegole(env));
}

/** PUT /v1/dev/regole {"regole"} → controlla e salva */
export async function salvaRegole(richiesta: Request, env: Ambiente, io: Sviluppatore): Promise<Response> {
  const corpo = await leggiCorpo(richiesta, 100_000); // le regole possono essere un po' lunghe
  const chiaviCorpo = Object.keys(corpo).filter((k) => k !== "regole");
  if (chiaviCorpo.length > 0) {
    throw new ErroreVoltix(400, "regole_non_valide", `chiave sconosciuta "${chiaviCorpo[0]}"`);
  }
  const errore = erroreNelleRegole(corpo.regole);
  if (errore) throw new ErroreVoltix(400, "regole_non_valide", errore);

  const regole = pulisci(corpo.regole as Regole);
  await env.DB.prepare(
    `INSERT INTO configurazione (chiave, valore, aggiornato_il, aggiornato_da) VALUES ('regole', ?1, ?2, ?3)
     ON CONFLICT (chiave) DO UPDATE SET valore = excluded.valore, aggiornato_il = excluded.aggiornato_il, aggiornato_da = excluded.aggiornato_da`,
  )
    .bind(JSON.stringify(regole), Date.now(), io.email)
    .run();
  return regoleSviluppatore(env);
}
