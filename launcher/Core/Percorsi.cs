namespace VoltixClient.Core;

/// <summary>
/// Tutte le cartelle che usa il launcher, in un posto solo.
///
/// %APPDATA%\.voltixclient\           (cartella dati, si può cambiare nelle impostazioni)
///    assets\ libraries\ versions\ runtime\   ← file del gioco, condivisi da tutte le edizioni
///    istanze\voltix\  istanze\vanilla\        ← mondi, opzioni, mod: separati per edizione
/// %APPDATA%\.voltixclient\launcher\  (sempre qui, anche se cambi la cartella dati)
///    impostazioni.json  account.dat  msal.dat  logs\launcher.log
/// </summary>
public sealed class Percorsi
{
    /// <summary>Cartella dati predefinita: %APPDATA%\.voltixclient</summary>
    public static string DatiPredefiniti =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".voltixclient");

    public Percorsi(string? cartellaDati = null, string? cartellaLauncher = null)
    {
        Dati = string.IsNullOrWhiteSpace(cartellaDati) ? DatiPredefiniti : Path.GetFullPath(cartellaDati);
        Launcher = cartellaLauncher ?? Path.Combine(DatiPredefiniti, "launcher");
    }

    /// <summary>Cartella con i file del gioco (condivisi) e le istanze.</summary>
    public string Dati { get; }

    /// <summary>Cartella con impostazioni, account e log del launcher.</summary>
    public string Launcher { get; }

    public string Assets => Path.Combine(Dati, "assets");
    public string Librerie => Path.Combine(Dati, "libraries");
    public string Versioni => Path.Combine(Dati, "versions");
    public string Runtime => Path.Combine(Dati, "runtime");
    public string Istanze => Path.Combine(Dati, "istanze");

    /// <summary>Cartella di gioco di un'edizione ("voltix" o "vanilla").</summary>
    public string Istanza(string tipo) => Path.Combine(Istanze, tipo);

    public string FileImpostazioni => Path.Combine(Launcher, "impostazioni.json");
    public string FileAccount => Path.Combine(Launcher, "account.dat");
    public string FileMsal => Path.Combine(Launcher, "msal.dat");
    public string FileVoltix => Path.Combine(Launcher, "voltix.dat");
    public string Log => Path.Combine(Launcher, "logs");
    public string Cache => Path.Combine(Launcher, "cache");

    /// <summary>Cartella dove si trova VoltixClient.exe (e wwwroot, versioni.json, ...).</summary>
    public static string CartellaApp => AppContext.BaseDirectory;

    /// <summary>
    /// Percorso completo di VoltixClient.exe. Se il programma è avviato con "dotnet VoltixClient.dll"
    /// (solo durante lo sviluppo) restituiamo comunque il percorso dell'exe accanto alla dll.
    /// </summary>
    public static string PercorsoExe
    {
        get
        {
            var p = Environment.ProcessPath;
            if (string.IsNullOrEmpty(p) || Path.GetFileName(p).Equals("dotnet.exe", StringComparison.OrdinalIgnoreCase))
                return Path.Combine(AppContext.BaseDirectory, "VoltixClient.exe");
            return p;
        }
    }

    public void CreaCartelle()
    {
        foreach (var c in new[] { Dati, Launcher, Log, Cache, Istanze })
            Directory.CreateDirectory(c);
    }
}
