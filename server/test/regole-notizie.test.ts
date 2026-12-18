// Test delle pagine dei developer per notizie e regole, e della versione del launcher nella presenza.
import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import regoleFile from "../src/regole.json";
import { accedi, chiama } from "./aiuto";
import { chiamaDev, comeDev, creaIdToken, PRIMO_DEVELOPER } from "./sviluppatori-aiuto";

const dev = (metodo: string, percorso: string, corpo?: unknown) => comeDev(PRIMO_DEVELOPER, metodo, percorso, { corpo });

describe("notizie (developer)", () => {
  let id = 0;

  it("crea una notizia con la data di adesso", async () => {
    const prima = Date.now();
    const { stato, dati } = await dev("POST", "/v1/dev/notizie", {
      titolo: "  Nuova versione  ",
      testo: "C'è la 2.0.1!",
      link: "https://voltix.example/novita",
    });
    expect(stato).toBe(201);
    expect(dati.notizia).toEqual({
      id: expect.any(Number),
      titolo: "Nuova versione",
      testo: "C'è la 2.0.1!",
      data: expect.any(Number),
      link: "https://voltix.example/novita",
      immagine: null,
    });
    expect(dati.notizia.data).toBeGreaterThanOrEqual(prima);
    id = dati.notizia.id;
    // la vedono tutti nella pagina pubblica, ed è la prima
    expect((await chiama("GET", "/v1/notizie")).dati.notizie[0].id).toBe(id);
  });

  it("GET /v1/dev/notizie: tutte, le più recenti prima", async () => {
    const { stato, dati } = await dev("GET", "/v1/dev/notizie");
    expect(stato).toBe(200);
    expect(dati.notizie.length).toBe(2); // benvenuto + quella nuova
    expect(dati.notizie[0].id).toBe(id);
  });

  it("cambia una notizia", async () => {
    const { stato, dati } = await dev("PUT", `/v1/dev/notizie/${id}`, { titolo: "Cambiata", testo: "Testo nuovo", immagine: "https://voltix.example/a.png" });
    expect(stato).toBe(200);
    expect(dati.notizia).toMatchObject({ id, titolo: "Cambiata", testo: "Testo nuovo", link: null, immagine: "https://voltix.example/a.png" });
  });

  it("controlla i dati: 400 notizia_non_valida", async () => {
    const sbagliate = [
      {},
      { titolo: "", testo: "t" },
      { titolo: "   ", testo: "t" },
      { titolo: "x".repeat(121), testo: "t" },
      { titolo: "t", testo: "" },
      { titolo: "t", testo: "x".repeat(2001) },
      { titolo: 5, testo: "t" },
      { titolo: "t", testo: "t", link: "http://non-sicuro.example" },
      { titolo: "t", testo: "t", link: "javascript:alert(1)" },
      { titolo: "t", testo: "t", immagine: "https://" + "a".repeat(500) + ".it" },
      { titolo: "t", testo: "t", immagine: 7 },
    ];
    for (const corpo of sbagliate) {
      const { stato, dati } = await dev("POST", "/v1/dev/notizie", corpo);
      expect(stato, JSON.stringify(corpo)).toBe(400);
      expect(dati.errore).toBe("notizia_non_valida");
    }
    expect((await dev("PUT", `/v1/dev/notizie/${id}`, { titolo: "" , testo: "t" })).stato).toBe(400);
    // i limiti esatti vanno bene
    expect((await dev("POST", "/v1/dev/notizie", { titolo: "x".repeat(120), testo: "y".repeat(2000) })).stato).toBe(201);
  });

  it("notizia che non esiste: 404 notizia_inesistente", async () => {
    const put = await dev("PUT", "/v1/dev/notizie/999999", { titolo: "a", testo: "b" });
    expect(put.stato).toBe(404);
    expect(put.dati.errore).toBe("notizia_inesistente");
    expect((await dev("DELETE", "/v1/dev/notizie/999999")).dati.errore).toBe("notizia_inesistente");
    // id non numerico: la pagina non esiste proprio
    expect((await dev("DELETE", "/v1/dev/notizie/abc")).stato).toBe(404);
  });

  it("cancella una notizia", async () => {
    const { stato, dati } = await dev("DELETE", `/v1/dev/notizie/${id}`);
    expect(stato).toBe(200);
    expect(dati).toEqual({ ok: true });
    expect((await dev("GET", "/v1/dev/notizie")).dati.notizie.some((n: any) => n.id === id)).toBe(false);
  });

  it("chi non è developer non può scrivere notizie", async () => {
    const t = await creaIdToken({ email: "intruso@example.com" });
    expect((await chiamaDev("POST", "/v1/dev/notizie", { idToken: t, corpo: { titolo: "a", testo: "b" } })).stato).toBe(403);
    expect((await chiamaDev("DELETE", "/v1/dev/notizie/1", { idToken: t })).stato).toBe(403);
  });
});

const regoleBuone = {
  versione: 2,
  server: [
    { nome: "Hypixel", domini: ["hypixel.net"], bloccate: ["freelook", "waypoints"], motivo: "Regole di Hypixel" },
    { nome: "Server di prova", domini: ["mc.esempio-1.it", "esempio.com"], bloccate: [], motivo: "" },
  ],
};

/** Una copia di regoleBuone con una modifica. */
function conModifica(cambia: (r: any) => void): unknown {
  const copia = structuredClone(regoleBuone) as any;
  cambia(copia);
  return copia;
}

describe("regole (developer)", () => {
  it("all'inizio: quelle predefinite del file", async () => {
    const { stato, dati } = await dev("GET", "/v1/dev/regole");
    expect(stato).toBe(200);
    expect(dati).toEqual({ regole: regoleFile, origine: "predefinite", aggiornatoIl: null, aggiornatoDa: null });
  });

  it("regole sbagliate: 400 regole_non_valide con il punto preciso", async () => {
    const casi: [unknown, string][] = [
      [null, "regole: deve essere un oggetto"],
      [[], "regole: deve essere un oggetto"],
      [conModifica((r) => (r.extra = 1)), 'regole: chiave sconosciuta "extra"'],
      [conModifica((r) => delete r.server), 'regole: manca "server"'],
      [conModifica((r) => (r.versione = 0)), "versione"],
      [conModifica((r) => (r.versione = 1.5)), "versione"],
      [conModifica((r) => (r.versione = "2")), "versione"],
      [conModifica((r) => (r.server = {})), "server: deve essere una lista"],
      [conModifica((r) => (r.server = Array.from({ length: 51 }, () => r.server[1]))), "server: massimo 50"],
      [conModifica((r) => (r.server[0] = "Hypixel")), "server[0]: deve essere un oggetto"],
      [conModifica((r) => (r.server[0].colore = "rosso")), 'server[0]: chiave sconosciuta "colore"'],
      [conModifica((r) => delete r.server[1].motivo), 'server[1]: manca "motivo"'],
      [conModifica((r) => (r.server[0].nome = "")), "server[0].nome"],
      [conModifica((r) => (r.server[0].nome = "x".repeat(61))), "server[0].nome"],
      [conModifica((r) => (r.server[0].domini = [])), "server[0].domini"],
      [conModifica((r) => (r.server[0].domini = Array.from({ length: 21 }, (_, i) => `s${i}.it`))), "server[0].domini"],
      [conModifica((r) => (r.server[1].domini[1] = "https://esempio.com")), "server[1].domini[1]: dominio non valido"],
      [conModifica((r) => (r.server[0].domini[0] = "Hypixel.net")), "server[0].domini[0]: dominio non valido"],
      [conModifica((r) => (r.server[0].domini[0] = "hypixel")), "server[0].domini[0]: dominio non valido"],
      [conModifica((r) => (r.server[0].domini[0] = "hypixel.net:25565")), "server[0].domini[0]: dominio non valido"],
      [conModifica((r) => (r.server[0].domini[0] = "hypixel.net/play")), "server[0].domini[0]: dominio non valido"],
      [conModifica((r) => (r.server[0].domini[0] = "-hypixel.net")), "server[0].domini[0]: dominio non valido"],
      [conModifica((r) => (r.server[0].bloccate = "freelook")), "server[0].bloccate: deve essere una lista"],
      [conModifica((r) => (r.server[0].bloccate[1] = "volare")), 'server[0].bloccate[1]: modulo sconosciuto "volare"'],
      [conModifica((r) => (r.server[0].bloccate[1] = "freelook")), 'server[0].bloccate[1]: modulo ripetuto "freelook"'],
      [conModifica((r) => (r.server[0].motivo = "x".repeat(201))), "server[0].motivo"],
    ];
    for (const [regole, messaggio] of casi) {
      const { stato, dati } = await dev("PUT", "/v1/dev/regole", { regole });
      expect(stato, messaggio).toBe(400);
      expect(dati.errore).toBe("regole_non_valide");
      expect(dati.messaggio).toContain(messaggio);
    }
    // chiavi in più nel corpo
    expect((await dev("PUT", "/v1/dev/regole", { regole: regoleBuone, altro: 1 })).stato).toBe(400);
    // niente è stato salvato
    expect((await dev("GET", "/v1/dev/regole")).dati.origine).toBe("predefinite");
  });

  it("salva le regole giuste e la pagina pubblica le restituisce", async () => {
    const prima = Date.now();
    const { stato, dati } = await dev("PUT", "/v1/dev/regole", { regole: regoleBuone });
    expect(stato).toBe(200);
    expect(dati).toEqual({ regole: regoleBuone, origine: "database", aggiornatoIl: expect.any(Number), aggiornatoDa: PRIMO_DEVELOPER });
    expect(dati.aggiornatoIl).toBeGreaterThanOrEqual(prima);

    const pubblica = await chiama("GET", "/v1/regole");
    expect(pubblica.stato).toBe(200);
    expect(pubblica.dati).toEqual(regoleBuone);
    expect(pubblica.risposta.headers.get("Cache-Control")).toBe("public, max-age=300");

    expect((await dev("GET", "/v1/dev/regole")).dati.origine).toBe("database");
  });

  it("tutti i 33 moduli conosciuti sono accettati", async () => {
    const tutti = "fps,cps,ping,keystrokes,armatura,orologio,coordinate,pozioni,contatore_oggetti,contatore_pozioni,saturazione,combo,tempo_gioco,indirizzo_server,zoom,mirino,evidenziazione,fullbright,freelook,colore_colpo,motion_blur,particelle,fisica_oggetti,tnt_countdown,pozioni_lucenti,skin_3d,colore_incantesimo,mantelli_pesanti,nametag,waypoints,chat,tab,hurt_cam".split(",");
    const regole = conModifica((r) => (r.server[0].bloccate = tutti));
    expect((await dev("PUT", "/v1/dev/regole", { regole })).stato).toBe(200);
    expect((await chiama("GET", "/v1/regole")).dati.server[0].bloccate).toEqual(tutti);
  });

  it("chi non è developer non può cambiare le regole", async () => {
    const t = await creaIdToken({ email: "intruso@example.com" });
    expect((await chiamaDev("PUT", "/v1/dev/regole", { idToken: t, corpo: { regole: regoleBuone } })).stato).toBe(403);
    expect((await chiamaDev("PUT", "/v1/dev/regole", { corpo: { regole: regoleBuone } })).stato).toBe(403);
  });
});

describe("presenza con la versione del launcher", () => {
  async function versioneDi(uuid: string) {
    return (await env.DB.prepare("SELECT versione_launcher FROM utenti WHERE uuid = ?").bind(uuid).first<any>()).versione_launcher;
  }
  async function rendiVecchia(uuid: string) {
    await env.DB.prepare("UPDATE utenti SET ultima_presenza = ? WHERE uuid = ?").bind(Date.now() - 120_000, uuid).run();
  }

  it("salva la versione se è giusta", async () => {
    const io = await accedi();
    await rendiVecchia(io.uuid); // l'accesso ha appena segnato la presenza
    const { stato, dati } = await chiama("POST", "/v1/presenza", { token: io.token, corpo: { versioneLauncher: "2.0.1" } });
    expect(stato).toBe(200);
    expect(dati).toEqual({ ok: true, richiesteInArrivo: 0 });
    expect(await versioneDi(io.uuid)).toBe("2.0.1");
  });

  it("senza corpo, corpo vuoto, JSON rotto o versione sbagliata: funziona come prima e non cambia la versione", async () => {
    const io = await accedi();
    await rendiVecchia(io.uuid);
    await chiama("POST", "/v1/presenza", { token: io.token, corpo: { versioneLauncher: "2.0.0" } });
    for (const corpo of [undefined, "", "{rotto", "[1,2]", { versioneLauncher: "2.0" }, { versioneLauncher: "abc" }, { versioneLauncher: 201 }, { versioneLauncher: "1.2.3; DROP TABLE utenti" }]) {
      await rendiVecchia(io.uuid);
      const { stato, dati } = await chiama("POST", "/v1/presenza", { token: io.token, corpo });
      expect(stato, JSON.stringify(corpo)).toBe(200);
      expect(dati.ok).toBe(true);
      expect(await versioneDi(io.uuid)).toBe("2.0.0");
    }
  });

  it("rispetta il risparmio di scritture: al massimo una volta al minuto", async () => {
    const io = await accedi();
    await rendiVecchia(io.uuid);
    await chiama("POST", "/v1/presenza", { token: io.token, corpo: { versioneLauncher: "2.0.1" } });
    // subito dopo: non riscrive
    await chiama("POST", "/v1/presenza", { token: io.token, corpo: { versioneLauncher: "2.0.2" } });
    expect(await versioneDi(io.uuid)).toBe("2.0.1");
    await rendiVecchia(io.uuid);
    await chiama("POST", "/v1/presenza", { token: io.token, corpo: { versioneLauncher: "2.0.2" } });
    expect(await versioneDi(io.uuid)).toBe("2.0.2");
  });
});
