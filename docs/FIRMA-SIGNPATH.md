# Firma digitale gratuita con SignPath Foundation

Perché serve: sui PC con **Controllo intelligente delle app** (Smart App Control) attivo, Windows
blocca i programmi senza firma digitale, come `VoltixClient.exe`. SignPath Foundation firma
**gratis** i progetti open source che rispettano le sue regole.

Fonti ufficiali (controllate il 15/12/2026):
[condizioni](https://signpath.org/terms) ·
[richiesta](https://signpath.org/apply) ·
[GitHub Actions](https://docs.signpath.io/trusted-build-systems/github) ·
[configurazione dei file](https://docs.signpath.io/artifact-configuration/reference) ·
[azione GitHub](https://github.com/SignPath/github-action-submit-signing-request)

## Già pronto nel repository

| Requisito di SignPath | Dove |
| --- | --- |
| Licenza OSI per tutto il progetto (MIT) | `LICENSE`; componenti di altri: `app/licenze/` (MIT, Apache-2.0, licenza WebView2 SDK) |
| Build verificabile su macchine di GitHub | `.github/workflows/build.yml` (runner `windows-latest` di GitHub) |
| Firma solo dei nostri file | si firmano solo `VoltixClient.exe`, `Disinstalla.exe` e l'installer; le DLL di altri progetti restano come sono |
| Nome prodotto e versione uguali in tutti i file | tutti dicono `VoltixClient` / `2.0.0` (`.signpath/*.xml` controlla questi dati) |
| Pagina "Code signing policy" | sezione nel `README.md` (va linkata anche nella pagina di download/release) |
| Informativa privacy, mostrata durante l'installazione, con possibilità di spegnere l'invio di dati | `docs/PRIVACY.md`; l'installer la riassume, la linka e ha la casella "Attiva le funzioni online" |
| Disinstallatore | `Disinstalla.exe` e voce in "App installate" |
| Il progetto deve essere già pubblicato | release `v2.0.0` su GitHub |
| Approvazione manuale di ogni firma | si fa su SignPath (politica `release-signing`) |

## Cosa potrebbe mancare (da sapere prima)

- **Reputazione:** per i programmi SignPath chiede "una certa reputazione verificabile" (persone che
  lo usano, articoli, stelle su GitHub, download). Per un progetto nuovo e piccolo è il punto più
  debole. SignPath può rifiutare senza possibilità di ricorso. Conviene aspettare qualche settimana
  di uso e qualche download prima di chiedere.
- **MFA (verifica in due passaggi)** obbligatoria su GitHub e su SignPath per chi fa parte del progetto.
- **Ruoli:** bisogna indicare chi scrive il codice (Committers), chi controlla (Reviewers) e chi
  approva le firme (Approvers). Le condizioni non dicono se una sola persona può avere tutti i ruoli.
- Le condizioni non dicono se la firma di SignPath Foundation basta per Smart App Control:
  di solito una firma valida aiuta molto, ma non è garantito.

## I passaggi (li fai tu: servono i tuoi account)

1. **Attiva la verifica in due passaggi** su GitHub (Settings → Password and authentication).
2. **Controlla che la release 2.0.0 sia pubblica** e che il README contenga la sezione
   "Code signing policy" (c'è già) e il link all'informativa privacy.
3. **Compila la richiesta** su <https://signpath.org/apply>. Ti chiede:
   - *Project Name:* `VoltixClient`
   - *Repository URL:* `https://github.com/cossazechegheze/VoltixClient`
   - *Homepage URL:* lo stesso indirizzo del repository
   - *Download URL:* `https://github.com/cossazechegheze/VoltixClient/releases`
   - *Privacy Policy URL:* `https://github.com/cossazechegheze/VoltixClient/blob/main/docs/PRIVACY.md`
   - *Tagline* (una frase): `Launcher e mod per Minecraft 1.8.9 con funzioni solo estetiche e informative, ammesse su Hypixel.`
   - *Category, Maintainer Type, Build System:* scegli dal menu (Build System: GitHub Actions)
   - *Description:* cosa fa (puoi copiare l'inizio del README)
   - *Reputation:* link a stelle, download della release, discussioni o articoli
   - *Nome, cognome, email:* i tuoi (servono a creare l'account SignPath)
   - le due caselle finali (regole di SignPath Foundation e trattamento dei dati) e il controllo anti-robot
4. **Aspetta la risposta.** SignPath non indica tempi.
5. Se accettano, **su app.signpath.io** (con il tuo account):
   - crea il progetto con slug `VoltixClient`;
   - aggiungi il "Trusted Build System" **GitHub.com** e collegalo al progetto;
   - installa la **SignPath GitHub App** sul repository VoltixClient;
   - crea due *artifact configuration* con slug `programma` e `installer`, copiando il contenuto
     di `.signpath/programma.xml` e `.signpath/installer.xml`;
   - crea le *signing policy* `test-signing` e `release-signing` (quest'ultima con approvazione manuale);
   - crea un **token API** per un utente con permesso "submitter".
6. **Su GitHub** (repository → Settings → Secrets and variables → Actions):
   - variabile `SIGNPATH_ORGANIZATION_ID` = l'ID della tua organizzazione SignPath;
   - segreto `SIGNPATH_API_TOKEN` = il token del punto 5.
7. Da quel momento ogni build firma da sola: con un tag nuovo (per esempio `v2.0.1`) la release
   esce con i file firmati, dopo che tu approvi la firma su SignPath.

Finché non fai questi passaggi la build funziona lo stesso, solo senza firma.
