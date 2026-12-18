# Informativa sulla privacy di VoltixClient

Ultimo aggiornamento: 18 dicembre 2026 · versione 2.0.4

VoltixClient è un progetto open source gratuito (licenza MIT). Questa pagina spiega, in parole
semplici, quali dati passano da dove.

## In breve

- **Password:** VoltixClient non le vede mai. L'accesso si fa sulla pagina ufficiale di Microsoft.
- **Token di accesso** (Microsoft, Xbox, Minecraft): restano **solo sul tuo PC**, cifrati con la
  protezione di Windows (DPAPI). Non finiscono mai nei log e non vengono mai mandati al server Voltix.
- **Server Voltix:** riceve solo ciò che serve alle funzioni online, ed è possibile **spegnerlo**.

## Funzioni online Voltix (si possono spegnere)

Le funzioni online sono: amici, cosmetici (per esempio il mantello) e il logo Voltix accanto al
nome degli altri utenti VoltixClient. Quando sono **attive**, il launcher e la mod parlano con
`https://voltix.cossazechegheze.com` (Cloudflare Workers + database D1) e il server salva **solo**:

| Dato | Perché |
| --- | --- |
| UUID e nome del tuo account Minecraft | per riconoscerti |
| Data e ora dell'ultima presenza online | per mostrare agli amici se sei online |
| Versione del launcher (es. 2.0.1) | per sapere quante persone usano ogni versione |
| I cosmetici che scegli | per mostrarli agli altri utenti Voltix |
| La lista dei tuoi amici e delle richieste | per la pagina Amici |

Il server **non salva**: email (tranne quella dei developer, vedi sotto), password, token, indirizzi IP,
posizione, server su cui giochi.
L'indirizzo IP viene usato solo in memoria, per un attimo, per limitare le richieste troppo
frequenti (protezione dagli abusi), e poi dimenticato. I log automatici delle richieste sono spenti.

La tua identità viene verificata con le firme digitali di Mojang: il launcher chiede a Mojang il tuo
"certificato giocatore" (lo stesso che Minecraft usa per la chat) e manda al server Voltix solo la
chiave **pubblica**, le firme di Mojang e il tuo profilo pubblico (UUID e nome). Il token Minecraft
va solo a Mojang e la chiave privata resta sul tuo PC: il server Voltix non riceve mai nessun token
e non salva certificati né firme.

Dalla 2.0.4 la mod non rifà questa verifica: quando premi GIOCA il launcher le passa la **sessione
Voltix** già verificata (solo in memoria, al processo del gioco, mai su disco né nei log).
Se la mod non riesce a collegarsi manda al server una **diagnosi anonima** (il passo che non va, il
motivo tecnico, la versione della mod e di Java: niente UUID, nome, token o IP). Il server non la salva
nel database: la scrive solo nel log tecnico del momento, per capire i problemi.

**Come spegnerle:** durante l'installazione togli la spunta "Attiva le funzioni online Voltix",
oppure nel launcher vai in **Impostazioni → Funzioni online Voltix**, oppure nel gioco
(Shift destro → Generale → Funzioni online Voltix). Spente, VoltixClient non contatta mai il
server Voltix per i tuoi dati.

## Developer di VoltixClient (solo per chi sviluppa il progetto)

Dalla 2.0.1 il launcher ha una pagina **Developer**, visibile solo alle persone che sviluppano
VoltixClient. Per riconoscerle:

- Al login Microsoft il launcher chiede anche il permesso **"email"** (OpenID). Microsoft rilascia
  un **ID token** firmato per la nostra app.
- Il launcher manda questo ID token al server Voltix **solo** per le funzioni Developer (e per
  controllare, all'accesso, se l'account è un developer). Il server controlla la firma con le chiavi
  pubbliche ufficiali di Microsoft, l'app a cui è destinato, chi l'ha emesso e la scadenza; solo dopo
  legge l'email. L'ID token **non viene mai salvato** (né sul server né su disco) e **non va mai nei log**.
- Il server salva **solo** l'email dei developer, un'impronta (hash SHA-256) dell'identificativo del
  loro account Microsoft (per evitare che un altro account con la stessa email prenda il loro posto)
  e il **registro dei cambi** (chi ha aggiunto o tolto chi, e quando).
- Dalla 2.0.3, **solo per i developer**, il server salva anche il **collegamento tra l'email e il loro
  account Minecraft** (UUID; il nome si legge dall'elenco degli utenti Voltix e si aggiorna da solo) e la
  scelta **"Mostra la mia corona"**. Il collegamento si crea in automatico solo quando nella stessa
  richiesta arrivano l'ID token Microsoft e la sessione Voltix verificata con le firme di Mojang.
  Serve per mostrare il nome Minecraft nella pagina Developer e la corona sul nametag in gioco.
  Agli altri giocatori il server dice solo "questo UUID ha la corona", mai l'email.
- Dalla 2.0.4 il launcher chiede al server se l'account è un developer (`/v1/canale`), per sapere se
  proporre anche le versioni **beta**. Il server risponde solo sì o no. Quando un developer preme
  **Pubblica**, nel registro dei cambi resta chi l'ha fatto, quale versione e quando.
- Per **tutti gli altri** l'email non viene chiesta dal server e **non viene mai salvata**: il server
  controlla il token, vede che l'email non è nell'elenco dei developer e la dimentica subito.

Sul tuo PC il launcher ricorda solo un identificativo opaco dell'ultimo account Microsoft (non è
l'email) in `impostazioni.json`, per poter fare il controllo anche quando Xbox o Minecraft danno errore.

## Cose che VoltixClient scarica sempre (senza mandare dati tuoi)

- **Regole dei server** (`/v1/regole`, file pubblico): quali mod sono vietate su certi server
  (per esempio Hypixel). Se non si scarica, si usa la copia dentro la mod.
- **Aggiornamenti** da GitHub (`api.github.com`, release di questo progetto), all'avvio e ogni 6 ore
  (le beta solo per i developer).
  Il launcher non installa mai niente da solo: chiede a te, e prima controlla l'impronta SHA-256.
- **Notizie di VoltixClient** dal server Voltix (`/v1/notizie`, pubbliche), se le funzioni online sono attive.
- **Notizie** di Minecraft da `launchercontent.mojang.com` (le stesse del launcher ufficiale).

## Servizi di altri che usi tramite VoltixClient

Questi servizi hanno le loro informative:

- Accesso Microsoft / Xbox Live: [privacy di Microsoft](https://privacy.microsoft.com/it-it/privacystatement)
- Minecraft e servizi Mojang (gioco, skin, `join`): [privacy di Mojang/Microsoft](https://privacy.microsoft.com/it-it/privacystatement)
- Download di Fabric/Legacy Fabric (maven.fabricmc.net, repo.legacyfabric.net)
- GitHub (aggiornamenti): [privacy di GitHub](https://docs.github.com/it/site-policy/privacy-policies/github-general-privacy-statement)
- Cloudflare (dove gira il server Voltix): [privacy di Cloudflare](https://www.cloudflare.com/it-it/privacypolicy/)

## Dati sul tuo PC

- `%APPDATA%\.voltixclient\launcher\`: impostazioni, account (cifrati con DPAPI), log senza token,
  ultima risposta di GitHub sugli aggiornamenti (`cache-aggiornamenti.json`).
- Se l'accesso non riesce, il log contiene una **diagnosi** dell'errore (tipo, codici HTTP/Xbox/Microsoft,
  inizio della risposta del server) ripulita da token, codici di autorizzazione, email e nomi.
  "Copia dettagli" copia lo stesso testo ripulito: lo mandi tu, se vuoi.
- `%APPDATA%\.voltixclient\istanze\`: mondi, screenshot, impostazioni del gioco e delle mod.
- "Segnala un problema" crea uno zip **sul tuo Desktop** con i log ripuliti (senza token né dati
  personali): non lo manda a nessuno, lo condividi tu se vuoi.

Il disinstallatore toglie tutto, chiedendo prima se vuoi tenere mondi e screenshot.

## Cancellare i dati dal server

Spegni le funzioni online e scrivi una richiesta nella pagina
[Issues del progetto](https://github.com/cossazechegheze/VoltixClient/issues) (senza scrivere
dati personali): i tuoi dati (UUID, nome, cosmetici, amici) vengono cancellati. Inoltre il server
cancella da solo, ogni notte, le richieste di amicizia più vecchie di 30 giorni.
