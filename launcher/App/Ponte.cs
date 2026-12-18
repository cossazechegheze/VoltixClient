using System.Diagnostics;
using System.Text.Json;
using System.Text.Json.Nodes;
using Microsoft.Web.WebView2.Core;
using VoltixClient.Core;
using VoltixClient.Core.Accesso;

namespace VoltixClient.App;

/// <summary>
/// Il "ponte" tra l'interfaccia (JavaScript) e il programma (C#).
///
/// JavaScript manda:   {"id": 7, "azione": "gioco.avvia", "dati": {...}}
/// C# risponde:        {"tipo": "risposta", "id": 7, "ok": true, "risultato": {...}}
///                  o  {"tipo": "risposta", "id": 7, "ok": false, "errore": "frase in italiano"}
/// C# può anche mandare notizie da solo:  {"tipo": "evento", "nome": "progresso", "dati": {...}}
///
/// REGOLA: verso l'interfaccia non mandiamo MAI token.
/// </summary>
public sealed partial class Ponte
{
    private readonly FinestraPrincipale _finestra;
    private readonly CoreWebView2 _web;
    private readonly string _paginaIniziale;
    private readonly bool _regioneNonClient;
    private readonly Dictionary<string, Func<JsonNode?, Task<JsonNode?>>> _azioni = new();
    private readonly CancellationTokenSource _chiusura = new();

    // Servizi
    private readonly string _cartellaLauncher = Path.Combine(Percorsi.DatiPredefiniti, "launcher");
    private readonly Impostazioni _imp;
    private Percorsi _percorsi;
    private readonly Registro _log;
    private readonly HttpClient _http;
    private readonly ServiziMojang _mojang;
    private readonly ServerVoltix _voltix;
    private readonly GestoreAccount _account;
    private readonly Aggiornamenti _aggiornamenti;
    private Lanciatore _lanciatore;

    // Stato
    private AccountAttivo? _attivo;
    private Process? _gioco;
    private bool _preparazioneInCorso;
    private string? _tipoUltimoGioco;
    private InfoAggiornamento? _aggiornamento;
    private byte[]? _skinScelta;
    private System.Windows.Forms.Timer? _timerPresenza;
    private readonly int _ramMb = Sistema.RamTotaleMb();

    public Ponte(FinestraPrincipale finestra, CoreWebView2 web, string paginaIniziale, bool regioneNonClient)
    {
        _finestra = finestra;
        _web = web;
        _paginaIniziale = paginaIniziale;
        _regioneNonClient = regioneNonClient;

        _imp = Impostazioni.Carica(Path.Combine(_cartellaLauncher, "impostazioni.json"));
        ApplicaSceltaInstallazione();
        _percorsi = new Percorsi(_imp.CartellaDati, _cartellaLauncher);
        _percorsi.CreaCartelle();
        _log = new Registro(_percorsi.Log);
        _log.Info($"Avvio launcher {Costanti.VersioneTesto} su {Sistema.VersioneWindows()}");

        _http = new HttpClient(new SocketsHttpHandler
        {
            AllowAutoRedirect = true,
            MaxAutomaticRedirections = 10,
            PooledConnectionLifetime = TimeSpan.FromMinutes(5),
        })
        { Timeout = TimeSpan.FromMinutes(10) };
        _http.DefaultRequestHeaders.UserAgent.ParseAdd($"{Costanti.UserAgent}/{Costanti.VersioneTesto}");

        _mojang = new ServiziMojang(_http);
        _voltix = new ServerVoltix(_http, _mojang, _percorsi.FileVoltix, _log);
        _voltix.Spento = !_imp.FunzioniOnline;
        _account = new GestoreAccount(_percorsi, _http, _log);
        _aggiornamenti = new Aggiornamenti(_http, _log, Path.Combine(_cartellaLauncher, "cache-aggiornamenti.json"));
        _lanciatore = new Lanciatore(_percorsi, _http, _log);

        RegistraAzioni();
    }

    private string FileImpostazioni => Path.Combine(_cartellaLauncher, "impostazioni.json");
    private CancellationToken Ct => _chiusura.Token;

    // ==================================================================
    // Messaggi da/verso JavaScript
    // ==================================================================
    public async void Ricevi(CoreWebView2WebMessageReceivedEventArgs e)
    {
        // Accettiamo messaggi solo dalla nostra interfaccia.
        if (!e.Source.StartsWith($"https://{Costanti.HostInterfaccia}/", StringComparison.OrdinalIgnoreCase)) return;
        JsonNode? msg;
        try { msg = JsonNode.Parse(e.WebMessageAsJson); } catch { return; }
        var id = msg?["id"]?.GetValue<int>() ?? 0;
        var azione = msg?["azione"]?.GetValue<string>() ?? "";
        var dati = msg?["dati"];

        var risposta = new JsonObject { ["tipo"] = "risposta", ["id"] = id };
        try
        {
            if (!_azioni.TryGetValue(azione, out var gestore)) throw new ErroreUtente("Azione sconosciuta.");
            JsonNode? risultato;
            try { risultato = await gestore(dati); }
            catch (ErroreVoltix ev) when (ev.Codice == "non_collegato")
            {
                // Non eravamo collegati a Voltix: proviamo a ricollegarci e, se va, riproviamo una volta.
                if (!await RiprovaCollegamentoAsync()) throw;
                risultato = await gestore(dati);
            }
            risposta["ok"] = true;
            risposta["risultato"] = risultato;
        }
        catch (Exception ex)
        {
            risposta["ok"] = false;
            risposta["errore"] = MessaggioErrore(ex);
            if (ex is ErroreVoltix ev) risposta["codice"] = ev.Codice;
            if (ex is ErroreUtente eu && eu.Codice != null) risposta["codice"] = eu.Codice;
            if (ex is ErroreUtente { Extra: not null } eux) risposta["extra"] = eux.Extra.DeepClone();
            if (ex is ErroreVoltix evx) _log.Errore($"Azione {azione} non riuscita ({evx.Message}) {evx.PerLog()}");
            else if (ex is not ErroreUtente) _log.Errore($"Azione {azione} non riuscita", ex);
        }
        Manda(risposta);
    }

    public void MandaEvento(string nome, JsonNode? dati) =>
        Manda(new JsonObject { ["tipo"] = "evento", ["nome"] = nome, ["dati"] = dati });

    private void Manda(JsonObject messaggio)
    {
        if (_finestra.IsDisposed) return;
        if (_finestra.InvokeRequired) { _finestra.BeginInvoke(() => Manda(messaggio)); return; }
        try { _web.PostWebMessageAsJson(messaggio.ToJsonString()); } catch { }
    }

    public void Naviga(string pagina) => MandaEvento("naviga", new JsonObject { ["pagina"] = pagina });

    public void Chiudi()
    {
        _chiusura.Cancel();
        _timerPresenza?.Stop();
        _timerAggiornamenti?.Stop();
    }

    /// <summary>Errore "previsto" con un messaggio già pronto per l'utente.</summary>
    private sealed class ErroreUtente(string messaggio, string? codice = null, JsonObject? extra = null) : Exception(messaggio)
    {
        public string? Codice { get; } = codice;
        /// <summary>Dati in più per l'interfaccia (es. codice errore e dettagli da copiare).</summary>
        public JsonObject? Extra { get; } = extra;
    }

    private static string MessaggioErrore(Exception ex) => ex switch
    {
        ErroreUtente => ex.Message,
        ErroreVoltix ev => ev.Stato switch
        {
            401 => "Non sei collegato a Voltix. Entra con il tuo account Minecraft.",
            429 => "Troppe richieste: aspetta un minuto e riprova.",
            >= 500 => "Il server Voltix ha un problema. Riprova più tardi.",
            _ => ev.Message,
        },
        HttpRequestException h when h.StatusCode == System.Net.HttpStatusCode.Unauthorized => ErroriAccesso.Scaduto,
        HttpRequestException => "Non riesco a collegarmi a Internet (o il server non risponde). Riprova tra poco.",
        TaskCanceledException => "L'operazione ci ha messo troppo ed è stata annullata.",
        FileNotFoundException f => f.Message,
        InvalidDataException d => d.Message,
        UnauthorizedAccessException => "Windows non mi permette di scrivere in quella cartella.",
        IOException => "Problema con un file sul disco: " + ex.Message,
        _ when EErroreAccesso(ex) => ErroriAccesso.Messaggio(ex),
        _ => "Qualcosa è andato storto. Se succede ancora usa \"Segnala un problema\" nelle Impostazioni.",
    };

    private static bool EErroreAccesso(Exception ex) =>
        ex.GetType().Namespace?.StartsWith("CmlLib.Core.Auth") == true ||
        ex.GetType().Namespace?.StartsWith("XboxAuthNet") == true ||
        ex.GetType().Namespace?.StartsWith("Microsoft.Identity") == true ||
        ex is AggregateException;

    private static string Testo(JsonNode? dati, string chiave) =>
        dati?[chiave]?.GetValue<string>() ?? throw new ErroreUtente("Dati mancanti.");

    // ==================================================================
    // Elenco delle azioni
    // ==================================================================
    private void RegistraAzioni()
    {
        // --- generale e finestra ---
        _azioni["inizio"] = _ => Task.FromResult<JsonNode?>(StatoIniziale());
        _azioni["finestra.minimizza"] = _ => Fatto(_finestra.Minimizza);
        _azioni["finestra.massimizza"] = _ => Fatto(_finestra.MassimizzaORipristina);
        _azioni["finestra.chiudi"] = _ => Fatto(_finestra.Close);
        _azioni["finestra.trascina"] = _ => Fatto(_finestra.IniziaTrascinamento);
        _azioni["link.apri"] = d => Task.FromResult<JsonNode?>(Collegamenti.Apri(d?["url"]?.GetValue<string>()));

        // --- impostazioni ---
        _azioni["impostazioni.salva"] = d => Task.FromResult(SalvaImpostazioni(d));
        _azioni["impostazioni.scegliJava"] = _ => Task.FromResult(ScegliJava());
        _azioni["impostazioni.cambiaCartella"] = _ => Task.FromResult(CambiaCartella());
        _azioni["impostazioni.apriCartella"] = _ => Fatto(() => Collegamenti.ApriCartella(_percorsi.Dati));
        _azioni["segnala"] = _ => SegnalaAsync();

        // --- account ---
        _azioni["account.elenco"] = _ => Task.FromResult<JsonNode?>(ElencoAccount());
        _azioni["account.aggiungi"] = _ => AggiungiAccountAsync();
        _azioni["account.usa"] = d => UsaAccountAsync(Testo(d, "id"));
        _azioni["account.esci"] = d => EsciAccountAsync(Testo(d, "id"));

        // --- gioco, versioni, mod ---
        _azioni["gioco.avvia"] = d => AvviaGiocoAsync(Testo(d, "versione"));
        _azioni["gioco.apriLog"] = d => Fatto(() => ApriLog(d?["tipo"]?.GetValue<string>()));
        _azioni["gioco.apriCartella"] = d => Fatto(() => Collegamenti.ApriCartella(_percorsi.Istanza(Voce(Testo(d, "versione")).Tipo)));
        _azioni["versioni.elenco"] = _ => Task.FromResult<JsonNode?>(ElencoVersioni());
        _azioni["versioni.ripara"] = d => RiparaAsync(Testo(d, "versione"));
        _azioni["versioni.riparaTutto"] = _ => RiparaTuttoAsync();
        _azioni["mod.elenco"] = _ => Task.FromResult<JsonNode?>(ElencoMod());
        RegistraAzioniDeveloper();
        _azioni["mod.imposta"] = d => Fatto(() => Moduli().Imposta(Testo(d, "id"), d?["attivo"]?.GetValue<bool>() ?? false));

        // --- notizie, skin ---
        _azioni["notizie.carica"] = _ => NotizieAsync();
        _azioni["skin.stato"] = _ => SkinStatoAsync();
        _azioni["skin.scegli"] = _ => Task.FromResult(ScegliSkin());
        _azioni["skin.carica"] = d => CaricaSkinAsync(d?["variante"]?.GetValue<string>() ?? "classic");
        _azioni["skin.ripristina"] = _ => RipristinaSkinAsync();

        // --- server Voltix: amici e cosmetici ---
        _azioni["voltix.stato"] = _ => Task.FromResult<JsonNode?>(new JsonObject { ["collegato"] = _voltix.Collegato });
        _azioni["voltix.collega"] = _ => CollegaVoltixAsync();
        _azioni["amici.elenco"] = _ => _voltix.GetAsync("/v1/amici", Ct);
        _azioni["amici.cerca"] = d => _voltix.GetAsync("/v1/amici/cerca?nome=" + Uri.EscapeDataString(Testo(d, "nome")), Ct);
        _azioni["amici.richiesta"] = d => _voltix.PostAsync("/v1/amici/richiesta", new JsonObject { ["nome"] = Testo(d, "nome") }, Ct);
        _azioni["amici.accetta"] = d => _voltix.PostAsync("/v1/amici/accetta", new JsonObject { ["uuid"] = Testo(d, "uuid") }, Ct);
        _azioni["amici.rifiuta"] = d => _voltix.PostAsync("/v1/amici/rifiuta", new JsonObject { ["uuid"] = Testo(d, "uuid") }, Ct);
        _azioni["amici.rimuovi"] = d => _voltix.PostAsync("/v1/amici/rimuovi", new JsonObject { ["uuid"] = Testo(d, "uuid") }, Ct);
        _azioni["cosmetici.stato"] = _ => _voltix.GetAsync("/v1/cosmetici", Ct);
        _azioni["cosmetici.imposta"] = d =>
        {
            var corpo = new JsonObject();
            if (d?["logo"] is JsonValue l) corpo["logo"] = l.GetValue<bool>();
            if (d?["mantello"] is JsonValue m) corpo["mantello"] = m.GetValue<bool>();
            return _voltix.PostAsync("/v1/cosmetici", corpo, Ct);
        };
    }

    private static Task<JsonNode?> Fatto(Action azione)
    {
        azione();
        return Task.FromResult<JsonNode?>(true);
    }

    // ==================================================================
    // Stato iniziale
    // ==================================================================
    private JsonNode StatoIniziale()
    {
        var stato = new JsonObject
        {
            ["versione"] = Costanti.VersioneTesto,
            ["pagina"] = _paginaIniziale,
            ["regioneNonClient"] = _regioneNonClient,
            ["massimizzata"] = _finestra.EMassimizzata,
            ["ramTotaleMb"] = _ramMb,
            ["memoriaConsigliataMb"] = Sistema.MemoriaConsigliataMb(_ramMb),
            ["impostazioni"] = ImpostazioniJson(),
            ["versioni"] = ElencoVersioni(),
            ["account"] = ElencoAccount(),
            ["inGioco"] = _gioco is { HasExited: false },
        };
        // Lavori in sottofondo: accesso automatico all'ultimo account e controllo aggiornamenti.
        _ = AccessoAutomaticoAsync();
        AvviaControlloAggiornamenti();
        return stato;
    }

    private JsonObject ImpostazioniJson() => new()
    {
        ["memoriaMb"] = _imp.MemoriaMb == 0 ? Sistema.MemoriaConsigliataMb(_ramMb) : _imp.MemoriaMb,
        ["javaAutomatico"] = _imp.JavaAutomatico,
        ["percorsoJava"] = _imp.PercorsoJava,
        ["larghezza"] = _imp.Larghezza,
        ["altezza"] = _imp.Altezza,
        ["schermoIntero"] = _imp.SchermoIntero,
        ["dopoAvvio"] = _imp.DopoAvvio,
        ["lingua"] = _imp.Lingua,
        ["cartellaDati"] = _percorsi.Dati,
        ["versioneScelta"] = _imp.VersioneScelta,
        ["funzioniOnline"] = _imp.FunzioniOnline,
    };

    private JsonNode? SalvaImpostazioni(JsonNode? d)
    {
        if (d == null) return ImpostazioniJson();
        if (d["memoriaMb"] is JsonValue mem) _imp.MemoriaMb = mem.GetValue<int>();
        if (d["javaAutomatico"] is JsonValue ja) _imp.JavaAutomatico = ja.GetValue<bool>();
        if (d["larghezza"] is JsonValue la) _imp.Larghezza = la.GetValue<int>();
        if (d["altezza"] is JsonValue al) _imp.Altezza = al.GetValue<int>();
        if (d["schermoIntero"] is JsonValue si) _imp.SchermoIntero = si.GetValue<bool>();
        if (d["dopoAvvio"] is JsonValue da) _imp.DopoAvvio = da.GetValue<string>();
        if (d["lingua"] is JsonValue li) _imp.Lingua = li.GetValue<string>();
        if (d["versioneScelta"] is JsonValue vs && CatalogoVersioni.Carica(FileVersioni).Any(v => v.Id == vs.GetValue<string>()))
            _imp.VersioneScelta = vs.GetValue<string>();
        if (d["funzioniOnline"] is JsonValue fo && fo.GetValue<bool>() != _imp.FunzioniOnline)
        {
            _imp.FunzioniOnline = fo.GetValue<bool>();
            _voltix.Spento = !_imp.FunzioniOnline;
            if (!_imp.FunzioniOnline) { _voltix.Esci(); FermaPresenza(); }
            else _ = CollegaVoltixAsync();
        }
        if (_imp.JavaAutomatico) _imp.PercorsoJava = null;
        _imp.Salva(FileImpostazioni);
        return ImpostazioniJson();
    }

    private JsonNode? ScegliJava()
    {
        using var dialogo = new OpenFileDialog
        {
            Title = "Scegli javaw.exe",
            Filter = "Java (javaw.exe)|javaw.exe|Programmi (*.exe)|*.exe",
            CheckFileExists = true,
        };
        if (dialogo.ShowDialog(_finestra) != DialogResult.OK) return null;
        _imp.PercorsoJava = dialogo.FileName;
        _imp.JavaAutomatico = false;
        _imp.Salva(FileImpostazioni);
        return ImpostazioniJson();
    }

    private JsonNode? CambiaCartella()
    {
        if (_gioco is { HasExited: false } || _preparazioneInCorso)
            throw new ErroreUtente("Chiudi il gioco prima di cambiare la cartella dei dati.");
        using var dialogo = new FolderBrowserDialog
        {
            Description = "Scegli dove salvare i file del gioco",
            UseDescriptionForTitle = true,
            SelectedPath = _percorsi.Dati,
        };
        if (dialogo.ShowDialog(_finestra) != DialogResult.OK) return null;
        var nuova = dialogo.SelectedPath;
        _imp.CartellaDati = string.Equals(Path.GetFullPath(nuova), Path.GetFullPath(Percorsi.DatiPredefiniti), StringComparison.OrdinalIgnoreCase) ? null : nuova;
        _imp.Salva(FileImpostazioni);
        _percorsi = new Percorsi(_imp.CartellaDati, _cartellaLauncher);
        _percorsi.CreaCartelle();
        _lanciatore = new Lanciatore(_percorsi, _http, _log);
        _log.Info("Cartella dati cambiata.");
        return ImpostazioniJson();
    }

    // ==================================================================
    // Account
    // ==================================================================
    private JsonNode ElencoAccount()
    {
        var lista = new JsonArray();
        try
        {
            _account.Inizializza();
            foreach (var a in _account.Elenco())
            {
                lista.Add(new JsonObject
                {
                    ["id"] = a.Id,
                    ["nome"] = a.Nome,
                    ["uuid"] = a.Uuid,
                    ["gamertag"] = a.Gamertag,
                    ["skin"] = SkinInCache(a.Uuid),
                    ["attivo"] = a.Id == _imp.AccountAttivo,
                });
            }
        }
        catch (Exception ex) { _log.Errore("Elenco account non leggibile", ex); }
        return new JsonObject
        {
            ["elenco"] = lista,
            ["attivo"] = _attivo == null ? null : DescriviAttivo(),
            ["voltix"] = _voltix.Collegato,
        };
    }

    private JsonObject DescriviAttivo() => new()
    {
        ["id"] = _attivo!.Info.Id,
        ["nome"] = _attivo.Info.Nome,
        ["uuid"] = _attivo.Info.Uuid,
        ["gamertag"] = _attivo.Info.Gamertag,
        ["skin"] = SkinInCache(_attivo.Info.Uuid),
    };

    private string? SkinInCache(string? uuid)
    {
        if (string.IsNullOrEmpty(uuid)) return null;
        var file = Path.Combine(_percorsi.Cache, $"skin-{uuid}.png");
        return File.Exists(file) ? "data:image/png;base64," + Convert.ToBase64String(File.ReadAllBytes(file)) : null;
    }

    private async Task AggiornaSkinInCacheAsync()
    {
        if (_attivo?.Info.Uuid is not { } uuid) return;
        try
        {
            var skin = await _mojang.SkinAttualeAsync(_attivo.TokenMinecraft, Ct);
            if (skin.Url == null) return;
            var url = skin.Url.StartsWith("http://") ? "https://" + skin.Url[7..] : skin.Url;
            var png = await _http.GetByteArrayAsync(url, Ct);
            Directory.CreateDirectory(_percorsi.Cache);
            await File.WriteAllBytesAsync(Path.Combine(_percorsi.Cache, $"skin-{uuid}.png"), png, Ct);
            MandaEvento("account", ElencoAccount());
        }
        catch (Exception ex) { _log.Avviso($"Skin non aggiornata: {ex.GetType().Name}"); }
    }

    private async Task AccessoAutomaticoAsync()
    {
        if (string.IsNullOrEmpty(_imp.AccountAttivo)) return;
        try
        {
            _account.Inizializza();
            _attivo = await _account.UsaInSilenzioAsync(_imp.AccountAttivo, Ct);
            MandaEvento("account", ElencoAccount());
            _ = AggiornaSkinInCacheAsync();
            _ = ControllaDeveloperAsync();
            await CollegaVoltixAsync();
        }
        catch (Exception ex)
        {
            var diagnosi = DiagnosiAccesso.Crea(ex, _log.NomiDaNascondere);
            _log.Avviso($"Accesso automatico non riuscito: {diagnosi.Codice}\n{diagnosi.Dettagli}");
            _ = ControllaDeveloperAsync();
            MandaEvento("account", ElencoAccount());
            MandaEvento("avviso", new JsonObject { ["testo"] = ErroriAccesso.Messaggio(ex) == ErroriAccesso.Generico ? ErroriAccesso.Scaduto : ErroriAccesso.Messaggio(ex) });
        }
    }

    private async Task<JsonNode?> AggiungiAccountAsync()
    {
        _account.Inizializza();
        try
        {
            _attivo = await _account.AggiungiAsync(Ct);
        }
        catch (Exception ex)
        {
            // Anche se Xbox o Minecraft hanno dato errore, il login Microsoft può essere riuscito:
            // ci ricordiamo l'account Microsoft così la verifica developer funziona lo stesso.
            if (_account.UltimoAccountMicrosoft != null)
            {
                _imp.UltimoAccountMicrosoft = _account.UltimoAccountMicrosoft;
                _imp.Salva(FileImpostazioni);
                _ = ControllaDeveloperAsync();
            }
            throw ErroreAccesso(ex, "Aggiunta account");
        }
        if (_account.UltimoAccountMicrosoft != null) _imp.UltimoAccountMicrosoft = _account.UltimoAccountMicrosoft;
        _imp.AccountAttivo = _attivo.Info.Id;
        _imp.Salva(FileImpostazioni);
        _finestra.MostraDavanti(); // dopo il browser torniamo davanti
        _ = AggiornaSkinInCacheAsync();
        _ = CollegaVoltixAsync();
        _ = ControllaDeveloperAsync();
        return ElencoAccount();
    }

    private async Task<JsonNode?> UsaAccountAsync(string id)
    {
        _account.Inizializza();
        try { _attivo = await _account.UsaAsync(id, Ct); }
        catch (Exception ex)
        {
            throw ErroreAccesso(ex, "Cambio account");
        }
        _imp.AccountAttivo = id;
        _imp.Salva(FileImpostazioni);
        _voltix.Esci();
        _ = AggiornaSkinInCacheAsync();
        _ = CollegaVoltixAsync();
        _ = ControllaDeveloperAsync();
        return ElencoAccount();
    }

    private async Task<JsonNode?> EsciAccountAsync(string id)
    {
        _account.Inizializza();
        var uuid = _account.Elenco().FirstOrDefault(a => a.Id == id)?.Uuid;
        await _account.EsciAsync(id, Ct);
        if (uuid != null)
        {
            _voltix.Dimentica(uuid);
            try { File.Delete(Path.Combine(_percorsi.Cache, $"skin-{uuid}.png")); } catch { }
        }
        if (_attivo?.Info.Id == id) { _attivo = null; _voltix.Esci(); FermaPresenza(); }
        if (_imp.AccountAttivo == id) { _imp.AccountAttivo = null; _imp.Salva(FileImpostazioni); }
        return ElencoAccount();
    }

    /// <summary>
    /// L'installatore chiede se attivare le funzioni online e scrive la risposta in
    /// launcher\scelta-installazione.json. Qui la mettiamo nelle impostazioni e cancelliamo il file.
    /// </summary>
    private void ApplicaSceltaInstallazione()
    {
        var file = Path.Combine(_cartellaLauncher, "scelta-installazione.json");
        if (!File.Exists(file)) return;
        try
        {
            if (JsonNode.Parse(File.ReadAllText(file))?["funzioniOnline"] is JsonValue v && v.TryGetValue<bool>(out var online))
            {
                _imp.FunzioniOnline = online;
                _imp.Salva(FileImpostazioni);
            }
        }
        catch (Exception) { /* file rovinato: teniamo le impostazioni come sono */ }
        try { File.Delete(file); } catch { }
    }

    private AccountAttivo RichiediAccount() =>
        _attivo ?? throw new ErroreUtente("Per questa funzione serve un account: aggiungilo nella pagina Account.", "serve_account");

    // ==================================================================
    // Server Voltix
    // ==================================================================
    private async Task<JsonNode?> CollegaVoltixAsync()
    {
        if (_attivo == null || _voltix.Spento) return new JsonObject { ["collegato"] = false };
        try
        {
            await _voltix.AccediAsync(_attivo.Sessione.Username ?? "", _attivo.Sessione.UUID ?? "", _attivo.TokenMinecraft, Ct);
            AvviaPresenza();
            MandaEvento("voltix", new JsonObject { ["collegato"] = true });
            _ = CollegaDeveloperAsync();
            _ = AggiornaCanaleAsync();
            return new JsonObject { ["collegato"] = true };
        }
        catch (Exception ex)
        {
            _log.Avviso(ex is ErroreVoltix ev
                ? $"Collegamento a Voltix non riuscito: {ev.PerLog()} messaggio={ev.Message}"
                : $"Collegamento a Voltix non riuscito: {ex.GetType().Name}: {ex.Message}");
            MandaEvento("voltix", new JsonObject { ["collegato"] = false });
            return new JsonObject { ["collegato"] = false };
        }
    }

    private DateTime _ultimoTentativoVoltix = DateTime.MinValue;

    /// <summary>Riprova a collegarsi a Voltix (al massimo una volta ogni 30 secondi).</summary>
    private async Task<bool> RiprovaCollegamentoAsync()
    {
        if (_attivo == null || _voltix.Spento || _voltix.Collegato) return _voltix.Collegato;
        if (DateTime.UtcNow - _ultimoTentativoVoltix < TimeSpan.FromSeconds(30)) return false;
        _ultimoTentativoVoltix = DateTime.UtcNow;
        await CollegaVoltixAsync();
        return _voltix.Collegato;
    }

    private void AvviaPresenza()
    {
        if (_finestra.InvokeRequired) { _finestra.BeginInvoke(AvviaPresenza); return; }
        _timerPresenza ??= new System.Windows.Forms.Timer { Interval = 2 * 60 * 1000 };
        _timerPresenza.Tick -= TickPresenza;
        _timerPresenza.Tick += TickPresenza;
        _timerPresenza.Start();
        TickPresenza(null, EventArgs.Empty);
    }

    private void FermaPresenza() => _timerPresenza?.Stop();

    private async void TickPresenza(object? s, EventArgs e)
    {
        if (!_voltix.Collegato) return;
        try
        {
            var r = await _voltix.PostAsync("/v1/presenza", new JsonObject { ["versioneLauncher"] = Costanti.VersioneTesto }, Ct);
            MandaEvento("presenza", new JsonObject { ["richieste"] = r?["richiesteInArrivo"]?.GetValue<int>() ?? 0 });
        }
        catch (Exception ex) { _log.Avviso($"Presenza: {ex.GetType().Name}"); }
    }

    // ==================================================================
    // Gioco
    // ==================================================================
    private static string FileVersioni => Path.Combine(AppContext.BaseDirectory, "versioni.json");

    private static VoceVersione Voce(string id) =>
        CatalogoVersioni.Carica(FileVersioni).FirstOrDefault(v => v.Id == id) ?? throw new ErroreUtente("Versione sconosciuta.");

    private JsonNode ElencoVersioni()
    {
        var arr = new JsonArray();
        foreach (var v in CatalogoVersioni.Carica(FileVersioni))
        {
            arr.Add(new JsonObject
            {
                ["id"] = v.Id,
                ["nome"] = v.Nome,
                ["minecraft"] = v.Minecraft,
                ["tipo"] = v.Tipo,
                ["installata"] = _lanciatore.EInstallata(v),
            });
        }
        return arr;
    }

    private ConfigModuli Moduli() =>
        new(Path.Combine(AppContext.BaseDirectory, "moduli.json"), _percorsi.Istanza("voltix"));

    private JsonNode ElencoMod()
    {
        var arr = new JsonArray();
        foreach (var m in Moduli().StatoAttuale())
            arr.Add(new JsonObject { ["id"] = m.Id, ["nome"] = m.Nome, ["categoria"] = m.Categoria, ["attivo"] = m.Attivo, ["descrizione"] = m.Descrizione });
        return arr;
    }

    private IProgress<Avanzamento> Progresso(string scopo) => new Progress<Avanzamento>(a =>
        MandaEvento("progresso", new JsonObject
        {
            ["scopo"] = scopo,
            ["passo"] = a.Passo,
            ["percentuale"] = Math.Round(a.Percentuale, 1),
            ["file"] = a.File == null ? null : Path.GetFileName(a.File.Replace('\\', '/')),
            ["testo"] = a.Testo,
        }));

    private async Task<JsonNode?> AvviaGiocoAsync(string idVersione)
    {
        if (_gioco is { HasExited: false }) throw new ErroreUtente("Il gioco è già aperto.");
        if (_installazioneInCorso) throw new ErroreUtente("Sto aggiornando il launcher: aspetta che finisca.");
        if (_preparazioneInCorso) throw new ErroreUtente("Sto già preparando il gioco, aspetta un attimo.");
        var voce = Voce(idVersione);
        RichiediAccount();
        _preparazioneInCorso = true;
        try
        {
            // Rinnoviamo i token (se sono scaduti potrebbe riaprirsi il browser).
            try { _attivo = await _account.UsaAsync(_attivo!.Info.Id, Ct); }
            catch (Exception ex) { throw ErroreAccesso(ex, "Rinnovo accesso prima del gioco"); }

            var opzioni = new OpzioniGioco
            {
                MemoriaMb = _imp.MemoriaMb == 0 ? Sistema.MemoriaConsigliataMb(_ramMb) : _imp.MemoriaMb,
                PercorsoJava = _imp.JavaAutomatico ? null : _imp.PercorsoJava,
                Larghezza = _imp.Larghezza,
                Altezza = _imp.Altezza,
                SchermoIntero = _imp.SchermoIntero,
                Sessione = _attivo!.Sessione,
                FunzioniOnline = _imp.FunzioniOnline,
            };
            _log.Info($"Preparo {voce.Nome}.");
            GiocoPronto pronto;
            try
            {
                pronto = await Task.Run(() => _lanciatore.PreparaAsync(voce, opzioni, Progresso("gioco"), Ct));
            }
            catch (Exception ex) when (EErroreFile(ex))
            {
                throw ErroreGioco(ex, $"Preparazione di {voce.Nome}");
            }

            pronto.Processo.EnableRaisingEvents = true;
            // La mod usa la sessione Voltix del launcher (stesso account): logo e corona subito.
            if (voce.EVoltix && _voltix.SessionePerIlGioco(_attivo.Sessione.UUID) is { } sessione)
                pronto.Processo.StartInfo.Environment["VOLTIX_SESSIONE"] = sessione;
            pronto.Processo.Start(); // NB: la riga di comando NON va mai nel log (contiene il token)
            _gioco = pronto.Processo;
            _tipoUltimoGioco = voce.Tipo;
            _log.Info($"Gioco avviato ({voce.Nome}).");
            MandaEvento("progresso", new JsonObject { ["scopo"] = "gioco", ["passo"] = "avvio", ["percentuale"] = 100 });
            MandaEvento("gioco", new JsonObject { ["stato"] = "in_gioco", ["versione"] = voce.Id });
            _ = SeguiGiocoAsync(pronto.Processo, voce);

            switch (_imp.DopoAvvio)
            {
                case "chiudi":
                    await Task.Delay(1500);
                    _finestra.BeginInvoke(_finestra.Close);
                    break;
                case "riduci":
                    _finestra.Minimizza();
                    break;
            }
            return new JsonObject { ["avviato"] = true };
        }
        finally { _preparazioneInCorso = false; }
    }

    private async Task SeguiGiocoAsync(Process processo, VoceVersione voce)
    {
        var inizio = DateTime.Now;
        try { await processo.WaitForExitAsync(Ct); } catch (OperationCanceledException) { return; }
        var codice = processo.ExitCode;
        _log.Info($"Gioco chiuso con codice {codice} dopo {(DateTime.Now - inizio).TotalMinutes:0} minuti.");
        if (_imp.DopoAvvio == "riduci") _finestra.BeginInvoke(_finestra.MostraDavanti);
        if (codice != 0)
        {
            MandaEvento("gioco", new JsonObject
            {
                ["stato"] = "crash",
                ["versione"] = voce.Id,
                ["codice"] = codice,
                ["motivo"] = $"Minecraft si è chiuso con un errore (codice {codice}). Guarda i log per capire perché.",
            });
        }
        else MandaEvento("gioco", new JsonObject { ["stato"] = "fermo", ["versione"] = voce.Id });
    }

    private void ApriLog(string? tipo)
    {
        tipo ??= _tipoUltimoGioco ?? "voltix";
        if (tipo is not ("voltix" or "vanilla")) tipo = "voltix";
        var istanza = _percorsi.Istanza(tipo);
        var crash = Path.Combine(istanza, "crash-reports");
        var ultimoCrash = Directory.Exists(crash)
            ? new DirectoryInfo(crash).GetFiles("*.txt").OrderByDescending(f => f.LastWriteTimeUtc).FirstOrDefault()
            : null;
        var latest = Path.Combine(istanza, "logs", "latest.log");
        // Se c'è un crash report di adesso mostriamo quello, altrimenti latest.log, altrimenti il log del launcher.
        if (ultimoCrash != null && ultimoCrash.LastWriteTime > DateTime.Now.AddMinutes(-10)) Collegamenti.ApriFile(ultimoCrash.FullName);
        else if (File.Exists(latest)) Collegamenti.ApriFile(latest);
        else if (File.Exists(_log.PercorsoFile)) Collegamenti.ApriFile(_log.PercorsoFile);
        else Collegamenti.ApriCartella(_percorsi.Log);
    }

    private async Task<JsonNode?> RiparaAsync(string idVersione)
    {
        if (_gioco is { HasExited: false } || _preparazioneInCorso) throw new ErroreUtente("Chiudi il gioco prima di riparare.");
        var voce = Voce(idVersione);
        _preparazioneInCorso = true;
        try
        {
            var opzioni = new OpzioniGioco
            {
                MemoriaMb = 1024,
                PercorsoJava = _imp.JavaAutomatico ? null : _imp.PercorsoJava,
            };
            var pronto = await Task.Run(() => _lanciatore.PreparaAsync(voce, opzioni, Progresso("ripara"), Ct, ripara: true));
            pronto.Processo.Dispose(); // non lo avviamo: serviva solo a ricontrollare i file
            _log.Info($"Versione {voce.Nome} riparata.");
            return ElencoVersioni();
        }
        catch (Exception ex) when (EErroreFile(ex))
        {
            throw ErroreGioco(ex, $"Riparazione di {voce.Nome}");
        }
        finally { _preparazioneInCorso = false; }
    }

    /// <summary>
    /// "Ripara installazione" (Impostazioni): per ogni versione ricontrolla TUTTI i file con le
    /// impronte SHA-1, cancella quelli rovinati e li riscarica, riscarica il profilo di Legacy Fabric
    /// e le impronte, e rifà la cartella dei natives.
    /// </summary>
    private async Task<JsonNode?> RiparaTuttoAsync()
    {
        foreach (var v in CatalogoVersioni.Carica(FileVersioni))
            await RiparaAsync(v.Id);
        _log.Info("Installazione riparata (tutte le versioni).");
        return ElencoVersioni();
    }

    // ==================================================================
    // Notizie e skin
    // ==================================================================
    private async Task<JsonNode?> NotizieAsync()
    {
        // Prima le notizie di VoltixClient (scritte dai developer), poi quelle di Minecraft: 3 in tutto.
        var voltix = new List<Notizia>();
        var mojang = new List<Notizia>();
        var compitoVoltix = _voltix.Spento ? Task.FromResult(voltix) : _voltix.NotizieAsync(Ct);
        try { mojang = await _mojang.NotizieAsync(Ct); }
        catch (Exception ex) { _log.Avviso($"Notizie Mojang non disponibili: {ex.GetType().Name}"); }
        try { voltix = await compitoVoltix; }
        catch (Exception ex) { _log.Avviso($"Notizie Voltix non disponibili: {ex.GetType().Name}"); }
        var notizie = voltix.Take(2).Concat(mojang).Take(3).ToList();
        if (notizie.Count == 0) throw new ErroreUtente("Notizie non disponibili.");
        var arr = new JsonArray();
        foreach (var n in notizie)
            arr.Add(new JsonObject
            {
                ["titolo"] = n.Titolo, ["data"] = n.Data, ["testo"] = n.Testo,
                ["immagine"] = n.Immagine, ["link"] = n.Link, ["tipo"] = n.Tipo,
            });
        return arr;
    }

    private async Task<JsonNode?> SkinStatoAsync()
    {
        var a = RichiediAccount();
        var skin = await _mojang.SkinAttualeAsync(a.TokenMinecraft, Ct);
        var dataUrl = await _mojang.ImmagineComeDataUrlAsync(skin.Url, Ct);
        return new JsonObject { ["immagine"] = dataUrl, ["variante"] = skin.Variante, ["nome"] = a.Info.Nome };
    }

    private JsonNode? ScegliSkin()
    {
        using var dialogo = new OpenFileDialog
        {
            Title = "Scegli la tua nuova skin",
            Filter = "Skin Minecraft (*.png)|*.png",
            CheckFileExists = true,
        };
        if (dialogo.ShowDialog(_finestra) != DialogResult.OK) return null;
        var info = new FileInfo(dialogo.FileName);
        if (info.Length > 1024 * 1024) throw new ErroreUtente("Il file è troppo grande per essere una skin.");
        var dati = File.ReadAllBytes(dialogo.FileName);
        var (ok, w, h) = ServiziMojang.ControllaPngSkin(dati);
        if (!ok) throw new ErroreUtente(w == 0 ? "Questo file non è un'immagine PNG valida." : $"La skin deve essere 64x64 o 64x32 pixel (questa è {w}x{h}).");
        _skinScelta = dati;
        return new JsonObject { ["immagine"] = "data:image/png;base64," + Convert.ToBase64String(dati), ["nomeFile"] = info.Name };
    }

    private async Task<JsonNode?> CaricaSkinAsync(string variante)
    {
        var a = RichiediAccount();
        if (_skinScelta == null) throw new ErroreUtente("Scegli prima un file PNG.");
        await _mojang.CaricaSkinAsync(a.TokenMinecraft, _skinScelta, variante, Ct);
        _skinScelta = null;
        _log.Info("Skin cambiata.");
        await Task.Delay(1000); // Mojang ci mette un attimo ad aggiornare il profilo
        await AggiornaSkinInCacheAsync();
        return await SkinStatoAsync();
    }

    private async Task<JsonNode?> RipristinaSkinAsync()
    {
        var a = RichiediAccount();
        await _mojang.RipristinaSkinAsync(a.TokenMinecraft, Ct);
        _log.Info("Skin ripristinata.");
        await Task.Delay(1000);
        await AggiornaSkinInCacheAsync();
        return await SkinStatoAsync();
    }

    // ==================================================================
    // Segnalazione e aggiornamenti
    // ==================================================================
    private async Task<JsonNode?> SegnalaAsync()
    {
        var nomi = new List<string>();
        try { nomi.AddRange(_account.Elenco().SelectMany(a => new[] { a.Nome, a.Gamertag }).OfType<string>()); } catch { }
        var zip = await Task.Run(() => Segnalazione.Crea(_percorsi, _imp, nomi));
        _log.Info("Creato file di segnalazione sul Desktop.");
        Collegamenti.MostraFile(zip);
        return new JsonObject { ["file"] = zip, ["nome"] = Path.GetFileName(zip) };
    }

}
