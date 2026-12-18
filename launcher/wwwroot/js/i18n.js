// Traduzioni dell'interfaccia. Per aggiungere una lingua basta copiare il blocco "en" e tradurlo.
// Nel testo, {0} {1} ... vengono sostituiti con i valori passati a t("chiave", valore0, valore1).
"use strict";

const TESTI = {
  it: {
    aggiorna: "Aggiorna", annulla: "Annulla", conferma: "Conferma", riprova: "Riprova", salvato: "Salvato!",
    minimizza: "Riduci a icona", massimizza: "Ingrandisci", ripristinaFinestra: "Ripristina", chiudi: "Chiudi",
    "menu.home": "Home", "menu.amici": "Amici", "menu.cosmetici": "Cosmetici", "menu.skin": "Skin",
    "menu.versioni": "Versioni", "menu.mod": "Mod", "menu.impostazioni": "Impostazioni", "menu.account": "Account",

    "home.chip": "MINECRAFT JAVA EDITION", "home.titolo": "Pronto quando vuoi.",
    "home.sottotitolo": "Un clic. Ogni versione. Ottimizzata per il tuo PC.",
    "home.versioneScelta": "Versione scelta", "home.vanilla": "Vanilla", "home.voltix": "Voltix Edition",
    "home.gioca": "GIOCA", "home.inGioco": "IN GIOCO", "home.inGiocoSotto": "Minecraft è aperto", "home.preparo": "PREPARO…",
    "home.altreAzioni": "Altre azioni", "home.apriCartella": "Apri cartella di gioco", "home.ripara": "Ripara questa versione", "home.apriLog": "Apri i log",
    "home.suggerimento": "Il primo avvio scarica il gioco. Una barra di avanzamento mostra ogni passo.",
    "home.accountAttivo": "Account attivo", "home.prestazioni": "Prestazioni", "home.memoria": "Memoria",
    "home.consigliata": "Consigliata", "home.ramPc": "il tuo PC ha {0}",
    "prof.leggero": "Leggero", "prof.bilanciato": "Bilanciato", "prof.potente": "Potente",

    "passo.download": "Download", "passo.java": "Java", "passo.avvio": "Avvio",
    "passo.prepara": "Preparo mod e impostazioni…", "passo.javaTesto": "Controllo Java…", "passo.avvioTesto": "Avvio Minecraft…",
    "errore.titolo": "Qualcosa è andato storto", "errore.apriLog": "Apri i log",

    "notizie.etichetta": "Ultime notizie", "notizie.titolo": "Le novità di Minecraft", "notizie.tutte": "Tutte le notizie",
    "notizie.leggi": "Leggi di più", "notizie.erroreTitolo": "Notizie non disponibili",
    "notizie.erroreTesto": "Non riesco a caricare le notizie adesso. Controlla la connessione: il gioco funziona lo stesso.",

    "acc.titolo": "Account", "acc.sottotitolo": "I tuoi account Microsoft. L'accesso avviene nel browser, in modo sicuro.",
    "acc.aggiungi": "Aggiungi account Microsoft", "acc.aggiungiBreve": "Aggiungi account",
    "acc.nessuno": "Nessun account", "acc.tocca": "Tocca per entrare",
    "acc.serve": "Per giocare serve un account Microsoft con Minecraft Java.",
    "acc.vuotoTitolo": "Ancora nessun account", "acc.vuotoTesto": "Premi \"Aggiungi account Microsoft\": si aprirà il browser per entrare in modo sicuro.",
    "acc.senzaNome": "Account senza profilo", "acc.soloGamertag": "Profilo Minecraft non ancora caricato",
    "acc.inUso": "In uso", "acc.usa": "Usa questo", "acc.esci": "Esci",
    "acc.esciTitolo": "Uscire da questo account?", "acc.esciTesto": "L'account verrà tolto da questo PC. Potrai sempre aggiungerlo di nuovo.",
    "acc.browser": "Si sta aprendo il browser: entra con il tuo account Microsoft e poi torna qui.",
    "acc.aggiunto": "Account aggiunto!", "acc.cambiato": "Account cambiato!",

    "voltix.serveAccountTitolo": "Entra con il tuo account", "voltix.serveAccountTesto": "Amici e cosmetici funzionano dopo aver aggiunto un account Microsoft con Minecraft.",
    "voltix.nonCollegatoTitolo": "Non sei collegato a Voltix", "voltix.nonCollegatoTesto": "Il collegamento al server Voltix non è ancora riuscito. Riprova tra poco.",
    "voltix.giuTitolo": "Server Voltix non raggiungibile", "voltix.giuTesto": "Il server Voltix non risponde. Puoi giocare lo stesso: riprova più tardi.",

    "amici.titolo": "Amici", "amici.sottotitolo": "Gioca con i tuoi amici che usano VoltixClient.",
    "amici.tuoi": "I tuoi amici", "amici.online": "online", "amici.inLinea": "Online adesso", "amici.visto": "Visto {0}",
    "amici.rimuovi": "Rimuovi", "amici.aggiungi": "Aggiungi un amico", "amici.cercaSegnaposto": "Nome Minecraft…",
    "amici.ricevute": "Richieste ricevute", "amici.inviate": "Richieste inviate", "amici.accetta": "Accetta", "amici.rifiuta": "Rifiuta",
    "amici.nessunaRichiesta": "Nessuna richiesta in arrivo.", "amici.minimo": "Scrivi almeno 2 lettere.",
    "amici.nessuno": "Nessun giocatore Voltix con questo nome.", "amici.invia": "Richiedi", "amici.usaVoltix": "Usa VoltixClient",
    "amici.vuotoTitolo": "Ancora nessun amico", "amici.vuotoTesto": "Cerca il nome di un amico qui a destra e mandagli una richiesta.",
    "amici.inviata": "Richiesta inviata a {0}!", "amici.oraAmici": "Tu e {0} adesso siete amici!",
    "amici.rimuoviTitolo": "Rimuovere?", "amici.rimuoviTesto": "Vuoi togliere {0}?",

    "cosmetici.titolo": "Cosmetici", "cosmetici.sottotitolo": "Fatti riconoscere dagli altri giocatori Voltix.",
    "cosm.logo": "Logo Voltix sul nome", "cosm.logoDescr": "Gli altri giocatori Voltix vedono il fulmine accanto al tuo nome.",
    "cosm.mantello": "Mantello Voltix", "cosm.mantelloDescr": "Un mantello blu visibile a chi usa VoltixClient.",
    "cosm.anteprima": "Anteprima del mantello", "cosm.anteprimaTesto": "Lo vedono solo i giocatori che usano VoltixClient.",

    "skin.titolo": "Skin", "skin.sottotitolo": "Guarda e cambia l'aspetto del tuo personaggio.",
    "skin.trascina": "Trascina per girare il personaggio", "skin.attuale": "Skin attuale", "skin.modello": "Modello",
    "skin.modelloAttuale": "Modello {0}", "skin.regola": "Serve un file PNG da 64×64 (o 64×32).",
    "skin.scegli": "Scegli file", "skin.cambia": "Cambia skin", "skin.pronta": "Pronta: {0}",
    "skin.cambiata": "Skin cambiata! Nel gioco la vedrai al prossimo avvio.",
    "skin.ripristina": "Ripristina skin", "skin.ripristinaBreve": "Ripristina",
    "skin.ripristinaDescr": "Torna alla skin normale di Minecraft.", "skin.ripristinaConferma": "Vuoi tornare alla skin normale di Minecraft?",
    "skin.serveTitolo": "Entra con il tuo account", "skin.serveTesto": "Per vedere e cambiare la skin serve un account Microsoft con Minecraft.",

    "versioni.titolo": "Versioni", "versioni.sottotitolo": "Le versioni che puoi avviare. \"Ripara\" ricontrolla tutti i file.",
    "ver.installata": "Installata", "ver.nonInstallata": "Non installata", "ver.ripara": "Ripara", "ver.scegli": "Scegli",
    "ver.riparo": "Ricontrollo tutti i file…", "ver.riparata": "Versione riparata!", "ver.attendi": "Aspetta che finisca l'operazione in corso.",

    "mod.titolo": "Mod", "mod.sottotitolo": "Accendi o spegni le mod di Voltix Edition. Le scelte valgono dal prossimo avvio.",
    "mod.hud": "HUD", "mod.visuali": "Visuali", "mod.utilita": "Utilità",
    "mod.erroreTitolo": "Elenco mod non disponibile", "mod.vuoto": "Il file moduli.json non è stato trovato.",

    "imp.titolo": "Impostazioni", "imp.sottotitolo": "Le scelte vengono salvate subito.", "imp.gioco": "Gioco", "imp.launcher": "Launcher",
    "imp.memoria": "Memoria", "imp.memoriaDescr": "Consigliata: {0} (il tuo PC ha {1}).",
    "imp.java": "Java automatico", "imp.javaDescr": "Il launcher scarica e usa la versione giusta di Java.",
    "imp.javaNessuno": "Nessun Java scelto: premi \"Scegli javaw.exe\".", "imp.scegliJava": "Scegli javaw.exe",
    "imp.risoluzione": "Risoluzione", "imp.risoluzioneDescr": "Grandezza della finestra del gioco.", "imp.schermoIntero": "Schermo intero",
    "imp.online": "Funzioni online Voltix", "imp.onlineDescr": "Amici, cosmetici e logo Voltix accanto al nome. Spente: VoltixClient non contatta mai il server Voltix.",
    "imp.dopoAvvio": "Dopo l'avvio", "imp.dopoAvvioDescr": "Cosa fa il launcher quando parte il gioco.",
    "imp.chiudi": "Chiudi", "imp.riduci": "Riduci a icona", "imp.resta": "Resta aperto",
    "imp.lingua": "Lingua", "imp.cartella": "Cartella dati", "imp.apri": "Apri cartella", "imp.cambia": "Cambia",
    "imp.cambiaTitolo": "Cambiare cartella?", "imp.cambiaTesto": "I file già scaricati NON vengono spostati: nella nuova cartella il gioco verrà scaricato di nuovo.",
    "imp.aggiornamenti": "Aggiornamenti", "imp.controlla": "Controlla aggiornamenti",
    "imp.problema": "Hai un problema?", "imp.problemaDescr": "Crea sul Desktop un file con i log (senza dati privati) da mandare a chi ti aiuta.",
    "imp.riparaTitolo": "Ripara installazione", "imp.riparaDescr": "Ricontrolla tutti i file del gioco e riscarica quelli rovinati o mancanti. Mondi, impostazioni e screenshot restano.", "imp.ripara": "Ripara installazione", "imp.riparaFatto": "Installazione riparata: ora puoi giocare!",
    "imp.segnala": "Segnala un problema", "imp.segnalaFatto": "Fatto! Il file \"{0}\" è sul tuo Desktop: mandalo a chi ti aiuta.",

    "agg.disponibile": "Nuova versione {0} disponibile", "agg.nessuno": "Hai già l'ultima versione.",
    "agg.attuale": "Versione attuale: {0}", "agg.scarico": "Scarico l'aggiornamento… {0}%",
    "agg.titolo": "VoltixClient {0} è disponibile", "agg.pubblicata": "Pubblicata il {0} · ora hai la {1}",
    "agg.dopo": "Più tardi", "agg.installa": "Aggiorna", "agg.beta": "Versione beta", "agg.verificato": "File verificato (SHA-256 ok).",
    "agg.attesaGioco": "Pronto: chiudi il gioco e l'aggiornamento parte da solo (non aggiorno mai con il gioco aperto).",
    "agg.installo": "Installo… il launcher si chiude e si riapre da solo.", "agg.bloccato": "Aggiornamenti in pausa: \"Resta su questa versione\" è attivo (pagina Developer).",
    "agg.cache": "GitHub non risponde: uso l'ultimo controllo salvato.", "agg.senzaNote": "Nessuna nota per questa versione.",
    "err.titolo": "Accesso non riuscito", "err.codice": "Codice errore", "err.copia": "Copia dettagli", "err.copiato": "Dettagli copiati: incollali nel messaggio per chi ti aiuta.",
    "menu.developer": "Developer", "dev.titolo": "Developer", "dev.sottotitolo": "Sei entrato come developer ({0}). Il server ricontrolla il tuo account a ogni operazione.",
    "dev.sDeveloper": "Developer", "dev.sVersioni": "Versioni", "dev.sServer": "Server Voltix", "dev.sNotizie": "Notizie", "dev.sRegole": "Regole server", "dev.sDiagnostica": "Diagnostica",

    "tempo.adesso": "adesso", "tempo.unOra": "un'ora fa", "tempo.ieri": "ieri", "tempo.minuti": "{0} minuti fa", "tempo.ore": "{0} ore fa", "tempo.giorni": "{0} giorni fa",
  },

  en: {
    aggiorna: "Update", annulla: "Cancel", conferma: "Confirm", riprova: "Retry", salvato: "Saved!",
    minimizza: "Minimize", massimizza: "Maximize", ripristinaFinestra: "Restore", chiudi: "Close",
    "menu.home": "Home", "menu.amici": "Friends", "menu.cosmetici": "Cosmetics", "menu.skin": "Skin",
    "menu.versioni": "Versions", "menu.mod": "Mods", "menu.impostazioni": "Settings", "menu.account": "Account",

    "home.chip": "MINECRAFT JAVA EDITION", "home.titolo": "Ready when you are.",
    "home.sottotitolo": "One click. Every version. Tuned for your PC.",
    "home.versioneScelta": "Selected version", "home.vanilla": "Vanilla", "home.voltix": "Voltix Edition",
    "home.gioca": "PLAY", "home.inGioco": "PLAYING", "home.inGiocoSotto": "Minecraft is running", "home.preparo": "PREPARING…",
    "home.altreAzioni": "More actions", "home.apriCartella": "Open game folder", "home.ripara": "Repair this version", "home.apriLog": "Open logs",
    "home.suggerimento": "The first launch downloads the game. A progress bar shows every step.",
    "home.accountAttivo": "Active account", "home.prestazioni": "Performance", "home.memoria": "Memory",
    "home.consigliata": "Recommended", "home.ramPc": "your PC has {0}",
    "prof.leggero": "Light", "prof.bilanciato": "Balanced", "prof.potente": "Powerful",

    "passo.download": "Download", "passo.java": "Java", "passo.avvio": "Launch",
    "passo.prepara": "Preparing mods and settings…", "passo.javaTesto": "Checking Java…", "passo.avvioTesto": "Starting Minecraft…",
    "errore.titolo": "Something went wrong", "errore.apriLog": "Open logs",

    "notizie.etichetta": "Latest news", "notizie.titolo": "What's new in Minecraft", "notizie.tutte": "All news",
    "notizie.leggi": "Read more", "notizie.erroreTitolo": "News unavailable",
    "notizie.erroreTesto": "Can't load the news right now. Check your connection: the game still works.",

    "acc.titolo": "Accounts", "acc.sottotitolo": "Your Microsoft accounts. Sign-in happens safely in your browser.",
    "acc.aggiungi": "Add Microsoft account", "acc.aggiungiBreve": "Add account",
    "acc.nessuno": "No account", "acc.tocca": "Click to sign in",
    "acc.serve": "You need a Microsoft account that owns Minecraft Java to play.",
    "acc.vuotoTitolo": "No accounts yet", "acc.vuotoTesto": "Press \"Add Microsoft account\": your browser will open so you can sign in safely.",
    "acc.senzaNome": "Account without profile", "acc.soloGamertag": "Minecraft profile not loaded yet",
    "acc.inUso": "In use", "acc.usa": "Use this", "acc.esci": "Sign out",
    "acc.esciTitolo": "Sign out of this account?", "acc.esciTesto": "The account will be removed from this PC. You can always add it again.",
    "acc.browser": "Your browser is opening: sign in with your Microsoft account, then come back here.",
    "acc.aggiunto": "Account added!", "acc.cambiato": "Account switched!",

    "voltix.serveAccountTitolo": "Sign in with your account", "voltix.serveAccountTesto": "Friends and cosmetics work after adding a Microsoft account that owns Minecraft.",
    "voltix.nonCollegatoTitolo": "Not connected to Voltix", "voltix.nonCollegatoTesto": "Connecting to the Voltix server hasn't worked yet. Try again in a moment.",
    "voltix.giuTitolo": "Voltix server unreachable", "voltix.giuTesto": "The Voltix server isn't answering. You can still play: try again later.",

    "amici.titolo": "Friends", "amici.sottotitolo": "Play with your friends who use VoltixClient.",
    "amici.tuoi": "Your friends", "amici.online": "online", "amici.inLinea": "Online now", "amici.visto": "Seen {0}",
    "amici.rimuovi": "Remove", "amici.aggiungi": "Add a friend", "amici.cercaSegnaposto": "Minecraft name…",
    "amici.ricevute": "Received requests", "amici.inviate": "Sent requests", "amici.accetta": "Accept", "amici.rifiuta": "Decline",
    "amici.nessunaRichiesta": "No incoming requests.", "amici.minimo": "Type at least 2 letters.",
    "amici.nessuno": "No Voltix player with that name.", "amici.invia": "Request", "amici.usaVoltix": "Uses VoltixClient",
    "amici.vuotoTitolo": "No friends yet", "amici.vuotoTesto": "Search for a friend's name on the right and send a request.",
    "amici.inviata": "Request sent to {0}!", "amici.oraAmici": "You and {0} are now friends!",
    "amici.rimuoviTitolo": "Remove?", "amici.rimuoviTesto": "Do you want to remove {0}?",

    "cosmetici.titolo": "Cosmetics", "cosmetici.sottotitolo": "Let other Voltix players recognise you.",
    "cosm.logo": "Voltix logo next to your name", "cosm.logoDescr": "Other Voltix players see the bolt next to your name.",
    "cosm.mantello": "Voltix cape", "cosm.mantelloDescr": "A blue cape visible to VoltixClient players.",
    "cosm.anteprima": "Cape preview", "cosm.anteprimaTesto": "Only players using VoltixClient can see it.",

    "skin.titolo": "Skin", "skin.sottotitolo": "View and change your character's look.",
    "skin.trascina": "Drag to rotate the character", "skin.attuale": "Current skin", "skin.modello": "Model",
    "skin.modelloAttuale": "{0} model", "skin.regola": "You need a 64×64 (or 64×32) PNG file.",
    "skin.scegli": "Choose file", "skin.cambia": "Change skin", "skin.pronta": "Ready: {0}",
    "skin.cambiata": "Skin changed! You'll see it in game next time you launch.",
    "skin.ripristina": "Reset skin", "skin.ripristinaBreve": "Reset",
    "skin.ripristinaDescr": "Go back to the default Minecraft skin.", "skin.ripristinaConferma": "Go back to the default Minecraft skin?",
    "skin.serveTitolo": "Sign in with your account", "skin.serveTesto": "You need a Microsoft account that owns Minecraft to view and change your skin.",

    "versioni.titolo": "Versions", "versioni.sottotitolo": "The versions you can launch. \"Repair\" re-checks every file.",
    "ver.installata": "Installed", "ver.nonInstallata": "Not installed", "ver.ripara": "Repair", "ver.scegli": "Select",
    "ver.riparo": "Re-checking every file…", "ver.riparata": "Version repaired!", "ver.attendi": "Wait for the current operation to finish.",

    "mod.titolo": "Mods", "mod.sottotitolo": "Turn Voltix Edition mods on or off. Changes apply from the next launch.",
    "mod.hud": "HUD", "mod.visuali": "Visuals", "mod.utilita": "Utilities",
    "mod.erroreTitolo": "Mod list unavailable", "mod.vuoto": "The moduli.json file was not found.",

    "imp.titolo": "Settings", "imp.sottotitolo": "Changes are saved right away.", "imp.gioco": "Game", "imp.launcher": "Launcher",
    "imp.memoria": "Memory", "imp.memoriaDescr": "Recommended: {0} (your PC has {1}).",
    "imp.java": "Automatic Java", "imp.javaDescr": "The launcher downloads and uses the right Java version.",
    "imp.javaNessuno": "No Java selected: press \"Choose javaw.exe\".", "imp.scegliJava": "Choose javaw.exe",
    "imp.risoluzione": "Resolution", "imp.risoluzioneDescr": "Size of the game window.", "imp.schermoIntero": "Fullscreen",
    "imp.online": "Voltix online features", "imp.onlineDescr": "Friends, cosmetics and the Voltix logo next to names. Off: VoltixClient never contacts the Voltix server.",
    "imp.dopoAvvio": "After launch", "imp.dopoAvvioDescr": "What the launcher does when the game starts.",
    "imp.chiudi": "Close", "imp.riduci": "Minimize", "imp.resta": "Stay open",
    "imp.lingua": "Language", "imp.cartella": "Data folder", "imp.apri": "Open folder", "imp.cambia": "Change",
    "imp.cambiaTitolo": "Change folder?", "imp.cambiaTesto": "Files already downloaded are NOT moved: the game will be downloaded again in the new folder.",
    "imp.aggiornamenti": "Updates", "imp.controlla": "Check for updates",
    "imp.problema": "Having a problem?", "imp.problemaDescr": "Creates a file on your Desktop with the logs (no private data) to send to whoever helps you.",
    "imp.riparaTitolo": "Repair installation", "imp.riparaDescr": "Checks every game file again and downloads the damaged or missing ones. Worlds, settings and screenshots are kept.", "imp.ripara": "Repair installation", "imp.riparaFatto": "Installation repaired: you can play now!",
    "imp.segnala": "Report a problem", "imp.segnalaFatto": "Done! The file \"{0}\" is on your Desktop: send it to whoever helps you.",

    "agg.disponibile": "New version {0} available", "agg.nessuno": "You already have the latest version.",
    "agg.attuale": "Current version: {0}", "agg.scarico": "Downloading update… {0}%",
    "agg.titolo": "VoltixClient {0} is available", "agg.pubblicata": "Released on {0} · you have {1}",
    "agg.dopo": "Later", "agg.installa": "Update", "agg.beta": "Beta version", "agg.verificato": "File verified (SHA-256 ok).",
    "agg.attesaGioco": "Ready: close the game and the update starts by itself (never updates while the game is open).",
    "agg.installo": "Installing… the launcher closes and reopens by itself.", "agg.bloccato": "Updates paused: \"Stay on this version\" is on (Developer page).",
    "agg.cache": "GitHub is not answering: using the last saved check.", "agg.senzaNote": "No notes for this version.",

    "tempo.adesso": "just now", "tempo.unOra": "an hour ago", "tempo.ieri": "yesterday", "tempo.minuti": "{0} minutes ago", "tempo.ore": "{0} hours ago", "tempo.giorni": "{0} days ago",
  },
};

let linguaAttuale = "it";

function lingua() { return linguaAttuale; }

function impostaLingua(codice) {
  linguaAttuale = TESTI[codice] ? codice : "it";
  document.documentElement.lang = linguaAttuale;
}

/** Restituisce il testo tradotto. Se manca in inglese usa l'italiano. */
function t(chiave, ...valori) {
  let testo = (TESTI[linguaAttuale] && TESTI[linguaAttuale][chiave]) ?? TESTI.it[chiave] ?? chiave;
  valori.forEach((v, i) => { testo = testo.replace("{" + i + "}", v); });
  return testo;
}

/** Traduce tutti gli elementi con data-i18n (testo) e data-i18n-title (suggerimento). */
function applicaTraduzioni(radice = document) {
  radice.querySelectorAll("[data-i18n]").forEach((el) => { el.textContent = t(el.dataset.i18n); });
  radice.querySelectorAll("[data-i18n-title]").forEach((el) => { el.title = t(el.dataset.i18nTitle); });
}
