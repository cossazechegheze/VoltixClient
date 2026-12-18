# Checklist di release — VoltixClient 2.0.4

Ogni funzione del launcher e della mod: come si prova, risultato, e se la prova è **automatica**
o **manuale**.

## Come si prova

- **Automatiche su GitHub** (workflow `Build`, ad ogni push e tag). Se una fallisce, il job si
  ferma e **la release non parte**: il job Windows aspetta anche le prove del server.
  - Server: `npx tsc --noEmit` e `npm test` (132 prove, database D1 finto).
  - Launcher: `dotnet test` (102 prove).
  - Mod: `gradlew build`, che comprende `test` (9 prove sul disegno del mirino).
  - Autoverifica del launcher pubblicato (`--autoverifica`): archivio cifrato DPAPI, impostazioni, config delle mod.
  - Prova di installazione del gioco (`--prova-installazione`): scarica e prepara Voltix Edition e Vanilla, controlla le impronte, il classpath e i natives.
  - Il jar della release deve essere quello provato con input veri (`docs/jar-provato.sha256`, jar riproducibile).
- **Input veri** (`tools/ProvaInput`, sul PC, serve uno schermo). Avvia il gioco con il jar ESATTO
  della release, preparato dal launcher come fa GIOCA (`VoltixClient.exe --prepara-gioco <dati> <comando.json>`),
  e lo usa con tastiera e mouse veri di Windows, con uno screenshot prima e dopo ogni azione:
  ```powershell
  dotnet tools\ProvaInput\bin\Release\net10.0-windows\ProvaInput.dll <comando.json> <cartella-risultati> --server http://127.0.0.1:8787
  ```
  Il server Voltix di prova gira in locale (`npx wrangler dev --local`, MODALITA_PROVA). Sicurezza:
  la prova non preme niente se davanti non c'è la finestra del gioco, e in quel caso si ferma.
  **Non usare il PC mentre gira.** Rapporti: `docs/prove-input-2.0.4/`.
- **Manuale**: una persona con un account vero (non si usano mai account veri nelle prove automatiche).

Legenda: ✅ riuscita · ⏳ da provare a mano prima di "Pubblica" · A = automatica · I = input veri · M = manuale

## Risultati delle prove con input veri (2.0.4, jar `81411a04…3f74`)

| Configurazione | Risultato |
|---|---|
| Config pulita (quella che scrive un launcher appena installato) | ✅ 80 su 80 ([rapporto](prove-input-2.0.4/config-pulita.md)) |
| Config vecchia stile 2.0.0, migrata | ✅ 80 su 80 ([rapporto](prove-input-2.0.4/config-vecchia-migrata.md)); dopo la partita "croce_punto", dimensione 7 e spessore 1,5 sono rimasti, mentre le impostazioni nuove e la Hurt Cam sono state aggiunte |

Bug trovati da queste prove e corretti prima della beta:
- Un carattere senza tasto (lettere accentate o "/" scritti come caratteri Unicode) faceva chiudere il gioco: `Keyboard.getKeyName(303)`.
- Due tasti diversi premuti entro circa 16 ms: il secondo veniva ignorato dal filtro "tasto consegnato due volte".
- Un codice tasto fuori dalla tastiera salvato nelle impostazioni dei tasti poteva far chiudere il gioco: ora viene rifiutato.

## Mod (in gioco)

| Funzione | Come si prova | Risultato | Tipo |
|---|---|---|---|
| Menu principale Voltix (Giocatore singolo, Multigiocatore, Opzioni, X) | clic veri su ogni pulsante | ✅ | I |
| Shift destro nel menu principale: NON apre il menu | tasto vero | ✅ | I |
| Shift destro in partita apre il menu, che resta aperto; Esc e Shift destro lo chiudono | tasti veri | ✅ | I |
| Chat con lettere accentate senza chiusura del gioco | T, testo Unicode, Invio | ✅ | I |
| H nasconde/mostra l'HUD | tasto vero | ✅ | I |
| Zoom tenendo premuto C | tasto tenuto | ✅ | I |
| F5 (tre visuali) | tasto vero | ✅ | I |
| Freelook (Alt sinistro tenuto + mouse) | tasto tenuto e mouse | ✅ | I |
| Ricerca Ctrl+K | Ctrl+K, testo, Backspace | ✅ | I |
| Card: clic accende/spegne, clic destro apre le impostazioni | clic veri | ✅ | I |
| Cursori (trascinamento) | trascinamento vero di "Livello zoom" e "Intensità" | ✅ | I |
| Modifica HUD (trascinare un elemento, Fatto) | trascinamento vero | ✅ | I |
| Collegamento al server Voltix (sessione dal launcher) | log "Server Voltix: collegato" | ✅ | I |
| Nametag: corona, logo, nome in F5 (developer finto sul server di prova) | screenshot e stato | ✅ | I |
| "Mostra la mia corona" spenta: sparisce per tutti; riaccesa: torna | clic vero, secondo utente Voltix finto | ✅ | I |
| Motivo preciso nel log se la mod non è collegata | prova automatica del server (`/v1/diagnosi`) e lettura del codice | ✅ | A |
| Accesso con firme Mojang dalla mod (certificato vero) | serve un account vero | ⏳ | M |
| Editor mirino: penna, gomma (clic destro), Annulla | clic veri, celle lette dal gioco | ✅ | I |
| Editor mirino: linea, cerchio, specchio a quadranti | trascinamenti veri | ✅ | I |
| Editor mirino: colore #RRGGBB, Salva, anteprima salvata, Copia/Incolla | clic e testo veri, appunti di Windows | ✅ | I |
| Mirino in partita uguale al disegno e centrato | confronto pixel per pixel (225 celle) dello screenshot | ✅ | I |
| "Mostra in terza persona" acceso/spento | screenshot in F5 | ✅ | I |
| Codice mirino, specchi, linea, cerchio (logica) | `DisegnoMirinoTest` (9 prove) | ✅ | A |
| Mirino con altre scale dell'interfaccia (Piccola/Normale/Grande/Auto) | cambia la scala nelle Opzioni video e guarda il mirino | ⏳ | M |
| Cestino nei mirini salvati | clic sul cestino | ⏳ | M |
| Hurt Cam 0%: nessuna inclinazione quando uno zombie colpisce | zombie vero, inclinazione letta dal gioco | ✅ (0°) | I |
| Hurt Cam 100%: inclinazione come in vanilla | zombie vero | ✅ (14°) | I |
| Hurt Cam bloccata su Hypixel | regole (`regole.json`) e prove del server | ✅ | A |
| Le altre mod (FPS, CPS, Ping, Keystrokes, Armatura, Orologio, Coordinate, Effetti, Item/Potion Counter, Saturazione, Combo, Playtime, Indirizzo server, Block Outline, Fullbright, Hit Color, Motion Blur, Particle Changer, Item Physics, TNT Countdown, Shiny Pots, 3D Skins, Glint Color, Heavy Capes, Nametags, Waypoints, Chat, Tab Editor) | accese una a una in un mondo, guardando che funzionino | ⏳ (non cambiate nella 2.0.4) | M |
| Mod bloccate su Hypixel si spengono da sole | entra su Hypixel con un account vero | ⏳ | M |
| Migrazione config vecchia | config stile 2.0.0 + partita con input veri | ✅ | I |

## Launcher

| Funzione | Come si prova | Risultato | Tipo |
|---|---|---|---|
| Login Microsoft ufficiale, più account | account vero | ⏳ | M |
| Token cifrati con DPAPI, mai nei log | autoverifica + prove del Sanificatore | ✅ | A |
| Download del gioco (impronte, file temporanei, 3 tentativi) | prova di installazione | ✅ | A |
| GIOCA Voltix Edition: prepara l'istanza e mette il jar giusto | `--prepara-gioco` + impronta del jar nell'istanza | ✅ | I |
| GIOCA Vanilla | prova di installazione (comando) | ✅ | A |
| Il launcher passa la sessione Voltix alla mod (VOLTIX_SESSIONE) | prova con input veri: mod collegata "sessione del launcher" | ✅ | I |
| Ripara installazione | prova di installazione + clic manuale | ✅ / ⏳ clic | A/M |
| Pagina Mod (interruttori) | config scritta dal launcher letta dalla mod | ✅ | I |
| Skin (carica/ripristina), Amici, Notizie | account vero | ⏳ | M |
| Aggiornamenti: pulsante "Aggiorna", progresso, SHA-256, riavvio | prove (`Aggiornamenti_PulsanteAggiorna`, impronta, cache) + aggiornamento vero da 2.0.4 a una beta successiva | ✅ / ⏳ | A/M |
| Beta solo ai developer, avviso "Versione beta" | `Aggiornamenti_BetaSoloPerIDeveloper` + server `/v1/canale` | ✅ | A |
| Nessuna chiave GitHub nel launcher | `Pubblica_NessunaChiaveGitHubNelLauncher` | ✅ | A |
| Developer: elenco, aggiungi, togli me, registro, corona | prove del server + clic manuali | ✅ / ⏳ | A/M |
| Developer → Versioni: beta in attesa, "Pubblica", conferma | prove del server (`versioni.test.ts`) + clic manuale | ✅ / ⏳ | A/M |
| Developer: statistiche, notizie, regole, diagnostica | prove del server | ✅ | A |

## Server Voltix

| Funzione | Come si prova | Risultato | Tipo |
|---|---|---|---|
| Accesso con firme Mojang, sfida monouso | `firme.test.ts` | ✅ | A |
| Developer con ID token Microsoft | `sviluppatori.test.ts` | ✅ | A |
| Canale beta solo ai developer | `versioni.test.ts` | ✅ | A |
| "Pubblica" rifiutata senza verifica developer | `versioni.test.ts` | ✅ | A |
| Chiave GitHub mancante o scaduta: messaggio chiaro, niente cambia | `versioni.test.ts` | ✅ | A |
| Pubblicazione scritta nel registro (chi, versione, quando) | `versioni.test.ts` | ✅ | A |
| Diagnosi anonima della mod | `varie.test.ts` | ✅ | A |
| Regole (Hurt Cam bloccata su Hypixel) | `regole-notizie.test.ts` | ✅ | A |

## Prima di premere "Pubblica" (Liam)

1. Installa la beta 2.0.4 (Setup dalla pagina della pre-release).
2. Accedi con il tuo account e premi GIOCA: in partita, Shift destro apre il menu.
3. F5: sopra la tua testa ci sono corona, logo e nome. Spegni e riaccendi "Mostra la mia corona".
4. Prova l'editor del mirino e guardalo in partita con le varie scale dell'interfaccia (Opzioni → Video).
5. Prova la Hurt Cam a 0% e a 100% (fatti colpire da uno zombie).
6. Entra su Hypixel: la Hurt Cam deve spegnersi da sola.
7. Se è tutto a posto: pagina Developer → Versioni → **Pubblica** → conferma.
