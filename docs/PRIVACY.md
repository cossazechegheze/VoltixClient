# Informativa sulla privacy di VoltixClient

Ultimo aggiornamento: 15 dicembre 2026 · versione 2.0.0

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
| I cosmetici che scegli | per mostrarli agli altri utenti Voltix |
| La lista dei tuoi amici e delle richieste | per la pagina Amici |

Il server **non salva**: email, password, token, indirizzi IP, posizione, server su cui giochi.
L'indirizzo IP viene usato solo in memoria, per un attimo, per limitare le richieste troppo
frequenti (protezione dagli abusi), e poi dimenticato. I log automatici delle richieste sono spenti.

La tua identità viene verificata con il sistema ufficiale di Mojang (`join` / `hasJoined`):
il token Minecraft va solo a Mojang, il server Voltix non lo riceve mai.

**Come spegnerle:** durante l'installazione togli la spunta "Attiva le funzioni online Voltix",
oppure nel launcher vai in **Impostazioni → Funzioni online Voltix**, oppure nel gioco
(Shift destro → Generale → Funzioni online Voltix). Spente, VoltixClient non contatta mai il
server Voltix per i tuoi dati.

## Cose che VoltixClient scarica sempre (senza mandare dati tuoi)

- **Regole dei server** (`/v1/regole`, file pubblico): quali mod sono vietate su certi server
  (per esempio Hypixel). Se non si scarica, si usa la copia dentro la mod.
- **Aggiornamenti** da GitHub (`api.github.com`, release di questo progetto), controllati con SHA-256.
- **Notizie** di Minecraft da `launchercontent.mojang.com` (le stesse del launcher ufficiale).

## Servizi di altri che usi tramite VoltixClient

Questi servizi hanno le loro informative:

- Accesso Microsoft / Xbox Live: [privacy di Microsoft](https://privacy.microsoft.com/it-it/privacystatement)
- Minecraft e servizi Mojang (gioco, skin, `join`): [privacy di Mojang/Microsoft](https://privacy.microsoft.com/it-it/privacystatement)
- Download di Fabric/Legacy Fabric (maven.fabricmc.net, repo.legacyfabric.net)
- GitHub (aggiornamenti): [privacy di GitHub](https://docs.github.com/it/site-policy/privacy-policies/github-general-privacy-statement)
- Cloudflare (dove gira il server Voltix): [privacy di Cloudflare](https://www.cloudflare.com/it-it/privacypolicy/)

## Dati sul tuo PC

- `%APPDATA%\.voltixclient\launcher\`: impostazioni, account (cifrati con DPAPI), log senza token.
- `%APPDATA%\.voltixclient\istanze\`: mondi, screenshot, impostazioni del gioco e delle mod.
- "Segnala un problema" crea uno zip **sul tuo Desktop** con i log ripuliti (senza token né dati
  personali): non lo manda a nessuno, lo condividi tu se vuoi.

Il disinstallatore toglie tutto, chiedendo prima se vuoi tenere mondi e screenshot.

## Cancellare i dati dal server

Spegni le funzioni online e scrivi una richiesta nella pagina
[Issues del progetto](https://github.com/cossazechegheze/VoltixClient/issues) (senza scrivere
dati personali): i tuoi dati (UUID, nome, cosmetici, amici) vengono cancellati. Inoltre il server
cancella da solo, ogni notte, le richieste di amicizia più vecchie di 30 giorni.
