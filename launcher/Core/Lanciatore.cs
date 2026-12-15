using System.Diagnostics;
using CmlLib.Core;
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
        await File.WriteAllTextAsync(file, json, ct);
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
        var launcher = new MinecraftLauncher(MinecraftLauncherParameters.CreateDefault(percorso, _http));
        if (launcher.GameInstaller is GameInstallerBase installatore)
        {
            // Con "ripara" ricontrolliamo ogni file con il suo codice di controllo (SHA-1).
            installatore.CheckFileChecksum = true;
            installatore.CheckFileSize = true;
        }

        progresso?.Report(new Avanzamento("download", 0, null, "Controllo dei file"));
        var versione = await launcher.GetVersionAsync(voce.IdMinecraft, ct);
        versione = TogliLibrerieDoppie(versione, _log);

        var limitatore = new LimitatoreProgresso(progresso);
        await launcher.InstallAsync(
            versione,
            new SyncProgress<InstallerProgressChangedEventArgs>(e => limitatore.File(e)),
            new SyncProgress<ByteProgress>(b => limitatore.Byte(b)),
            ct);
        limitatore.Fine();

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
        var processo = launcher.BuildProcess(versione, opz);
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
        };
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
        var prima = genitore.LibraryList.Count;
        genitore.LibraryList = genitore.LibraryList.Where(l => !chiaviFiglia.Contains(ChiaveLibreria(l))).ToList();
        var tolte = prima - genitore.LibraryList.Count;
        if (tolte > 0) log?.Info($"Tolte {tolte} librerie doppie dalla versione {genitore.Id}.");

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
