# Chiave GitHub per il pulsante "Pubblica"

Il pulsante **Pubblica** (pagina Developer → Versioni) trasforma una beta (pre-release) in una
versione normale per tutti. Il launcher **non ha nessuna chiave GitHub**: chiama il server Voltix,
che controlla che tu sia un developer (ID token Microsoft) e poi usa una chiave salvata come
**segreto del Worker** Cloudflare (`GITHUB_TOKEN`). La chiave non è mai nel repository, nel launcher o nei log.

## Che chiave serve
- Tipo: **fine-grained personal access token** (non "classic").
- Accesso: **solo** il repository `cossazechegheze/VoltixClient`.
- Permessi: **Contents: Read and write**. È il minimo per modificare una release
  (secondo la documentazione di GitHub, "Update a release" richiede "Contents" in scrittura).
  "Metadata: Read-only" lo aggiunge GitHub da solo. Nessun altro permesso.
- Scadenza: sì, per esempio **90 giorni**. Quando scade, "Pubblica" mostra un messaggio chiaro
  e non pubblica niente: basta creare una chiave nuova e salvarla di nuovo.

## Come crearla (passo per passo)
1. Vai su github.com con l'account **cossazechegheze** (quello che possiede il repository).
2. In alto a destra clicca la tua **foto profilo**, poi **Settings**.
3. Nella colonna a sinistra, in fondo, clicca **Developer settings**.
4. A sinistra: **Personal access tokens** → **Fine-grained tokens**.
5. Clicca **Generate new token**.
6. **Token name**: `Voltix Pubblica`.
7. **Expiration**: scegli **90 days** (oppure una data precisa).
8. **Description** (facoltativa): `Il server Voltix rende normali le beta`.
9. **Resource owner**: `cossazechegheze`.
10. **Repository access**: scegli **Only select repositories** e nel menu seleziona **cossazechegheze/VoltixClient** (solo quello).
11. **Permissions** → **Repository permissions** → **Contents**: scegli **Read and write**. Non toccare gli altri.
12. In fondo clicca **Generate token** e copia la chiave (comincia con `github_pat_`). GitHub la mostra una volta sola.

## Come salvarla sul server
Dalla cartella `server`:

```powershell
npx wrangler secret put GITHUB_TOKEN
```

Incolla la chiave quando te la chiede e premi Invio. Non serve rifare il deploy.
Non scriverla in nessun file e non mandarla in chat.

## Se la chiave manca o è scaduta
- Manca: "Sul server Voltix manca la chiave GitHub per pubblicare: non è stato pubblicato niente."
- Scaduta o senza permesso: "La chiave GitHub del server è scaduta o non ha il permesso giusto: non è stato pubblicato niente."
In tutti e due i casi la beta resta beta. Crea una chiave nuova (passi sopra) e salvala.

## Ogni pubblicazione resta scritta
Nel **Registro delle modifiche** della pagina Developer compare una riga:
"*email* ha pubblicato per tutti la versione **v2.0.4**" con data e ora.
