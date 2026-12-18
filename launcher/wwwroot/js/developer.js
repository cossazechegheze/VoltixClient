// La pagina "Developer". Compare SOLO quando il server Voltix conferma che l'account è un developer
// (il controllo vero lo fa il server a ogni operazione: qui c'è solo l'interfaccia).
"use strict";

const DEV = { attivo: false, email: null, nome: null, uuid: null, corona: true, scheda: "sviluppatori", notiziaInModifica: null };

function mostraDeveloper(d) {
  DEV.attivo = !!(d && d.attivo);
  DEV.email = DEV.attivo ? d.email : null;
  DEV.nome = DEV.attivo ? d.nome || null : null;
  DEV.uuid = DEV.attivo ? d.uuid || null : null;
  DEV.corona = DEV.attivo ? d.corona !== false : true;
  const interruttore = $("#devMostraCorona");
  if (interruttore) { interruttore.checked = DEV.corona; interruttore.disabled = !DEV.uuid; }
  $("#voceDeveloper").classList.toggle("nascosto", !DEV.attivo);
  if (!DEV.attivo && S.pagina === "developer") vaiA("home");
}

function dataOra(ms) {
  if (!ms) return "—";
  const d = new Date(typeof ms === "number" && ms < 1e12 ? ms * 1000 : ms);
  return d.toLocaleString("it-IT", { day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit" });
}

function caricaDeveloper() {
  if (!DEV.attivo) { vaiA("home"); return; }
  $("#devSottotitolo").textContent = t("dev.sottotitolo", DEV.email || "");
  $$("#schedeDev button").forEach((b) => b.classList.toggle("attivo", b.dataset.scheda === DEV.scheda));
  const funzioni = { sviluppatori: schedaSviluppatori, versioni: schedaVersioni, server: schedaServer, notizie: schedaNotizie, regole: schedaRegole, diagnostica: schedaDiagnostica };
  $("#contenutoDev").innerHTML = `<div class="vetro scheda"><div class="scheletro" style="height:120px"></div></div>`;
  (funzioni[DEV.scheda] || schedaSviluppatori)().catch((e) => {
    $("#contenutoDev").innerHTML = `<div class="vetro scheda">${vuoto("nuvola_off", "Non riesco a caricare", e.message)}</div>`;
    applicaIcone($("#contenutoDev"));
  });
}

// ---------------------------------------------------------------------------
// Developer: elenco, aggiungi, "Togli me", registro delle modifiche
// ---------------------------------------------------------------------------
async function schedaSviluppatori() {
  const [elenco, registro] = await Promise.all([ponte.chiama("dev.sviluppatori"), ponte.chiama("dev.registro")]);
  const nomiAzione = { creato: "è il primo developer (creato dal server)", aggiunto: "è stato aggiunto", tolto: "si è tolto", collegato: "ha collegato il suo account Minecraft", pubblicata: "ha pubblicato per tutti la versione" };
  $("#contenutoDev").innerHTML = `
    <div class="dev-griglia">
      <div class="vetro scheda">
        <div class="titolo-sezione etichetta">Developer (${elenco.totale})</div>
        <div class="elenco">
          ${elenco.sviluppatori.map((s) => `
            <div class="elemento riga-developer" data-uuid="${esc(s.uuid || "")}">
              <canvas class="testa testa-media" width="8" height="8"></canvas>
              <div class="testi">
                <div class="titolo">${s.nome ? esc(s.nome) : `<span class="muto">In attesa del primo accesso</span>`}${s.io ? `<span class="etichetta-dev">TU</span>` : ""}${elenco.ultimo ? `<span class="etichetta-dev giallo">ULTIMO</span>` : ""}</div>
                <div class="email-developer">${esc(s.email)}</div>
                <div class="descrizione">Aggiunto da ${esc(s.aggiuntoDa)} · ${dataOra(s.aggiuntoIl)}</div>
              </div>
              ${s.io ? `<div class="azioni"><button class="pulsante piccolo pericolo" data-togli-me>${icona("esci")}<span>Togli me</span></button></div>` : ""}
            </div>`).join("")}
        </div>
        <div class="dev-riga-campo">
          <input class="campo" id="devNuovaEmail" type="email" maxlength="254" placeholder="email dell'account Microsoft del nuovo developer" autocomplete="off" spellcheck="false">
          <button class="pulsante primario" id="devAggiungi">${icona("utente_piu")}<span>Aggiungi developer</span></button>
        </div>
        <div class="muto piccolo-testo" style="margin-top:8px">Puoi togliere solo te stesso. Il server non permette di togliere l'ultimo developer.</div>
        <div class="dev-corona">
          <div class="testi"><div style="font-weight:600">Mostra la mia corona</div>
            <div class="muto piccolo-testo">${DEV.uuid ? "La corona da developer sul tuo nametag in gioco, vista da tutti gli utenti VoltixClient. Vale solo per te." : "Entra a Voltix con il tuo account Minecraft per collegarlo e avere la corona."}</div></div>
          <label class="interruttore"><input type="checkbox" id="devMostraCorona" ${DEV.corona ? "checked" : ""} ${DEV.uuid ? "" : "disabled"}><span class="cursore"></span></label>
        </div>
      </div>
      <div class="vetro scheda">
        <div class="titolo-sezione etichetta">Registro delle modifiche</div>
        <div class="dev-registro">
          ${registro.voci.length ? registro.voci.map((v) => `
            <div class="voce"><b>${esc(v.email)}</b> ${esc(nomiAzione[v.azione] || v.azione)}${v.dettaglio ? ` <b>${esc(v.dettaglio)}</b>` : ""}${v.azione === "creato" || v.azione === "pubblicata" ? "" : ` da <b>${esc(v.da)}</b>`}<br><span class="muto">${dataOra(v.quando)}</span></div>`).join("")
            : `<div class="muto">Nessuna modifica.</div>`}
        </div>
      </div>
    </div>`;
  // Le teste: la skin pubblica di ogni developer collegato (chi non è ancora entrato ha la testa di base).
  $$(".riga-developer").forEach(async (riga) => {
    const tela = $("canvas", riga);
    disegnaTesta(tela, null);
    if (!riga.dataset.uuid) return;
    try { const img = await ponte.chiama("dev.testa", { uuid: riga.dataset.uuid }); if (img) disegnaTesta(tela, img); } catch { }
  });
  $("#devMostraCorona").onchange = async (e) => {
    const visibile = e.target.checked;
    try { await prova("dev.corona", { visibile }); notifica(visibile ? "La tua corona è visibile." : "La tua corona è nascosta.", "successo"); caricaDeveloper(); }
    catch { e.target.checked = !visibile; }
  };
  $("#devAggiungi").onclick = async () => {
    const email = $("#devNuovaEmail").value.replace(/\s+/g, "").toLowerCase();
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) { notifica("Scrivi un'email valida.", "errore"); return; }
    if (!(await conferma("Aggiungere un developer?", `${email} potrà vedere e usare questa pagina (anche aggiungere altri developer).`, "Aggiungi"))) return;
    try { await prova("dev.aggiungi", { email }); notifica("Developer aggiunto.", "successo"); caricaDeveloper(); } catch { }
  };
  $("#devNuovaEmail").onkeydown = (e) => { if (e.key === "Enter") $("#devAggiungi").click(); };
  const togli = $("[data-togli-me]");
  if (togli) togli.onclick = async () => {
    if (elenco.ultimo) { notifica("Sei l'unico developer: aggiungine un altro prima di toglierti", "errore", 8000); return; }
    if (!(await conferma("Toglierti dai developer?", "Non vedrai più questa pagina. Solo un altro developer potrà aggiungerti di nuovo.", "Togli me"))) return;
    try { await prova("dev.togliMe"); notifica("Non sei più developer.", "successo"); } catch { }
  };
}

// ---------------------------------------------------------------------------
// Versioni: tutte quelle su GitHub dalla 2.0.0 (anche le beta in attesa), installa / torna indietro / Pubblica
// ---------------------------------------------------------------------------
async function schedaVersioni() {
  const r = await ponte.chiama("dev.versioni");
  $("#contenutoDev").innerHTML = `
    <div class="vetro scheda">
      <div class="riga tra" style="margin-bottom:14px">
        <div><div class="titolo-sezione etichetta" style="margin:0">Versione installata: ${esc(r.installata)}</div>
          ${r.dallaCache ? `<div class="muto piccolo-testo">GitHub non risponde: elenco dall'ultimo controllo salvato.</div>` : ""}</div>
        <label class="riga" title="Dopo essere tornato indietro, il launcher non propone aggiornamenti finché lo tieni acceso.">
          <span class="piccolo-testo">Resta su questa versione</span>
          <span class="interruttore"><input type="checkbox" id="devRestaSu" ${r.restaSu ? "checked" : ""}><span></span></span>
        </label>
      </div>
      <div class="elenco">
        ${r.versioni.length ? r.versioni.map((v) => `
          <div class="elemento dev-versione">
            <div class="avatar-lettera">${icona("versioni")}</div>
            <div class="testi">
              <div class="titolo">VoltixClient ${esc(v.versione)}${v.beta ? `<span class="etichetta-dev">BETA IN ATTESA</span>` : ""}${v.installata ? `<span class="etichetta-dev verde">INSTALLATA</span>` : ""}</div>
              <div class="descrizione">Pubblicata il ${esc(v.data || "—")}</div>
              <details><summary>Note di rilascio</summary><div class="note-versione">${esc((v.note || "").trim() || "Nessuna nota.")}</div></details>
            </div>
            <div class="azioni">${v.beta ? `<button class="pulsante piccolo primario" data-pubblica="${esc(v.versione)}">${icona("carica")}<span>Pubblica</span></button>` : ""}
            ${v.installata ? "" : `<button class="pulsante piccolo ${v.precedente ? "" : "primario"}" data-installa="${esc(v.versione)}" data-precedente="${v.precedente ? 1 : 0}">${icona("carica")}<span>Installa questa versione</span></button>`}</div>
          </div>`).join("") : vuoto("nuvola_off", "Nessuna versione trovata", "Controlla la connessione a Internet e riprova.")}
      </div>
      <div class="muto piccolo-testo" style="margin-top:12px">Account, impostazioni, mondi e screenshot restano sempre: sono nella cartella dati, non nel programma.</div>
    </div>`;
  $("#devRestaSu").onchange = async (e) => {
    try { await prova("dev.restaSu", { attivo: e.target.checked }); notifica(e.target.checked ? "Aggiornamenti in pausa." : "Aggiornamenti di nuovo attivi.", "successo"); }
    catch { e.target.checked = !e.target.checked; }
  };
  // "Pubblica": la beta diventa una versione normale per tutti. Lo fa il server Voltix
  // (che controlla che tu sia developer e ha la chiave GitHub): il launcher non ha chiavi.
  $$("[data-pubblica]").forEach((b) => (b.onclick = async () => {
    const versione = b.dataset.pubblica;
    if (!(await conferma(`Pubblicare la versione ${versione} per tutti?`,
      "Tutti gli utenti VoltixClient riceveranno l'avviso di aggiornamento. Fallo solo dopo averla provata.", "Pubblica"))) return;
    b.disabled = true;
    try {
      await prova("dev.pubblica", { versione });
      notifica(`Versione ${versione} pubblicata per tutti.`, "successo");
      schedaVersioni();
    } catch { b.disabled = false; }
  }));
  $$("[data-installa]").forEach((b) => (b.onclick = async () => {
    const versione = b.dataset.installa;
    const indietro = b.dataset.precedente === "1";
    const testo = indietro
      ? `Stai per tornare alla ${versione}, più vecchia di quella che hai (${r.installata}). "Resta su questa versione" si accenderà da solo. ` +
        (versione === "2.0.0" ? "Attenzione: la 2.0.0 non ha la pagina Developer né questa opzione, e ti riproporrà l'aggiornamento. " : "") +
        "Account, impostazioni, mondi e screenshot restano. Il launcher si chiude e si riapre."
      : `Installo la ${versione}. Il launcher si chiude e si riapre da solo.`;
    if (!(await conferma(indietro ? "Tornare a una versione precedente?" : "Installare questa versione?", testo, "Installa"))) return;
    b.disabled = true;
    notifica(`Scarico la ${versione}…`, "info");
    try { await prova("dev.installaVersione", { versione }); } catch { b.disabled = false; }
  }));
  applicaIcone($("#contenutoDev"));
}

// ---------------------------------------------------------------------------
// Server Voltix: numeri semplici e stato
// ---------------------------------------------------------------------------
async function schedaServer() {
  const r = await ponte.chiama("dev.statistiche");
  const ok = r.server && r.server.database === "ok";
  $("#contenutoDev").innerHTML = `
    <div class="dev-numeri">
      <div class="dev-numero"><div class="valore">${Number(r.utentiRegistrati) || 0}</div><div class="etichetta">Utenti Voltix registrati</div></div>
      <div class="dev-numero"><div class="valore">${Number(r.onlineAdesso) || 0}</div><div class="etichetta">Online adesso</div></div>
      <div class="dev-numero"><div class="valore" style="color:${ok ? "var(--verde)" : "var(--rosso)"}">${ok ? "OK" : "ERRORE"}</div><div class="etichetta">Server ${esc(r.server?.versione || "")} · ${Number(r.tempoRispostaMs) || 0} ms</div></div>
    </div>
    <div class="vetro scheda">
      <div class="riga tra"><div class="titolo-sezione etichetta" style="margin:0">Versioni del launcher in uso</div>
        <button class="pulsante piccolo" id="devAggiornaServer">${icona("aggiorna")}<span>Aggiorna</span></button></div>
      <div class="elenco" style="margin-top:12px">
        ${(r.versioniLauncher || []).length ? r.versioniLauncher.map((v) => `
          <div class="elemento"><div class="testi"><div class="titolo">${esc(v.versione)}</div></div><div class="muto">${Number(v.utenti) || 0} utenti</div></div>`).join("")
          : `<div class="muto">Ancora nessun dato (arriva dai launcher 2.0.1 o più nuovi).</div>`}
      </div>
    </div>`;
  $("#devAggiornaServer").onclick = caricaDeveloper;
}

// ---------------------------------------------------------------------------
// Notizie: scrivi, modifica, elimina (si vedono nella Home di tutti)
// ---------------------------------------------------------------------------
async function schedaNotizie() {
  const r = await ponte.chiama("dev.notizie");
  const n = DEV.notiziaInModifica;
  $("#contenutoDev").innerHTML = `
    <div class="dev-griglia">
      <div class="vetro scheda">
        <div class="titolo-sezione etichetta">${n ? "Modifica notizia" : "Nuova notizia"}</div>
        <input class="campo" id="devTitolo" maxlength="120" placeholder="Titolo (max 120)" value="${esc(n?.titolo || "")}" style="width:100%">
        <textarea class="campo" id="devTesto" maxlength="2000" placeholder="Testo (max 2000)" style="width:100%;min-height:150px;margin-top:10px;padding:10px">${esc(n?.testo || "")}</textarea>
        <input class="campo" id="devLink" maxlength="500" placeholder="Link (facoltativo, https://…)" value="${esc(n?.link || "")}" style="width:100%;margin-top:10px">
        <input class="campo" id="devImmagine" maxlength="500" placeholder="Immagine (facoltativa, https://…)" value="${esc(n?.immagine || "")}" style="width:100%;margin-top:10px">
        <div class="riga" style="justify-content:flex-end;margin-top:14px">
          ${n ? `<button class="pulsante" id="devAnnullaNotizia">Annulla</button>` : ""}
          <button class="pulsante primario" id="devSalvaNotizia">${icona("spunta")}<span>${n ? "Salva modifiche" : "Pubblica"}</span></button>
        </div>
      </div>
      <div class="vetro scheda">
        <div class="titolo-sezione etichetta">Notizie pubblicate (${r.notizie.length})</div>
        <div class="elenco">
          ${r.notizie.length ? r.notizie.map((x, i) => `
            <div class="elemento">
              <div class="testi"><div class="titolo">${esc(x.titolo)}</div><div class="descrizione">${dataOra(x.data)}</div></div>
              <div class="azioni">
                <button class="pulsante piccolo" data-modifica="${i}" title="Modifica">${icona("matita")}</button>
                <button class="pulsante piccolo pericolo" data-elimina="${i}" title="Elimina">${icona("cestino")}</button>
              </div>
            </div>`).join("") : `<div class="muto">Nessuna notizia.</div>`}
        </div>
      </div>
    </div>`;
  $("#devSalvaNotizia").onclick = async () => {
    const dati = { titolo: $("#devTitolo").value, testo: $("#devTesto").value, link: $("#devLink").value, immagine: $("#devImmagine").value };
    if (n) dati.id = n.id;
    try { await prova("dev.notiziaSalva", dati); notifica(n ? "Notizia aggiornata." : "Notizia pubblicata.", "successo"); DEV.notiziaInModifica = null; caricaDeveloper(); caricaNotizie(); } catch { }
  };
  if (n) $("#devAnnullaNotizia").onclick = () => { DEV.notiziaInModifica = null; caricaDeveloper(); };
  $$("[data-modifica]").forEach((b) => (b.onclick = () => { DEV.notiziaInModifica = r.notizie[+b.dataset.modifica]; caricaDeveloper(); }));
  $$("[data-elimina]").forEach((b) => (b.onclick = async () => {
    const x = r.notizie[+b.dataset.elimina];
    if (!(await conferma("Eliminare la notizia?", `"${x.titolo}" sparirà dalla Home di tutti.`, "Elimina"))) return;
    try { await prova("dev.notiziaElimina", { id: x.id }); notifica("Notizia eliminata.", "successo"); caricaDeveloper(); caricaNotizie(); } catch { }
  }));
}

// ---------------------------------------------------------------------------
// Regole server: quali mod si spengono su quali server (es. Hypixel)
// ---------------------------------------------------------------------------
async function schedaRegole() {
  const r = await ponte.chiama("dev.regole");
  $("#contenutoDev").innerHTML = `
    <div class="vetro scheda">
      <div class="riga tra" style="margin-bottom:12px">
        <div><div class="titolo-sezione etichetta" style="margin:0">File delle regole</div>
          <div class="muto piccolo-testo">${r.origine === "database" ? `Salvate da ${esc(r.aggiornatoDa || "?")} il ${dataOra(r.aggiornatoIl)}` : "Regole predefinite (mai modificate)"}</div></div>
        <button class="pulsante primario" id="devSalvaRegole">${icona("spunta")}<span>Controlla e salva</span></button>
      </div>
      <textarea class="campo dev-testo" id="devRegole" spellcheck="false">${esc(JSON.stringify(r.regole, null, 2))}</textarea>
      <div class="dev-errore" id="devErroreRegole"></div>
      <div class="muto piccolo-testo" style="margin-top:8px">Formato: { "versione": 1, "server": [ { "nome", "domini": [...], "bloccate": [id delle mod], "motivo" } ] }. Il server controlla il formato prima di salvare.</div>
    </div>`;
  $("#devSalvaRegole").onclick = async () => {
    $("#devErroreRegole").textContent = "";
    try { await ponte.chiama("dev.regoleSalva", { testo: $("#devRegole").value }); notifica("Regole salvate: valgono per tutti dal prossimo controllo.", "successo"); caricaDeveloper(); }
    catch (e) { $("#devErroreRegole").textContent = e.message; }
  };
}

// ---------------------------------------------------------------------------
// Diagnostica: il TUO log del launcher (già ripulito) + "Copia dettagli"
// ---------------------------------------------------------------------------
async function schedaDiagnostica() {
  const r = await ponte.chiama("dev.diagnostica");
  const ultimo = r.ultimoErroreAccesso;
  const testoCompleto = `VoltixClient ${r.versione} · ${r.windows}\n` +
    (ultimo ? `Ultimo errore di accesso: ${ultimo.codice}\n${ultimo.dettagli}\n\n` : "") + `--- launcher.log ---\n${r.log}`;
  $("#contenutoDev").innerHTML = `
    <div class="vetro scheda">
      <div class="riga tra" style="margin-bottom:12px">
        <div><div class="titolo-sezione etichetta" style="margin:0">Log del launcher (senza token, email e nomi)</div>
          ${ultimo ? `<div class="muto piccolo-testo">Ultimo errore di accesso: <span class="mono">${esc(ultimo.codice)}</span></div>` : ""}</div>
        <div class="riga">
          <button class="pulsante piccolo" id="devAggiornaLog">${icona("aggiorna")}<span>Aggiorna</span></button>
          <button class="pulsante piccolo primario" id="devCopiaLog">${icona("copia")}<span>Copia dettagli</span></button>
        </div>
      </div>
      <pre class="dev-log mono">${esc(r.log)}</pre>
    </div>`;
  const pre = $(".dev-log");
  pre.scrollTop = pre.scrollHeight;
  $("#devAggiornaLog").onclick = caricaDeveloper;
  $("#devCopiaLog").onclick = async () => {
    try { await ponte.chiama("appunti.copia", { testo: testoCompleto }); notifica("Dettagli copiati.", "successo"); } catch (e) { notifica(e.message, "errore"); }
  };
}

window.addEventListener("DOMContentLoaded", () => {
  $("#schedeDev").onclick = (e) => {
    const b = e.target.closest("[data-scheda]");
    if (!b) return;
    DEV.scheda = b.dataset.scheda;
    DEV.notiziaInModifica = null;
    caricaDeveloper();
  };
  // Stato iniziale (la verifica arriva poi con l'evento "developer").
  ponte.chiama("dev.stato").then(mostraDeveloper).catch(() => {});
});
