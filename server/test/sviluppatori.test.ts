// Test dei developer: controllo dell'ID token Microsoft, elenco, aggiungi, togli-me, registro, statistiche.
import { env } from "cloudflare:workers";
import { describe, expect, it, vi } from "vitest";
import { dimenticaChiavi, URL_CHIAVI } from "../src/microsoft";
import { accedi, chiama } from "./aiuto";
import { chiamaDev, comeDev, creaIdToken, PRIMO_DEVELOPER, subDi } from "./sviluppatori-aiuto";

const ADESSO = () => Math.floor(Date.now() / 1000);

async function quantiDeveloper(): Promise<number> {
  return (await env.DB.prepare("SELECT COUNT(*) AS n FROM sviluppatori").first<{ n: number }>())!.n;
}

/** Controlla che la richiesta con questo token venga rifiutata con 403 e quel codice. */
async function rifiutato(idToken: string | null, codice = "token_non_valido") {
  const { stato, dati } = await chiamaDev("POST", "/v1/dev/verifica", { idToken });
  expect(stato).toBe(403);
  expect(dati).toEqual({ errore: codice, messaggio: expect.any(String) });
}

describe("il primo developer", () => {
  it("esiste già (dalla migrazione) e può fare la verifica", async () => {
    const { stato, dati } = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/verifica");
    expect(stato).toBe(200);
    expect(dati).toEqual({ developer: true, email: PRIMO_DEVELOPER, ultimo: true, uuid: null, nome: null, corona: true });
  });

  it("il registro contiene 'creato' da 'sistema'", async () => {
    const { dati } = await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/registro");
    expect(dati.voci).toContainEqual({ azione: "creato", email: PRIMO_DEVELOPER, da: "sistema", quando: expect.any(Number), dettaglio: null });
  });
});

describe("controllo dell'ID token", () => {
  it("token valido: accettato (anche con email in maiuscolo)", async () => {
    const t = await creaIdToken({ email: "  Primo.DEVELOPER@Esempio.IT ", sub: subDi(PRIMO_DEVELOPER) });
    expect((await chiamaDev("POST", "/v1/dev/verifica", { idToken: t })).stato).toBe(200);
  });

  it("intestazione mancante: 403", async () => rifiutato(null));
  it("token di un'altra app (aud sbagliato): 403", async () => rifiutato(await creaIdToken({ aud: "00000000-1111-2222-3333-444444444444" })));
  it("aud come lista: 403", async () => rifiutato(await creaIdToken({ aud: ["7dcbd44d-c682-414d-9459-9ca83a7dd833"] })));
  it("emittente sbagliato: 403", async () =>
    rifiutato(await creaIdToken({ iss: "https://login.microsoftonline.com/common/v2.0" })));
  it("tenant sbagliato (account aziendale): 403", async () =>
    rifiutato(await creaIdToken({ tid: "72f988bf-86f1-41af-91ab-2d7cd011db47" })));
  it("scaduto: 403", async () => rifiutato(await creaIdToken({ exp: ADESSO() - 600, iat: ADESSO() - 4000, nbf: ADESSO() - 4000 })));
  it("scaduto da poco (dentro i 5 minuti di tolleranza): accettato", async () => {
    const t = await creaIdToken({ exp: ADESSO() - 60 });
    expect((await chiamaDev("POST", "/v1/dev/verifica", { idToken: t })).stato).toBe(200);
  });
  it("dal futuro (nbf / iat): 403", async () => {
    await rifiutato(await creaIdToken({ nbf: ADESSO() + 3600 }));
    await rifiutato(await creaIdToken({ iat: ADESSO() + 3600 }));
  });
  it("senza exp: 403", async () => rifiutato(await creaIdToken({ exp: undefined })));
  it("firma modificata: 403", async () => {
    const t = await creaIdToken();
    const [a, b, c] = t.split(".");
    await rifiutato(`${a}.${b}.${c.slice(0, -4)}${c.slice(-4) === "AAAA" ? "BBBB" : "AAAA"}`);
    // anche cambiando il contenuto (es. un'altra email) con la firma vecchia
    const altro = await creaIdToken({ email: "cattivo@example.com" });
    await rifiutato(`${a}.${altro.split(".")[1]}.${c}`);
  });
  it("alg none: 403", async () => {
    const [, b] = (await creaIdToken()).split(".");
    const testa = btoa(JSON.stringify({ alg: "none", typ: "JWT" })).replace(/=+$/, "");
    await rifiutato(`${testa}.${b}.`);
    await rifiutato(`${testa}.${b}.AAAA`);
  });
  it("alg HS256 (anche se la firma fosse giusta): 403", async () => rifiutato(await creaIdToken({}, { alg: "HS256" })));
  it("kid sconosciuto: 403", async () => rifiutato(await creaIdToken({}, { kid: "chiave-che-non-esiste" })));
  it("spazzatura e token troppo lungo: 403", async () => {
    await rifiutato("non.un.token");
    await rifiutato("abc");
    const t = await creaIdToken({ riempitivo: "x".repeat(17_000) });
    await rifiutato(t);
  });
  it("account senza email: 403 senza_email", async () => rifiutato(await creaIdToken({ email: undefined, sub: "sub-x" }), "senza_email"));
  it("non developer: 403 non_developer", async () => rifiutato(await creaIdToken({ email: "qualcuno@example.com" }), "non_developer"));
  it("non è mai 200 per chi non è developer, anche sulle altre pagine", async () => {
    const t = await creaIdToken({ email: "qualcuno@example.com" });
    for (const [m, p] of [["GET", "/v1/dev/sviluppatori"], ["GET", "/v1/dev/statistiche"], ["PUT", "/v1/dev/regole"], ["DELETE", "/v1/dev/notizie/1"]]) {
      expect((await chiamaDev(m, p, { idToken: t, corpo: m === "GET" ? undefined : {} })).stato).toBe(403);
    }
  });
  it("il token Voltix normale non basta per le pagine dei developer", async () => {
    const g = await accedi();
    expect((await chiama("POST", "/v1/dev/verifica", { token: g.token })).stato).toBe(403);
  });

  it("JWKS_PROVA è ignorato se MODALITA_PROVA non è '1' (usa le chiavi vere di Microsoft)", async () => {
    dimenticaChiavi();
    const fetchVero = globalThis.fetch;
    const chiamate: string[] = [];
    const spia = vi.spyOn(globalThis, "fetch").mockImplementation(async (input, init) => {
      const url = input instanceof Request ? input.url : String(input);
      if (url === URL_CHIAVI) {
        chiamate.push(url);
        return Response.json({ keys: [] }); // Microsoft non conosce la nostra chiave finta
      }
      return fetchVero(input as RequestInfo, init);
    });
    try {
      const t = await creaIdToken();
      for (const MODALITA_PROVA of [undefined, "0", "true"]) {
        const { stato, dati } = await chiamaDev("POST", "/v1/dev/verifica", { idToken: t, ambiente: { MODALITA_PROVA } });
        expect(stato).toBe(403);
        expect(dati.errore).toBe("token_non_valido");
      }
      expect(chiamate.length).toBeGreaterThanOrEqual(1);
      // La memoria funziona: non riscarica a ogni richiesta (al massimo 2 volte: prima + kid sconosciuto)
      expect(chiamate.length).toBeLessThanOrEqual(2);
    } finally {
      spia.mockRestore();
      dimenticaChiavi();
    }
  });
});

describe("aggiungere e togliere developer", () => {
  it("aggiunge con l'email pulita (spazi e maiuscole) e l'elenco mostra chi l'ha aggiunto", async () => {
    const { stato, dati } = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori", { corpo: { email: "  Amico.Uno@Example.COM " } });
    expect(stato).toBe(200);
    expect(dati.totale).toBe(2);
    expect(dati.ultimo).toBe(false);
    expect(dati.sviluppatori).toEqual([
      { email: PRIMO_DEVELOPER, aggiuntoDa: "sistema", aggiuntoIl: expect.any(Number), io: true, uuid: null, nome: null, corona: true },
      { email: "amico.uno@example.com", aggiuntoDa: PRIMO_DEVELOPER, aggiuntoIl: expect.any(Number), io: false, uuid: null, nome: null, corona: true },
    ]);
    // GET dà lo stesso elenco; per il nuovo developer "io" è lui
    const lista = await comeDev("amico.uno@example.com", "GET", "/v1/dev/sviluppatori");
    expect(lista.dati.sviluppatori.map((s: any) => s.io)).toEqual([false, true]);
  });

  it("email non valida: 400", async () => {
    for (const email of ["", "senza-chiocciola", "a@b", "a b@example.com", "a@@example.com", "a@ex ample.com", 42, null, "x".repeat(250) + "@a.it"]) {
      const { stato, dati } = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori", { corpo: { email } });
      expect(stato).toBe(400);
      expect(dati.errore).toBe("email_non_valida");
    }
  });

  it("già developer: 409 (anche scritto in modo diverso)", async () => {
    const { stato, dati } = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori", { corpo: { email: "AMICO.UNO@example.com" } });
    expect(stato).toBe(409);
    expect(dati.errore).toBe("gia_developer");
  });

  it("legame con l'account: dopo il primo accesso, la stessa email con un altro account è rifiutata", async () => {
    await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori", { corpo: { email: "legato@example.com" } });
    const prima = await env.DB.prepare("SELECT sub_hash FROM sviluppatori WHERE email = ?").bind("legato@example.com").first<any>();
    expect(prima.sub_hash).toBeNull();
    // primo accesso: lega
    expect((await chiamaDev("POST", "/v1/dev/verifica", { idToken: await creaIdToken({ email: "legato@example.com", sub: "account-vero" }) })).stato).toBe(200);
    const dopo = await env.DB.prepare("SELECT sub_hash FROM sviluppatori WHERE email = ?").bind("legato@example.com").first<any>();
    expect(dopo.sub_hash).toMatch(/^[0-9a-f]{64}$/);
    expect(dopo.sub_hash).not.toContain("account-vero"); // mai il sub vero
    // un altro account con la stessa email: no
    await rifiutato(await creaIdToken({ email: "legato@example.com", sub: "account-ladro" }), "non_developer");
    // quello vero funziona ancora
    expect((await chiamaDev("POST", "/v1/dev/verifica", { idToken: await creaIdToken({ email: "legato@example.com", sub: "account-vero" }) })).stato).toBe(200);
  });

  it("togli-me toglie SOLO chi lo chiede", async () => {
    const prima = await quantiDeveloper();
    const { stato, dati } = await comeDev("amico.uno@example.com", "POST", "/v1/dev/sviluppatori/togli-me", { corpo: { email: PRIMO_DEVELOPER } });
    expect(stato).toBe(200);
    expect(dati).toEqual({ ok: true, email: "amico.uno@example.com" });
    expect(await quantiDeveloper()).toBe(prima - 1);
    const lista = await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/sviluppatori");
    expect(lista.dati.sviluppatori.map((s: any) => s.email)).toEqual([PRIMO_DEVELOPER, "legato@example.com"]);
    // e non è più un developer
    await rifiutato(await creaIdToken({ email: "amico.uno@example.com" }), "non_developer");
  });

  it("non esiste nessuna pagina per togliere un altro developer", async () => {
    const corpo = { email: "legato@example.com" };
    for (const [m, p] of [
      ["POST", "/v1/dev/sviluppatori/togli"],
      ["POST", "/v1/dev/sviluppatori/rimuovi"],
      ["DELETE", "/v1/dev/sviluppatori"],
      ["DELETE", "/v1/dev/sviluppatori/1"],
    ]) {
      expect((await comeDev(PRIMO_DEVELOPER, m, p, { corpo })).stato).toBe(404);
    }
    expect(await env.DB.prepare("SELECT 1 FROM sviluppatori WHERE email = ?").bind("legato@example.com").first()).not.toBeNull();
  });

  it("l'ultimo developer non può togliersi: 409 e ne resta 1", async () => {
    const via = await chiamaDev("POST", "/v1/dev/sviluppatori/togli-me", {
      idToken: await creaIdToken({ email: "legato@example.com", sub: "account-vero" }),
    });
    expect(via.stato).toBe(200);
    expect(await quantiDeveloper()).toBe(1);
    expect((await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/verifica")).dati.ultimo).toBe(true);
    const { stato, dati } = await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori/togli-me");
    expect(stato).toBe(409);
    expect(dati).toEqual({ errore: "ultimo_developer", messaggio: "Sei l'unico developer: aggiungine un altro prima di toglierti" });
    expect(await quantiDeveloper()).toBe(1);
  });

  it("due developer che si tolgono nello stesso momento: ne resta sempre uno", async () => {
    await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori", { corpo: { email: "gemello@example.com" } });
    expect(await quantiDeveloper()).toBe(2);
    const risultati = await Promise.all([
      comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori/togli-me"),
      comeDev("gemello@example.com", "POST", "/v1/dev/sviluppatori/togli-me"),
    ]);
    expect(risultati.map((r) => r.stato).sort()).toEqual([200, 409]);
    expect(await quantiDeveloper()).toBe(1);
    // rimettiamo a posto: se è rimasto il gemello, riaggiunge il primo developer
    const rimasto = (await env.DB.prepare("SELECT email FROM sviluppatori").first<any>()).email;
    if (rimasto !== PRIMO_DEVELOPER) {
      await comeDev(rimasto, "POST", "/v1/dev/sviluppatori", { corpo: { email: PRIMO_DEVELOPER } });
      await env.DB.prepare("UPDATE sviluppatori SET sub_hash = NULL WHERE email = ?").bind(PRIMO_DEVELOPER).run();
      await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/verifica"); // ri-lega
      await comeDev(rimasto, "POST", "/v1/dev/sviluppatori/togli-me");
    }
    expect(await quantiDeveloper()).toBe(1);
  });

  it("il registro ha creato / aggiunto / tolto, i più recenti prima", async () => {
    const { stato, dati } = await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/registro");
    expect(stato).toBe(200);
    const voci = dati.voci as { azione: string; email: string; da: string; quando: number }[];
    expect(voci).toContainEqual({ azione: "aggiunto", email: "amico.uno@example.com", da: PRIMO_DEVELOPER, quando: expect.any(Number), dettaglio: null });
    expect(voci).toContainEqual({ azione: "tolto", email: "amico.uno@example.com", da: "amico.uno@example.com", quando: expect.any(Number), dettaglio: null });
    expect(voci.at(-1)!.azione).toBe("creato");
    for (let i = 1; i < voci.length; i++) expect(voci[i - 1].quando).toBeGreaterThanOrEqual(voci[i].quando);
  });
});

describe("statistiche", () => {
  it("conta utenti, online e versioni del launcher", async () => {
    const prima = (await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/statistiche")).dati;
    const adesso = Date.now();
    await env.DB.prepare(
      `INSERT INTO utenti (uuid, nome, nome_minuscolo, ultima_presenza, versione_launcher, creato) VALUES
       ('s1000000000000000000000000000001', 'S1', 's1', ?1, '9.9.1', ?1),
       ('s1000000000000000000000000000002', 'S2', 's2', ?1, '9.9.1', ?1),
       ('s1000000000000000000000000000003', 'S3', 's3', ?2, '9.9.0', ?1),
       ('s1000000000000000000000000000004', 'S4', 's4', NULL, NULL, ?1)`,
    )
      .bind(adesso - 60_000, adesso - 10 * 60_000)
      .run();
    const { stato, dati } = await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/statistiche");
    expect(stato).toBe(200);
    expect(dati.utentiRegistrati).toBe(prima.utentiRegistrati + 4);
    expect(dati.onlineAdesso).toBe(prima.onlineAdesso + 2);
    expect(dati.versioniLauncher).toContainEqual({ versione: "9.9.1", utenti: 2 });
    expect(dati.versioniLauncher).toContainEqual({ versione: "9.9.0", utenti: 1 });
    expect(dati.versioniLauncher.some((v: any) => v.versione === null)).toBe(false);
    expect(dati.server).toEqual({ versione: "2.0.4", database: "ok" });
  });
});

describe("primo developer dal segreto PRIMO_DEVELOPER", () => {
  it("viene creato una volta sola, con l'email pulita, e non torna dopo che si è tolto", async () => {
    // Il segreto dei test è " Primo.Developer@Esempio.it ": spazi e maiuscole spariscono.
    const { stato, dati } = await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/sviluppatori");
    expect(stato).toBe(200);
    expect(dati.sviluppatori.map((s: { email: string }) => s.email)).toEqual([PRIMO_DEVELOPER]);
    await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori", { corpo: { email: "secondo@esempio.it" } });
    expect((await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori/togli-me")).stato).toBe(200);
    // Una nuova richiesta NON deve rimettere il primo developer: il registro ha già "creato".
    const dopo = await comeDev("secondo@esempio.it", "GET", "/v1/dev/sviluppatori");
    expect(dopo.dati.sviluppatori.map((s: { email: string }) => s.email)).toEqual(["secondo@esempio.it"]);
    expect((await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/verifica")).stato).toBe(403);
  });
});
