# Server Voltix

Il "cervello online" di VoltixClient. Gira su **Cloudflare Workers** (gratis) e usa un piccolo
database **D1**. Indirizzo: `https://voltix.cossazechegheze.com`.

Cosa fa:
- **Accesso sicuro** con il metodo dei server Minecraft (Mojang conferma chi sei).
- **Amici**: cercare giocatori, mandare/accettare/rifiutare richieste, vedere chi è online.
- **Cosmetici**: logo Voltix vicino al nome e mantello Voltix (`/v1/cosmetici/mantello.png`).
- **Regole dei server**: su alcuni server certe funzioni della mod vanno spente (`src/regole.json`).
- **Notizie** per il launcher.

Il contratto preciso delle API (percorsi, risposte, errori) è in `../docs/API-SERVER.md`.

## Privacy

Il server salva **solo**: UUID e nome Minecraft, ultima presenza, cosmetici scelti, richieste e liste
di amici, notizie. **Mai** email, **mai** indirizzi IP (l'IP serve solo in memoria per i limiti
anti-abuso), **mai** token Microsoft/Minecraft. Il "token Voltix" non è salvato: è firmato con il
segreto `SEGRETO_TOKEN` e dura 30 giorni. Le richieste di amicizia più vecchie di 30 giorni vengono
cancellate ogni notte alle 3:00 (UTC).

## I file

| File | A cosa serve |
|---|---|
| `src/index.ts` | Il "centralino": smista ogni richiesta alla funzione giusta, CORS, cron notturno |
| `src/auth.ts` | Accesso (sfida + Mojang), token firmati, modalità prova |
| `src/amici.ts` | Amici e richieste di amicizia |
| `src/cosmetici.ts` | Logo, mantello e controllo di chi usa Voltix |
| `src/presenza.ts` | "Ci sono!" ogni 2 minuti |
| `src/regole.ts` + `src/regole.json` | Le regole dei server |
| `src/notizie.ts` | Le notizie |
| `src/limiti.ts` | Limiti anti-abuso (Cloudflare + piano B in memoria) |
| `src/risposte.ts` | Risposte JSON, errori in italiano, controlli sui dati |
| `migrations/` | Le tabelle del database |
| `assets/mantello-voltix.png` | Il mantello (creato da `scripts/crea-mantello.mjs`) |
| `test/` | I test automatici |

## Provare sul computer

```bash
npm install
npm test            # lancia tutti i test (database finto, Mojang finto)
npx tsc --noEmit    # controlla che il TypeScript non abbia errori
```

Per far girare il server in locale (`http://127.0.0.1:8787`):

```bash
cp .dev.vars.example .dev.vars     # poi scrivi un segreto a caso dentro .dev.vars
npx wrangler d1 migrations apply voltix --local
npm run dev
```

Con `MODALITA_PROVA=1` in `.dev.vars` esiste anche `POST /v1/prova/registra {"uuid","nome"}`, che crea
un giocatore finto e restituisce un token (serve per provare il logo nel gioco senza Mojang).
**Non mettere mai `MODALITA_PROVA` in `wrangler.jsonc`**: in produzione quella pagina dà 404.

## Mettere il server online (deploy)

Una volta sola:

```bash
npx wrangler login                 # apre il browser per entrare nel tuo account Cloudflare
npx wrangler d1 create voltix      # crea il database e ti scrive il suo "database_id"
```

Copia il `database_id` in `wrangler.jsonc` al posto di `DA-SOSTITUIRE`, poi:

```bash
npm run db:migra                   # crea le tabelle nel database online
npx wrangler secret put SEGRETO_TOKEN   # scrivi una frase lunga e segreta (non dirla a nessuno!)
npm run deploy
```

Le volte dopo basta `npm run deploy` (e `npm run db:migra` se aggiungi una nuova migrazione).
Attenzione: se cambi `SEGRETO_TOKEN`, tutti i giocatori devono rifare l'accesso.

## Aggiungere una notizia

```bash
npx wrangler d1 execute voltix --remote --command "INSERT INTO notizie (titolo, testo, data, link, immagine) VALUES ('Nuovo aggiornamento!', 'Ecco cosa c''è di nuovo...', strftime('%s','now') * 1000, 'https://esempio.it', NULL)"
```

- `data` è in millisecondi: `strftime('%s','now') * 1000` vuol dire "adesso".
- Nel testo, un apostrofo si scrive doppio: `c''è`.
- Vengono mostrate le 10 notizie più recenti. Per toglierne una:
  `npx wrangler d1 execute voltix --remote --command "DELETE FROM notizie WHERE id = 3"`

## Cambiare le regole dei server

1. Modifica `src/regole.json` (aumenta anche `"versione"`).
2. Copia lo stesso file in `../src/main/resources/assets/voltixclient/regole.json`
   (la copia di riserva della mod deve restare identica).
3. `npm test` e poi `npm run deploy`.

Un dominio vale anche per i sottodomini (`hypixel.net` vale anche per `mc.hypixel.net`).

## Cambiare il mantello

Modifica i disegni in `scripts/crea-mantello.mjs` e lancia `npm run mantello`: salva il PNG sia qui
(`assets/mantello-voltix.png`) sia nella mod (`../src/main/resources/assets/voltixclient/mantello.png`).

## Limiti del piano gratis di Cloudflare

100.000 richieste al giorno, 10 ms di calcolo per richiesta, 100.000 righe scritte al giorno su D1.
Per risparmiare scritture, la presenza viene salvata al massimo una volta al minuto per giocatore.

Limiti anti-abuso: `auth/*` 10 al minuto per IP, il resto 120 al minuto per giocatore (o per IP),
richieste di amicizia 30 al giorno. Se il limitatore di Cloudflare non è disponibile, il server usa
un contatore in memoria (meno preciso, ma funziona).
