using System.Diagnostics;
using System.Text.Json;
using System.Text.Json.Nodes;
using VoltixClient.Core;
using VoltixClient.Core.Accesso;

namespace VoltixClient.App;

/// <summary>
/// Seconda parte del Ponte (novità della 2.0.1):
///  - diagnosi degli errori di accesso (codice errore + "Copia dettagli");
///  - aggiornamenti: avviso con note, "Aggiorna", controllo ogni 6 ore; le beta solo ai developer;
///  - pagina Developer (visibile solo se il SERVER conferma che l'account è un developer).
/// </summary>
public sealed partial class Ponte
{
    private System.Windows.Forms.Timer? _timerAggiornamenti;
    private bool _installazioneInCorso;
    private Diagnosi? _ultimaDiagnosi;

    // Developer: chi è stato confermato dal server (solo in memoria).
    private bool _developer;
    private string? _emailDeveloper;
    private string? _accountDeveloper;
    // Il mio account Minecraft collegato (lo dice il server) e se mostro la corona.
    private string? _nomeDeveloper;
    private string? _uuidDeveloper;
    private bool _coronaDeveloper = true;

    private void RegistraAzioniDeveloper()
    {
        _azioni["appunti.copia"] = d => Fatto(() => CopiaNegliAppunti(Testo(d, "testo")));
        _azioni["accesso.diagnosi"] = _ => Task.FromResult<JsonNode?>(_ultimaDiagnosi == null ? null
            : new JsonObject { ["codice"] = _ultimaDiagnosi.Codice, ["dettagli"] = _ultimaDiagnosi.Dettagli });

        // --- aggiornamenti ---
        _azioni["aggiornamenti.controlla"] = _ => ControllaAggiornamentiAsync(true);
        _azioni["aggiornamenti.installa"] = _ => InstallaAggiornamentoAsync();

        // --- developer (ogni chiamata al server porta l'ID token: il server ricontrolla sempre) ---
        _azioni["dev.stato"] = _ => Task.FromResult<JsonNode?>(StatoDeveloper());
        _azioni["dev.sviluppatori"] = _ => DevAsync(HttpMethod.Get, "/v1/dev/sviluppatori");
        _azioni["dev.aggiungi"] = d => DevAsync(HttpMethod.Post, "/v1/dev/sviluppatori", new JsonObject { ["email"] = Testo(d, "email") });
        _azioni["dev.togliMe"] = _ => TogliMeAsync();
        _azioni["dev.registro"] = _ => DevAsync(HttpMethod.Get, "/v1/dev/registro");
        _azioni["dev.statistiche"] = _ => StatisticheAsync();
        _azioni["dev.notizie"] = _ => DevAsync(HttpMethod.Get, "/v1/dev/notizie");
        _azioni["dev.notiziaSalva"] = d => SalvaNotiziaAsync(d);
        _azioni["dev.notiziaElimina"] = d => DevAsync(HttpMethod.Delete, "/v1/dev/notizie/" + Numero(d, "id"));
        _azioni["dev.regole"] = _ => DevAsync(HttpMethod.Get, "/v1/dev/regole");
        _azioni["dev.regoleSalva"] = d => SalvaRegoleAsync(Testo(d, "testo"));
        _azioni["dev.versioni"] = _ => VersioniDeveloperAsync();
        _azioni["dev.pubblica"] = d => PubblicaVersioneAsync(Testo(d, "versione"));
        _azioni["dev.installaVersione"] = d => InstallaVersioneDeveloperAsync(Testo(d, "versione"));
        _azioni["dev.restaSu"] = d => Task.FromResult(ImpostaRestaSu(d?["attivo"]?.GetValue<bool>() == true));
        _azioni["dev.diagnostica"] = _ => Task.FromResult<JsonNode?>(Diagnostica());
        _azioni["dev.testa"] = d => TestaDeveloperAsync(Testo(d, "uuid"));
        _azioni["dev.corona"] = d => ImpostaCoronaAsync(d?["visibile"]?.GetValue<bool>() == true);
    }

    private static long Numero(JsonNode? d, string chiave) =>
        d?[chiave] is JsonValue v && v.TryGetValue<long>(out var n) ? n : throw new ErroreUtente("Dati mancanti.");

    // ==================================================================
    // Errori di accesso: diagnosi pulita nel log + codice per l'utente
    // ==================================================================
    /// <summary>
    /// Scrive nel log la diagnosi COMPLETA (ma pulita dal Sanificatore) e prepara l'errore per l'interfaccia.
    /// Se il messaggio è quello generico, l'interfaccia mostra anche il codice e "Copia dettagli".
    /// </summary>
    private ErroreUtente ErroreAccesso(Exception ex, string contesto)
    {
        var diagnosi = DiagnosiAccesso.Crea(ex, _log.NomiDaNascondere);
        _ultimaDiagnosi = diagnosi;
        _log.Avviso($"{contesto} non riuscito: {diagnosi.Codice}\n{diagnosi.Dettagli}");
        var messaggio = ErroriAccesso.Messaggio(ex);
        var mostraCodice = messaggio is ErroriAccesso.Generico or ErroriAccesso.AppNonConfigurata;
        var extra = new JsonObject { ["dettagli"] = diagnosi.Dettagli };
        if (mostraCodice) extra["codiceErrore"] = diagnosi.Codice;
        return new ErroreUtente(messaggio, "accesso", extra);
    }

    /// <summary>
    /// Errore durante download/preparazione del gioco: scrive nel log indirizzo completo, file,
    /// codice HTTP e passo; all'utente mostra un messaggio semplice con "Codice errore" e "Copia dettagli".
    /// </summary>
    private ErroreUtente ErroreGioco(Exception ex, string contesto)
    {
        string codice, messaggio, dettaglio;
        switch (ex)
        {
            case ErroreDownload ed:
                dettaglio = ed.PerLog();
                codice = ed.Passo switch
                {
                    "download" => $"Download HTTP {ed.CodiceHttp}",
                    "verifica" => "File rovinato",
                    "nativi" => "Natives rovinati",
                    _ => "Download rete",
                };
                messaggio = ed.Passo switch
                {
                    "download" when ed.CodiceHttp == 404 => "Un file del gioco non si trova sul server (errore 404). Premi \"Ripara installazione\" nelle Impostazioni e riprova.",
                    "download" => $"Il server dei file ha risposto con l'errore {ed.CodiceHttp}. Riprova tra poco.",
                    "verifica" or "nativi" => "Alcuni file del gioco erano rovinati. Premi \"Ripara installazione\" nelle Impostazioni e riprova.",
                    _ => "Download non riuscito: controlla la connessione a Internet e riprova.",
                };
                break;
            case HttpRequestException h:
                codice = $"Download HTTP {(int?)h.StatusCode}";
                dettaglio = $"passo=preparazione http={(int?)h.StatusCode} motivo={h.Message}";
                messaggio = "Download non riuscito: controlla la connessione a Internet e riprova.";
                break;
            default:
                codice = ex.GetType().Name;
                dettaglio = $"passo=preparazione tipo={ex.GetType().FullName} motivo={ex.Message}";
                messaggio = "Alcuni file del gioco erano rovinati. Premi \"Ripara installazione\" nelle Impostazioni e riprova.";
                break;
        }
        _log.Errore($"{contesto} non riuscito: {dettaglio}");
        var dettagli = Sanificatore.Pulisci($"VoltixClient {Costanti.VersioneTesto} · Windows {Environment.OSVersion.Version}\n{contesto}\n{dettaglio}", _log.NomiDaNascondere);
        return new ErroreUtente(messaggio, "download", new JsonObject { ["codiceErrore"] = codice, ["dettagli"] = dettagli });
    }

    /// <summary>Errori che vengono dalla preparazione dei file del gioco (download, zip rovinati…).</summary>
    private static bool EErroreFile(Exception ex) =>
        ex is ErroreDownload or HttpRequestException or InvalidDataException || ex.GetType().Name.Contains("Zip");

    private void CopiaNegliAppunti(string testo)
    {
        // Ripuliamo ancora una volta: negli appunti non deve finire niente di privato.
        var pulito = Sanificatore.Pulisci(testo, _log.NomiDaNascondere);
        if (_finestra.InvokeRequired) { _finestra.Invoke(() => CopiaNegliAppunti(pulito)); return; }
        Clipboard.SetText(string.IsNullOrEmpty(pulito) ? " " : pulito);
    }

    // ==================================================================
    // Aggiornamenti (mai in automatico: decide l'utente)
    // ==================================================================
    private void AvviaControlloAggiornamenti()
    {
        _ = ControllaAggiornamentiAsync(false);
        if (_finestra.InvokeRequired) { _finestra.BeginInvoke(AvviaControlloAggiornamenti); return; }
        _timerAggiornamenti ??= new System.Windows.Forms.Timer { Interval = 6 * 60 * 60 * 1000 }; // ogni 6 ore
        _timerAggiornamenti.Tick -= TickAggiornamenti;
        _timerAggiornamenti.Tick += TickAggiornamenti;
        _timerAggiornamenti.Start();
    }

    private void TickAggiornamenti(object? s, EventArgs e) => _ = ControllaAggiornamentiAsync(false);

    private static JsonObject InfoJson(InfoAggiornamento v) => new()
    {
        ["versione"] = v.Versione.ToString(3),
        ["data"] = v.Data,
        ["note"] = v.Note,
        ["installata"] = v.Versione == Costanti.VersioneLauncher,
        ["precedente"] = v.Versione < Costanti.VersioneLauncher,
        ["beta"] = v.Beta,
    };

    /// <summary>
    /// Vero se il server Voltix dice che l'account attivo è un developer (GET /v1/canale):
    /// allora gli aggiornamenti comprendono anche le beta. Nessun interruttore: decide il server.
    /// </summary>
    private bool _canaleBeta;

    /// <summary>Chiede al server il canale degli aggiornamenti; se cambia, ricontrolla subito.</summary>
    private async Task AggiornaCanaleAsync()
    {
        var prima = _canaleBeta;
        try
        {
            var r = _voltix.Collegato ? await _voltix.GetAsync("/v1/canale", Ct) : null;
            _canaleBeta = r?["beta"]?.GetValue<bool>() == true;
        }
        catch (Exception ex)
        {
            _canaleBeta = false; // nel dubbio: solo versioni normali
            _log.Avviso($"Canale aggiornamenti non letto: {ex.GetType().Name}");
        }
        if (_canaleBeta != prima)
        {
            _log.Info(_canaleBeta ? "Account developer: ricevo anche le versioni beta." : "Ricevo solo le versioni normali.");
            _ = ControllaAggiornamentiAsync(false);
        }
    }

    private async Task<JsonNode?> ControllaAggiornamentiAsync(bool chiestoDallUtente)
    {
        InfoAggiornamento? nuova;
        bool dallaCache;
        try
        {
            var elenco = await _aggiornamenti.ElencoAsync(Ct, _canaleBeta);
            dallaCache = _aggiornamenti.DallaCache;
            if (elenco.Count == 0 && dallaCache)
            {
                if (chiestoDallUtente) throw new ErroreUtente("Non riesco a controllare gli aggiornamenti adesso (niente Internet o GitHub non risponde). Riprova più tardi.");
                return null;
            }
            nuova = Aggiornamenti.PiuNuova(elenco, Costanti.VersioneLauncher);
        }
        catch (ErroreUtente) { throw; }
        catch (Exception ex)
        {
            _log.Avviso($"Controllo aggiornamenti non riuscito: {ex.GetType().Name}");
            if (chiestoDallUtente) throw new ErroreUtente("Non riesco a controllare gli aggiornamenti adesso. Riprova più tardi.");
            return null;
        }

        // "Resta su questa versione" (scelto da un developer): niente proposte.
        if (_imp.RestaSuVersione) nuova = null;
        _aggiornamento = nuova;
        var risultato = new JsonObject
        {
            ["disponibile"] = nuova != null,
            ["attuale"] = Costanti.VersioneTesto,
            ["dallaCache"] = dallaCache,
            ["bloccato"] = _imp.RestaSuVersione,
            ["canaleBeta"] = _canaleBeta,
        };
        if (nuova != null)
        {
            foreach (var (k, v) in InfoJson(nuova)) risultato[k] = v?.DeepClone();
            MandaEvento("aggiornamento", risultato.DeepClone());
        }
        return risultato;
    }

    private Task<JsonNode?> InstallaAggiornamentoAsync()
    {
        if (_aggiornamento == null) throw new ErroreUtente("Non ci sono aggiornamenti da installare.");
        return InstallaAsync(_aggiornamento);
    }

    /// <summary>
    /// Scarica, controlla lo SHA-256, aspetta che il gioco sia chiuso, poi chiude il launcher
    /// e avvia l'installazione (che alla fine riapre il launcher).
    /// </summary>
    private async Task<JsonNode?> InstallaAsync(InfoAggiornamento info)
    {
        if (_installazioneInCorso) throw new ErroreUtente("Sto già installando una versione, aspetta.");
        if (_preparazioneInCorso) throw new ErroreUtente("Sto preparando il gioco: riprova tra poco.");
        _installazioneInCorso = true;
        try
        {
            void Stato(string passo, double? percentuale = null) => MandaEvento("progresso", new JsonObject
            {
                ["scopo"] = "aggiornamento", ["passo"] = passo, ["versione"] = info.Versione.ToString(3),
                ["percentuale"] = percentuale == null ? null : Math.Round(percentuale.Value, 1),
            });
            var p = new Progress<double>(x => Stato("download", x));
            Stato("download", 0);
            var file = await _aggiornamenti.ScaricaEVerificaAsync(info, p, Ct);
            Stato("verificato", 100);

            // Mai aggiornare con il gioco aperto: aspettiamo che venga chiuso.
            if (_gioco is { HasExited: false })
            {
                Stato("attesaGioco");
                _log.Info("Aggiornamento pronto: aspetto che il gioco venga chiuso.");
                while (_gioco is { HasExited: false }) await Task.Delay(2000, Ct);
            }
            Stato("installo");
            _aggiornamenti.AvviaInstallazione(file);
            // Il setup è partito: chiudiamo il launcher così può sostituire i file.
            _finestra.BeginInvoke(() => Application.Exit());
            return true;
        }
        catch (InvalidDataException ex)
        {
            _log.Avviso($"Aggiornamento annullato: {ex.Message}");
            throw new ErroreUtente(ex.Message);
        }
        catch (HttpRequestException ex)
        {
            _log.Avviso($"Download aggiornamento non riuscito: {ex.GetType().Name} {(int?)ex.StatusCode}");
            throw new ErroreUtente("Download dell'aggiornamento non riuscito: controlla la connessione e riprova.");
        }
        finally { _installazioneInCorso = false; }
    }

    // ==================================================================
    // Developer
    // ==================================================================
    private JsonObject StatoDeveloper() => new()
    {
        ["attivo"] = _developer,
        ["email"] = _developer ? _emailDeveloper : null,
        ["nome"] = _developer ? _nomeDeveloper : null,
        ["uuid"] = _developer ? _uuidDeveloper : null,
        ["corona"] = _developer && _coronaDeveloper,
    };

    /// <summary>Legge dalla risposta del server il mio account collegato e la corona.</summary>
    private void LeggiCollegamento(JsonNode? r)
    {
        _uuidDeveloper = r?["uuid"]?.GetValue<string>();
        _nomeDeveloper = r?["nome"]?.GetValue<string>();
        if (r?["corona"] is JsonValue c && c.TryGetValue<bool>(out var corona)) _coronaDeveloper = corona;
    }

    /// <summary>
    /// Collega (in automatico) l'email del developer al suo account Minecraft.
    /// Il server lo fa SOLO se nella stessa richiesta ci sono l'ID token Microsoft e la sessione Voltix
    /// verificata con le firme di Mojang. Lo facciamo solo se l'account Minecraft attivo appartiene
    /// allo stesso account Microsoft del developer. Ad ogni accesso: così il nome si aggiorna da solo.
    /// </summary>
    private async Task CollegaDeveloperAsync()
    {
        try
        {
            if (!_developer || !_voltix.Collegato || _attivo == null || _accountDeveloper == null) return;
            if (_account.AccountMicrosoftDi(_attivo.Info.Id) != _accountDeveloper) return;
            var token = await _account.IdTokenAsync(_accountDeveloper, Ct);
            if (token == null) return;
            var r = await _voltix.DeveloperConSessioneAsync(HttpMethod.Post, "/v1/dev/collega", new JsonObject(), token, Ct);
            _uuidDeveloper = r?["uuid"]?.GetValue<string>();
            _nomeDeveloper = r?["nome"]?.GetValue<string>();
            _log.Info("Developer collegato al suo account Minecraft.");
            MandaEvento("developer", StatoDeveloper());
        }
        catch (ErroreVoltix ev)
        {
            _log.Avviso("Collegamento developer non riuscito: " + ev.PerLog());
        }
        catch (Exception ex)
        {
            _log.Avviso($"Collegamento developer non riuscito: {ex.GetType().Name}");
        }
    }

    private readonly Dictionary<string, string?> _testeDeveloper = new();

    /// <summary>La skin pubblica di un developer (per disegnarne la testa), presa da Mojang e tenuta in memoria.</summary>
    private async Task<JsonNode?> TestaDeveloperAsync(string uuid)
    {
        if (!_developer) throw new ErroreUtente("Questa funzione non è disponibile.");
        uuid = uuid.Replace("-", "").ToLowerInvariant();
        if (uuid.Length != 32 || !uuid.All(Uri.IsHexDigit)) throw new ErroreUtente("Dati mancanti.");
        if (!_testeDeveloper.TryGetValue(uuid, out var immagine))
        {
            try { immagine = await _mojang.ImmagineComeDataUrlAsync(await _mojang.UrlSkinPubblicaAsync(uuid, Ct), Ct); }
            catch (Exception ex) when (ex is HttpRequestException or InvalidDataException or TaskCanceledException) { immagine = null; }
            _testeDeveloper[uuid] = immagine;
        }
        return immagine;
    }

    /// <summary>"Mostra la mia corona": la scelta si salva sul server (vale solo per me).</summary>
    private async Task<JsonNode?> ImpostaCoronaAsync(bool visibile)
    {
        if (!_developer) throw new ErroreUtente("Questa funzione non è disponibile.");
        if (_uuidDeveloper == null) throw new ErroreUtente("Entra prima a Voltix con il tuo account Minecraft.");
        var r = await _voltix.PostAsync("/v1/corona", new JsonObject { ["visibile"] = visibile }, Ct);
        _coronaDeveloper = r?["corona"]?.GetValue<bool>() ?? visibile;
        MandaEvento("developer", StatoDeveloper());
        return StatoDeveloper();
    }

    /// <summary>Quale account Microsoft usare: quello attivo, altrimenti l'ultimo entrato col browser.</summary>
    private string? AccountMicrosoftPerDeveloper()
    {
        try { _account.Inizializza(); } catch { return null; }
        string? home = null;
        if (_attivo != null) home = _account.AccountMicrosoftDi(_attivo.Info.Id);
        return home ?? _account.UltimoAccountMicrosoft ?? _imp.UltimoAccountMicrosoft;
    }

    private void ImpostaDeveloper(bool attivo, string? email, string? account)
    {
        var cambiato = attivo != _developer || email != _emailDeveloper;
        _developer = attivo;
        _emailDeveloper = attivo ? email : null;
        _accountDeveloper = attivo ? account : null;
        if (cambiato) MandaEvento("developer", StatoDeveloper());
    }

    /// <summary>
    /// Chiede al SERVER se l'account è un developer. Il launcher non decide niente da solo:
    /// se il server non conferma, la voce "Developer" non compare.
    /// </summary>
    private async Task ControllaDeveloperAsync()
    {
        try
        {
            if (_voltix.Spento) { ImpostaDeveloper(false, null, null); return; }
            var account = AccountMicrosoftPerDeveloper();
            var token = await _account.IdTokenAsync(account, Ct);
            if (token == null) { ImpostaDeveloper(false, null, null); return; }
            var r = await _voltix.DeveloperAsync(HttpMethod.Post, "/v1/dev/verifica", new JsonObject(), token, Ct);
            var ok = r?["developer"]?.GetValue<bool>() == true;
            if (ok) LeggiCollegamento(r);
            ImpostaDeveloper(ok, r?["email"]?.GetValue<string>(), account);
            if (ok)
            {
                _log.Info("Account developer confermato dal server.");
                MandaEvento("developer", StatoDeveloper());
                await CollegaDeveloperAsync();
            }
        }
        catch (ErroreVoltix ev) when (ev.Stato == 403)
        {
            ImpostaDeveloper(false, null, null); // normale per chi non è developer: nessun avviso
        }
        catch (Exception ex)
        {
            _log.Avviso($"Verifica developer non riuscita: {ex.GetType().Name}");
            ImpostaDeveloper(false, null, null);
        }
    }

    /// <summary>Chiamata al server per le funzioni Developer (con ID token nuovo ogni volta che serve).</summary>
    private async Task<JsonNode?> DevAsync(HttpMethod metodo, string percorso, JsonNode? corpo = null)
    {
        if (!_developer) throw new ErroreUtente("Questa funzione non è disponibile.");
        var token = await _account.IdTokenAsync(_accountDeveloper, Ct)
            ?? throw new ErroreUtente("Non riesco a confermare il tuo account: esci e rientra con l'account Microsoft.");
        try
        {
            return await _voltix.DeveloperAsync(metodo, percorso, corpo, token, Ct);
        }
        catch (ErroreVoltix ev) when (ev.Stato == 403)
        {
            // Il server dice che non sei (più) developer: togliamo la pagina.
            ImpostaDeveloper(false, null, null);
            Naviga("home");
            throw new ErroreUtente("Il server non ti riconosce più come developer.");
        }
    }

    private async Task<JsonNode?> TogliMeAsync()
    {
        try
        {
            var r = await DevAsync(HttpMethod.Post, "/v1/dev/sviluppatori/togli-me");
            _log.Info("Ti sei tolto dai developer.");
            ImpostaDeveloper(false, null, null);
            Naviga("home");
            return r;
        }
        catch (ErroreVoltix ev) when (ev.Codice == "ultimo_developer")
        {
            throw new ErroreUtente("Sei l'unico developer: aggiungine un altro prima di toglierti");
        }
    }

    private async Task<JsonNode?> StatisticheAsync()
    {
        var orologio = Stopwatch.StartNew();
        var r = await DevAsync(HttpMethod.Get, "/v1/dev/statistiche");
        if (r is JsonObject o) o["tempoRispostaMs"] = orologio.ElapsedMilliseconds;
        return r;
    }

    private Task<JsonNode?> SalvaNotiziaAsync(JsonNode? d)
    {
        var corpo = new JsonObject
        {
            ["titolo"] = (d?["titolo"]?.GetValue<string>() ?? "").Trim(),
            ["testo"] = (d?["testo"]?.GetValue<string>() ?? "").Trim(),
        };
        var link = d?["link"]?.GetValue<string>()?.Trim();
        var immagine = d?["immagine"]?.GetValue<string>()?.Trim();
        if (!string.IsNullOrEmpty(link)) corpo["link"] = link;
        if (!string.IsNullOrEmpty(immagine)) corpo["immagine"] = immagine;
        if (corpo["titolo"]!.GetValue<string>() == "" || corpo["testo"]!.GetValue<string>() == "")
            throw new ErroreUtente("Scrivi il titolo e il testo della notizia.");
        return d?["id"] is JsonValue v && v.TryGetValue<long>(out var id)
            ? DevAsync(HttpMethod.Put, "/v1/dev/notizie/" + id, corpo)
            : DevAsync(HttpMethod.Post, "/v1/dev/notizie", corpo);
    }

    private Task<JsonNode?> SalvaRegoleAsync(string testo)
    {
        // Primo controllo qui (JSON valido); il controllo completo del formato lo fa il server.
        JsonNode? regole;
        try { regole = JsonNode.Parse(testo); }
        catch (JsonException ex) { throw new ErroreUtente($"Il testo non è un JSON valido (riga {ex.LineNumber + 1}): controlla virgole e parentesi."); }
        if (regole is not JsonObject) throw new ErroreUtente("Le regole devono essere un oggetto JSON { ... }.");
        return DevAsync(HttpMethod.Put, "/v1/dev/regole", new JsonObject { ["regole"] = regole });
    }

    // ---------- Versioni (solo developer) ----------
    private async Task<JsonNode?> VersioniDeveloperAsync()
    {
        if (!_developer) throw new ErroreUtente("Questa funzione non è disponibile.");
        var elenco = await _aggiornamenti.ElencoAsync(Ct, conBeta: true);
        var arr = new JsonArray();
        foreach (var v in elenco) arr.Add(InfoJson(v));
        return new JsonObject
        {
            ["installata"] = Costanti.VersioneTesto,
            ["restaSu"] = _imp.RestaSuVersione,
            ["dallaCache"] = _aggiornamenti.DallaCache,
            ["versioni"] = arr,
        };
    }

    private async Task<JsonNode?> InstallaVersioneDeveloperAsync(string versione)
    {
        if (!_developer) throw new ErroreUtente("Questa funzione non è disponibile.");
        var elenco = await _aggiornamenti.ElencoAsync(Ct, conBeta: true);
        var info = elenco.FirstOrDefault(v => v.Versione.ToString(3) == versione)
            ?? throw new ErroreUtente("Versione non trovata su GitHub.");
        if (info.Versione == Costanti.VersioneLauncher) throw new ErroreUtente("Questa versione è già installata.");
        if (info.Versione < Costanti.VersioneLauncher)
        {
            // Tornando indietro attiviamo "Resta su questa versione", sennò ti verrebbe subito riproposto l'aggiornamento.
            _imp.RestaSuVersione = true;
            _imp.Salva(FileImpostazioni);
            _log.Info($"Ritorno alla versione {versione} chiesto da un developer.");
        }
        return await InstallaAsync(info);
    }

    /// <summary>
    /// "Pubblica": chiede al server Voltix di trasformare la beta in versione normale per tutti.
    /// Il launcher NON ha chiavi GitHub: le ha solo il server, che prima controlla l'ID token del developer.
    /// </summary>
    private async Task<JsonNode?> PubblicaVersioneAsync(string versione)
    {
        if (!_developer) throw new ErroreUtente("Questa funzione non è disponibile.");
        if (!System.Text.RegularExpressions.Regex.IsMatch(versione, @"^\d{1,3}\.\d{1,3}\.\d{1,3}$"))
            throw new ErroreUtente("Versione non valida.");
        var r = await DevAsync(HttpMethod.Post, "/v1/dev/pubblica", new JsonObject { ["versione"] = versione });
        _log.Info($"Versione {versione} pubblicata per tutti (chiesto da un developer).");
        return r;
    }

    private JsonNode? ImpostaRestaSu(bool attivo)
    {
        if (!_developer) throw new ErroreUtente("Questa funzione non è disponibile.");
        _imp.RestaSuVersione = attivo;
        _imp.Salva(FileImpostazioni);
        if (!attivo) _ = ControllaAggiornamentiAsync(false);
        return new JsonObject { ["restaSu"] = attivo };
    }

    // ---------- Diagnostica ----------
    private JsonNode Diagnostica()
    {
        if (!_developer) throw new ErroreUtente("Questa funzione non è disponibile.");
        string testo;
        try
        {
            // Leggiamo anche se il file è aperto in scrittura; prendiamo le ultime 400 righe.
            using var fs = new FileStream(_log.PercorsoFile, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
            using var lettore = new StreamReader(fs);
            var righe = lettore.ReadToEnd().Split('\n');
            testo = string.Join('\n', righe.TakeLast(400));
        }
        catch (Exception ex) { testo = $"(log non leggibile: {ex.GetType().Name})"; }
        // Il log è già pulito riga per riga; lo ripuliamo comunque prima di mostrarlo.
        testo = Sanificatore.Pulisci(testo, _log.NomiDaNascondere);
        return new JsonObject
        {
            ["log"] = testo,
            ["ultimoErroreAccesso"] = _ultimaDiagnosi == null ? null
                : new JsonObject { ["codice"] = _ultimaDiagnosi.Codice, ["dettagli"] = _ultimaDiagnosi.Dettagli },
            ["versione"] = Costanti.VersioneTesto,
            ["windows"] = Sistema.VersioneWindows(),
        };
    }
}
