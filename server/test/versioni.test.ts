// Test delle beta (2.0.4): canale beta solo per i developer, pubblicazione con la chiave GitHub del server.
import { env } from "cloudflare:workers";
import { afterEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index";
import type { Ambiente } from "../src/tipi";
import { accedi, richiesta, uuidNuovo } from "./aiuto";
import { AMBIENTE_PROVA, PRIMO_DEVELOPER, chiamaDev, comeDev, creaIdToken } from "./sviluppatori-aiuto";

const CHIAVE = "github_pat_finta_per_i_test";

/** Fa finta di essere GitHub: la release "v<ver>" con prerelease come vogliamo. */
function finguiGitHub(o: { stato?: number; prerelease?: boolean; statoPatch?: number } = {}) {
  const fetchVero = globalThis.fetch;
  const chiamate: { metodo: string; url: string; corpo: any; auth: string | null }[] = [];
  const spia = vi.spyOn(globalThis, "fetch").mockImplementation(async (input, init) => {
    const url = input instanceof Request ? input.url : String(input);
    if (!url.startsWith("https://api.github.com/")) return fetchVero(input as RequestInfo, init);
    const metodo = init?.method ?? "GET";
    const intestazioni = new Headers(init?.headers);
    chiamate.push({ metodo, url, corpo: init?.body ? JSON.parse(String(init.body)) : null, auth: intestazioni.get("Authorization") });
    if (metodo === "GET") {
      if (o.stato && o.stato !== 200) return new Response("{}", { status: o.stato });
      return Response.json({ id: 77, tag_name: "v2.0.4", prerelease: o.prerelease ?? true, draft: false });
    }
    return new Response("{}", { status: o.statoPatch ?? 200 });
  });
  return { spia, chiamate };
}

afterEach(() => vi.restoreAllMocks());

/** Chiama /v1/canale con il token Voltix di un giocatore. */
async function canale(token: string) {
  const r = await worker.fetch(richiesta("GET", "/v1/canale", { token }), { ...(env as unknown as Ambiente) });
  return { stato: r.status, dati: (await r.json()) as any };
}

describe("canale beta", () => {
  it("un giocatore normale riceve solo le versioni normali", async () => {
    const { token } = await accedi();
    expect(await canale(token)).toEqual({ stato: 200, dati: { beta: false } });
  });

  it("un developer collegato riceve anche le beta", async () => {
    const io = await accedi();
    await env.DB.prepare("UPDATE sviluppatori SET uuid = ?1 WHERE email = ?2").bind(io.uuid, PRIMO_DEVELOPER).run();
    await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/verifica"); // crea il primo developer se serve
    await env.DB.prepare("UPDATE sviluppatori SET uuid = ?1 WHERE email = ?2").bind(io.uuid, PRIMO_DEVELOPER).run();
    expect((await canale(io.token)).dati).toEqual({ beta: true });
  });

  it("senza token niente canale", async () => {
    const r = await worker.fetch(richiesta("GET", "/v1/canale"), { ...(env as unknown as Ambiente) });
    expect(r.status).toBe(401);
  });

  it("un uuid a caso non è developer", async () => {
    const { token } = await accedi(undefined, uuidNuovo());
    expect((await canale(token)).dati.beta).toBe(false);
  });
});

describe("Pubblica", () => {
  it("senza verifica developer viene rifiutata e GitHub non viene chiamato", async () => {
    const { chiamate } = finguiGitHub();
    const senza = await chiamaDev("POST", "/v1/dev/pubblica", { corpo: { versione: "2.0.4" }, ambiente: { GITHUB_TOKEN: CHIAVE } });
    expect(senza.stato).toBe(403);
    const t = await creaIdToken({ email: "intruso@example.com" });
    const intruso = await chiamaDev("POST", "/v1/dev/pubblica", { idToken: t, corpo: { versione: "2.0.4" }, ambiente: { GITHUB_TOKEN: CHIAVE } });
    expect(intruso.stato).toBe(403);
    expect(chiamate).toHaveLength(0);
  });

  it("senza chiave GitHub: messaggio chiaro e non succede niente", async () => {
    const { chiamate } = finguiGitHub();
    const r = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/pubblica", { corpo: { versione: "2.0.4" } });
    expect(r.stato).toBe(503);
    expect(r.dati.errore).toBe("chiave_github_mancante");
    expect(r.dati.messaggio).toContain("non è stato pubblicato niente");
    expect(chiamate).toHaveLength(0);
  });

  it("chiave scaduta (GitHub 401): messaggio chiaro e niente PATCH", async () => {
    const { chiamate } = finguiGitHub({ stato: 401 });
    const r = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/pubblica", { corpo: { versione: "2.0.4" }, ambiente: { GITHUB_TOKEN: CHIAVE } });
    expect(r.stato).toBe(503);
    expect(r.dati.errore).toBe("chiave_github_non_valida");
    expect(chiamate.filter((c) => c.metodo === "PATCH")).toHaveLength(0);
  });

  it("versione non valida o inesistente", async () => {
    finguiGitHub({ stato: 404 });
    const brutta = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/pubblica", { corpo: { versione: "2.0.4; DROP" }, ambiente: { GITHUB_TOKEN: CHIAVE } });
    expect(brutta.stato).toBe(400);
    const manca = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/pubblica", { corpo: { versione: "9.9.9" }, ambiente: { GITHUB_TOKEN: CHIAVE } });
    expect(manca.stato).toBe(404);
  });

  it("già pubblicata: nessuna modifica", async () => {
    const { chiamate } = finguiGitHub({ prerelease: false });
    const r = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/pubblica", { corpo: { versione: "2.0.4" }, ambiente: { GITHUB_TOKEN: CHIAVE } });
    expect(r.stato).toBe(409);
    expect(chiamate.filter((c) => c.metodo === "PATCH")).toHaveLength(0);
  });

  it("pubblica: la beta diventa normale e latest, e finisce nel registro", async () => {
    const { chiamate } = finguiGitHub();
    const r = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/pubblica", { corpo: { versione: "v2.0.4" }, ambiente: { GITHUB_TOKEN: CHIAVE } });
    expect(r.stato).toBe(200);
    expect(r.dati).toEqual({ ok: true, versione: "2.0.4", quando: expect.any(Number) });
    expect(chiamate[0]).toMatchObject({ metodo: "GET", url: "https://api.github.com/repos/cossazechegheze/VoltixClient/releases/tags/v2.0.4", auth: `Bearer ${CHIAVE}` });
    expect(chiamate[1]).toMatchObject({ metodo: "PATCH", url: "https://api.github.com/repos/cossazechegheze/VoltixClient/releases/77", corpo: { prerelease: false, make_latest: "true", name: "VoltixClient 2.0.4" } });

    const registro = await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/registro");
    expect(registro.dati.voci).toContainEqual({ azione: "pubblicata", email: PRIMO_DEVELOPER, da: PRIMO_DEVELOPER, quando: expect.any(Number), dettaglio: "v2.0.4" });
  });

  it("la chiave non finisce mai nelle risposte", async () => {
    finguiGitHub({ stato: 403 });
    const r = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/pubblica", { corpo: { versione: "2.0.4" }, ambiente: { GITHUB_TOKEN: CHIAVE } });
    expect(JSON.stringify(r.dati)).not.toContain(CHIAVE);
  });
});

void AMBIENTE_PROVA;
