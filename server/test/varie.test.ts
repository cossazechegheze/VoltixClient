// Test delle pagine pubbliche, CORS, limiti, cron e modalità prova.
import { createScheduledController } from "cloudflare:test";
import { env, exports } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import worker from "../src/index";
import { controllaLimite, limiteInMemoria } from "../src/limiti";
import type { Ambiente } from "../src/tipi";
import regoleFile from "../src/regole.json";
import { chiama, richiesta, uuidNuovo } from "./aiuto";

/** Chiama il server direttamente, con un ambiente modificato a piacere. */
async function chiamaCon(ambiente: Partial<Ambiente>, req: Request) {
  const risposta = await worker.fetch(req, { ...(env as unknown as Ambiente), ...ambiente });
  return { stato: risposta.status, dati: (await risposta.json()) as any };
}

describe("pagine pubbliche", () => {
  it("stato", async () => {
    const { stato, dati, risposta } = await chiama("GET", "/v1/stato");
    expect(stato).toBe(200);
    expect(dati).toEqual({ ok: true, versione: "2.0.4" });
    expect(risposta.headers.get("Content-Type")).toBe("application/json; charset=utf-8");
  });

  it("regole", async () => {
    const { stato, dati } = await chiama("GET", "/v1/regole");
    expect(stato).toBe(200);
    expect(dati).toEqual(regoleFile);
    expect(dati.server[0].domini).toEqual(["hypixel.net"]);
  });

  it("notizie: c'è la notizia di benvenuto", async () => {
    const { stato, dati } = await chiama("GET", "/v1/notizie");
    expect(stato).toBe(200);
    expect(dati.notizie[0]).toEqual({
      id: expect.any(Number),
      titolo: "Benvenuto in VoltixClient 2.0!",
      testo: expect.any(String),
      data: expect.any(Number),
      link: null,
      immagine: null,
    });
  });

  it("notizie: massimo 10, le più recenti prima", async () => {
    for (let i = 0; i < 12; i++) {
      await env.DB.prepare("INSERT INTO notizie (titolo, testo, data) VALUES (?, ?, ?)").bind(`N${i}`, "t", 2_000_000_000_000 + i).run();
    }
    const { dati } = await chiama("GET", "/v1/notizie");
    expect(dati.notizie.length).toBe(10);
    expect(dati.notizie[0].titolo).toBe("N11");
  });

  it("mantello: PNG 64x32", async () => {
    const risposta = await exports.default.fetch(richiesta("GET", "/v1/cosmetici/mantello.png"));
    expect(risposta.status).toBe(200);
    expect(risposta.headers.get("Content-Type")).toBe("image/png");
    const byte = new Uint8Array(await risposta.arrayBuffer());
    expect([...byte.slice(0, 8)]).toEqual([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
    const vista = new DataView(byte.buffer);
    expect(vista.getUint32(16)).toBe(64); // larghezza
    expect(vista.getUint32(20)).toBe(32); // altezza
  });

  it("pagina sconosciuta: 404", async () => {
    const { stato, dati } = await chiama("GET", "/v1/non-esiste");
    expect(stato).toBe(404);
    expect(dati).toEqual({ errore: "non_trovato", messaggio: expect.any(String) });
    // Anche il metodo sbagliato su una pagina vera
    expect((await chiama("DELETE", "/v1/stato")).stato).toBe(404);
  });
});

describe("CORS", () => {
  it("OPTIONS dal launcher: permesso", async () => {
    const { stato, risposta } = await chiama("OPTIONS", "/v1/amici", { origine: "https://app.voltix.example" });
    expect(stato).toBe(204);
    expect(risposta.headers.get("Access-Control-Allow-Origin")).toBe("https://app.voltix.example");
    expect(risposta.headers.get("Access-Control-Allow-Headers")).toContain("Authorization");
    expect(risposta.headers.get("Access-Control-Allow-Methods")).toContain("POST");
    expect(risposta.headers.get("Access-Control-Allow-Credentials")).toBeNull();
  });

  it("le risposte normali hanno l'intestazione CORS per il launcher", async () => {
    const { risposta } = await chiama("GET", "/v1/stato", { origine: "https://app.voltix.example" });
    expect(risposta.headers.get("Access-Control-Allow-Origin")).toBe("https://app.voltix.example");
  });

  it("un altro sito: nessun permesso", async () => {
    const { risposta } = await chiama("OPTIONS", "/v1/amici", { origine: "https://sito-cattivo.example" });
    expect(risposta.headers.get("Access-Control-Allow-Origin")).toBeNull();
  });
});

describe("limiti anti-abuso", () => {
  it("auth: all'11a richiesta in un minuto dallo stesso IP → 429", async () => {
    const ip = "192.0.2.77";
    for (let i = 0; i < 10; i++) {
      expect((await chiama("POST", "/v1/auth/inizia", { ip, corpo: { nome: "Steve" } })).stato).toBe(200);
    }
    const { stato, dati } = await chiama("POST", "/v1/auth/inizia", { ip, corpo: { nome: "Steve" } });
    expect(stato).toBe(429);
    expect(dati.errore).toBe("troppe_richieste");
  });

  it("piano B (senza limitatore Cloudflare): 429 dopo 10 richieste", async () => {
    const ip = "192.0.2.88";
    const senzaLimitatori = { LIMITE_AUTH: undefined, LIMITE_API: undefined };
    for (let i = 0; i < 10; i++) {
      const req = richiesta("POST", "/v1/auth/inizia", { ip, corpo: { nome: "Alex" } });
      expect((await chiamaCon(senzaLimitatori, req)).stato).toBe(200);
    }
    const { stato, dati } = await chiamaCon(senzaLimitatori, richiesta("POST", "/v1/auth/inizia", { ip, corpo: { nome: "Alex" } }));
    expect(stato).toBe(429);
    expect(dati.errore).toBe("troppe_richieste");
  });

  it("piano B: anche se il limitatore di Cloudflare dà errore", async () => {
    const rotto = { limit: async () => { throw new Error("non disponibile"); } };
    const chiave = "prova:" + uuidNuovo();
    for (let i = 0; i < 3; i++) expect(await controllaLimite(rotto, chiave, 3, 60)).toBe(true);
    expect(await controllaLimite(rotto, chiave, 3, 60)).toBe(false);
  });

  it("piano B: dopo il periodo si riparte da zero", () => {
    const chiave = "tempo:" + uuidNuovo();
    expect(limiteInMemoria(chiave, 1, 60, 1_000)).toBe(true);
    expect(limiteInMemoria(chiave, 1, 60, 2_000)).toBe(false);
    expect(limiteInMemoria(chiave, 1, 60, 62_000)).toBe(true);
  });
});

describe("pulizia notturna (cron)", () => {
  it("cancella le richieste più vecchie di 30 giorni", async () => {
    const [a, b, c] = [uuidNuovo(), uuidNuovo(), uuidNuovo()];
    await env.DB.prepare("INSERT INTO richieste (da, a, creata) VALUES (?, ?, ?), (?, ?, ?)")
      .bind(a, b, Date.now() - 31 * 86_400_000, a, c, Date.now() - 86_400_000)
      .run();
    await worker.scheduled(createScheduledController({ cron: "0 3 * * *" }), env as unknown as Ambiente);
    const { results } = await env.DB.prepare("SELECT a FROM richieste WHERE da = ?").bind(a).all<any>();
    expect(results.map((r) => r.a)).toEqual([c]);
  });
});

describe("modalità prova", () => {
  it("in produzione (senza MODALITA_PROVA) la pagina non esiste: 404", async () => {
    const { stato, dati } = await chiama("POST", "/v1/prova/registra", { corpo: { uuid: uuidNuovo(), nome: "Finto" } });
    expect(stato).toBe(404);
    expect(dati.errore).toBe("non_trovato");
    // Anche con un valore diverso da "1"
    const r = await chiamaCon({ MODALITA_PROVA: "0" }, richiesta("POST", "/v1/prova/registra", { corpo: { uuid: uuidNuovo(), nome: "Finto" } }));
    expect(r.stato).toBe(404);
  });

  it("con MODALITA_PROVA=1 crea un giocatore finto e restituisce un token", async () => {
    const uuid = uuidNuovo();
    const r = await chiamaCon({ MODALITA_PROVA: "1" }, richiesta("POST", "/v1/prova/registra", { corpo: { uuid, nome: "Finto" } }));
    expect(r.stato).toBe(200);
    expect(r.dati).toEqual({ token: expect.any(String), uuid, nome: "Finto" });
    // Il token funziona davvero
    expect((await chiama("GET", "/v1/cosmetici", { token: r.dati.token })).stato).toBe(200);
  });
});

describe("diagnosi della mod (2.0.4)", () => {
  it("accetta passo e motivo, risponde ok e non salva niente", async () => {
    const { stato, dati } = await chiama("POST", "/v1/diagnosi", {
      corpo: { passo: "certificato", motivo: "Mojang HTTP 401 <script>", versione: "2.0.4", java: "1.8.0_51" },
    });
    expect(stato).toBe(200);
    expect(dati).toEqual({ ok: true });
  });

  it("rifiuta un corpo troppo grande", async () => {
    const { stato } = await chiama("POST", "/v1/diagnosi", { corpo: { motivo: "x".repeat(5000) } });
    expect(stato).toBeGreaterThanOrEqual(400);
  });
});
