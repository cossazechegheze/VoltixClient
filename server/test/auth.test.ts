// Test dell'accesso (auth) e dei token.
import { env } from "cloudflare:workers";
import { afterEach, describe, expect, it, vi } from "vitest";
import { calcolaServerId, creaToken, finestraAttuale } from "../src/auth";
import { accedi, chiama, finguiMojang, nomeNuovo, uuidNuovo } from "./aiuto";

afterEach(() => vi.restoreAllMocks());

describe("auth/inizia", () => {
  it("restituisce un serverId di 40 caratteri esadecimali", async () => {
    const { stato, dati } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome: "Steve" } });
    expect(stato).toBe(200);
    expect(dati.serverId).toMatch(/^[0-9a-f]{40}$/);
    expect(dati.scadeTra).toBe(120);
  });

  it("rifiuta un nome non valido", async () => {
    const { stato, dati } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome: "no spazi!" } });
    expect(stato).toBe(400);
    expect(dati.errore).toBe("richiesta_non_valida");
    expect(typeof dati.messaggio).toBe("string");
  });

  it("rifiuta un JSON rotto", async () => {
    const { stato } = await chiama("POST", "/v1/auth/inizia", { corpo: "{non json" });
    expect(stato).toBe(400);
  });
});

describe("auth/verifica", () => {
  it("Mojang dice 200: crea l'utente e restituisce il token", async () => {
    const nome = nomeNuovo("Steve");
    const uuid = uuidNuovo();
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
    const { chiamate } = finguiMojang(200, { id: uuid, name: nome });
    const { stato, dati } = await chiama("POST", "/v1/auth/verifica", { corpo: { nome, serverId: sfida.serverId } });
    expect(stato).toBe(200);
    expect(dati).toEqual({ token: expect.any(String), uuid, nome });
    expect(chiamate[0]).toContain(`/session/minecraft/hasJoined?username=${nome}&serverId=${sfida.serverId}`);
    const riga = await env.DB.prepare("SELECT * FROM utenti WHERE uuid = ?").bind(uuid).first<any>();
    expect(riga.nome).toBe(nome);
    expect(riga.nome_minuscolo).toBe(nome.toLowerCase());
    expect(riga.logo).toBe(1);
    expect(riga.mantello).toBe(0);
  });

  it("Mojang dice 204: 401 non_verificato e nessun utente creato", async () => {
    const nome = nomeNuovo();
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
    finguiMojang(204);
    const { stato, dati } = await chiama("POST", "/v1/auth/verifica", { corpo: { nome, serverId: sfida.serverId } });
    expect(stato).toBe(401);
    expect(dati.errore).toBe("non_verificato");
    const riga = await env.DB.prepare("SELECT * FROM utenti WHERE nome = ?").bind(nome).first();
    expect(riga).toBeNull();
  });

  it("serverId sbagliato: 401 senza chiamare Mojang", async () => {
    const { chiamate } = finguiMojang(200, { id: uuidNuovo(), name: "Steve" });
    const { stato, dati } = await chiama("POST", "/v1/auth/verifica", {
      corpo: { nome: "Steve", serverId: "a".repeat(40) },
    });
    expect(stato).toBe(401);
    expect(dati.errore).toBe("sfida_non_valida");
    expect(chiamate.length).toBe(0);
  });

  it("serverId scaduto (2 minuti fa): 401", async () => {
    const vecchio = await calcolaServerId(env.SEGRETO_TOKEN, "Steve", finestraAttuale() - 2);
    finguiMojang(200, { id: uuidNuovo(), name: "Steve" });
    const { stato, dati } = await chiama("POST", "/v1/auth/verifica", { corpo: { nome: "Steve", serverId: vecchio } });
    expect(stato).toBe(401);
    expect(dati.errore).toBe("sfida_non_valida");
  });

  it("serverId della finestra precedente: ancora valido", async () => {
    const nome = nomeNuovo();
    const uuid = uuidNuovo();
    const precedente = await calcolaServerId(env.SEGRETO_TOKEN, nome, finestraAttuale() - 1);
    finguiMojang(200, { id: uuid, name: nome });
    const { stato } = await chiama("POST", "/v1/auth/verifica", { corpo: { nome, serverId: precedente } });
    expect(stato).toBe(200);
  });

  it("serverId di un altro nome: 401", async () => {
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome: "Alex" } });
    const { stato } = await chiama("POST", "/v1/auth/verifica", { corpo: { nome: "Steve", serverId: sfida.serverId } });
    expect(stato).toBe(401);
  });

  it("nome cambiato per lo stesso UUID: il nome viene aggiornato", async () => {
    const uuid = uuidNuovo();
    await accedi(nomeNuovo("vecchio"), uuid);
    const nuovo = nomeNuovo("nuovo");
    const secondo = await accedi(nuovo, uuid);
    expect(secondo.nome).toBe(nuovo);
    const riga = await env.DB.prepare("SELECT nome, nome_minuscolo FROM utenti WHERE uuid = ?").bind(uuid).first<any>();
    expect(riga).toEqual({ nome: nuovo, nome_minuscolo: nuovo.toLowerCase() });
    const conteggio = await env.DB.prepare("SELECT COUNT(*) AS n FROM utenti WHERE uuid = ?").bind(uuid).first<any>();
    expect(conteggio.n).toBe(1);
  });
});

describe("token Voltix", () => {
  it("senza token: 401", async () => {
    const { stato, dati } = await chiama("GET", "/v1/amici");
    expect(stato).toBe(401);
    expect(dati.errore).toBe("non_autorizzato");
  });

  it("token valido: funziona", async () => {
    const { token } = await accedi();
    const { stato } = await chiama("GET", "/v1/amici", { token });
    expect(stato).toBe(200);
  });

  it("token modificato (dati cambiati): 401", async () => {
    const { token } = await accedi();
    const [dati, firma] = token.split(".");
    // Cambiamo l'UUID dentro il token ma teniamo la vecchia firma.
    const contenuto = JSON.parse(atob(dati.replace(/-/g, "+").replace(/_/g, "/")));
    contenuto.u = uuidNuovo();
    const falso = btoa(JSON.stringify(contenuto)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
    expect((await chiama("GET", "/v1/amici", { token: `${falso}.${firma}` })).stato).toBe(401);
  });

  it("firma modificata: 401", async () => {
    const { token } = await accedi();
    // Cambiamo l'ultima lettera (anche solo nei bit "inutili" del Base64)...
    const ultimo = token.at(-1) === "A" ? "B" : "A";
    expect((await chiama("GET", "/v1/amici", { token: token.slice(0, -1) + ultimo })).stato).toBe(401);
    // ...e una lettera in mezzo alla firma.
    const punto = token.indexOf(".") + 5;
    const cambiata = token[punto] === "x" ? "y" : "x";
    expect((await chiama("GET", "/v1/amici", { token: token.slice(0, punto) + cambiata + token.slice(punto + 1) })).stato).toBe(401);
    expect((await chiama("GET", "/v1/amici", { token: "spazzatura" })).stato).toBe(401);
  });

  it("token firmato con un altro segreto: 401", async () => {
    const token = await creaToken("segreto-sbagliato", { uuid: uuidNuovo(), nome: "Hacker" });
    expect((await chiama("GET", "/v1/amici", { token })).stato).toBe(401);
  });

  it("token scaduto (più di 30 giorni): 401", async () => {
    const token = await creaToken(env.SEGRETO_TOKEN, { uuid: uuidNuovo(), nome: "Vecchio" }, Date.now() - 31 * 86_400_000);
    expect((await chiama("GET", "/v1/amici", { token })).stato).toBe(401);
  });
});
