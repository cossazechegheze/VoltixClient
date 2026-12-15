# API del server Voltix (v1)

Indirizzo: `https://voltix.cossazechegheze.com` (in sviluppo: `http://127.0.0.1:8787`).
Tutte le risposte sono JSON (`Content-Type: application/json; charset=utf-8`), tranne `/v1/cosmetici/mantello.png`.
Errori: `{"errore": "<codice>", "messaggio": "<testo in italiano>"}` con stato HTTP 400/401/403/404/409/429/500.

## Regole sulla privacy
- Il server salva SOLO: UUID e nome Minecraft, ultima presenza, cosmetici scelti, richieste e liste di amici, notizie.
- Mai email, mai indirizzi IP salvati (l'IP serve solo in memoria per i limiti anti-abuso), mai token Microsoft/Minecraft.
- Il "token Voltix" restituito dopo la verifica NON è salvato nel database: è firmato con HMAC-SHA256
  usando il segreto `SEGRETO_TOKEN` (impostato con `wrangler secret put`). Dura 30 giorni.

## Identità (metodo standard dei server Minecraft)
1. `POST /v1/auth/inizia` corpo `{"nome": "Steve"}` → `{"serverId": "<40 caratteri esadecimali>", "scadeTra": 120}`
   Il serverId è HMAC(segreto, "sfida:" + nome minuscolo + ":" + finestra di 60 s), quindi non serve salvarlo.
2. Il client chiama Mojang: `POST https://sessionserver.mojang.com/session/minecraft/join`
   `{"accessToken": "...", "selectedProfile": "<uuid senza trattini>", "serverId": "<serverId>"}`
   (il token va SOLO a Mojang, mai a Voltix).
3. `POST /v1/auth/verifica` corpo `{"nome": "Steve", "serverId": "..."}`
   Il server controlla che il serverId sia valido (finestra attuale o precedente), poi chiama
   `GET https://sessionserver.mojang.com/session/minecraft/hasJoined?username=<nome>&serverId=<serverId>`.
   200 con `{"id","name"}` → registra/aggiorna l'utente → `{"token": "...", "uuid": "<32 hex>", "nome": "Steve"}`.
   204/altro → 401 `non_verificato`.

Le richieste protette usano l'intestazione `Authorization: Bearer <token Voltix>`.
UUID sempre in formato 32 caratteri esadecimali minuscoli, senza trattini.

## Funzioni protette
| Metodo e percorso | Corpo / parametri | Risposta |
|---|---|---|
| `POST /v1/presenza` | `{}` | `{"ok":true,"richiesteInArrivo":n}` (aggiorna l'ultima presenza; i client lo chiamano ogni 2 minuti) |
| `POST /v1/utenti/controlla` | `{"uuids":["...", ...]}` (max 100) | `{"voltix":{"<uuid>":{"logo":true,"mantello":false}}}` solo per chi usa VoltixClient; chi ha spento il logo ha `logo:false` |
| `GET /v1/amici` | | `{"amici":[{"uuid","nome","online","ultimaPresenza"}],"ricevute":[{"uuid","nome","data"}],"inviate":[{"uuid","nome","data"}]}` (online = presenza negli ultimi 3 minuti; date in millisecondi) |
| `GET /v1/amici/cerca?nome=abc` | min 2 caratteri | `{"risultati":[{"uuid","nome"}]}` (max 10, solo utenti Voltix, inizio del nome, senza sé stessi) |
| `POST /v1/amici/richiesta` | `{"nome":"Alex"}` | `{"ok":true,"stato":"inviata"}` o `"stato":"amici"` se l'altro ti aveva già chiesto (accettazione automatica) |
| `POST /v1/amici/accetta` | `{"uuid":"..."}` | `{"ok":true}` |
| `POST /v1/amici/rifiuta` | `{"uuid":"..."}` | `{"ok":true}` |
| `POST /v1/amici/rimuovi` | `{"uuid":"..."}` | `{"ok":true}` (toglie l'amicizia o annulla una richiesta inviata) |
| `GET /v1/cosmetici` | | `{"disponibili":[{"id":"logo","nome":"Logo Voltix sul nome"},{"id":"mantello","nome":"Mantello Voltix"}],"scelti":{"logo":true,"mantello":false}}` |
| `POST /v1/cosmetici` | `{"logo":bool,"mantello":bool}` (anche uno solo) | `{"ok":true,"scelti":{...}}` |

## Funzioni pubbliche
| Metodo e percorso | Risposta |
|---|---|
| `GET /v1/stato` | `{"ok":true,"versione":"2.0.0"}` |
| `GET /v1/regole` | file delle regole dei server (sotto) |
| `GET /v1/notizie` | `{"notizie":[{"id","titolo","testo","data","link","immagine"}]}` (max 10, le più recenti) |
| `GET /v1/cosmetici/mantello.png` | immagine PNG 64x32 del mantello Voltix |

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
- tutte le altre: 120 richieste al minuto per utente (o per IP se pubbliche).
- `amici/richiesta`: 30 al giorno per utente.
Oltre il limite: 429 `troppe_richieste`.
