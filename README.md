# VoltixClient

Launcher e mod per **Minecraft 1.8.9** (Legacy Fabric), tutto in italiano: un launcher moderno
con account Microsoft, un menu principale nuovo, 32 mod estetiche e informative, amici e
cosmetici tramite il server Voltix.

> **Solo funzioni estetiche o informative, ammesse su Hypixel.** Niente vantaggi di gioco,
> niente macro, autoclicker o manipolazione dei pacchetti. Sui server Hypixel le mod che non
> rientrano chiaramente nelle categorie permesse (per esempio Freelook) si spengono da sole.

**Scarica:** [ultima versione](https://github.com/cossazechegheze/VoltixClient/releases/latest) ·
**Privacy:** [docs/PRIVACY.md](docs/PRIVACY.md) ·
**Code signing policy:** [sezione qui sotto](#code-signing-policy)

## Cosa c'è dentro

**Launcher** (`VoltixClient.exe`): Home ("Pronto quando vuoi."), scelta versione e
Vanilla / **Voltix Edition**, pulsante GIOCA con i passaggi, notizie di Minecraft, scheda
account e memoria; pagine **Amici, Cosmetici, Skin** (vista 3D/2D e caricamento),
**Versioni, Mod** (interruttori), **Impostazioni** (memoria, Java, risoluzione, cosa fare
all'avvio del gioco, lingua, cartella dati, funzioni online, aggiornamenti) e **Account**
(più account Microsoft). "Segnala un problema" crea sul Desktop uno zip di log ripuliti.

**Mod** (Voltix Edition = 1.8.9 + Fabric Loader + Legacy Fabric API + legacy-fixes + VoltixClient):

- Menu principale nuovo: sfondo, logo, Singleplayer/Multiplayer, account con "Cambia account",
  link al progetto, Opzioni ed Esci.
- **Shift destro** (solo in partita) apre il menu Voltix: card delle mod, profili, tasti, temi,
  editor dell'HUD.
- **32 mod:** FPS, CPS, Ping HUD, Keystrokes, Armatura, Clock HUD, Coordinate, Effetti attivi,
  Item Counter, Potion Counter, Saturation, Combo Counter, Playtime, Server Address, Zoom, Mirino,
  Block Outline, Fullbright, Freelook, Hit Color, Motion Blur, Particle Changer, Item Physics,
  TNT Countdown, Shiny Pots, 3D Skins, Glint Color, Heavy Capes, Nametags, Waypoints, Chat, Tab Editor.
- Logo Voltix accanto al nome degli utenti VoltixClient (sopra la testa e nel Tab), si può nascondere.
- **Regole dei server:** file scaricato dal server Voltix + copia di riserva nella mod. Una mod
  vietata mostra un lucchetto grigio e "Non consentita su questo server", e torna quando esci.

**Server Voltix** (`server/`): Cloudflare Workers + D1 su `https://voltix.cossazechegheze.com`.
Verifica l'identità con le firme digitali di Mojang (certificato del giocatore + profilo firmato), senza mai ricevere token. Salva solo
UUID/nome, ultima presenza, cosmetici e amici. API: [docs/API-SERVER.md](docs/API-SERVER.md).

## Architettura

```
VoltixClient/
  launcher/            Launcher C# .NET 10 (WinForms + WebView2), un solo exe "self-contained"
    App/               finestra senza bordi, ponte JavaScript <-> C#
    Core/              accesso Microsoft (MSAL + CmlLib), avvio del gioco (CmlLib.Core),
                       account cifrati (DPAPI), aggiornamenti (GitHub + SHA-256), server Voltix
    wwwroot/           l'interfaccia (HTML/CSS/JS, skinview3d per la skin 3D)
    Test/ ProvaAvvio/  prove automatiche (xUnit) e prova di installazione del gioco
  src/main/java/       la mod (Legacy Fabric, Yarn 1.8.9, mixin spiegati nel codice)
    core/              logica senza classi di Minecraft (config, moduli, tasti, animazioni)
    moduli/            le 32 mod (hud/, visuali/, utilita/)
    gui/               menu Voltix, menu principale, editor HUD
    rete/              server Voltix e regole dei server
    mixin/             i punti dove la mod si aggancia a Minecraft
  server/              Cloudflare Worker (TypeScript) + migrazioni D1 + prove (Vitest)
  app/installer/       Installa.cs: installer, disinstallatore e migrazione dalla 1.x
  mods-incluse/        Legacy Fabric API 1.13.3 e legacy-fixes 1.0.1 (Apache-2.0)
  tools/costruisci.ps1 build completa
  .github/workflows/   build automatica, prove e release (firma SignPath facoltativa)
```

Come lavorano insieme: l'installer copia launcher e mod in `%LOCALAPPDATA%\VoltixClient`.
Il launcher scarica Minecraft, Java e Fabric dai server ufficiali in `%APPDATA%\.voltixclient`
(cartelle di gioco separate: `istanze\voltix` e `istanze\vanilla`), copia le mod nell'istanza,
scrive le scelte della pagina Mod in `config\voltixclient.json` e avvia il gioco. Il token
Minecraft va solo al gioco e a Mojang.

## Ricostruire tutto (un comando)

Servono **JDK 21** (in `JAVA_HOME`) e **.NET SDK 10**; l'installer si compila con `csc.exe` di Windows.

```powershell
.\build.bat
```

Risultato in `dist\`: `VoltixClient-Setup-<versione>.exe`, `VoltixClient-<versione>-installazione-alternativa.zip`
e `SHA256SUMS.txt`. La versione si cambia in `gradle.properties`, `launcher/VoltixClient.csproj`
e `app/installer/Installa.cs`.

Altri comandi utili:

```powershell
.\gradlew.bat runClient -PvoltixProva=completa                 # prova automatica della mod nel gioco
dotnet test launcher\Test\VoltixClient.Test.csproj             # prove del launcher
cd server; npm ci; npm test                                    # prove del server
cd server; npx wrangler deploy                                 # pubblica il server
```

## Code signing policy

I programmi Windows di VoltixClient sono costruiti solo da questo repository, con GitHub Actions
su macchine di GitHub (`.github/workflows/build.yml`). Si firmano solo i file nostri
(`VoltixClient.exe`, `Disinstalla.exe`, l'installer); le librerie di altri progetti open source
incluse non vengono firmate da noi.

Quando la firma sarà attiva: *Free code signing provided by [SignPath.io](https://about.signpath.io),
certificate by [SignPath Foundation](https://signpath.org).*

- Committers e reviewers: [cossazechegheze](https://github.com/cossazechegheze)
- Approvers: [cossazechegheze](https://github.com/cossazechegheze)

Privacy: VoltixClient non trasferisce informazioni ad altri sistemi in rete se non per le
funzioni descritte nell'[informativa sulla privacy](docs/PRIVACY.md), che si possono spegnere
durante l'installazione e nelle impostazioni.

Stato attuale: i file della 2.0.0 **non sono ancora firmati**. Sui PC con il Controllo
intelligente delle app attivo Windows può bloccarli. Come chiedere la firma gratuita:
[docs/FIRMA-SIGNPATH.md](docs/FIRMA-SIGNPATH.md).

## Versioni usate

| Componente | Versione | Note |
| --- | --- | --- |
| Minecraft | 1.8.9 | |
| Fabric Loader | 0.20.1 | con le librerie LWJGL 2.9.4 di Legacy Fabric |
| Legacy Fabric API | 1.13.3 (nel gioco) / 1.13.5 (per compilare) | dalla 1.14 serve Ornithe `osl-core`, che non è incluso: va in crash |
| legacy-fixes | 1.0.1 | |
| Yarn / Loom | build 604 / 1.16-SNAPSHOT | |
| .NET | 10 (LTS) | launcher self-contained, non serve installarlo |
| CmlLib.Core / Auth.Microsoft | 4.1.0 / 3.5.2 | |
| MSAL.NET | 4.93.0 | app Entra "VoltixClient", autorità `consumers` |
| WebView2 SDK | 1.0.4402.50 | il motore WebView2 è quello di Windows |
| skinview3d | 3.4.2 | |
| Wrangler / Node | 4.x / 24 | server su piano gratuito Cloudflare |

## Differenze dalle istruzioni (e perché)

- **Archivio account:** al posto di `XboxAuthNet.Game.WindowsSecurity` c'è un archivio cifrato
  scritto qui (`ArchivioProtetto`, DPAPI), perché quella DLL veniva bloccata dal Controllo
  intelligente delle app.
- **LWJGL:** CmlLib metteva insieme LWJGL di Mojang e di Legacy Fabric; il launcher toglie i
  6 doppioni. Il jar `lwjgl-platform` di Legacy Fabric contiene solo i file nativi e non si scarica.
- **Accesso con risposta 403:** finché Mojang non approva l'app, il launcher mostra
  "VoltixClient è in attesa di approvazione da Mojang: riprova tra qualche giorno".
- **Un solo programma per installare e disinstallare:** `Disinstalla.exe` è lo stesso file
  dell'installer piccolo; si comporta da disinstallatore per il suo nome.
- **Log del server:** i log automatici di Cloudflare sono spenti (potrebbero contenere l'IP);
  restano solo i messaggi di errore del codice.
- **Funzioni online spegnibili** (installer, launcher, gioco): richiesto da SignPath e più rispettoso.
- **Account dalla versione 1.x:** Prism li salvava in un formato suo, quindi dopo l'aggiornamento
  bisogna rifare l'accesso Microsoft una volta. Mondi, screenshot e impostazioni passano da soli.

## Licenza

MIT: vedi [LICENSE](LICENSE). Componenti di altri progetti e le loro licenze: `app/licenze/`.

VoltixClient non è un prodotto ufficiale di Minecraft. Non è approvato da Mojang o Microsoft,
né associato a loro.
