// La logica dell'interfaccia: pagine, pulsanti, avanzamento del gioco.
// Tutto quello che tocca file, account o Internet lo fa C# (vedi ponte.js).
"use strict";

const $ = (sel, radice = document) => radice.querySelector(sel);
const $$ = (sel, radice = document) => [...radice.querySelectorAll(sel)];

// Lo stato dell'interfaccia (quello che sappiamo in questo momento)
const S = {
  versioni: [],
  impostazioni: {},
  account: { elenco: [], attivo: null, voltix: false },
  ramTotaleMb: 8192,
  consigliataMb: 2048,
  inGioco: false,
  occupato: false,
  pagina: "home",
  timerAmici: null,
  viewerSkin: null,
  ultimoTipoGioco: "voltix",
};

// Evita di inserire testo come HTML (sicurezza: i nomi arrivano da Internet).
function esc(testo) {
  return String(testo ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}

// ---------------------------------------------------------------------------
// Notifiche e conferme
// ---------------------------------------------------------------------------
function notifica(testo, tipo = "info", durata = 5000) {
  const el = document.createElement("div");
  el.className = "notifica " + tipo;
  el.innerHTML = `<span class="punto"></span><div>${esc(testo)}</div>`;
  $("#notifiche").appendChild(el);
  setTimeout(() => { el.classList.add("esce"); setTimeout(() => el.remove(), 300); }, durata);
}

function conferma(titolo, testo, testoSi) {
  return new Promise((risolvi) => {
    $("#modaleTitolo").textContent = titolo;
    $("#modaleTesto").textContent = testo;
    $("#modaleSi").textContent = testoSi || t("conferma");
    const m = $("#modale");
    m.classList.add("aperto");
    const chiudi = (r) => { m.classList.remove("aperto"); $("#modaleSi").onclick = $("#modaleNo").onclick = null; risolvi(r); };
    $("#modaleSi").onclick = () => chiudi(true);
    $("#modaleNo").onclick = () => chiudi(false);
  });
}

/** Esegue una chiamata a C# e mostra l'errore in una notifica se qualcosa va male. */
async function prova(azione, dati, { silenzioso = false } = {}) {
  try {
    return await ponte.chiama(azione, dati);
  } catch (e) {
    // Errore di accesso "generico": mostriamo anche il codice e il pulsante "Copia dettagli".
    if (e.extra && e.extra.codiceErrore) mostraErroreConCodice(e);
    else if (!silenzioso) notifica(e.message, "errore", 7000);
    throw e;
  }
}

/** Finestra con messaggio, codice errore corto e "Copia dettagli" (testo già ripulito da C#). */
function mostraErroreConCodice(e) {
  $("#erroreTesto").textContent = e.message;
  $("#erroreCodice").textContent = e.extra.codiceErrore;
  const m = $("#modaleErrore");
  m.classList.add("aperto");
  $("#erroreChiudi").onclick = () => m.classList.remove("aperto");
  $("#erroreCopia").onclick = async () => {
    try { await ponte.chiama("appunti.copia", { testo: `Codice errore: ${e.extra.codiceErrore}\n${e.extra.dettagli || ""}` }); notifica(t("err.copiato"), "successo"); }
    catch (x) { notifica(x.message, "errore"); }
  };
}

// ---------------------------------------------------------------------------
// Aggiornamenti: avviso con note, "Aggiorna" o "Più tardi" (le beta, solo per i developer, hanno l'etichetta "Versione beta")
// ---------------------------------------------------------------------------
function apriAggiornamento(d) {
  S.aggiornamento = d;
  $("#aggTitolo").textContent = t("agg.titolo", d.versione);
  $("#aggBeta").classList.toggle("nascosto", !d.beta);
  $("#aggData").textContent = t("agg.pubblicata", d.data || "—", d.attuale || S.versioneApp);
  $("#aggNote").textContent = (d.note || "").trim() || t("agg.senzaNote");
  $("#aggAvanzamento").classList.add("nascosto");
  $("#aggInstalla").disabled = false;
  $("#aggDopo").disabled = false;
  $("#modaleAggiornamento").classList.add("aperto");
}

async function installaAggiornamento() {
  $("#aggInstalla").disabled = true;
  $("#aggAvanzamento").classList.remove("nascosto");
  $("#aggStato").textContent = t("agg.scarico", 0);
  try { await prova("aggiornamenti.installa"); }
  catch { $("#aggInstalla").disabled = false; $("#aggAvanzamento").classList.add("nascosto"); }
}

function avanzamentoAggiornamento(d) {
  if ($("#modaleAggiornamento").classList.contains("aperto")) $("#aggAvanzamento").classList.remove("nascosto");
  const testi = { download: t("agg.scarico", Math.round(d.percentuale || 0)), verificato: t("agg.verificato"), attesaGioco: t("agg.attesaGioco"), installo: t("agg.installo") };
  const testo = testi[d.passo] || "";
  $("#aggStato").textContent = testo;
  $("#aggBarra").style.width = (d.passo === "download" ? (d.percentuale || 0) : 100) + "%";
  $("#testoAggiornamento").textContent = testo;
  if (d.passo === "attesaGioco") { $("#aggDopo").disabled = true; notifica(testo, "info", 10000); }
}

// ---------------------------------------------------------------------------
// Navigazione tra le pagine
// ---------------------------------------------------------------------------
function vaiA(pagina) {
  if (!$("#pagina-" + pagina)) pagina = "home";
  S.pagina = pagina;
  $$(".voce-menu").forEach((b) => b.classList.toggle("attiva", b.dataset.pagina === pagina));
  $$(".pagina").forEach((p) => p.classList.toggle("visibile", p.id === "pagina-" + pagina));
  $("#contenuto").scrollTop = 0;

  clearInterval(S.timerAmici);
  if (pagina === "amici") { caricaAmici(); S.timerAmici = setInterval(caricaAmici, 60000); }
  if (pagina === "cosmetici") caricaCosmetici();
  if (pagina === "skin") caricaSkin();
  if (pagina === "versioni") caricaVersioni();
  if (pagina === "mod") caricaMod();
  if (pagina === "account") mostraAccount();
  if (pagina === "developer") caricaDeveloper();
  if (pagina !== "skin" && S.viewerSkin) { S.viewerSkin.dispose(); S.viewerSkin = null; }
}

// ---------------------------------------------------------------------------
// Finestra
// ---------------------------------------------------------------------------
function preparaFinestra(regioneNonClient) {
  $("#btnMinimizza").onclick = () => ponte.chiama("finestra.minimizza");
  $("#btnMassimizza").onclick = () => ponte.chiama("finestra.massimizza");
  $("#btnChiudi").onclick = () => ponte.chiama("finestra.chiudi");
  if (!regioneNonClient) {
    // Piano B: se WebView2 non gestisce "app-region", chiediamo a C# di spostare la finestra.
    $("#barraTitolo").addEventListener("mousedown", (e) => {
      if (e.button === 0 && !e.target.closest("button")) ponte.chiama("finestra.trascina");
    });
    $("#barraTitolo").addEventListener("dblclick", (e) => { if (!e.target.closest("button")) ponte.chiama("finestra.massimizza"); });
  }
  ponte.su("finestra", (d) => {
    $("#btnMassimizza").innerHTML = icona(d.massimizzata ? "ripristina" : "massimizza");
    $("#btnMassimizza").title = t(d.massimizzata ? "ripristinaFinestra" : "massimizza");
  });
}

// ---------------------------------------------------------------------------
// Account (barra laterale, Home, pagina Account)
// ---------------------------------------------------------------------------
function uuidCorto(uuid) { return uuid ? uuid.replace(/-/g, "").slice(0, 8) + "…" : ""; }

function mostraAccount() {
  const a = S.account.attivo;
  // Barra laterale
  $("#nomeLaterale").textContent = a ? (a.nome || a.gamertag) : t("acc.nessuno");
  $("#uuidLaterale").textContent = a ? uuidCorto(a.uuid) : t("acc.tocca");
  $("#pallinoLaterale").classList.toggle("online", !!a);
  disegnaTesta($("#testaLaterale"), a && a.skin);

  // Home
  const home = $("#accountHome");
  if (a) {
    home.innerHTML = `
      <div class="account-attivo">
        <canvas class="testa testa-grande" width="8" height="8"></canvas>
        <div style="min-width:0">
          <div class="nome">${esc(a.nome || a.gamertag)}</div>
          <div class="uuid mono">${esc((a.uuid || "").replace(/-/g, ""))}</div>
          <span class="badge"><i data-icona="scudo"></i>Microsoft / Xbox Live</span>
        </div>
      </div>`;
    disegnaTesta($("canvas", home), a.skin);
  } else {
    home.innerHTML = `
      <div class="account-attivo">
        <canvas class="testa testa-grande" width="8" height="8"></canvas>
        <div>
          <div class="nome">${esc(t("acc.nessuno"))}</div>
          <div class="muto piccolo" style="margin:4px 0 10px">${esc(t("acc.serve"))}</div>
          <button class="pulsante primario piccolo" data-vai="account">${esc(t("acc.aggiungiBreve"))}</button>
        </div>
      </div>`;
    disegnaTesta($("canvas", home), null);
  }
  applicaIcone(home);

  // Pagina Account
  const el = $("#elencoAccount");
  if (!S.account.elenco.length) {
    el.innerHTML = vuoto("account", t("acc.vuotoTitolo"), t("acc.vuotoTesto"));
    return;
  }
  el.innerHTML = S.account.elenco.map((x) => `
    <div class="elemento" data-id="${esc(x.id)}">
      <canvas class="testa testa-media" width="8" height="8"></canvas>
      <div class="testi">
        <div class="titolo">${esc(x.nome || x.gamertag || t("acc.senzaNome"))} ${x.attivo ? `<span class="badge verde" style="margin-left:6px">${esc(t("acc.inUso"))}</span>` : ""}</div>
        <div class="descrizione">${x.nome ? `<span class="mono">${esc(uuidCorto(x.uuid))}</span>` : esc(t("acc.soloGamertag"))}${x.gamertag ? " · Xbox: " + esc(x.gamertag) : ""}</div>
      </div>
      <div class="azioni">
        ${x.attivo ? "" : `<button class="pulsante piccolo" data-usa>${esc(t("acc.usa"))}</button>`}
        <button class="pulsante piccolo pericolo" data-esci><i data-icona="esci"></i>${esc(t("acc.esci"))}</button>
      </div>
    </div>`).join("");
  $$(".elemento", el).forEach((riga, i) => disegnaTesta($("canvas", riga), S.account.elenco[i].skin));
  applicaIcone(el);
}

async function aggiungiAccount() {
  const b = $("#aggiungiAccount");
  b.disabled = true;
  notifica(t("acc.browser"), "info", 8000);
  try {
    S.account = await prova("account.aggiungi");
    mostraAccount();
    notifica(t("acc.aggiunto"), "successo");
  } catch { /* già mostrato */ } finally { b.disabled = false; }
}

async function azioneAccount(e) {
  const riga = e.target.closest(".elemento");
  if (!riga) return;
  const id = riga.dataset.id;
  if (e.target.closest("[data-usa]")) {
    try { S.account = await prova("account.usa", { id }); mostraAccount(); notifica(t("acc.cambiato"), "successo"); } catch { }
  } else if (e.target.closest("[data-esci]")) {
    if (!(await conferma(t("acc.esciTitolo"), t("acc.esciTesto"), t("acc.esci")))) return;
    try { S.account = await prova("account.esci", { id }); mostraAccount(); } catch { }
  }
}

// ---------------------------------------------------------------------------
// HOME: versione, edizione, memoria, GIOCA
// ---------------------------------------------------------------------------
function versioneScelta() {
  return S.versioni.find((v) => v.id === S.impostazioni.versioneScelta) || S.versioni[0];
}

function nomeEdizione(tipo) { return tipo === "voltix" ? "Voltix Edition" : "Vanilla"; }

function mostraScelta() {
  const v = versioneScelta();
  if (!v) return;
  $("#valoreVersione").textContent = v.minecraft;
  $$("#sceltaEdizione button").forEach((b) => {
    b.classList.toggle("attivo", b.dataset.tipo === v.tipo);
    b.disabled = !S.versioni.some((x) => x.minecraft === v.minecraft && x.tipo === b.dataset.tipo);
  });
  $("#sottorigaGioca").textContent = S.inGioco ? t("home.inGiocoSotto") : `${v.minecraft} · ${nomeEdizione(v.tipo)}`;
  // tendina delle versioni Minecraft (una voce per numero di versione)
  const numeri = [...new Set(S.versioni.map((x) => x.minecraft))];
  $("#tendinaVersioni").innerHTML = numeri.map((n) => `
    <button data-minecraft="${esc(n)}" class="${n === v.minecraft ? "scelta" : ""}">
      ${icona("versioni")}<span>Minecraft ${esc(n)}</span>${n === v.minecraft ? `<span class="spunta">${icona("spunta")}</span>` : ""}
    </button>`).join("");
}

async function scegliVersione(minecraft, tipo) {
  const v = S.versioni.find((x) => x.minecraft === minecraft && x.tipo === tipo)
         || S.versioni.find((x) => x.minecraft === minecraft);
  if (!v) return;
  S.impostazioni.versioneScelta = v.id;
  mostraScelta();
  try { S.impostazioni = await ponte.chiama("impostazioni.salva", { versioneScelta: v.id }); } catch { }
}

function testoMemoria(mb) {
  const gb = mb / 1024;
  return (Number.isInteger(gb) ? gb : gb.toFixed(1)) + " GB";
}

function mostraMemoria() {
  const mb = S.impostazioni.memoriaMb;
  const massimo = Math.max(2048, Math.min(16384, Math.floor((S.ramTotaleMb * 0.75) / 512) * 512));
  for (const id of ["#memoriaHome", "#memoriaImp"]) { $(id).max = massimo; $(id).value = mb; }
  $("#valoreMemoriaHome").textContent = testoMemoria(mb);
  $("#valoreMemoriaImp").textContent = testoMemoria(mb);
  $("#testoConsigliata").textContent = testoMemoria(S.consigliataMb) + " · " + t("home.ramPc", testoMemoria(S.ramTotaleMb));
  $("#badgeConsigliata").textContent = testoMemoria(S.consigliataMb);
  $("#descrMemoria").textContent = t("imp.memoriaDescr", testoMemoria(S.consigliataMb), testoMemoria(S.ramTotaleMb));
  const profilo = mb < S.consigliataMb ? "leggero" : mb > S.consigliataMb ? "potente" : "bilanciato";
  $("#badgePrestazioni").textContent = t("prof." + profilo).toUpperCase();
  // riempimento colorato del cursore
  for (const id of ["#memoriaHome", "#memoriaImp"]) {
    const el = $(id);
    const p = ((mb - el.min) / (el.max - el.min)) * 100;
    el.style.background = `linear-gradient(90deg, #38bdf8 0%, #3b82f6 ${p}%, rgba(255,255,255,.1) ${p}%)`;
  }
}

let timerSalvaMemoria = null;
function cambiaMemoria(e) {
  S.impostazioni.memoriaMb = Number(e.target.value);
  mostraMemoria();
  clearTimeout(timerSalvaMemoria);
  timerSalvaMemoria = setTimeout(() => ponte.chiama("impostazioni.salva", { memoriaMb: S.impostazioni.memoriaMb }), 300);
}

function mostraGioca() {
  const b = $("#pulsanteGioca");
  b.disabled = S.inGioco || S.occupato;
  $("#testoGioca").textContent = S.inGioco ? t("home.inGioco") : S.occupato ? t("home.preparo") : t("home.gioca");
  $("#cerchioGioca").classList.toggle("gira", S.occupato);
  $("#cerchioGioca").innerHTML = icona(S.occupato ? "carica_giro" : "gioca");
  mostraScelta();
}

function mostraErrore(motivo) {
  $("#rigaErrore").classList.toggle("nascosto", !motivo);
  $("#motivoErrore").textContent = motivo || "";
  $("#motivoErrore").title = motivo || "";
}

const ORDINE_PASSI = ["prepara", "download", "java", "avvio"];
function mostraAvanzamento(d) {
  if (d.scopo !== "gioco" && d.scopo !== "ripara") {
    if (d.scopo === "aggiornamento") avanzamentoAggiornamento(d);
    return;
  }
  $("#avanzamento").classList.remove("nascosto");
  const indice = ORDINE_PASSI.indexOf(d.passo);
  $$(".passo").forEach((p) => {
    const i = ORDINE_PASSI.indexOf(p.dataset.passo);
    p.classList.toggle("fatto", i < indice);
    p.classList.toggle("attivo", i === indice);
  });
  const perc = d.passo === "prepara" ? 0 : d.percentuale;
  $("#barraAvanzamento").style.width = perc + "%";
  $("#percAvanzamento").textContent = Math.round(perc) + "%";
  const testi = { prepara: t("passo.prepara"), java: t("passo.javaTesto"), avvio: t("passo.avvioTesto") };
  $("#fileAvanzamento").textContent = d.file || testi[d.passo] || d.testo || "";
}

async function gioca() {
  if (S.inGioco || S.occupato) return;
  const v = versioneScelta();
  if (!S.account.attivo) {
    notifica(t("acc.serve"), "errore");
    vaiA("account");
    return;
  }
  S.occupato = true;
  S.ultimoTipoGioco = v.tipo;
  mostraErrore(null);
  mostraGioca();
  mostraAvanzamento({ scopo: "gioco", passo: "prepara", percentuale: 0 });
  try {
    await ponte.chiama("gioco.avvia", { versione: v.id });
  } catch (e) {
    mostraErrore(e.message);
    $("#avanzamento").classList.add("nascosto");
  } finally {
    S.occupato = false;
    mostraGioca();
  }
}

function statoGioco(d) {
  if (d.stato === "in_gioco") {
    S.inGioco = true;
    setTimeout(() => $("#avanzamento").classList.add("nascosto"), 1500);
  } else {
    S.inGioco = false;
    if (d.stato === "crash") mostraErrore(d.motivo);
    caricaVersioniSilenzioso();
  }
  mostraGioca();
}

async function azioneMenuGioca(azione) {
  const v = versioneScelta();
  $("#tendinaGioca").classList.remove("aperta");
  if (azione === "cartella") prova("gioco.apriCartella", { versione: v.id }).catch(() => {});
  if (azione === "log") prova("gioco.apriLog", { tipo: v.tipo }).catch(() => {});
  if (azione === "ripara") ripara(v.id);
}

// ---------------------------------------------------------------------------
// Notizie
// ---------------------------------------------------------------------------
const MESI = { it: ["GEN", "FEB", "MAR", "APR", "MAG", "GIU", "LUG", "AGO", "SET", "OTT", "NOV", "DIC"], en: ["JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"] };
function dataBreve(iso) {
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso || "");
  if (!m) return esc(iso || "");
  return `${Number(m[3])} ${MESI[lingua()][Number(m[2]) - 1]} ${m[1]}`;
}

async function caricaNotizie() {
  const g = $("#grigliaNotizie");
  g.innerHTML = [0, 1, 2].map(() => `<div class="notizia"><div class="immagine scheletro"></div><div class="corpo"><div class="scheletro" style="height:12px;width:40%"></div><div class="scheletro" style="height:16px;width:80%"></div><div class="scheletro" style="height:28px"></div></div></div>`).join("");
  try {
    const notizie = await ponte.chiama("notizie.carica");
    if (!notizie || !notizie.length) throw new Error();
    g.innerHTML = notizie.map((n, i) => `
      <div class="notizia" data-i="${i}">
        <div class="immagine" ${n.immagine ? `style="background-image:url('${esc(n.immagine)}')"` : ""}>
          ${n.immagine ? "" : `<div class="stellina">${icona("stella")}</div>`}
          <span class="chip">${esc((n.tipo || "News").toUpperCase())}</span>
        </div>
        <div class="corpo">
          <div class="data">${dataBreve(n.data)}</div>
          <div class="titolo">${esc(n.titolo)}</div>
          <div class="testo">${esc(n.testo)}</div>
          <div class="leggi">${esc(t("notizie.leggi"))} ${icona("destra")}</div>
        </div>
      </div>`).join("");
    $$(".notizia", g).forEach((el) => { el.onclick = () => ponte.chiama("link.apri", { url: notizie[el.dataset.i].link }); });
  } catch {
    g.innerHTML = `<div style="grid-column:1/-1">${vuoto("nuvola_off", t("notizie.erroreTitolo"), t("notizie.erroreTesto"))}</div>`;
  }
}

// ---------------------------------------------------------------------------
// "Vuoto": riquadro amichevole quando non c'è niente da mostrare
// ---------------------------------------------------------------------------
function vuoto(nomeIcona, titolo, testo, pulsante) {
  return `<div class="vuoto">
    <div class="icona-grande">${icona(nomeIcona)}</div>
    <h4>${esc(titolo)}</h4>
    <p>${esc(testo)}</p>
    ${pulsante || ""}
  </div>`;
}

function vuotoVoltix(e) {
  if (!S.account.attivo || (e && e.codice === "serve_account")) {
    return vuoto("account", t("voltix.serveAccountTitolo"), t("voltix.serveAccountTesto"), `<button class="pulsante primario" data-vai="account">${esc(t("acc.aggiungiBreve"))}</button>`);
  }
  if (e && e.codice === "non_collegato") {
    return vuoto("nuvola_off", t("voltix.nonCollegatoTitolo"), t("voltix.nonCollegatoTesto"), `<button class="pulsante" data-collega>${icona("aggiorna")}${esc(t("riprova"))}</button>`);
  }
  return vuoto("nuvola_off", t("voltix.giuTitolo"), (e && e.message) || t("voltix.giuTesto"), `<button class="pulsante" data-collega>${icona("aggiorna")}${esc(t("riprova"))}</button>`);
}

async function ricollegaVoltix(dopo) {
  try {
    const r = await ponte.chiama("voltix.collega");
    if (!r || !r.collegato) notifica(t("voltix.giuTesto"), "errore");
  } catch { }
  dopo();
}

// ---------------------------------------------------------------------------
// AMICI
// ---------------------------------------------------------------------------
function quando(ms) {
  if (!ms) return "";
  const min = Math.round((Date.now() - ms) / 60000);
  if (min < 2) return t("tempo.adesso");
  if (min < 60) return t("tempo.minuti", min);
  const ore = Math.round(min / 60);
  if (ore < 24) return ore === 1 ? t("tempo.unOra") : t("tempo.ore", ore);
  const giorni = Math.round(ore / 24);
  return giorni === 1 ? t("tempo.ieri") : t("tempo.giorni", giorni);
}

function rigaGiocatore(p, dx, sotto, pallino) {
  return `<div class="elemento" data-uuid="${esc(p.uuid)}" data-nome="${esc(p.nome)}">
    <div class="avatar-lettera">${esc((p.nome || "?")[0].toUpperCase())}</div>
    <div class="testi"><div class="titolo">${esc(p.nome)}</div><div class="descrizione">${sotto}</div></div>
    ${pallino === undefined ? "" : `<span class="pallino ${pallino ? "online" : ""}"></span>`}
    <div class="azioni">${dx}</div>
  </div>`;
}

async function caricaAmici() {
  const c = $("#contenutoAmici");
  if (!S.account.attivo) { c.innerHTML = `<div class="vetro scheda">${vuotoVoltix()}</div>`; return; }
  let d;
  try { d = await ponte.chiama("amici.elenco"); }
  catch (e) { c.innerHTML = `<div class="vetro scheda">${vuotoVoltix(e)}</div>`; return; }
  if (S.pagina !== "amici") return;
  const amici = (d.amici || []).sort((a, b) => (b.online - a.online) || a.nome.localeCompare(b.nome));
  const ricevute = d.ricevute || [], inviate = d.inviate || [];
  $("#contatoreAmici").textContent = ricevute.length;
  $("#contatoreAmici").classList.toggle("visibile", ricevute.length > 0);
  const valoreCerca = $("#campoCerca") ? $("#campoCerca").value : "";
  c.innerHTML = `
    <div class="griglia-pagina">
      <div class="vetro scheda">
        <div class="titolo-sezione etichetta">${esc(t("amici.tuoi"))} · ${amici.filter((a) => a.online).length} ${esc(t("amici.online"))}</div>
        <div class="elenco">${amici.length ? amici.map((a) => rigaGiocatore(a,
          `<button class="pulsante piccolo pericolo" data-rimuovi>${esc(t("amici.rimuovi"))}</button>`,
          a.online ? esc(t("amici.inLinea")) : esc(t("amici.visto", quando(a.ultimaPresenza))), a.online)).join("")
          : vuoto("amici", t("amici.vuotoTitolo"), t("amici.vuotoTesto"))}</div>
      </div>
      <div style="display:flex;flex-direction:column;gap:18px">
        <div class="vetro scheda">
          <div class="titolo-sezione etichetta">${esc(t("amici.aggiungi"))}</div>
          <div class="cerca">
            <input class="campo" id="campoCerca" maxlength="16" placeholder="${esc(t("amici.cercaSegnaposto"))}" value="${esc(valoreCerca)}">
            <button class="pulsante" id="pulsanteCerca">${icona("cerca")}</button>
          </div>
          <div class="elenco" id="risultatiCerca"></div>
        </div>
        <div class="vetro scheda">
          <div class="titolo-sezione etichetta">${esc(t("amici.ricevute"))}</div>
          <div class="elenco">${ricevute.length ? ricevute.map((r) => rigaGiocatore(r,
            `<button class="pulsante piccolo primario" data-accetta>${esc(t("amici.accetta"))}</button><button class="pulsante piccolo" data-rifiuta>${esc(t("amici.rifiuta"))}</button>`,
            esc(quando(r.data)))).join("") : `<div class="muto piccolo">${esc(t("amici.nessunaRichiesta"))}</div>`}</div>
          ${inviate.length ? `<div class="titolo-sezione etichetta" style="margin-top:16px">${esc(t("amici.inviate"))}</div>
          <div class="elenco">${inviate.map((r) => rigaGiocatore(r, `<button class="pulsante piccolo" data-rimuovi>${esc(t("annulla"))}</button>`, esc(quando(r.data)))).join("")}</div>` : ""}
        </div>
      </div>
    </div>`;
  $("#pulsanteCerca").onclick = cercaAmici;
  $("#campoCerca").onkeydown = (e) => { if (e.key === "Enter") cercaAmici(); };
}

async function cercaAmici() {
  const nome = $("#campoCerca").value.trim();
  const r = $("#risultatiCerca");
  if (nome.length < 2) { r.innerHTML = `<div class="muto piccolo">${esc(t("amici.minimo"))}</div>`; return; }
  try {
    const d = await prova("amici.cerca", { nome });
    const lista = d.risultati || [];
    r.innerHTML = lista.length
      ? lista.map((p) => rigaGiocatore(p, `<button class="pulsante piccolo primario" data-richiedi>${icona("piu")}${esc(t("amici.invia"))}</button>`, esc(t("amici.usaVoltix")))).join("")
      : `<div class="muto piccolo">${esc(t("amici.nessuno"))}</div>`;
  } catch { }
}

async function azioneAmici(e) {
  if (e.target.closest("[data-collega]")) { ricollegaVoltix(caricaAmici); return; }
  const riga = e.target.closest(".elemento");
  if (!riga) return;
  const uuid = riga.dataset.uuid, nome = riga.dataset.nome;
  try {
    if (e.target.closest("[data-richiedi]")) {
      const r = await prova("amici.richiesta", { nome });
      notifica(r.stato === "amici" ? t("amici.oraAmici", nome) : t("amici.inviata", nome), "successo");
    } else if (e.target.closest("[data-accetta]")) await prova("amici.accetta", { uuid });
    else if (e.target.closest("[data-rifiuta]")) await prova("amici.rifiuta", { uuid });
    else if (e.target.closest("[data-rimuovi]")) {
      if (!(await conferma(t("amici.rimuoviTitolo"), t("amici.rimuoviTesto", nome), t("amici.rimuovi")))) return;
      await prova("amici.rimuovi", { uuid });
    } else return;
    caricaAmici();
  } catch { }
}

// ---------------------------------------------------------------------------
// COSMETICI
// ---------------------------------------------------------------------------
async function caricaCosmetici() {
  const c = $("#contenutoCosmetici");
  if (!S.account.attivo) { c.innerHTML = `<div class="vetro scheda">${vuotoVoltix()}</div>`; return; }
  let d;
  try { d = await ponte.chiama("cosmetici.stato"); }
  catch (e) { c.innerHTML = `<div class="vetro scheda">${vuotoVoltix(e)}</div>`; return; }
  const scelti = d.scelti || {};
  c.innerHTML = `
    <div class="griglia-2">
      <div class="vetro scheda">
        <div class="riga-impostazione">
          <div class="riga" style="gap:14px">
            <img src="img/logo.png" alt="" style="width:40px;height:40px">
            <div class="testi"><div class="titolo">${esc(t("cosm.logo"))}</div><div class="descrizione">${esc(t("cosm.logoDescr"))}</div></div>
          </div>
          <label class="interruttore"><input type="checkbox" data-cosmetico="logo" ${scelti.logo ? "checked" : ""}><span></span></label>
        </div>
        <div class="riga-impostazione">
          <div class="testi"><div class="titolo">${esc(t("cosm.mantello"))}</div><div class="descrizione">${esc(t("cosm.mantelloDescr"))}</div></div>
          <label class="interruttore"><input type="checkbox" data-cosmetico="mantello" ${scelti.mantello ? "checked" : ""}><span></span></label>
        </div>
      </div>
      <div class="vetro scheda riga" style="gap:20px">
        <div class="mantello"><canvas id="canvasMantello" width="10" height="16"></canvas></div>
        <div class="testi"><div class="etichetta">${esc(t("cosm.anteprima"))}</div><p class="muto">${esc(t("cosm.anteprimaTesto"))}</p></div>
      </div>
    </div>`;
  // Anteprima: prima il file dentro il launcher, se manca quello del server.
  disegnaMantello($("#canvasMantello"), "img/mantello.png", () =>
    disegnaMantello($("#canvasMantello"), "https://voltix.cossazechegheze.com/v1/cosmetici/mantello.png"));
}

async function cambiaCosmetico(e) {
  const input = e.target.closest("[data-cosmetico]");
  if (!input) return;
  try {
    await prova("cosmetici.imposta", { [input.dataset.cosmetico]: input.checked });
    notifica(t("salvato"), "successo", 2500);
  } catch { input.checked = !input.checked; }
}

// ---------------------------------------------------------------------------
// SKIN
// ---------------------------------------------------------------------------
let skinMostrata = { immagine: null, variante: "classic" };
function creaViewer(immagine, variante) {
  const area = $("#areaSkin");
  if (!area || typeof skinview3d === "undefined") return;
  if (S.viewerSkin) S.viewerSkin.dispose();
  const canvas = document.createElement("canvas");
  area.querySelector("canvas")?.remove();
  area.prepend(canvas);
  try {
    S.viewerSkin = new skinview3d.SkinViewer({ canvas, width: 300, height: 400, skin: immagine || skinDiBase(), model: variante === "slim" ? "slim" : "default" });
    S.viewerSkin.background = null;
    S.viewerSkin.zoom = 0.85;
    S.viewerSkin.autoRotate = true;
    S.viewerSkin.autoRotateSpeed = 0.6;
    S.viewerSkin.animation = new skinview3d.WalkingAnimation();
    S.viewerSkin.animation.speed = 0.6;
  } catch (e) { console.warn(e); }
}

async function caricaSkin() {
  const c = $("#contenutoSkin");
  if (!S.account.attivo) { c.innerHTML = `<div class="vetro scheda">${vuoto("skin", t("skin.serveTitolo"), t("skin.serveTesto"), `<button class="pulsante primario" data-vai="account">${esc(t("acc.aggiungiBreve"))}</button>`)}</div>`; return; }
  c.innerHTML = `
    <div class="griglia-pagina">
      <div class="vetro scheda">
        <div class="anteprima-skin" id="areaSkin"><span class="nota">${esc(t("skin.trascina"))}</span></div>
      </div>
      <div style="display:flex;flex-direction:column;gap:18px">
        <div class="vetro scheda">
          <div class="riga" style="gap:14px;margin-bottom:16px">
            <canvas class="testa testa-grande" id="testaSkin" width="8" height="8"></canvas>
            <div><div class="etichetta">${esc(t("skin.attuale"))}</div><div style="font-weight:700;font-size:16px" id="nomeSkin">${esc(S.account.attivo.nome || "")}</div><div class="muto piccolo" id="modelloSkin"></div></div>
          </div>
          <div class="titolo-sezione etichetta">${esc(t("skin.modello"))}</div>
          <div class="segmentato scelta-due" id="variante" style="margin-bottom:16px">
            <button data-valore="classic">Classic</button><button data-valore="slim">Slim</button>
          </div>
          <div class="muto piccolo" id="fileScelto" style="margin-bottom:12px">${esc(t("skin.regola"))}</div>
          <div class="riga">
            <button class="pulsante" id="scegliSkin">${icona("cartella")}${esc(t("skin.scegli"))}</button>
            <button class="pulsante primario" id="caricaSkin" disabled>${icona("carica")}${esc(t("skin.cambia"))}</button>
          </div>
        </div>
        <div class="vetro scheda riga tra">
          <div class="testi"><div style="font-weight:600">${esc(t("skin.ripristina"))}</div><div class="muto piccolo">${esc(t("skin.ripristinaDescr"))}</div></div>
          <button class="pulsante pericolo" id="ripristinaSkin">${icona("annulla")}${esc(t("skin.ripristinaBreve"))}</button>
        </div>
      </div>
    </div>`;
  const impostaVariante = (v) => { skinMostrata.variante = v; $$("#variante button").forEach((b) => b.classList.toggle("attivo", b.dataset.valore === v)); if (S.viewerSkin) S.viewerSkin.loadSkin(skinMostrata.immagine || skinDiBase(), { model: v === "slim" ? "slim" : "default" }); };
  $$("#variante button").forEach((b) => (b.onclick = () => impostaVariante(b.dataset.valore)));
  $("#scegliSkin").onclick = async () => {
    try {
      const r = await prova("skin.scegli");
      if (!r) return;
      skinMostrata.immagine = r.immagine;
      $("#fileScelto").textContent = t("skin.pronta", r.nomeFile);
      $("#caricaSkin").disabled = false;
      creaViewer(r.immagine, skinMostrata.variante);
      disegnaTesta($("#testaSkin"), r.immagine);
    } catch { }
  };
  $("#caricaSkin").onclick = async () => {
    $("#caricaSkin").disabled = true;
    try { const r = await prova("skin.carica", { variante: skinMostrata.variante }); mostraSkin(r); notifica(t("skin.cambiata"), "successo"); aggiornaAccount(); }
    catch { $("#caricaSkin").disabled = false; }
  };
  $("#ripristinaSkin").onclick = async () => {
    if (!(await conferma(t("skin.ripristina"), t("skin.ripristinaConferma"), t("skin.ripristinaBreve")))) return;
    try { const r = await prova("skin.ripristina"); mostraSkin(r); aggiornaAccount(); } catch { }
  };
  impostaVariante("classic");
  creaViewer(null, "classic");
  disegnaTesta($("#testaSkin"), S.account.attivo.skin);
  try { mostraSkin(await ponte.chiama("skin.stato")); } catch (e) { $("#modelloSkin").textContent = e.message; }
}

function mostraSkin(r) {
  if (!r || !$("#areaSkin")) return;
  skinMostrata = { immagine: r.immagine, variante: r.variante || "classic" };
  $$("#variante button").forEach((b) => b.classList.toggle("attivo", b.dataset.valore === skinMostrata.variante));
  $("#modelloSkin").textContent = t("skin.modelloAttuale", skinMostrata.variante === "slim" ? "Slim" : "Classic");
  creaViewer(r.immagine, skinMostrata.variante);
  disegnaTesta($("#testaSkin"), r.immagine);
}

// ---------------------------------------------------------------------------
// VERSIONI
// ---------------------------------------------------------------------------
function mostraVersioni() {
  $("#elencoVersioni").innerHTML = S.versioni.map((v) => `
    <div class="elemento" data-id="${esc(v.id)}">
      <div class="avatar-lettera" style="background:${v.tipo === "voltix" ? "linear-gradient(135deg,#38bdf8,#3b82f6)" : "linear-gradient(135deg,#334155,#1e293b)"}">${icona(v.tipo === "voltix" ? "fulmine" : "versioni")}</div>
      <div class="testi"><div class="titolo">${esc(v.nome)}</div><div class="descrizione">Minecraft ${esc(v.minecraft)} · ${esc(nomeEdizione(v.tipo))}</div></div>
      <span class="badge ${v.installata ? "verde" : ""}">${esc(v.installata ? t("ver.installata") : t("ver.nonInstallata"))}</span>
      <div class="azioni">
        <button class="pulsante piccolo" data-ripara>${icona("ripara")}${esc(t("ver.ripara"))}</button>
        <button class="pulsante piccolo primario" data-scegli>${esc(t("ver.scegli"))}</button>
      </div>
    </div>`).join("");
}
async function caricaVersioni() { try { S.versioni = await ponte.chiama("versioni.elenco"); } catch { } mostraVersioni(); }
async function caricaVersioniSilenzioso() { try { S.versioni = await ponte.chiama("versioni.elenco"); if (S.pagina === "versioni") mostraVersioni(); } catch { } }

async function ripara(id) {
  if (S.occupato || S.inGioco) { notifica(t("ver.attendi"), "errore"); return; }
  S.occupato = true; mostraGioca();
  notifica(t("ver.riparo"), "info");
  mostraAvanzamento({ scopo: "ripara", passo: "prepara", percentuale: 0 });
  try {
    S.versioni = await prova("versioni.ripara", { versione: id });
    notifica(t("ver.riparata"), "successo");
    if (S.pagina === "versioni") mostraVersioni();
  } catch { } finally {
    S.occupato = false; mostraGioca();
    $("#avanzamento").classList.add("nascosto");
  }
}

function azioneVersioni(e) {
  const riga = e.target.closest(".elemento");
  if (!riga) return;
  if (e.target.closest("[data-ripara]")) ripara(riga.dataset.id);
  if (e.target.closest("[data-scegli]")) {
    const v = S.versioni.find((x) => x.id === riga.dataset.id);
    scegliVersione(v.minecraft, v.tipo);
    vaiA("home");
  }
}

// ---------------------------------------------------------------------------
// MOD
// ---------------------------------------------------------------------------
const CATEGORIE = [["HUD", "mod.hud"], ["VISUALI", "mod.visuali"], ["UTILITA", "mod.utilita"]];
async function caricaMod() {
  const c = $("#contenutoMod");
  let mod;
  try { mod = await ponte.chiama("mod.elenco"); } catch (e) { c.innerHTML = `<div class="vetro scheda">${vuoto("mod", t("mod.erroreTitolo"), e.message)}</div>`; return; }
  if (!mod.length) { c.innerHTML = `<div class="vetro scheda">${vuoto("mod", t("mod.erroreTitolo"), t("mod.vuoto"))}</div>`; return; }
  const altre = [...new Set(mod.map((m) => m.categoria))].filter((x) => !CATEGORIE.some(([k]) => k === x)).map((k) => [k, null]);
  c.innerHTML = [...CATEGORIE, ...altre].map(([cat, chiave]) => {
    const lista = mod.filter((m) => m.categoria === cat);
    if (!lista.length) return "";
    return `<div class="vetro scheda categoria-mod">
      <div class="titolo-sezione"><span class="etichetta">${esc(chiave ? t(chiave) : cat)}</span><span class="badge">${lista.filter((m) => m.attivo).length}/${lista.length}</span></div>
      <div class="griglia-mod">${lista.map((m) => `
        <div class="elemento">
          <div class="testi"><div class="titolo">${esc(m.nome)}</div><div class="descrizione">${esc(m.descrizione)}</div></div>
          <label class="interruttore"><input type="checkbox" data-mod="${esc(m.id)}" ${m.attivo ? "checked" : ""}><span></span></label>
        </div>`).join("")}</div>
    </div>`;
  }).join("");
}

async function cambiaMod(e) {
  const input = e.target.closest("[data-mod]");
  if (!input) return;
  try {
    await prova("mod.imposta", { id: input.dataset.mod, attivo: input.checked });
    const sezione = input.closest(".categoria-mod");
    const tutti = $$("[data-mod]", sezione);
    $(".badge", sezione).textContent = `${tutti.filter((x) => x.checked).length}/${tutti.length}`;
  } catch { input.checked = !input.checked; }
}

// ---------------------------------------------------------------------------
// IMPOSTAZIONI
// ---------------------------------------------------------------------------
function mostraImpostazioni() {
  const i = S.impostazioni;
  $("#javaAutomatico").checked = i.javaAutomatico;
  $("#scegliJava").classList.toggle("nascosto", i.javaAutomatico);
  $("#descrJava").textContent = i.javaAutomatico ? t("imp.javaDescr") : (i.percorsoJava || t("imp.javaNessuno"));
  $("#larghezza").value = i.larghezza;
  $("#altezza").value = i.altezza;
  $("#schermoIntero").checked = i.schermoIntero;
  $("#funzioniOnline").checked = i.funzioniOnline !== false;
  $$("#dopoAvvio button").forEach((b) => b.classList.toggle("attivo", b.dataset.valore === i.dopoAvvio));
  $$("#lingua button").forEach((b) => b.classList.toggle("attivo", b.dataset.valore === i.lingua));
  $("#cartellaDati").textContent = i.cartellaDati || "";
  $("#cartellaDati").title = i.cartellaDati || "";
  mostraMemoria();
}

async function salva(parziale) {
  try { S.impostazioni = await prova("impostazioni.salva", parziale); mostraImpostazioni(); } catch { }
}

function preparaImpostazioni() {
  $("#javaAutomatico").onchange = (e) => salva({ javaAutomatico: e.target.checked });
  $("#scegliJava").onclick = async () => { try { const r = await prova("impostazioni.scegliJava"); if (r) { S.impostazioni = r; mostraImpostazioni(); } } catch { } };
  $("#larghezza").onchange = (e) => salva({ larghezza: Number(e.target.value) || 1280 });
  $("#altezza").onchange = (e) => salva({ altezza: Number(e.target.value) || 720 });
  $("#schermoIntero").onchange = (e) => salva({ schermoIntero: e.target.checked });
  $("#funzioniOnline").onchange = (e) => salva({ funzioniOnline: e.target.checked });
  $$("#dopoAvvio button").forEach((b) => (b.onclick = () => salva({ dopoAvvio: b.dataset.valore })));
  $$("#lingua button").forEach((b) => (b.onclick = async () => { await salva({ lingua: b.dataset.valore }); impostaLingua(b.dataset.valore); ridisegnaTutto(); }));
  $("#apriCartella").onclick = () => prova("impostazioni.apriCartella").catch(() => {});
  $("#cambiaCartella").onclick = async () => {
    if (!(await conferma(t("imp.cambiaTitolo"), t("imp.cambiaTesto"), t("imp.cambia")))) return;
    try { const r = await prova("impostazioni.cambiaCartella"); if (r) { S.impostazioni = r; mostraImpostazioni(); caricaVersioniSilenzioso(); notifica(t("salvato"), "successo"); } } catch { }
  };
  $("#controllaAggiornamenti").onclick = async () => {
    const b = $("#controllaAggiornamenti"); b.disabled = true;
    try {
      const r = await prova("aggiornamenti.controlla");
      let testo = r && r.disponibile ? t("agg.disponibile", r.versione) + (r.beta ? " (" + t("agg.beta") + ")" : "") : (r && r.bloccato ? t("agg.bloccato") : t("agg.nessuno"));
      if (r && r.dallaCache) testo += " " + t("agg.cache");
      $("#descrAggiornamenti").textContent = t("agg.attuale", S.versioneApp) + " · " + testo;
      if (r && r.disponibile) apriAggiornamento(r); else notifica(testo, "info");
    } catch { } finally { b.disabled = false; }
  };
  $("#riparaTutto").onclick = async () => {
    if (S.occupato || S.inGioco) { notifica(t("ver.attendi"), "errore"); return; }
    const b = $("#riparaTutto"); b.disabled = true;
    S.occupato = true; mostraGioca();
    notifica(t("ver.riparo"), "info");
    mostraAvanzamento({ scopo: "ripara", passo: "prepara", percentuale: 0 });
    try { S.versioni = await prova("versioni.riparaTutto"); notifica(t("imp.riparaFatto"), "successo", 7000); }
    catch { } finally {
      b.disabled = false; S.occupato = false; mostraGioca();
      $("#avanzamento").classList.add("nascosto");
    }
  };
  $("#segnala").onclick = async () => {
    const b = $("#segnala"); b.disabled = true;
    try { const r = await prova("segnala"); notifica(t("imp.segnalaFatto", r.nome), "successo", 10000); } catch { } finally { b.disabled = false; }
  };
}

// ---------------------------------------------------------------------------
// Avvio dell'interfaccia
// ---------------------------------------------------------------------------
async function aggiornaAccount() {
  try { S.account = await ponte.chiama("account.elenco"); mostraAccount(); } catch { }
}

function ridisegnaTutto() {
  applicaTraduzioni();
  mostraAccount();
  mostraGioca();
  mostraImpostazioni();
  $("#descrAggiornamenti").textContent = t("agg.attuale", S.versioneApp);
  caricaNotizie();
  if (S.pagina !== "home") vaiA(S.pagina);
}

async function avvia() {
  applicaIcone();
  const stato = await ponte.chiama("inizio");
  S.versioni = stato.versioni;
  S.impostazioni = stato.impostazioni;
  S.account = stato.account;
  S.ramTotaleMb = stato.ramTotaleMb;
  S.consigliataMb = stato.memoriaConsigliataMb;
  S.inGioco = stato.inGioco;
  S.versioneApp = stato.versione;
  impostaLingua(S.impostazioni.lingua);
  $("#versioneApp").textContent = `V${stato.versione} · WINDOWS`;
  preparaFinestra(stato.regioneNonClient);
  preparaImpostazioni();

  // Menu e collegamenti "data-vai"
  document.addEventListener("click", (e) => {
    const vai = e.target.closest("[data-vai]");
    if (vai) { e.preventDefault(); vaiA(vai.dataset.vai); }
    const voce = e.target.closest(".voce-menu");
    if (voce) vaiA(voce.dataset.pagina);
    // chiudi le tendine cliccando fuori
    if (!e.target.closest("#selettoreVersione")) { $("#tendinaVersioni").classList.remove("aperta"); $("#selettoreVersione").classList.remove("aperto"); }
    if (!e.target.closest("#menuGioca") && !e.target.closest("#tendinaGioca")) $("#tendinaGioca").classList.remove("aperta");
  });

  // Home
  $("#selettoreVersione").onclick = (e) => {
    const scelta = e.target.closest("[data-minecraft]");
    if (scelta) { scegliVersione(scelta.dataset.minecraft, versioneScelta().tipo); }
    const aperta = !scelta && !$("#tendinaVersioni").classList.contains("aperta");
    $("#tendinaVersioni").classList.toggle("aperta", aperta);
    $("#selettoreVersione").classList.toggle("aperto", aperta);
    e.stopPropagation();
  };
  $$("#sceltaEdizione button").forEach((b) => (b.onclick = () => scegliVersione(versioneScelta().minecraft, b.dataset.tipo)));
  $("#pulsanteGioca").onclick = (e) => {
    if (e.target.closest("#menuGioca")) { $("#tendinaGioca").classList.toggle("aperta"); return; }
    gioca();
  };
  $("#menuGioca").onclick = (e) => { e.stopPropagation(); $("#tendinaGioca").classList.toggle("aperta"); };
  $$("#tendinaGioca button").forEach((b) => (b.onclick = () => azioneMenuGioca(b.dataset.azione)));
  $("#apriLogErrore").onclick = () => prova("gioco.apriLog", { tipo: S.ultimoTipoGioco }).catch(() => {});
  $("#memoriaHome").oninput = cambiaMemoria;
  $("#memoriaImp").oninput = cambiaMemoria;
  $("#linkNotizie").onclick = () => ponte.chiama("link.apri", { url: "https://www.minecraft.net/it-it/articles" });

  // Pagine
  $("#aggiungiAccount").onclick = aggiungiAccount;
  $("#elencoAccount").onclick = azioneAccount;
  $("#contenutoAmici").onclick = azioneAmici;
  $("#aggiornaAmici").onclick = caricaAmici;
  $("#contenutoCosmetici").onchange = cambiaCosmetico;
  $("#contenutoCosmetici").onclick = (e) => { if (e.target.closest("[data-collega]")) ricollegaVoltix(caricaCosmetici); };
  $("#elencoVersioni").onclick = azioneVersioni;
  $("#contenutoMod").onchange = cambiaMod;

  // Eventi da C#
  ponte.su("progresso", mostraAvanzamento);
  ponte.su("gioco", statoGioco);
  ponte.su("naviga", (d) => vaiA(d.pagina));
  ponte.su("account", (d) => { S.account = d; mostraAccount(); if (["amici", "cosmetici", "skin"].includes(S.pagina)) vaiA(S.pagina); });
  ponte.su("voltix", () => { if (["amici", "cosmetici"].includes(S.pagina)) vaiA(S.pagina); });
  ponte.su("avviso", (d) => notifica(d.testo, "errore", 8000));
  ponte.su("presenza", (d) => {
    $("#contatoreAmici").textContent = d.richieste;
    $("#contatoreAmici").classList.toggle("visibile", d.richieste > 0);
  });
  ponte.su("aggiornamento", (d) => {
    $("#testoAggiornamento").textContent = t("agg.disponibile", d.versione);
    $("#bannerAggiornamento").classList.add("visibile");
    $("#descrAggiornamenti").textContent = t("agg.attuale", S.versioneApp) + " · " + t("agg.disponibile", d.versione);
    // L'avviso si apre da solo (una volta per versione in questa sessione); poi resta il banner in alto.
    if (S.avvisoMostrato !== d.versione) { S.avvisoMostrato = d.versione; apriAggiornamento(d); }
  });
  $("#pulsanteAggiorna").onclick = () => { if (S.aggiornamento) apriAggiornamento(S.aggiornamento); };
  $("#aggInstalla").onclick = installaAggiornamento;
  $("#aggDopo").onclick = () => $("#modaleAggiornamento").classList.remove("aperto");
  ponte.su("developer", (d) => mostraDeveloper(d));

  ridisegnaTutto();
  vaiA(stato.pagina || "home");
}

window.addEventListener("DOMContentLoaded", () => {
  avvia().catch((e) => { console.error(e); notifica("Errore di avvio dell'interfaccia: " + e.message, "errore", 15000); });
});
