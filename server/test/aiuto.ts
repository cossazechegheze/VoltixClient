// Attrezzi comuni per i test.
import { exports } from "cloudflare:workers";
import { env } from "cloudflare:workers";
import { vi } from "vitest";

export const BASE = "https://voltix.test";

let contatore = 0;
/** Un nome Minecraft nuovo per ogni test (così i test non si disturbano). */
export function nomeNuovo(prefisso = "g"): string {
  contatore++;
  return `${prefisso}${contatore}_${Math.random().toString(36).slice(2, 7)}`.slice(0, 16);
}
/** Un UUID finto (32 caratteri esadecimali). */
export function uuidNuovo(): string {
  return crypto.randomUUID().replace(/-/g, "");
}
/** Un indirizzo IP finto diverso ogni volta (così i limiti anti-abuso non scattano per sbaglio). */
export function ipNuovo(): string {
  return `10.${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}.${Math.floor(Math.random() * 255)}`;
}

export interface Opzioni {
  corpo?: unknown;
  token?: string;
  ip?: string;
  origine?: string;
  metodo?: string;
}

/** Crea una richiesta per il server. */
export function richiesta(metodo: string, percorso: string, o: Opzioni = {}): Request {
  const h = new Headers({ "CF-Connecting-IP": o.ip ?? ipNuovo() });
  if (o.token) h.set("Authorization", `Bearer ${o.token}`);
  if (o.origine) h.set("Origin", o.origine);
  if (o.corpo !== undefined) h.set("Content-Type", "application/json");
  return new Request(BASE + percorso, {
    method: metodo,
    headers: h,
    body: o.corpo === undefined ? undefined : typeof o.corpo === "string" ? o.corpo : JSON.stringify(o.corpo),
  });
}

/** Chiama il server vero (quello in src/index.ts) e restituisce stato + JSON. */
export async function chiama(metodo: string, percorso: string, o: Opzioni = {}) {
  const risposta = await exports.default.fetch(richiesta(metodo, percorso, o));
  const testo = await risposta.text();
  let dati: any = null;
  try {
    dati = JSON.parse(testo);
  } catch {
    dati = testo;
  }
  return { stato: risposta.status, dati, risposta };
}

/**
 * Fa finta di essere Mojang: risponde a "hasJoined" con lo stato e il profilo che vogliamo.
 * Le altre chiamate fetch passano normalmente.
 */
export function finguiMojang(stato: number, profilo?: { id: string; name: string }) {
  const fetchVero = globalThis.fetch;
  const chiamate: string[] = [];
  const spia = vi.spyOn(globalThis, "fetch").mockImplementation(async (input, init) => {
    const url = input instanceof Request ? input.url : String(input);
    if (url.startsWith(env.MOJANG_SESSION_URL)) {
      chiamate.push(url);
      if (stato === 200 && profilo) return Response.json(profilo);
      return new Response(null, { status: stato });
    }
    return fetchVero(input as RequestInfo, init);
  });
  return { spia, chiamate };
}

/** Fa tutto l'accesso (inizia + verifica con Mojang finto) e restituisce il token. */
export async function accedi(nome = nomeNuovo(), uuid = uuidNuovo()) {
  const inizio = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
  const { spia } = finguiMojang(200, { id: uuid, name: nome });
  const fine = await chiama("POST", "/v1/auth/verifica", { corpo: { nome, serverId: inizio.dati.serverId } });
  spia.mockRestore();
  if (fine.stato !== 200) throw new Error("accesso fallito: " + JSON.stringify(fine.dati));
  return { token: fine.dati.token as string, uuid, nome };
}
