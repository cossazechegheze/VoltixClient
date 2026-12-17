// Il "ponte" verso il programma C#.
// - Dentro il launcher vero esiste window.chrome.webview: i messaggi vanno a C#.
// - In un browser normale (per le anteprime) usiamo un ponte FINTO con dati inventati.
"use strict";

const ponte = (() => {
  const ascoltatori = {};              // nome evento → elenco di funzioni
  const inAttesa = new Map();          // id richiesta → {risolvi, rifiuta}
  let prossimoId = 1;
  const vero = !!(window.chrome && window.chrome.webview);

  function emetti(nome, dati) {
    (ascoltatori[nome] || []).forEach((f) => { try { f(dati); } catch (e) { console.error(e); } });
  }

  if (vero) {
    window.chrome.webview.addEventListener("message", (e) => {
      const m = e.data;
      if (!m || typeof m !== "object") return;
      if (m.tipo === "risposta" && inAttesa.has(m.id)) {
        const p = inAttesa.get(m.id);
        inAttesa.delete(m.id);
        if (m.ok) p.risolvi(m.risultato);
        else { const err = new Error(m.errore || "Errore"); err.codice = m.codice; err.extra = m.extra || null; p.rifiuta(err); }
      } else if (m.tipo === "evento") {
        emetti(m.nome, m.dati);
      }
    });
  }

  /** Chiede qualcosa a C#. Restituisce una Promise con il risultato. */
  function chiama(azione, dati) {
    if (!vero) return finto.chiama(azione, dati, emetti);
    return new Promise((risolvi, rifiuta) => {
      const id = prossimoId++;
      inAttesa.set(id, { risolvi, rifiuta });
      window.chrome.webview.postMessage({ id, azione, dati: dati ?? null });
    });
  }

  function su(nome, funzione) {
    (ascoltatori[nome] = ascoltatori[nome] || []).push(funzione);
  }

  return { chiama, su, vero };
})();

// ============================================================================
// PONTE FINTO (solo per vedere l'interfaccia in un browser normale)
// ============================================================================
const finto = (() => {
  const attesa = (ms) => new Promise((r) => setTimeout(r, ms));
  const stato = {
    impostazioni: {
      memoriaMb: 3072, javaAutomatico: true, percorsoJava: null, larghezza: 1280, altezza: 720,
      schermoIntero: false, funzioniOnline: true, dopoAvvio: "riduci", lingua: "it",
      cartellaDati: "C:\\Users\\<utente>\\AppData\\Roaming\\.voltixclient", versioneScelta: "voltix-1.8.9",
    },
    versioni: [
      { id: "voltix-1.8.9", nome: "1.8.9 Voltix Edition", minecraft: "1.8.9", tipo: "voltix", installata: true },
      { id: "vanilla-1.8.9", nome: "1.8.9 Vanilla", minecraft: "1.8.9", tipo: "vanilla", installata: false },
    ],
    account: [
      { id: "a1", nome: "VoltixFan", uuid: "34645472a1534fe7b6de7d932f82786c", gamertag: "VoltixFan", attivo: true },
      { id: "a2", nome: null, uuid: null, gamertag: "AmicoDiProva", attivo: false },
    ],
    amici: {
      amici: [
        { uuid: "1".repeat(32), nome: "CreeperPro", online: true, ultimaPresenza: Date.now() },
        { uuid: "2".repeat(32), nome: "LunaBlock", online: false, ultimaPresenza: Date.now() - 3600e3 * 5 },
      ],
      ricevute: [{ uuid: "3".repeat(32), nome: "PixelNinja", data: Date.now() - 600e3 }],
      inviate: [{ uuid: "4".repeat(32), nome: "RedstoneKid", data: Date.now() - 86400e3 }],
    },
    cosmetici: { logo: true, mantello: false },
    mod: null,
  };

  const notizie = [
    { titolo: "Minecraft Realms", data: "2026-12-11", testo: "Scopri le novità di Realms: gioca con fino a dieci amici su un mondo sempre online.", immagine: null, link: "https://www.minecraft.net/", tipo: "News" },
    { titolo: "The Deep Freeze is available now!", data: "2026-12-08", testo: "Grotte ghiacciate, nuovi blocchi e tanta musica: l'aggiornamento invernale è arrivato.", immagine: null, link: "https://www.minecraft.net/", tipo: "News" },
    { titolo: "The Snow Golem Cape", data: "2026-12-06", testo: "Un mantello nuovo di zecca per l'inverno: ecco come ottenerlo.", immagine: null, link: "https://www.minecraft.net/", tipo: "News" },
  ];

  async function modElenco() {
    if (!stato.mod) {
      try {
        // In anteprima proviamo a leggere moduli.json se è accanto (non sempre possibile da file://)
        stato.mod = [
          { id: "fps", nome: "FPS", categoria: "HUD", attivo: true, descrizione: "Mostra i fotogrammi al secondo." },
          { id: "cps", nome: "CPS", categoria: "HUD", attivo: true, descrizione: "Mostra i click al secondo." },
          { id: "keystrokes", nome: "Keystrokes", categoria: "HUD", attivo: true, descrizione: "Mostra i tasti W A S D e i click del mouse." },
          { id: "coordinate", nome: "Coordinate", categoria: "HUD", attivo: false, descrizione: "Mostra la tua posizione X Y Z e la direzione." },
          { id: "zoom", nome: "Zoom", categoria: "VISUALI", attivo: true, descrizione: "Tieni premuto C per ingrandire." },
          { id: "fullbright", nome: "Fullbright", categoria: "VISUALI", attivo: false, descrizione: "Luminosità al massimo." },
          { id: "freelook", nome: "Freelook", categoria: "VISUALI", attivo: false, descrizione: "Tieni premuto Alt sinistro per guardarti intorno senza girarti." },
          { id: "waypoints", nome: "Waypoints", categoria: "UTILITA", attivo: false, descrizione: "Segna dei punti nel mondo e vedi quanto distano." },
          { id: "chat", nome: "Chat", categoria: "UTILITA", attivo: false, descrizione: "Personalizza la chat: orario, sfondo, messaggi ripetuti." },
        ];
      } catch { stato.mod = []; }
    }
    return stato.mod;
  }

  function elencoAccount() {
    const attivo = stato.account.find((a) => a.attivo);
    return { elenco: stato.account, attivo: attivo || null, voltix: !!attivo };
  }

  async function chiama(azione, dati, emetti) {
    await attesa(120);
    switch (azione) {
      case "inizio":
        setTimeout(() => emetti("presenza", { richieste: 1 }), 800);
        return {
          versione: "2.0.3", pagina: new URLSearchParams(location.search).get("pagina") || "home",
          regioneNonClient: true, massimizzata: false, ramTotaleMb: 16384, memoriaConsigliataMb: 4096,
          impostazioni: stato.impostazioni, versioni: stato.versioni, account: elencoAccount(), inGioco: false,
        };
      case "impostazioni.salva": Object.assign(stato.impostazioni, dati); return stato.impostazioni;
      case "account.elenco": return elencoAccount();
      case "account.usa": stato.account.forEach((a) => (a.attivo = a.id === dati.id)); return elencoAccount();
      case "account.esci": stato.account = stato.account.filter((a) => a.id !== dati.id); return elencoAccount();
      case "account.aggiungi": {
        await attesa(500);
        const e = new Error("Accesso non riuscito. Riprova tra poco.");
        e.codice = "accesso"; e.extra = { codiceErrore: "XboxAuthException 8015dc99 HTTP 401", dettagli: "VoltixClient 2.0.1 (anteprima)\n[0] XboxAuthNet.XboxLive.XboxAuthException" };
        throw e;
      }
      case "versioni.elenco": return stato.versioni;
      case "versioni.ripara":
      case "versioni.riparaTutto":
        for (let p = 0; p <= 100; p += 10) { emetti("progresso", { scopo: "ripara", passo: "download", percentuale: p, file: "file-" + p + ".jar" }); await attesa(120); }
        return stato.versioni;
      case "mod.elenco": return modElenco();
      case "mod.imposta": (await modElenco()).find((m) => m.id === dati.id).attivo = dati.attivo; return true;
      case "notizie.carica": await attesa(400); return notizie;
      case "gioco.avvia": {
        const passi = [["download", 0, 100, "assets/objects/3f/3f2c… (indice 1.8)"], ["java", 0, 100, "jre-legacy"], ["avvio", 0, 50, ""]];
        for (const [passo, da, a, file] of passi) {
          for (let p = da; p <= a; p += 5) { emetti("progresso", { scopo: "gioco", passo, percentuale: p, file }); await attesa(passo === "download" ? 70 : 30); }
        }
        emetti("progresso", { scopo: "gioco", passo: "avvio", percentuale: 100 });
        emetti("gioco", { stato: "in_gioco", versione: dati.versione });
        setTimeout(() => emetti("gioco", { stato: "crash", versione: dati.versione, codice: 1, motivo: "Minecraft si è chiuso con un errore (codice 1). Guarda i log per capire perché." }), 4000);
        return { avviato: true };
      }
      case "skin.stato": return { immagine: null, variante: "classic", nome: "VoltixFan" };
      case "skin.scegli": return null;
      case "voltix.stato": return { collegato: true };
      case "amici.elenco": return stato.amici;
      case "amici.cerca": return { risultati: [{ uuid: "5".repeat(32), nome: (dati.nome || "") + "Craft" }] };
      case "cosmetici.stato": return { disponibili: [{ id: "logo", nome: "Logo Voltix sul nome" }, { id: "mantello", nome: "Mantello Voltix" }], scelti: stato.cosmetici };
      case "cosmetici.imposta": Object.assign(stato.cosmetici, dati); return { ok: true, scelti: stato.cosmetici };
      case "aggiornamenti.controlla": return { disponibile: true, attuale: "2.0.1", versione: "2.0.2", data: "2026-12-20", note: "## Novità\n- Esempio di note di rilascio.\n- Seconda riga." };
      case "dev.stato": return { attivo: true, email: "developer@esempio.it", nome: "DevDiProva", uuid: "00000000000040008000000000000001", corona: true };
      case "dev.sviluppatori": return { sviluppatori: [
        { email: "developer@esempio.it", aggiuntoDa: "sistema", aggiuntoIl: Date.now() - 86400000, io: true, uuid: "00000000000040008000000000000001", nome: "DevDiProva", corona: true },
        { email: "nuovo@esempio.it", aggiuntoDa: "developer@esempio.it", aggiuntoIl: Date.now() - 3600000, io: false, uuid: null, nome: null, corona: true }], totale: 2, ultimo: false };
      case "dev.testa": return null;
      case "dev.corona": return { attivo: true, email: "developer@esempio.it", nome: "DevDiProva", uuid: "00000000000040008000000000000001", corona: !!(dati && dati.visibile) };
      case "dev.registro": return { voci: [{ azione: "creato", email: "developer@esempio.it", da: "sistema", quando: Date.now() - 86400000 }] };
      case "dev.statistiche": return { utentiRegistrati: 12, onlineAdesso: 3, versioniLauncher: [{ versione: "2.0.1", utenti: 8 }, { versione: "2.0.0", utenti: 4 }], server: { versione: "2.0.1", database: "ok" }, tempoRispostaMs: 84 };
      case "dev.notizie": return { notizie: [{ id: 1, titolo: "Benvenuto in VoltixClient!", testo: "Prova notizia.", data: Date.now(), link: null, immagine: null }] };
      case "dev.regole": return { regole: { versione: 1, server: [{ nome: "Hypixel", domini: ["hypixel.net"], bloccate: ["freelook"], motivo: "Hypixel Allowed Modifications" }] }, origine: "predefinite", aggiornatoIl: null, aggiornatoDa: null };
      case "dev.versioni": return { installata: "2.0.1", restaSu: false, dallaCache: false, versioni: [{ versione: "2.0.1", data: "2026-12-17", note: "Note 2.0.1", installata: true, precedente: false }, { versione: "2.0.0", data: "2026-12-15", note: "Note 2.0.0", installata: false, precedente: true }] };
      case "dev.diagnostica": return { log: "2026-12-17 10:00:00 [INFO] Avvio launcher 2.0.1", ultimoErroreAccesso: null, versione: "2.0.1", windows: "Windows 11" };
      case "segnala": return { file: "C:\\Users\\<utente>\\Desktop\\VoltixClient-segnalazione.zip", nome: "VoltixClient-segnalazione.zip" };
      default: return true;
    }
  }
  return { chiama };
})();
