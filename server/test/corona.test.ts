// Test 2.0.3: collegamento email ↔ account Minecraft dei developer e corona sul nametag.
import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import { accedi, chiama, nomeNuovo, uuidNuovo } from "./aiuto";
import { chiamaDev, comeDev, PRIMO_DEVELOPER } from "./sviluppatori-aiuto";

/** Un developer nuovo (aggiunto dal primo) con il suo account Minecraft verificato. */
async function nuovoDeveloper() {
  const email = `dev.${crypto.randomUUID().slice(0, 8)}@esempio.it`;
  await comeDev(PRIMO_DEVELOPER, "POST", "/v1/dev/sviluppatori", { corpo: { email } });
  const gioco = await accedi(nomeNuovo("Dev"));
  return { email, gioco };
}

// Chi guarda: un giocatore Voltix qualsiasi (la pagina "controlla" vuole un token Voltix).
let osservatore: string | undefined;
async function guarda(uuids: string[]) {
  osservatore ??= (await accedi(nomeNuovo("Occhio"))).token;
  return (await chiama("POST", "/v1/utenti/controlla", { token: osservatore, corpo: { uuids } })).dati;
}
const corona = async (uuid: string) => (await guarda([uuid])).voltix[uuid];

describe("collegamento developer ↔ Minecraft", () => {
  it("prima del primo accesso il nome è null (\"In attesa del primo accesso\") e non c'è corona", async () => {
    const { email, gioco } = await nuovoDeveloper();
    const { dati } = await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/sviluppatori");
    expect(dati.sviluppatori.find((s: any) => s.email === email)).toMatchObject({ uuid: null, nome: null, corona: true });
    expect(await corona(gioco.uuid)).toEqual({ logo: true, mantello: false, corona: false });
  });

  it("serve l'ID token Microsoft: con il solo token Voltix → 403", async () => {
    const { gioco } = await nuovoDeveloper();
    const { stato } = await chiamaDev("POST", "/v1/dev/collega", { token: gioco.token });
    expect(stato).toBe(403);
  });

  it("serve la sessione Voltix verificata: con il solo ID token → 401 e nessun collegamento", async () => {
    const { email } = await nuovoDeveloper();
    const { stato } = await comeDev(email, "POST", "/v1/dev/collega");
    expect(stato).toBe(401);
    const riga = await env.DB.prepare("SELECT uuid FROM sviluppatori WHERE email = ?1").bind(email).first<any>();
    expect(riga.uuid).toBeNull();
  });

  it("token Voltix falso → 401", async () => {
    const { email } = await nuovoDeveloper();
    const { stato } = await comeDev(email, "POST", "/v1/dev/collega", { token: "abc.def" });
    expect(stato).toBe(401);
  });

  it("chi non è developer non può collegarsi anche con un token Voltix valido → 403", async () => {
    const gioco = await accedi();
    const { stato } = await comeDev("non.developer@esempio.it", "POST", "/v1/dev/collega", { token: gioco.token });
    expect(stato).toBe(403);
  });

  it("con entrambe le prove: collega, mostra il nome Minecraft e la corona; il nome si aggiorna da solo", async () => {
    const { email, gioco } = await nuovoDeveloper();
    const r = await comeDev(email, "POST", "/v1/dev/collega", { token: gioco.token });
    expect(r.stato).toBe(200);
    expect(r.dati).toEqual({ ok: true, uuid: gioco.uuid, nome: gioco.nome });

    let elenco = (await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/sviluppatori")).dati.sviluppatori;
    expect(elenco.find((s: any) => s.email === email)).toMatchObject({ uuid: gioco.uuid, nome: gioco.nome, corona: true });
    expect(await corona(gioco.uuid)).toEqual({ logo: true, mantello: false, corona: true });

    // Cambia nome in Minecraft: al prossimo accesso verificato il nome nell'elenco cambia da solo.
    const nuovoNome = nomeNuovo("Nuovo");
    await accedi(nuovoNome, gioco.uuid);
    elenco = (await comeDev(PRIMO_DEVELOPER, "GET", "/v1/dev/sviluppatori")).dati.sviluppatori;
    expect(elenco.find((s: any) => s.email === email).nome).toBe(nuovoNome);
    const stato = (await comeDev(email, "POST", "/v1/dev/verifica")).dati;
    expect(stato).toMatchObject({ uuid: gioco.uuid, nome: nuovoNome, corona: true });
  });

  it("lo stesso account Minecraft può essere collegato a un solo developer", async () => {
    const a = await nuovoDeveloper();
    const b = await nuovoDeveloper();
    await comeDev(a.email, "POST", "/v1/dev/collega", { token: a.gioco.token });
    await comeDev(b.email, "POST", "/v1/dev/collega", { token: a.gioco.token });
    const righe = await env.DB.prepare("SELECT email FROM sviluppatori WHERE uuid = ?1").bind(a.gioco.uuid).all<any>();
    expect(righe.results).toEqual([{ email: b.email }]);
  });
});

describe("corona", () => {
  it("un giocatore normale non ha mai la corona e non può accenderla (403)", async () => {
    const gioco = await accedi();
    expect((await chiama("POST", "/v1/corona", { token: gioco.token, corpo: { visibile: true } })).stato).toBe(403);
    // Neanche provando a mandarla tra i cosmetici: il campo viene ignorato.
    await chiama("POST", "/v1/cosmetici", { token: gioco.token, corpo: { logo: true, corona: true } as any });
    expect((await corona(gioco.uuid)).corona).toBe(false);
    expect((await chiama("GET", "/v1/cosmetici", { token: gioco.token })).dati.corona).toBeNull();
  });

  it("\"Mostra la mia corona\" cambia solo la propria corona", async () => {
    const a = await nuovoDeveloper();
    const b = await nuovoDeveloper();
    await comeDev(a.email, "POST", "/v1/dev/collega", { token: a.gioco.token });
    await comeDev(b.email, "POST", "/v1/dev/collega", { token: b.gioco.token });

    const r = await chiama("POST", "/v1/corona", { token: a.gioco.token, corpo: { visibile: false } });
    expect(r.dati).toEqual({ ok: true, corona: false });
    expect((await corona(a.gioco.uuid)).corona).toBe(false);
    expect((await corona(b.gioco.uuid)).corona).toBe(true); // quella dell'altro non cambia
    expect((await chiama("GET", "/v1/cosmetici", { token: a.gioco.token })).dati.corona).toBe(false);

    await chiama("POST", "/v1/corona", { token: a.gioco.token, corpo: { visibile: true } });
    expect((await corona(a.gioco.uuid)).corona).toBe(true);
  });

  it("valore non booleano → 400", async () => {
    const a = await nuovoDeveloper();
    await comeDev(a.email, "POST", "/v1/dev/collega", { token: a.gioco.token });
    expect((await chiama("POST", "/v1/corona", { token: a.gioco.token, corpo: { visibile: "si" } })).stato).toBe(400);
  });

  it("un developer che si toglie perde la corona", async () => {
    const a = await nuovoDeveloper();
    await comeDev(a.email, "POST", "/v1/dev/collega", { token: a.gioco.token });
    expect((await corona(a.gioco.uuid)).corona).toBe(true);
    await comeDev(a.email, "POST", "/v1/dev/sviluppatori/togli-me");
    expect((await corona(a.gioco.uuid)).corona).toBe(false);
  });

  it("controlla risponde con logo, mantello e corona per ogni utente Voltix (e niente per gli altri)", async () => {
    const a = await nuovoDeveloper();
    await comeDev(a.email, "POST", "/v1/dev/collega", { token: a.gioco.token });
    const normale = await accedi();
    const estraneo = uuidNuovo();
    const dati = await guarda([a.gioco.uuid, normale.uuid, estraneo]);
    expect(dati.voltix).toEqual({
      [a.gioco.uuid]: { logo: true, mantello: false, corona: true },
      [normale.uuid]: { logo: true, mantello: false, corona: false },
    });
  });
});
