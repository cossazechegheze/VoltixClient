using System.Diagnostics;
using System.Text.Json.Nodes;
using CmlLib.Core;
using CmlLib.Core.Files;
using CmlLib.Core.Auth;
using CmlLib.Core.Installers;
using CmlLib.Core.ProcessBuilder;
using CmlLib.Core.Version;

namespace VoltixClient.Core;

/// <summary>
/// A che punto siamo: Passo = "prepara" | "download" | "java" | "avvio",
/// Percentuale da 0 a 100, File = nome del file che si sta scaricando.
/// </summary>
public sealed record Avanzamento(string Passo, double Percentuale, string? File = null, string? Testo = null);

/// <summary>Le scelte per avviare il gioco.</summary>
public sealed class OpzioniGioco
{
    public int MemoriaMb { get; set; } = 2048;
    /// <summary>null = Java automatico (scaricato da Mojang). Altrimenti il percorso di javaw.exe.</summary>
    public string? PercorsoJava { get; set; }
    public int Larghezza { get; set; } = 1280;
    public int Altezza { get; set; } = 720;
    public bool SchermoIntero { get; set; }
    /// <summary>La "sessione" del giocatore (nome, uuid, token). Il token va solo al gioco.</summary>
    public MSession? Sessione { get; set; }
    /// <summary>Funzioni online di Voltix (amici, cosmetici, logo): la mod legge questa scelta.</summary>
    public bool FunzioniOnline { get; set; } = true;
}

/// <summary>Risultato della preparazione: il processo del gioco (NON ancora avviato) e alcune informazioni.</summary>
public sealed class GiocoPronto
{
    public required Process Processo { get; init; }
    public required IVersion Versione { get; init; }
    public required string PercorsoJava { get; init; }
    public required string CartellaGioco { get; init; }
    public required string CartellaNatives { get; init; }
    /// <summary>Tutti i file della versione (per i controlli di integrità).</summary>
    public IReadOnlyList<GameFile> File { get; init; } = [];
}

/// <summary>
/// Il cuore del launcher: scarica il gioco con CmlLib e prepara il processo Java.
/// Lo usano sia il launcher vero sia il programma di prova "ProvaAvvio".
/// </summary>
public sealed class Lanciatore
{
    private readonly Percorsi _percorsi;
    private readonly HttpClient _http;
    private readonly Registro? _log;

    public Lanciatore(Percorsi percorsi, HttpClient http, Registro? log = null)
    {
        _percorsi = percorsi;
        _http = http;
        _log = log;
    }

    /// <summary>
    /// Crea il "MinecraftPath": la cartella di gioco è quella dell'istanza (mondi, opzioni, mod),
    /// mentre librerie, versioni, assets e Java sono condivisi.
    /// In CmlLib 4 basta cambiare le proprietà Library/Versions/Assets/Runtime dopo averlo creato.
    /// </summary>
    public MinecraftPath CreaPercorso(VoceVersione voce)
    {
        var istanza = _percorsi.Istanza(voce.Tipo);
        Directory.CreateDirectory(istanza);
        var mp = new MinecraftPath(istanza)
        {
            Library = _percorsi.Librerie,
            Versions = _percorsi.Versioni,
            Assets = _percorsi.Assets,
            Runtime = _percorsi.Runtime,
        };
        mp.CreateDirs();
        return mp;
    }

    /// <summary>true se i file principali della versione sono già sul disco.</summary>
    public bool EInstallata(VoceVersione voce)
    {
        var json = Path.Combine(_percorsi.Versioni, voce.IdMinecraft, voce.IdMinecraft + ".json");
        var jar = Path.Combine(_percorsi.Versioni, voce.Minecraft, voce.Minecraft + ".jar");
        return File.Exists(json) && File.Exists(jar);
    }

    /// <summary>
    /// Mette in "versions" il profilo di Legacy Fabric (es. fabric-loader-0.20.1-1.8.9.json).
    /// Prima prova a scaricarlo, se non va usa la copia di riserva che sta dentro l'app.
    /// </summary>
    public async Task AssicuraProfiloFabricAsync(VoceVersione voce, bool forza, CancellationToken ct)
    {
        var id = voce.IdMinecraft;
        var cartella = Path.Combine(_percorsi.Versioni, id);
        var file = Path.Combine(cartella, id + ".json");
        if (File.Exists(file) && !forza) return;
        Directory.CreateDirectory(cartella);

        string? json = null;
        try
        {
            var url = $"{Costanti.ServerLegacyFabric}/v2/versions/loader/{voce.Minecraft}/{voce.LoaderFabric}/profile/json";
            json = await _http.GetStringAsync(url, ct);
            if (!json.Contains("\"mainClass\"")) json = null;
        }
        catch (Exception ex) when (ex is not OperationCanceledException || !ct.IsCancellationRequested)
        {
            _log?.Avviso($"Profilo Legacy Fabric non scaricabile ({ex.Message}): uso la copia di riserva.");
        }

        if (json == null)
        {
            var riserva = Path.Combine(AppContext.BaseDirectory, "profili", id + ".json");
            if (!File.Exists(riserva))
                throw new FileNotFoundException("Manca il profilo di Legacy Fabric e non c'è Internet.", riserva);
            json = await File.ReadAllTextAsync(riserva, ct);
        }
        // Scriviamo prima un file temporaneo e poi lo rinominiamo: mai un profilo a metà.
        await File.WriteAllTextAsync(file + ".tmp", json, ct);
        File.Move(file + ".tmp", file, true);
        _log?.Info($"Profilo {id} pronto.");
    }

    /// <summary>
    /// Fa tutto: (1) prepara, (2) scarica, (3) Java, (4) costruisce il processo.
    /// Il processo restituito NON è avviato: lo avvia chi chiama (così ProvaAvvio può solo guardarlo).
    /// </summary>
    public async Task<GiocoPronto> PreparaAsync(
        VoceVersione voce,
        OpzioniGioco opzioni,
        IProgress<Avanzamento>? progresso,
        CancellationToken ct,
        bool ripara = false)
    {
        // ---------- 1) PREPARA ----------
        progresso?.Report(new Avanzamento("prepara", 0, null, "Preparazione"));
        var percorso = CreaPercorso(voce);
        if (voce.EVoltix)
        {
            var istanza = _percorsi.Istanza(voce.Tipo);
            SincronizzatoreMod.Sincronizza(SincronizzatoreMod.CartellaSorgente(), Path.Combine(istanza, "mods"), _log);
            new ConfigModuli(Path.Combine(AppContext.BaseDirectory, "moduli.json"), istanza).Assicura(opzioni.FunzioniOnline);
            await AssicuraProfiloFabricAsync(voce, ripara, ct);
        }
        progresso?.Report(new Avanzamento("prepara", 100));

        // ---------- 2) DOWNLOAD ----------
        // Il nostro installatore: scarica in un file temporaneo, controlla e solo dopo rinomina.
        var parametri = MinecraftLauncherParameters.CreateDefault(percorso, _http);
        parametri.GameInstaller = new InstallatoreSicuro(_http);
        var launcher = new MinecraftLauncher(parametri);

        progresso?.Report(new Avanzamento("download", 0, null, "Controllo dei file"));
        var versione = await launcher.GetVersionAsync(voce.IdMinecraft, ct);
        versione = TogliLibrerieDoppie(versione, _log);
        if (voce.EVoltix) versione = await CorreggiLibrerieFabricAsync(versione, ripara, ct);

        // Prima di tutto togliamo i file rovinati (vuoti, troncati, zip che non si aprono):
        // CmlLib altrimenti li considera "già scaricati" se non hanno un'impronta.
        var file = await ElencoFileAsync(launcher, versione, ct);
        var tolti = 0;
        foreach (var f in file)
        {
            if (string.IsNullOrEmpty(f.Path)) continue;
            // Con "ripara" ricalcoliamo anche le impronte SHA-1 qui (oltre al controllo di CmlLib).
            if (Scaricamenti.Controlla(f.Path, f.Size, f.Hash, ripara, out var motivo) == StatoFile.Rovinato)
            {
                _log?.Avviso($"File rovinato, lo riscarico: {f.Path} ({motivo})");
                Scaricamenti.TryDelete(f.Path);
                tolti++;
            }
        }
        if (tolti > 0) _log?.Info($"Tolti {tolti} file rovinati.");
        if (ripara) PulisciNatives(percorso, versione);

        var limitatore = new LimitatoreProgresso(progresso);
        await launcher.GameInstaller.Install(
            file,
            new SyncProgress<InstallerProgressChangedEventArgs>(e => limitatore.File(e)),
            new SyncProgress<ByteProgress>(b => limitatore.Byte(b)),
            ct);
        limitatore.Fine();

        // Controllo finale: tutti i file ci sono e sono integri?
        var problemi = ControllaFile(file);
        if (problemi.Count > 0)
        {
            var (f, motivo) = problemi[0];
            foreach (var (pf, pm) in problemi.Take(10)) _log?.Errore($"File non a posto dopo il download: {pf.Path} ({pm}) url={Scaricamenti.PulisciUrl(pf.Url)}");
            throw new ErroreDownload($"{problemi.Count} file non a posto dopo il download ({motivo})", f.Url ?? "", f.Path ?? "", null, "verifica");
        }

        // ---------- 3) JAVA ----------
        progresso?.Report(new Avanzamento("java", 0, null, "Controllo di Java"));
        string java;
        if (!string.IsNullOrWhiteSpace(opzioni.PercorsoJava))
        {
            java = opzioni.PercorsoJava!;
            if (!File.Exists(java)) throw new FileNotFoundException("Il Java scelto nelle impostazioni non esiste più.", java);
        }
        else
        {
            java = launcher.GetJavaPath(versione) ?? "";
            if (string.IsNullOrEmpty(java) || !File.Exists(java))
                throw new FileNotFoundException("Java non è stato scaricato correttamente. Prova \"Ripara\" nella pagina Versioni.");
        }
        progresso?.Report(new Avanzamento("java", 100));

        // ---------- 4) AVVIO (solo costruzione del processo) ----------
        progresso?.Report(new Avanzamento("avvio", 0, null, "Preparazione dell'avvio"));
        var jvm = new List<MArgument>(MLaunchOption.DefaultExtraJvmArguments)
        {
            // La mod usa questo valore per riaprire il launcher sulla pagina Account.
            new("-Dvoltix.launcher=" + Percorsi.PercorsoExe),
        };
        var opz = new MLaunchOption
        {
            Session = opzioni.Sessione ?? MSession.CreateOfflineSession("Giocatore"),
            JavaPath = java,
            MaximumRamMb = opzioni.MemoriaMb,
            MinimumRamMb = Math.Min(512, opzioni.MemoriaMb),
            ScreenWidth = opzioni.Larghezza,
            ScreenHeight = opzioni.Altezza,
            FullScreen = opzioni.SchermoIntero,
            GameLauncherName = "VoltixClient",
            GameLauncherVersion = Costanti.VersioneTesto,
            ExtraJvmArguments = jvm,
        };
        Process processo;
        try { processo = launcher.BuildProcess(versione, opz); }
        catch (Exception ex) when (ex.GetType().Name.Contains("Zip") || ex is InvalidDataException)
        {
            // I natives non si estraggono: cancelliamo i loro jar così il prossimo avvio li riscarica.
            foreach (var f in file.Where(f => f.Path != null && f.Path.Contains("natives", StringComparison.OrdinalIgnoreCase)))
                Scaricamenti.TryDelete(f.Path!);
            throw new ErroreDownload("i natives non si estraggono: " + ex.Message, "", percorso.GetNativePath(versione.Id), null, "nativi", ex);
        }
        processo.StartInfo.WorkingDirectory = percorso.BasePath;
        processo.StartInfo.UseShellExecute = false;
        processo.StartInfo.RedirectStandardOutput = false;
        processo.StartInfo.RedirectStandardError = false;
        processo.StartInfo.CreateNoWindow = true;
        progresso?.Report(new Avanzamento("avvio", 50));

        return new GiocoPronto
        {
            Processo = processo,
            Versione = versione,
            PercorsoJava = java,
            CartellaGioco = percorso.BasePath,
            CartellaNatives = percorso.GetNativePath(versione.Id),
            File = file,
        };
    }

    /// <summary>Tutti i file della versione e delle versioni "genitore" (come fa CmlLib in InstallAsync).</summary>
    public static async Task<List<GameFile>> ElencoFileAsync(MinecraftLauncher launcher, IVersion versione, CancellationToken ct)
    {
        var tutti = new List<GameFile>();
        foreach (var v in versione.EnumerateToParent())
            tutti.AddRange(await launcher.ExtractFiles(v, ct));
        return tutti;
    }

    /// <summary>Controlla che ogni file ci sia e sia integro (dimensione; zip che si apre se non c'è impronta).</summary>
    public static List<(GameFile File, string Motivo)> ControllaFile(IEnumerable<GameFile> file, bool controllaImpronte = false)
    {
        var problemi = new List<(GameFile, string)>();
        foreach (var f in file)
        {
            if (string.IsNullOrEmpty(f.Path) || string.IsNullOrEmpty(f.Url)) continue;
            if (Scaricamenti.Controlla(f.Path, f.Size, f.Hash, controllaImpronte, out var motivo) != StatoFile.Ok)
                problemi.Add((f, motivo ?? "?"));
        }
        return problemi;
    }

    private void PulisciNatives(MinecraftPath percorso, IVersion versione)
    {
        try
        {
            var cartella = percorso.GetNativePath(versione.Id);
            if (Directory.Exists(cartella)) Directory.Delete(cartella, true);
        }
        catch (Exception ex) { _log?.Avviso($"Cartella natives non cancellabile: {ex.Message}"); }
    }

    /// <summary>
    /// PROBLEMA (errore 404 della 2.0.2): nel profilo di Legacy Fabric la libreria dei natives di LWJGL
    /// ("lwjgl-platform", con "natives") ha l'indirizzo del suo server in "url". CmlLib 4.1.0 però,
    /// quando c'è "natives", ignora "url" (JsonLibraryParser) e la chiede a libraries.minecraft.net,
    /// che risponde 404 ("The specified blob does not exist"). Inoltre le librerie di Fabric non hanno
    /// l'impronta SHA-1 nel profilo.
    /// SOLUZIONE: leggiamo "url" dal profilo e diciamo a CmlLib l'indirizzo giusto dei natives
    /// (https://maven.legacyfabric.net/…-natives-windows.jar). Le impronte SHA-1 le prendiamo dai
    /// file ".sha1" ufficiali dei server maven (le teniamo in voltix-impronte.json).
    /// </summary>
    public async Task<IVersion> CorreggiLibrerieFabricAsync(IVersion versione, bool aggiorna, CancellationToken ct)
    {
        var fileProfilo = Path.Combine(_percorsi.Versioni, versione.Id, versione.Id + ".json");
        if (!File.Exists(fileProfilo)) return versione;
        var indirizzi = IndirizziLibrerie(await File.ReadAllTextAsync(fileProfilo, ct));

        // Impronte: dalla copia salvata, altrimenti dai file .sha1 dei server maven.
        var fileImpronte = Path.Combine(_percorsi.Versioni, versione.Id, "voltix-impronte.json");
        var impronte = new Dictionary<string, string>(StringComparer.Ordinal);
        if (!aggiorna && File.Exists(fileImpronte))
        {
            try
            {
                foreach (var (k, v) in JsonNode.Parse(await File.ReadAllTextAsync(fileImpronte, ct))?.AsObject() ?? [])
                    if (Scaricamenti.ImprontaValida(v?.GetValue<string>()) is { } h) impronte[k] = h;
            }
            catch (Exception) { impronte.Clear(); }
        }
        var daFare = UrlLibrerieSenzaImpronta(versione, indirizzi).Where(u => !impronte.ContainsKey(u)).ToList();
        var nuove = 0;
        foreach (var url in daFare)
        {
            try
            {
                var testo = (await _http.GetStringAsync(url + ".sha1", ct)).Trim();
                if (Scaricamenti.ImprontaValida(testo.Split(' ')[0]) is { } h) { impronte[url] = h.ToLowerInvariant(); nuove++; }
            }
            catch (HttpRequestException ex)
            {
                _log?.Avviso($"Impronta non disponibile: url={Scaricamenti.PulisciUrl(url)}.sha1 http={(int?)ex.StatusCode} (controllerò che lo zip si apra)");
            }
        }
        if (nuove > 0)
        {
            var obj = new JsonObject();
            foreach (var (k, v) in impronte) obj[k] = v;
            await File.WriteAllTextAsync(fileImpronte, obj.ToJsonString(), ct);
        }
        return ApplicaIndirizzi(versione, indirizzi, impronte);
    }

    /// <summary>Dal profilo JSON: nome della libreria → indirizzo del suo server maven ("url").</summary>
    public static Dictionary<string, string> IndirizziLibrerie(string jsonProfilo)
    {
        var mappa = new Dictionary<string, string>(StringComparer.Ordinal);
        foreach (var l in JsonNode.Parse(jsonProfilo)?["libraries"]?.AsArray() ?? [])
        {
            if (l?["name"]?.GetValue<string>() is { } nome && l["url"]?.GetValue<string>() is { Length: > 0 } url)
                mappa[nome] = url.EndsWith('/') ? url : url + "/";
        }
        return mappa;
    }

    /// <summary>Percorso maven: gruppo/artefatto/versione/artefatto-versione[-classificatore].jar</summary>
    public static string PercorsoMaven(string nome, string? classificatore = null)
    {
        var p = nome.Split(':');
        if (p.Length < 3) return nome;
        var file = $"{p[1]}-{p[2]}" + (string.IsNullOrEmpty(classificatore) ? "" : "-" + classificatore) + ".jar";
        return $"{p[0].Replace('.', '/')}/{p[1]}/{p[2]}/{file}";
    }

    private static IEnumerable<string> UrlLibrerieSenzaImpronta(IVersion versione, Dictionary<string, string> indirizzi)
    {
        foreach (var lib in versione.Libraries)
        {
            if (!indirizzi.TryGetValue(lib.Name, out var server)) continue;
            if (lib.Natives is { Count: > 0 } natives)
            {
                foreach (var c in natives.Values.SelectMany(Classificatori)) yield return server + PercorsoMaven(lib.Name, c);
            }
            else if (lib.Artifact != null && Scaricamenti.ImprontaValida(lib.Artifact.GetSha1()) == null)
                yield return server + PercorsoMaven(lib.Name);
        }
    }

    // "natives-windows-${arch}" → natives-windows-64 e natives-windows-32
    private static IEnumerable<string> Classificatori(string c) =>
        c.Contains("${arch}") ? [c.Replace("${arch}", "64"), c.Replace("${arch}", "32")] : [c];

    /// <summary>Mette gli indirizzi giusti dei natives e le impronte SHA-1 nelle librerie della versione.</summary>
    public static IVersion ApplicaIndirizzi(IVersion versione, IReadOnlyDictionary<string, string> indirizzi, IReadOnlyDictionary<string, string> impronte)
    {
        var v = versione as MinecraftVersion ?? versione.ToMutableVersion();
        for (var i = 0; i < v.LibraryList.Count; i++)
        {
            var lib = v.LibraryList[i];
            if (!indirizzi.TryGetValue(lib.Name, out var server)) continue;
            if (lib.Natives is { Count: > 0 } natives && lib.Classifiers == null)
            {
                var classificatori = new Dictionary<string, MFileMetadata>(StringComparer.Ordinal);
                foreach (var c in natives.Values.SelectMany(Classificatori))
                {
                    var url = server + PercorsoMaven(lib.Name, c);
                    classificatori[c] = new MFileMetadata { Url = url, Sha1 = impronte.GetValueOrDefault(url) };
                }
                v.LibraryList[i] = lib with { Classifiers = classificatori };
            }
            else if (lib.Artifact != null && Scaricamenti.ImprontaValida(lib.Artifact.GetSha1()) == null
                     && impronte.TryGetValue(server + PercorsoMaven(lib.Name), out var h))
            {
                v.LibraryList[i] = lib with { Artifact = lib.Artifact with { Sha1 = h } };
            }
        }
        return v;
    }

    /// <summary>
    /// PROBLEMA: Legacy Fabric aggiunge LWJGL "2.9.4+legacyfabric.18", ma la 1.8.9 normale
    /// ha già LWJGL "2.9.4-nightly-20150209". Se restano tutte e due Java può caricare quella sbagliata.
    /// SOLUZIONE: facciamo una copia della versione "genitore" (1.8.9) senza le librerie che
    /// la versione "figlia" (Fabric) sostituisce (stesso gruppo:nome).
    /// </summary>
    public static IVersion TogliLibrerieDoppie(IVersion versione, Registro? log = null)
    {
        if (versione.ParentVersion == null) return versione;

        var figlia = versione.ToMutableVersion();

        // Le librerie "solo natives" di Legacy Fabric (lwjgl-platform) non hanno un jar normale
        // sul loro server (404): CmlLib però proverebbe a scaricarlo. Teniamo solo i natives.
        for (var i = 0; i < figlia.LibraryList.Count; i++)
        {
            var lib = figlia.LibraryList[i];
            if (lib.Natives is { Count: > 0 } && lib.Artifact != null)
                figlia.LibraryList[i] = lib with { Artifact = null };
        }

        var chiaviFiglia = figlia.LibraryList.Select(ChiaveLibreria).ToHashSet(StringComparer.Ordinal);

        var genitore = versione.ParentVersion.ToMutableVersion();
        var tolteLib = genitore.LibraryList.Where(l => chiaviFiglia.Contains(ChiaveLibreria(l))).ToList();
        genitore.LibraryList = genitore.LibraryList.Where(l => !chiaviFiglia.Contains(ChiaveLibreria(l))).ToList();
        var tolte = tolteLib.Count;
        if (tolte > 0) log?.Info($"Tolte {tolte} librerie doppie dalla versione {genitore.Id}: {string.Join(", ", tolteLib.Select(l => l.Name))}.");

        // PROBLEMA 2: la 1.8.9 ha gli argomenti del gioco nel vecchio formato "minecraftArguments"
        // (--username, --version, --gameDir, --accessToken…). Il profilo di Legacy Fabric non ne ha:
        // come nel launcher ufficiale, allora valgono quelli del genitore. CmlLib 4.1.0 invece non
        // passa i "minecraftArguments" del genitore alla figlia (JsonVersion: _gameArgsForBase vuoto):
        // il gioco partirebbe senza --accessToken e --version. Li copiamo noi.
        if (figlia.GetGameArguments(false).Count == 0 && genitore.GameArgumentsForBaseVersion.Count == 0 && genitore.GameArguments.Count > 0)
        {
            genitore.GameArgumentsForBaseVersion = [.. genitore.GameArguments];
            log?.Info($"Argomenti di gioco presi dalla versione {genitore.Id} ({genitore.GameArguments.Count}).");
        }

        figlia.ParentVersion = genitore;
        return figlia;
    }

    /// <summary>"org.lwjgl.lwjgl:lwjgl:2.9.4-nightly" → "org.lwjgl.lwjgl:lwjgl" (senza la versione).</summary>
    public static string ChiaveLibreria(MLibrary lib)
    {
        var pezzi = (lib.Name ?? "").Split(':');
        if (pezzi.Length < 2) return lib.Name ?? "";
        var chiave = pezzi[0] + ":" + pezzi[1];
        if (pezzi.Length >= 4) chiave += ":" + pezzi[3]; // classificatore (es. natives-windows)
        return chiave;
    }

    /// <summary>
    /// CmlLib manda migliaia di aggiornamenti al secondo: qui ne lasciamo passare al massimo
    /// uno ogni 100 millisecondi, così l'interfaccia non si blocca.
    /// </summary>
    private sealed class LimitatoreProgresso(IProgress<Avanzamento>? destinazione)
    {
        private readonly Stopwatch _orologio = Stopwatch.StartNew();
        private long _ultimo = -1000;
        private string? _file;
        private int _fatti, _totali;
        private long _byteFatti, _byteTotali;
        private readonly object _blocco = new();

        public void File(InstallerProgressChangedEventArgs e)
        {
            lock (_blocco)
            {
                _fatti = e.ProgressedTasks;
                _totali = e.TotalTasks;
                if (!string.IsNullOrEmpty(e.Name)) _file = e.Name;
            }
            Manda(false);
        }

        public void Byte(ByteProgress b)
        {
            lock (_blocco)
            {
                _byteFatti = b.ProgressedBytes;
                _byteTotali = b.TotalBytes;
            }
            Manda(false);
        }

        public void Fine() => Manda(true, 100);

        private void Manda(bool forza, double? percentualeFissa = null)
        {
            if (destinazione == null) return;
            Avanzamento a;
            lock (_blocco)
            {
                var ora = _orologio.ElapsedMilliseconds;
                if (!forza && ora - _ultimo < 100) return;
                _ultimo = ora;
                double p;
                if (percentualeFissa.HasValue) p = percentualeFissa.Value;
                else if (_byteTotali > 0) p = 100.0 * _byteFatti / _byteTotali;
                else if (_totali > 0) p = 100.0 * _fatti / _totali;
                else p = 0;
                var testo = _byteTotali > 0
                    ? $"{_byteFatti / 1048576.0:0.0} / {_byteTotali / 1048576.0:0.0} MB"
                    : $"{_fatti} / {_totali}";
                a = new Avanzamento("download", Math.Clamp(p, 0, 100), _file, testo);
            }
            destinazione.Report(a);
        }
    }
}
