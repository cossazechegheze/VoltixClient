# API del server Voltix (v1)

Indirizzo: `https://voltix.cossazechegheze.com` (in sviluppo: `http://127.0.0.1:8787`).
Tutte le risposte sono JSON (`Content-Type: application/json; charset=utf-8`), tranne `/v1/cosmetici/mantello.png`.
Errori: `{"errore": "<codice>", "messaggio": "<testo in italiano>"}` con stato HTTP 400/401/403/404/409/429/500.

## Regole sulla privacy
- Il server salva SOLO: UUID e nome Minecraft, ultima presenza, cosmetici scelti, richieste e liste di amici, notizie.
- Mai email, mai indirizzi IP salvati (l'IP serve solo in memoria per i limiti anti-abuso), mai token Microsoft/Minecraft.
- Developer (dalla 2.0.1): il server salva l'email SOLO dei developer (serve per riconoscerli),
  un'impronta SHA-256 dell'ID del loro account Microsoft (il `sub`, mai salvato in chiaro) e il registro
  dei cambi dei developer (chi ha aggiunto/tolto chi e quando). Le email dei giocatori normali non vengono
  mai chieste né salvate. Gli ID token Microsoft vengono controllati e buttati: mai salvati, mai scritti nei log.
- Il "token Voltix" restituito dopo la verifica NON è salvato nel database: è firmato con HMAC-SHA256
  usando il segreto `SEGRETO_TOKEN` (impostato con `wrangler secret put`). Dura 30 giorni.

## Identità
1. `POST /v1/auth/inizia` corpo `{"nome": "Steve"}` → `{"serverId": "<40 caratteri esadecimali>", "scadeTra": 120}`
   Dalla 2.0.3 il serverId è **casuale e monouso**: il server lo salva (tabella `sfide`) per 2 minuti e lo
   **cancella appena viene usato** in `/v1/auth/verifica`, anche se la verifica non riesce. Una sfida
   sconosciuta, già usata, scaduta o chiesta per un altro nome → 401 `sfida_non_valida` con `dettaglio`
   `sfida_usata_o_sconosciuta`, `sfida_scaduta` o `sfida_altro_nome`.

### Metodo principale (dalla 2.0.3): firme di Mojang
I server di Mojang rispondono **403** a tutte le richieste che arrivano da Cloudflare Workers
(provato il 17/12/2026: `hasJoined`, profili, `publickeys`), quindi il server non può chiamare Mojang.
Verifica invece, senza rete, tre firme con le chiavi **pubbliche** di Mojang
(`src/chiavi-mojang.json`, da `https://api.minecraftservices.com/publickeys`):

2. Il client chiede a Mojang il suo certificato: `POST https://api.minecraftservices.com/player/certificates`
   con `Authorization: Bearer <token Minecraft>` (il token va SOLO a Mojang). La chiave privata resta sul PC.
3. Il client legge il profilo pubblico firmato: `GET https://sessionserver.mojang.com/session/minecraft/profile/<uuid>?unsigned=false`.
4. `POST /v1/auth/verifica` corpo:
   `{"nome","serverId","uuid","chiavePubblica":"<DER X.509 base64>","scadenzaChiave":<ms>,"firmaMojang":"<publicKeySignatureV2>","firmaSfida":"<base64>","textures":{"valore","firma"}}`
   - `firmaMojang`: SHA1withRSA di Mojang (chiavi `playerCertificateKeys`) su UUID (16 byte) + scadenza in ms
     (8 byte big endian) + chiave pubblica DER — lo stesso formato di Minecraft/Velocity;
   - `firmaSfida`: SHA256withRSA della chiave del giocatore sul testo `voltix-accesso:<serverId>:<uuid>`.
     Dimostra che il client possiede la **chiave privata** del certificato: un certificato copiato da un
     altro giocatore (che è pubblico) non basta, e la sfida monouso impedisce di riusare una risposta vecchia;
   - `textures`: firma SHA1withRSA di Mojang (chiavi `profilePropertyKeys`); dentro ci sono `profileId`
     (deve essere l'UUID), `profileName` (deve essere il nome della sfida) e `timestamp` (massimo 1 giorno).
   Tutto giusto → `{"token","uuid","nome","metodo":"firme"}`. Altrimenti 401 `non_verificato` con
   `dettaglio` (`certificato_scaduto`, `firma_certificato`, `firma_sfida`, `firma_profilo`, `profilo_diverso`,
   `profilo_vecchio`, `nome_diverso`).

### Metodo vecchio (fino alla 2.0.2, ancora accettato)
2. Il client chiama Mojang: `POST https://sessionserver.mojang.com/session/minecraft/join`
   `{"accessToken": "...", "selectedProfile": "<uuid senza trattini>", "serverId": "<serverId>"}`
   (il token va SOLO a Mojang, mai a Voltix).
3. `POST /v1/auth/verifica` corpo `{"nome": "Steve", "serverId": "..."}`
   Il server controlla (e consuma) la sfida monouso, poi chiama
   `GET https://sessionserver.mojang.com/session/minecraft/hasJoined?username=<nome>&serverId=<serverId>`.
   200 con `{"id","name"}` → registra/aggiorna l'utente → `{"token": "...", "uuid": "<32 hex>", "nome": "Steve"}`.
   204/altro → 401 `non_verificato` con `dettaglio` = `mojang_http_<codice>` (da Cloudflare di solito `mojang_http_403`).

Le richieste protette usano l'intestazione `Authorization: Bearer <token Voltix>`.
UUID sempre in formato 32 caratteri esadecimali minuscoli, senza trattini.

## Funzioni protette
| Metodo e percorso | Corpo / parametri | Risposta |
|---|---|---|
| `POST /v1/presenza` | `{}` oppure `{"versioneLauncher":"2.0.1"}` | `{"ok":true,"richiesteInArrivo":n}` (aggiorna l'ultima presenza; i client lo chiamano ogni 2 minuti). La versione (formato `n.n.n`, max 3 cifre per numero) viene salvata per le statistiche; corpo vuoto o sbagliato = come prima. Il database si aggiorna al massimo una volta al minuto per utente. |
| `POST /v1/utenti/controlla` | `{"uuids":["...", ...]}` (max 100) | `{"voltix":{"<uuid>":{"logo":true,"mantello":false,"corona":false}}}` solo per chi usa VoltixClient; chi ha spento il logo ha `logo:false`. `corona:true` SOLO per i developer collegati che la mostrano (lo decide il server) |
| `GET /v1/amici` | | `{"amici":[{"uuid","nome","online","ultimaPresenza"}],"ricevute":[{"uuid","nome","data"}],"inviate":[{"uuid","nome","data"}]}` (online = presenza negli ultimi 3 minuti; date in millisecondi) |
| `GET /v1/amici/cerca?nome=abc` | min 2 caratteri | `{"risultati":[{"uuid","nome"}]}` (max 10, solo utenti Voltix, inizio del nome, senza sé stessi) |
| `POST /v1/amici/richiesta` | `{"nome":"Alex"}` | `{"ok":true,"stato":"inviata"}` o `"stato":"amici"` se l'altro ti aveva già chiesto (accettazione automatica) |
| `POST /v1/amici/accetta` | `{"uuid":"..."}` | `{"ok":true}` |
| `POST /v1/amici/rifiuta` | `{"uuid":"..."}` | `{"ok":true}` |
| `POST /v1/amici/rimuovi` | `{"uuid":"..."}` | `{"ok":true}` (toglie l'amicizia o annulla una richiesta inviata) |
| `GET /v1/cosmetici` | | `{"disponibili":[{"id":"logo","nome":"Logo Voltix sul nome"},{"id":"mantello","nome":"Mantello Voltix"}],"scelti":{"logo":true,"mantello":false},"corona":null}` (`corona`: null se non sei un developer collegato, altrimenti true/false) |
| `POST /v1/corona` | `{"visibile":bool}` | `{"ok":true,"corona":bool}` — "Mostra la mia corona": cambia SOLO la corona del developer collegato all'UUID del tuo token. Chi non è developer: 403 `non_developer` |
| `POST /v1/cosmetici` | `{"logo":bool,"mantello":bool}` (anche uno solo) | `{"ok":true,"scelti":{...}}` |

## Funzioni pubbliche
| Metodo e percorso | Risposta |
|---|---|
| `GET /v1/stato` | `{"ok":true,"versione":"2.0.1"}` |
| `GET /v1/regole` | regole dei server (sotto): quelle salvate dai developer nel database, altrimenti quelle predefinite di `src/regole.json`. `Cache-Control: public, max-age=300` |
| `GET /v1/notizie` | `{"notizie":[{"id","titolo","testo","data","link","immagine"}]}` (max 10, le più recenti) |
| `GET /v1/cosmetici/mantello.png` | immagine PNG 64x32 del mantello Voltix |

## Funzioni dei developer (dalla 2.0.1)
Ogni richiesta deve avere l'intestazione `X-Voltix-Id: <ID token Microsoft>` (l'ID token che il launcher
riceve facendo l'accesso Microsoft con l'app Voltix). Non ci sono sessioni: il token viene controllato a OGNI richiesta.

Controlli sul token: algoritmo solo `RS256`; firma verificata con le chiavi pubbliche di Microsoft
(`https://login.microsoftonline.com/consumers/discovery/v2.0/keys`, tenute in memoria per circa 1 ora;
chiave sconosciuta → riscaricate al massimo una volta al minuto); `iss` =
`https://login.microsoftonline.com/9188040d-6c67-4c5b-b112-36a304b66dad/v2.0`; `tid` =
`9188040d-6c67-4c5b-b112-36a304b66dad` (account personali); `aud` = `7dcbd44d-c682-414d-9459-9ca83a7dd833`
(la nostra app); `exp` nel futuro, `iat`/`nbf` non nel futuro (tolleranza 5 minuti); massimo 16 KB.

Poi l'email del token (pulita: senza spazi, in minuscolo) deve essere nella tabella `sviluppatori`.
Al primo accesso l'email viene "legata" all'account Microsoft (impronta del `sub`): da quel momento
un altro account con la stessa email NON è un developer.

Errori (sempre 403, mai 200): `token_non_valido` (token mancante, sbagliato, scaduto, di un'altra app),
`senza_email` (l'account Microsoft non ha un'email), `non_developer`.
Limite: 120 richieste al minuto per IP.

| Metodo e percorso | Corpo | Risposta |
|---|---|---|
| `POST /v1/dev/verifica` | | `{"developer":true,"email","ultimo":bool,"uuid","nome","corona":bool}` (`ultimo` = sei l'unico developer; `uuid`/`nome` null finché non colleghi l'account Minecraft) |
| `POST /v1/dev/collega` | `{}` + **anche** `Authorization: Bearer <token Voltix>` | `{"ok":true,"uuid","nome"}` — collega la tua email al tuo account Minecraft. Servono ENTRAMBE le prove nella stessa richiesta: l'ID token Microsoft (email) e il token Voltix (UUID e nome verificati con le firme di Mojang e la sfida monouso). Senza token Voltix valido: 401. Un account Minecraft può essere collegato a un solo developer. Il launcher lo chiama da solo a ogni accesso |
| `GET /v1/dev/sviluppatori` | | `{"sviluppatori":[{"email","aggiuntoDa","aggiuntoIl","io":bool,"uuid","nome","corona":bool}],"totale":n,"ultimo":bool}` (in ordine di aggiunta; `nome` null = "In attesa del primo accesso"; il nome si legge dagli utenti, quindi si aggiorna da solo quando cambia) |
| `POST /v1/dev/sviluppatori` | `{"email":"..."}` | come il GET. Errori: 400 `email_non_valida`, 409 `gia_developer` |
| `POST /v1/dev/sviluppatori/togli-me` | | `{"ok":true,"email"}` — toglie SOLO te. Se sei l'ultimo: 409 `ultimo_developer`. Non esiste un modo per togliere un altro developer. |
| `GET /v1/dev/registro` | | `{"voci":[{"azione":"creato"\|"aggiunto"\|"tolto","email","da","quando"}]}` (le più recenti prima, max 200) |
| `GET /v1/dev/statistiche` | | `{"utentiRegistrati":n,"onlineAdesso":n,"versioniLauncher":[{"versione","utenti"}],"server":{"versione":"2.0.1","database":"ok"\|"errore"}}` (online = presenza negli ultimi 5 minuti) |
| `GET /v1/dev/notizie` | | `{"notizie":[...]}` tutte, le più recenti prima |
| `POST /v1/dev/notizie` | `{"titolo","testo","link"?,"immagine"?}` | 201 `{"notizia":{...}}` (data = adesso) |
| `PUT /v1/dev/notizie/:id` | come sopra | `{"notizia":{...}}` (la data non cambia). 404 `notizia_inesistente` |
| `DELETE /v1/dev/notizie/:id` | | `{"ok":true}`. 404 `notizia_inesistente` |
| `GET /v1/dev/regole` | | `{"regole":{...},"origine":"database"\|"predefinite","aggiornatoIl","aggiornatoDa"}` |
| `PUT /v1/dev/regole` | `{"regole":{...}}` | come il GET, dopo il salvataggio. Errore: 400 `regole_non_valide` con il punto preciso (es. `server[0].domini[1]: dominio non valido`) |

Notizie: `titolo` da 1 a 120 caratteri, `testo` da 1 a 2000 (spazi all'inizio/fine tolti), `link` e
`immagine` facoltativi, solo indirizzi `https://` (max 500 caratteri). Errore: 400 `notizia_non_valida`.

Regole (controllo severo, nessuna chiave in più): `versione` intero ≥ 1; `server` lista di massimo 50 elementi
`{"nome": 1-60 caratteri, "domini": 1-20 domini in minuscolo (lettere, numeri, punti, trattini, almeno un punto;
niente https://, percorso o porta), "bloccate": moduli conosciuti senza ripetizioni, "motivo": 0-200 caratteri}`.
Moduli conosciuti: `fps, cps, ping, keystrokes, armatura, orologio, coordinate, pozioni, contatore_oggetti,
contatore_pozioni, saturazione, combo, tempo_gioco, indirizzo_server, zoom, mirino, evidenziazione, fullbright,
freelook, colore_colpo, motion_blur, particelle, fisica_oggetti, tnt_countdown, pozioni_lucenti, skin_3d,
colore_incantesimo, mantelli_pesanti, nametag, waypoints, chat, tab`.

Il primo developer viene creato dal server alla prima richiesta Developer, leggendo l'email dal segreto Cloudflare `PRIMO_DEVELOPER` (impostato con `wrangler secret put PRIMO_DEVELOPER`, mai scritto nel repository). Succede una volta sola: poi il registro ha la riga "creato".

## File delle regole
```json
{
  "versione": 1,
  "server": [
    {
      "nome": "Hypixel",
      "domini": ["hypixel.net"],
      "bloccate": ["freelook", "waypoints", "tnt_countdown", "saturazione", "combo"],
      "motivo": "Hypixel Allowed Modifications"
    }
  ]
}
```
Un dominio vale anche per tutti i sottodomini (`mc.hypixel.net` corrisponde a `hypixel.net`).
La mod ha una copia di riserva identica in `assets/voltixclient/regole.json`.

## Limiti anti-abuso
- `auth/*`: 10 richieste al minuto per IP.
- tutte le altre: 120 richieste al minuto per utente (o per IP se pubbliche o dei developer).
- `amici/richiesta`: 30 al giorno per utente.
Oltre il limite: 429 `troppe_richieste`.
