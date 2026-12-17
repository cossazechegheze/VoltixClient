// Test della verifica con le firme di Mojang (dalla 2.0.3).
// Creiamo una "finta Mojang" con chiavi RSA nostre: il server la usa SOLO con MODALITA_PROVA=1.
import { env } from "cloudflare:workers";
import { describe, expect, it } from "vitest";
import worker from "../src/index";
import { datiCertificato, testoSfida, verificaIdentita } from "../src/firmeMojang";
import type { Ambiente } from "../src/tipi";
import { chiama, nomeNuovo, richiesta, uuidNuovo } from "./aiuto";

const RSA = (hash: string) => ({ name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash });
const b64 = (b: ArrayBuffer | Uint8Array) => btoa(String.fromCharCode(...new Uint8Array(b as ArrayBuffer)));
const testo = (s: string) => new TextEncoder().encode(s);

// "Mojang finta": una chiave per i certificati (SHA-1) e una per i profili (SHA-1).
const mojang = (await crypto.subtle.generateKey(RSA("SHA-1"), true, ["sign", "verify"])) as CryptoKeyPair;
const mojangDer = new Uint8Array((await crypto.subtle.exportKey("spki", mojang.publicKey)) as ArrayBuffer);
const AMBIENTE: Partial<Ambiente> = {
  MODALITA_PROVA: "1",
  CHIAVI_MOJANG_PROVA: JSON.stringify({ profilePropertyKeys: [b64(mojangDer)], playerCertificateKeys: [b64(mojangDer)] }),
};
const amb = () => ({ ...(env as unknown as Ambiente), ...AMBIENTE });

/** Prepara tutto quello che il launcher manderebbe, con eventuali "guasti" per i test. */
async function prova(uuid: string, nome: string, serverId: string, guasti: { scadenza?: number; nomeProfilo?: string; idProfilo?: string; quando?: number; altraSfida?: boolean } = {}) {
  const giocatore = (await crypto.subtle.generateKey(RSA("SHA-256"), true, ["sign", "verify"])) as CryptoKeyPair;
  const der = new Uint8Array((await crypto.subtle.exportKey("spki", giocatore.publicKey)) as ArrayBuffer);
  const scadenza = guasti.scadenza ?? Date.now() + 48 * 3600_000;
  const firmaMojang = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", mojang.privateKey, datiCertificato(uuid, scadenza, der));
  const firmaSfida = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", giocatore.privateKey, testo(testoSfida(guasti.altraSfida ? "0".repeat(40) : serverId, uuid)));
  const valore = btoa(JSON.stringify({ timestamp: guasti.quando ?? Date.now(), profileId: guasti.idProfilo ?? uuid, profileName: guasti.nomeProfilo ?? nome, textures: {} }));
  const firmaProfilo = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", mojang.privateKey, testo(valore));
  return { uuid, chiavePubblica: b64(der), scadenzaChiave: scadenza, firmaMojang: b64(firmaMojang), firmaSfida: b64(firmaSfida), textures: { valore, firma: b64(firmaProfilo) } };
}

async function verifica(corpo: object, ambiente = amb()) {
  const r = await worker.fetch(richiesta("POST", "/v1/auth/verifica", { corpo }), ambiente);
  return { stato: r.status, dati: (await r.json()) as any };
}

describe("auth/verifica con le firme di Mojang", () => {
  it("tutto giusto: crea l'utente con il nome del profilo firmato e NON chiama Mojang", async () => {
    const nome = nomeNuovo("Firma");
    const uuid = uuidNuovo();
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome: nome.toLowerCase() } });
    const chiamate: string[] = [];
    const vero = globalThis.fetch;
    globalThis.fetch = (async (u: RequestInfo | URL) => { chiamate.push(String(u)); return new Response("", { status: 403 }); }) as typeof fetch;
    try {
      const { stato, dati } = await verifica({ nome: nome.toLowerCase(), serverId: sfida.serverId, ...(await prova(uuid, nome, sfida.serverId)) });
      expect(stato).toBe(200);
      expect(dati).toMatchObject({ token: expect.any(String), uuid, nome, metodo: "firme" });
    } finally {
      globalThis.fetch = vero;
    }
    expect(chiamate).toEqual([]);
    const riga = await env.DB.prepare("SELECT nome FROM utenti WHERE uuid = ?").bind(uuid).first<any>();
    expect(riga.nome).toBe(nome);
  });

  const casi: [string, object, string][] = [
    ["certificato scaduto", { scadenza: Date.now() - 1000 }, "certificato_scaduto"],
    ["sfida firmata per un altro serverId", { altraSfida: true }, "firma_sfida"],
    ["profilo di un altro UUID", { idProfilo: "f".repeat(32) }, "profilo_diverso"],
    ["profilo vecchio di 2 giorni", { quando: Date.now() - 48 * 3600_000 }, "profilo_vecchio"],
    ["nome diverso da quello della sfida", { nomeProfilo: "AltroNome" }, "nome_diverso"],
  ];
  for (const [titolo, guasto, dettaglio] of casi) {
    it(`rifiuta: ${titolo}`, async () => {
      const nome = nomeNuovo("Firma");
      const uuid = uuidNuovo();
      const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
      const { stato, dati } = await verifica({ nome, serverId: sfida.serverId, ...(await prova(uuid, nome, sfida.serverId, guasto)) });
      expect(stato).toBe(401);
      expect(dati).toMatchObject({ errore: "non_verificato", dettaglio });
      expect(await env.DB.prepare("SELECT 1 FROM utenti WHERE uuid = ?").bind(uuid).first()).toBeNull();
    });
  }

  it("sfida riusata: la stessa richiesta (anche se tutta giusta) funziona solo la prima volta", async () => {
    const nome = nomeNuovo("Firma");
    const uuid = uuidNuovo();
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
    const corpo = { nome, serverId: sfida.serverId, ...(await prova(uuid, nome, sfida.serverId)) };
    expect((await verifica(corpo)).stato).toBe(200);
    const { stato, dati } = await verifica(corpo);
    expect(stato).toBe(401);
    expect(dati).toMatchObject({ errore: "sfida_non_valida", dettaglio: "sfida_usata_o_sconosciuta" });
  });

  it("certificato copiato da un altro giocatore: senza la sua chiave privata la firma della sfida è falsa", async () => {
    const nome = nomeNuovo("Firma");
    const uuid = uuidNuovo();
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
    const vittima = await prova(uuid, nome, sfida.serverId);
    // Chi ha copiato il certificato firma la sfida con una chiave sua.
    const ladro = (await crypto.subtle.generateKey(RSA("SHA-256"), true, ["sign", "verify"])) as CryptoKeyPair;
    const firmaFalsa = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", ladro.privateKey, testo(testoSfida(sfida.serverId, uuid)));
    const { stato, dati } = await verifica({ nome, serverId: sfida.serverId, ...vittima, firmaSfida: b64(firmaFalsa) });
    expect(stato).toBe(401);
    expect(dati.dettaglio).toBe("firma_sfida");
    // E la sfida ormai è bruciata: non si può riprovare con la stessa.
    expect((await verifica({ nome, serverId: sfida.serverId, ...vittima })).dati.dettaglio).toBe("sfida_usata_o_sconosciuta");
  });

  it("firma di Mojang falsificata (un byte cambiato): 401 firma_certificato", async () => {
    const nome = nomeNuovo("Firma");
    const uuid = uuidNuovo();
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
    const p = await prova(uuid, nome, sfida.serverId);
    const byte = Uint8Array.from(atob(p.firmaMojang), (c) => c.charCodeAt(0));
    byte[10] ^= 1;
    const { stato, dati } = await verifica({ nome, serverId: sfida.serverId, ...p, firmaMojang: b64(byte) });
    expect(stato).toBe(401);
    expect(dati.dettaglio).toBe("firma_certificato");
  });

  it("rifiuta un certificato firmato da una chiave che non è di Mojang", async () => {
    const nome = nomeNuovo("Firma");
    const uuid = uuidNuovo();
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
    const p = await prova(uuid, nome, sfida.serverId);
    const altra = (await crypto.subtle.generateKey(RSA("SHA-1"), true, ["sign", "verify"])) as CryptoKeyPair;
    const altraDer = new Uint8Array((await crypto.subtle.exportKey("spki", altra.publicKey)) as ArrayBuffer);
    const ambiente = { ...amb(), CHIAVI_MOJANG_PROVA: JSON.stringify({ profilePropertyKeys: [b64(mojangDer)], playerCertificateKeys: [b64(altraDer)] }) };
    const { stato, dati } = await verifica({ nome, serverId: sfida.serverId, ...p }, ambiente);
    expect(stato).toBe(401);
    expect(dati.dettaglio).toBe("firma_certificato");
  });

  it("senza MODALITA_PROVA le chiavi finte sono ignorate (si usano quelle vere di Mojang)", async () => {
    const nome = nomeNuovo("Firma");
    const uuid = uuidNuovo();
    const { dati: sfida } = await chiama("POST", "/v1/auth/inizia", { corpo: { nome } });
    const { stato, dati } = await verifica({ nome, serverId: sfida.serverId, ...(await prova(uuid, nome, sfida.serverId)) }, { ...amb(), MODALITA_PROVA: undefined });
    expect(stato).toBe(401);
    expect(dati.dettaglio).toBe("firma_certificato");
  });

  it("le chiavi vere di Mojang verificano un profilo vero (Notch, scaricato da sessionserver)", async () => {
    // Profilo pubblico vero: controlla che chiavi-mojang.json e il formato della firma siano giusti.
    const vero = {"valore": "ewogICJ0aW1lc3RhbXAiIDogMTc5NzU0MzMxMTkyOCwKICAicHJvZmlsZUlkIiA6ICIwNjlhNzlmNDQ0ZTk0NzI2YTViZWZjYTkwZTM4YWFmNSIsCiAgInByb2ZpbGVOYW1lIiA6ICJOb3RjaCIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS8yOTIwMDlhNDkyNWI1OGYwMmM3N2RhZGMzZWNlZjA3ZWE0Yzc0NzJmNjRlMGZkYzMyY2U1NTIyNDg5MzYyNjgwIgogICAgfQogIH0KfQ==", "firma": "gu+p74fqshuDYsJYnGddlM/4G5hZDHAjWLsBgaVQvxdUNp8kPQIFqeZqmy6pWJk3sbaOIkEPGZATmjp1m+5bjjT/pNWi4fesNh7LFXN/gdm1CjPWTdvG+MrmgPA6KE7nddjHuYjFuSY/6vK7LJbgz0atl0SVWDAySavVI6ViDF/e1OTA6xlFJIRNYU6Pu7QYfeSSbRim5ueuh3mVx7XouF5pJq4mwjiEOk0j0PvgVtXMSH/28dgTBF68qK7gGtR4be08AP5hAvivq6TNij0BoxLK+4xx5kvIbCKFVXIB6Kb4kEUOtDU4VeazoHBvOq5xyw11KyGcCwE+ot6bNy+/z63eKkGizYG4JjFNc1db1iYyM+Ck5YCD2w0bQvncbPm4NDZu3G3N3dmATqy6Hc1VjTJEJRE93m/lNMsIWPojq5n6BZuUhpEczRUsbVv1DNY5BPikYuQ7lxIvpfS8HGuUzQ5Sfh3TaSpJZOg2qUAVVV/1vVVBGYe1xRiw7bsqlGHQfJg1g4N4VFz8f2pO6kpSvg5zK8hfmy2zvufeUpg8j3Q6NgPTSIOIApmdt6ZnTv92VyNIdN4duGpWO1SdORQyDxzv2VlEgT9sJLO58xv5OJv3zUhXcqFWqii4+UIrHD1OSd6SWt1frjExgnoSA27TICy6usppQgmj2FcMjJI4TK8="};
    const quando = JSON.parse(atob(vero.valore)).timestamp as number;
    // Certificato della "finta Mojang", ma profilo e chiavi del profilo VERI.
    const p = await prova("069a79f444e94726a5befca90e38aaf5", "Notch", "a".repeat(40));
    const misto = { ...amb(), CHIAVI_MOJANG_PROVA: JSON.stringify({ profilePropertyKeys: (await import("../src/chiavi-mojang.json")).default.profilePropertyKeys, playerCertificateKeys: [b64(mojangDer)] }) };
    const r = await verificaIdentita(misto, { ...p, textures: vero }, "a".repeat(40), "notch", quando + 1000);
    expect(r).toEqual({ uuid: "069a79f444e94726a5befca90e38aaf5", nome: "Notch" });
  });
});
