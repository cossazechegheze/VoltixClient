// Test di presenza, controllo utenti, amici e cosmetici.
import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { accedi, chiama, nomeNuovo, uuidNuovo } from "./aiuto";

/** Inserisce un giocatore direttamente nel database (più veloce dell'accesso completo). */
async function inserisciUtente(nome = nomeNuovo(), uuid = uuidNuovo(), logo = 1, mantello = 0) {
  await env.DB.prepare(
    "INSERT INTO utenti (uuid, nome, nome_minuscolo, logo, mantello, creato) VALUES (?, ?, ?, ?, ?, ?)",
  )
    .bind(uuid, nome, nome.toLowerCase(), logo, mantello, Date.now())
    .run();
  return { uuid, nome };
}

async function presenzaDi(uuid: string) {
  const r = await env.DB.prepare("SELECT ultima_presenza FROM utenti WHERE uuid = ?").bind(uuid).first<any>();
  return r.ultima_presenza as number | null;
}

describe("presenza", () => {
  it("risponde ok e conta le richieste in arrivo", async () => {
    const io = await accedi();
    const altro = await inserisciUtente();
    await env.DB.prepare("INSERT INTO richieste (da, a, creata) VALUES (?, ?, ?)").bind(altro.uuid, io.uuid, Date.now()).run();
    const { stato, dati } = await chiama("POST", "/v1/presenza", { token: io.token, corpo: {} });
    expect(stato).toBe(200);
    expect(dati).toEqual({ ok: true, richiesteInArrivo: 1 });
  });

  it("non riscrive il database se l'ultima presenza ha meno di 60 secondi", async () => {
    const io = await accedi();
    const recente = Date.now() - 30_000;
    await env.DB.prepare("UPDATE utenti SET ultima_presenza = ? WHERE uuid = ?").bind(recente, io.uuid).run();
    await chiama("POST", "/v1/presenza", { token: io.token });
    expect(await presenzaDi(io.uuid)).toBe(recente);

    const vecchia = Date.now() - 120_000;
    await env.DB.prepare("UPDATE utenti SET ultima_presenza = ? WHERE uuid = ?").bind(vecchia, io.uuid).run();
    await chiama("POST", "/v1/presenza", { token: io.token });
    expect(await presenzaDi(io.uuid)).toBeGreaterThan(Date.now() - 5_000);
  });
});

describe("utenti/controlla", () => {
  it("restituisce solo gli utenti Voltix e rispetta logo:false", async () => {
    const io = await accedi();
    const conLogo = await inserisciUtente(undefined, undefined, 1, 1);
    const senzaLogo = await inserisciUtente(undefined, undefined, 0, 0);
    const sconosciuto = uuidNuovo();
    // Proviamo anche il formato con i trattini e le maiuscole.
    const conTrattini = conLogo.uuid.toUpperCase().replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, "$1-$2-$3-$4-$5");
    const { stato, dati } = await chiama("POST", "/v1/utenti/controlla", {
      token: io.token,
      corpo: { uuids: [conTrattini, senzaLogo.uuid, sconosciuto, "non-un-uuid"] },
    });
    expect(stato).toBe(200);
    expect(dati).toEqual({
      voltix: {
        [conLogo.uuid]: { logo: true, mantello: true, corona: false },
        [senzaLogo.uuid]: { logo: false, mantello: false, corona: false },
      },
    });
  });

  it("massimo 100 UUID", async () => {
    const io = await accedi();
    const cento = Array.from({ length: 100 }, uuidNuovo);
    expect((await chiama("POST", "/v1/utenti/controlla", { token: io.token, corpo: { uuids: cento } })).stato).toBe(200);
    const centouno = [...cento, uuidNuovo()];
    const { stato, dati } = await chiama("POST", "/v1/utenti/controlla", { token: io.token, corpo: { uuids: centouno } });
    expect(stato).toBe(400);
    expect(dati.errore).toBe("richiesta_non_valida");
  });

  it("serve il token", async () => {
    expect((await chiama("POST", "/v1/utenti/controlla", { corpo: { uuids: [] } })).stato).toBe(401);
  });
});

describe("amici", () => {
  it("flusso completo: cerca, richiesta, accetta, elenco, online, rimuovi", async () => {
    const prefisso = "zz" + Math.random().toString(36).slice(2, 6);
    const alice = await accedi(prefisso + "Alice");
    const bob = await accedi(prefisso + "Bob");

    // Cerca: trova Bob (inizio del nome, senza sé stessi)
    const cerca = await chiama("GET", `/v1/amici/cerca?nome=${prefisso.toUpperCase()}`, { token: alice.token });
    expect(cerca.stato).toBe(200);
    expect(cerca.dati.risultati).toEqual([{ uuid: bob.uuid, nome: bob.nome }]);

    // Cerca con meno di 2 caratteri: errore
    expect((await chiama("GET", "/v1/amici/cerca?nome=z", { token: alice.token })).stato).toBe(400);

    // Alice chiede a Bob
    const r1 = await chiama("POST", "/v1/amici/richiesta", { token: alice.token, corpo: { nome: bob.nome.toLowerCase() } });
    expect(r1.dati).toEqual({ ok: true, stato: "inviata" });

    // Elenchi: Alice vede la richiesta "inviata", Bob la vede "ricevuta"
    const elencoAlice = (await chiama("GET", "/v1/amici", { token: alice.token })).dati;
    expect(elencoAlice.inviate).toEqual([{ uuid: bob.uuid, nome: bob.nome, data: expect.any(Number) }]);
    const elencoBob = (await chiama("GET", "/v1/amici", { token: bob.token })).dati;
    expect(elencoBob.ricevute).toEqual([{ uuid: alice.uuid, nome: alice.nome, data: expect.any(Number) }]);
    expect((await chiama("POST", "/v1/presenza", { token: bob.token })).dati.richiesteInArrivo).toBe(1);

    // Bob accetta
    expect((await chiama("POST", "/v1/amici/accetta", { token: bob.token, corpo: { uuid: alice.uuid } })).dati).toEqual({ ok: true });
    // Accettare di nuovo: la richiesta non c'è più
    expect((await chiama("POST", "/v1/amici/accetta", { token: bob.token, corpo: { uuid: alice.uuid } })).stato).toBe(404);

    // Ora sono amici. Alice è online (ha appena fatto l'accesso).
    const amiciBob = (await chiama("GET", "/v1/amici", { token: bob.token })).dati;
    expect(amiciBob.amici).toEqual([
      { uuid: alice.uuid, nome: alice.nome, online: true, ultimaPresenza: expect.any(Number) },
    ]);
    expect(amiciBob.ricevute).toEqual([]);

    // Se Alice non si fa sentire da 10 minuti, è offline.
    await env.DB.prepare("UPDATE utenti SET ultima_presenza = ? WHERE uuid = ?").bind(Date.now() - 600_000, alice.uuid).run();
    expect((await chiama("GET", "/v1/amici", { token: bob.token })).dati.amici[0].online).toBe(false);

    // Chiedere di nuovo l'amicizia: 409, siete già amici
    const doppia = await chiama("POST", "/v1/amici/richiesta", { token: alice.token, corpo: { nome: bob.nome } });
    expect(doppia.stato).toBe(409);
    expect(doppia.dati.errore).toBe("gia_amici");

    // Alice rimuove Bob
    expect((await chiama("POST", "/v1/amici/rimuovi", { token: alice.token, corpo: { uuid: bob.uuid } })).dati).toEqual({ ok: true });
    expect((await chiama("GET", "/v1/amici", { token: bob.token })).dati.amici).toEqual([]);
  });

  it("accettazione automatica se vi chiedete l'amicizia a vicenda", async () => {
    const a = await accedi();
    const b = await accedi();
    expect((await chiama("POST", "/v1/amici/richiesta", { token: a.token, corpo: { nome: b.nome } })).dati.stato).toBe("inviata");
    expect((await chiama("POST", "/v1/amici/richiesta", { token: b.token, corpo: { nome: a.nome } })).dati).toEqual({ ok: true, stato: "amici" });
    const elenco = (await chiama("GET", "/v1/amici", { token: a.token })).dati;
    expect(elenco.amici.map((x: any) => x.uuid)).toEqual([b.uuid]);
    expect(elenco.inviate).toEqual([]);
    expect(elenco.ricevute).toEqual([]);
    // Nel database la coppia è salvata una volta sola, in ordine.
    const righe = await env.DB.prepare("SELECT * FROM amicizie WHERE utente_a IN (?1, ?2)").bind(a.uuid, b.uuid).all<any>();
    expect(righe.results.length).toBe(1);
    expect(righe.results[0].utente_a < righe.results[0].utente_b).toBe(true);
  });

  it("rifiuta una richiesta", async () => {
    const a = await accedi();
    const b = await accedi();
    await chiama("POST", "/v1/amici/richiesta", { token: a.token, corpo: { nome: b.nome } });
    expect((await chiama("POST", "/v1/amici/rifiuta", { token: b.token, corpo: { uuid: a.uuid } })).dati).toEqual({ ok: true });
    expect((await chiama("GET", "/v1/amici", { token: b.token })).dati.ricevute).toEqual([]);
    expect((await chiama("GET", "/v1/amici", { token: a.token })).dati.inviate).toEqual([]);
    expect((await chiama("GET", "/v1/amici", { token: a.token })).dati.amici).toEqual([]);
  });

  it("rimuovi annulla anche una richiesta inviata", async () => {
    const a = await accedi();
    const b = await accedi();
    await chiama("POST", "/v1/amici/richiesta", { token: a.token, corpo: { nome: b.nome } });
    await chiama("POST", "/v1/amici/rimuovi", { token: a.token, corpo: { uuid: b.uuid } });
    expect((await chiama("GET", "/v1/amici", { token: b.token })).dati.ricevute).toEqual([]);
  });

  it("non puoi chiedere l'amicizia a te stesso", async () => {
    const a = await accedi();
    const { stato, dati } = await chiama("POST", "/v1/amici/richiesta", { token: a.token, corpo: { nome: a.nome } });
    expect(stato).toBe(400);
    expect(dati.errore).toBe("te_stesso");
  });

  it("giocatore che non usa Voltix: 404", async () => {
    const a = await accedi();
    const { stato, dati } = await chiama("POST", "/v1/amici/richiesta", { token: a.token, corpo: { nome: "NessunoQui_123" } });
    expect(stato).toBe(404);
    expect(dati.errore).toBe("utente_non_trovato");
  });

  it("massimo 30 richieste al giorno", async () => {
    const io = await accedi();
    const adesso = Date.now();
    // 30 richieste già mandate nelle ultime 24 ore + 5 vecchie (di 2 giorni fa, non contano)
    for (let i = 0; i < 35; i++) {
      const altro = await inserisciUtente();
      const quando = i < 30 ? adesso - 1000 * i : adesso - 2 * 86_400_000;
      await env.DB.prepare("INSERT INTO richieste (da, a, creata) VALUES (?, ?, ?)").bind(io.uuid, altro.uuid, quando).run();
    }
    const ultimo = await inserisciUtente();
    const { stato, dati } = await chiama("POST", "/v1/amici/richiesta", { token: io.token, corpo: { nome: ultimo.nome } });
    expect(stato).toBe(429);
    expect(dati.errore).toBe("troppe_richieste");

    // Se una richiesta "esce" dalle 24 ore, si può di nuovo.
    await env.DB.prepare("UPDATE richieste SET creata = ? WHERE da = ? AND creata = ?").bind(adesso - 2 * 86_400_000, io.uuid, adesso).run();
    expect((await chiama("POST", "/v1/amici/richiesta", { token: io.token, corpo: { nome: ultimo.nome } })).stato).toBe(200);
  });
});

describe("cosmetici", () => {
  it("leggere e cambiare i cosmetici", async () => {
    const io = await accedi();
    const prima = await chiama("GET", "/v1/cosmetici", { token: io.token });
    expect(prima.dati).toEqual({
      disponibili: [
        { id: "logo", nome: "Logo Voltix sul nome" },
        { id: "mantello", nome: "Mantello Voltix" },
      ],
      scelti: { logo: true, mantello: false },
      corona: null,
    });

    // Solo il mantello
    const r1 = await chiama("POST", "/v1/cosmetici", { token: io.token, corpo: { mantello: true } });
    expect(r1.dati).toEqual({ ok: true, scelti: { logo: true, mantello: true } });
    // Entrambi
    const r2 = await chiama("POST", "/v1/cosmetici", { token: io.token, corpo: { logo: false, mantello: false } });
    expect(r2.dati).toEqual({ ok: true, scelti: { logo: false, mantello: false } });

    // Il controllo utenti vede logo:false
    const altro = await accedi();
    const c = await chiama("POST", "/v1/utenti/controlla", { token: altro.token, corpo: { uuids: [io.uuid] } });
    expect(c.dati.voltix[io.uuid]).toEqual({ logo: false, mantello: false, corona: false });
  });

  it("valori sbagliati: 400", async () => {
    const io = await accedi();
    expect((await chiama("POST", "/v1/cosmetici", { token: io.token, corpo: { logo: "si" } })).stato).toBe(400);
    expect((await chiama("POST", "/v1/cosmetici", { token: io.token, corpo: {} })).stato).toBe(400);
  });
});
