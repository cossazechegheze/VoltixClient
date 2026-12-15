# Launcher di VoltixClient

Il programma che apri per giocare: scegli la versione, entri con l'account Microsoft e premi **GIOCA**.

## Com'è fatto

```
launcher\
  VoltixClient.csproj     la finestra (WinForms + WebView2) e il "ponte" tra pagina e C#
  App\                    Program, FinestraPrincipale, Ponte, IstanzaSingola, Collegamenti
  Core\                   tutto il lavoro vero (si può provare senza finestra)
    Lanciatore.cs           scarica Minecraft + Legacy Fabric e prepara il processo del gioco
    Accesso\                login Microsoft (MSAL) → Xbox → Minecraft, account cifrati
    ServiziMojang.cs        notizie, skin, "join" per il server Voltix
    ServerVoltix.cs         amici, presenza, cosmetici (vedi docs/API-SERVER.md)
    ConfigModuli.cs         accende/spegne le mod in config/voltixclient.json
    SincronizzatoreMod.cs   copia le nostre mod nell'istanza senza toccare quelle dell'utente
    Aggiornamenti.cs        controlla le release su GitHub (cossazechegheze/VoltixClient)
    Segnalazione.cs         "Segnala un problema": zip con i log ripuliti
    Registro.cs, Sanificatore.cs   log senza dati privati
  wwwroot\                l'interfaccia: HTML + CSS + JS semplici, nessun framework
    js\ponte.js             parla con C#; se apri index.html nel browser usa dati finti
    js\i18n.js              testi in italiano e inglese
    lib\skinview3d\         visualizzatore 3D della skin (licenza MIT, contiene three.js)
  versioni.json           le versioni che il launcher mostra
  profili\                copia di riserva del profilo Legacy Fabric (se il sito non risponde)
  ProvaAvvio\             programma di prova (non distribuito): installa e controlla il classpath
  Test\                   prove automatiche xUnit
  pubblica.ps1            crea il launcher pronto in ..\build\launcher\
```

La pagina viene caricata da `https://app.voltix.example/` (un indirizzo finto che WebView2
collega alla cartella `wwwroot`). Pagina e C# si scambiano messaggi JSON:
`{id, azione, dati}` → `{tipo:"risposta", id, ok, risultato | errore}` e
`{tipo:"evento", nome, dati}` per le notizie che arrivano da sole (avanzamento, gioco chiuso, ...).

Per provare solo la grafica: apri `wwwroot\index.html` con un piccolo server locale
(per esempio `python -m http.server` dentro `wwwroot`) e usa il browser. Senza WebView2 parte
il "ponte finto" con dati inventati.

## Compilare

Serve il .NET SDK 10.

```powershell
dotnet build VoltixClient.slnx            # compila tutto
dotnet test  Test\VoltixClient.Test.csproj
.\pubblica.ps1                            # crea ..\build\launcher\VoltixClient.exe
```

`pubblica.ps1` produce un solo `VoltixClient.exe` (contiene già .NET) più le cartelle
`wwwroot` e `profili`, `versioni.json` e `moduli.json`. Le mod (`*.jar`) le mette
l'installatore nella cartella `mods` accanto all'exe; per le prove si può usare la variabile
`VOLTIX_MODS_DIR`.

Serve **WebView2 Runtime** (già presente su Windows 10/11 aggiornati). Se manca, il launcher
mostra un messaggio con il link per scaricarlo.

### Prova di installazione (senza finestra)

```powershell
$env:VOLTIX_MODS_DIR = "...\VoltixClient\mods-incluse"
dotnet ProvaAvvio\bin\Debug\net10.0-windows\ProvaAvvio.dll C:\temp\prova-voltix --solo-installa
```

Scarica Minecraft 1.8.9 + Legacy Fabric nella cartella indicata, costruisce il comando del gioco
**senza avviarlo** e controlla che ci sia solo la LWJGL di Legacy Fabric. Con `--avvia` avvia
davvero il gioco (con un account finto "Prova", quindi solo in locale).
La stessa prova si può lanciare dentro `dotnet test` impostando `VOLTIX_PROVA_INSTALLAZIONE`
con la cartella di prova (scarica circa 200 MB).

### Smart App Control

Se Windows ha **Smart App Control** acceso, può bloccare i file `.exe`/`.dll` appena compilati e
non firmati ("Un criterio di controllo dell'applicazione ha bloccato il file"). Non è un errore
del codice. Soluzioni: firmare i file con un certificato di firma del codice, oppure provare su
un PC di sviluppo dove Smart App Control è spento. Per la distribuzione la firma è consigliata.

## Dove salva i dati

Tutto in `%APPDATA%\.voltixclient` (la cartella del gioco si può cambiare dalle Impostazioni):

```
assets\  libraries\  versions\  runtime\     condivisi tra le versioni
istanze\voltix\      mods, config, salvataggi dell'edizione Voltix
istanze\vanilla\     Minecraft normale
launcher\            resta SEMPRE qui, anche se cambi la cartella del gioco
  impostazioni.json
  account.dat        account Minecraft (cifrato con DPAPI: si legge solo da questo utente Windows)
  msal.dat           accesso Microsoft (cifrato con DPAPI)
  voltix.dat         gettone del server Voltix (cifrato con DPAPI)
  logs\launcher.log  (a 1 MB diventa launcher.1.log)
  cache\             skin scaricate
```

I dati di WebView2 vanno in `%LOCALAPPDATA%\VoltixClient\WebView2`.

## Privacy

- L'accesso Microsoft si fa **nel browser di sistema**: il launcher non vede mai la password.
- I gettoni Microsoft e Minecraft restano sul PC, cifrati. **Non vengono mai mandati al server
  Voltix**: per farsi riconoscere da Voltix il launcher usa il "join" di Mojang (come fanno i
  server Minecraft), e Voltix riceve solo nome e UUID.
- Nei log non finiscono mai gettoni, riga di comando del gioco o dati dell'account. Ogni riga
  passa dal `Sanificatore`, che toglie anche il nome utente di Windows e i nomi dei giocatori.
- "Segnala un problema" crea uno zip **sul Desktop** e non lo manda da nessuna parte: decidi tu
  a chi darlo. Dentro ci sono solo log ripuliti, gli ultimi 3 crash report e informazioni sul PC
  (Windows, RAM, scheda video).

## Errori di accesso più comuni

| Cosa succede | Messaggio |
| --- | --- |
| Mojang non ha ancora approvato l'app (403) | VoltixClient è in attesa di approvazione da Mojang: riprova tra qualche giorno |
| Account di un minore senza gruppo famiglia (8015dc0e) | chiede a un genitore di aggiungerlo alla famiglia Microsoft |
| Nessun profilo Xbox (8015dc09) | chiede di creare il profilo su xbox.com |
| L'account non ha Minecraft (404) | spiega che serve Minecraft Java Edition |
| Finestra di accesso chiusa | Accesso annullato. |

Le prove in `Test\ProveAccesso.cs` controllano questi casi con un "Internet finto".

## Note

- Gli indirizzi delle API Mojang per caricare/ripristinare la skin non sono documentati
  ufficialmente: li abbiamo presi da minecraft.wiki.
- Gli aggiornamenti si cercano su `github.com/cossazechegheze/VoltixClient`. Se il repository
  o la release non esistono ancora (404) il launcher non mostra nessun errore.
