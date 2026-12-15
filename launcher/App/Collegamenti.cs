using System.Diagnostics;

namespace VoltixClient.App;

/// <summary>
/// Apre link e cartelle in modo sicuro.
/// I link si aprono nel browser solo se sono https e di siti "fidati" (elenco qui sotto).
/// </summary>
public static class Collegamenti
{
    private static readonly string[] SitiPermessi =
    [
        "minecraft.net", "www.minecraft.net", "xbox.com", "www.xbox.com", "account.microsoft.com",
        "go.microsoft.com", "account.live.com", "login.live.com", "aka.ms", "github.com",
        "voltix.cossazechegheze.com", "launchercontent.mojang.com", "help.minecraft.net",
    ];

    public static bool Apri(string? url)
    {
        if (!Uri.TryCreate(url, UriKind.Absolute, out var uri) || uri.Scheme != Uri.UriSchemeHttps) return false;
        var host = uri.Host.ToLowerInvariant();
        if (!SitiPermessi.Any(s => host == s || host.EndsWith("." + s))) return false;
        try
        {
            Process.Start(new ProcessStartInfo(uri.AbsoluteUri) { UseShellExecute = true });
            return true;
        }
        catch { return false; }
    }

    /// <summary>Apre una cartella in Esplora file (la crea se non esiste).</summary>
    public static void ApriCartella(string cartella)
    {
        Directory.CreateDirectory(cartella);
        Process.Start(new ProcessStartInfo("explorer.exe", $"\"{cartella}\"") { UseShellExecute = true });
    }

    /// <summary>Apre Esplora file con un file selezionato.</summary>
    public static void MostraFile(string file)
    {
        if (!File.Exists(file)) { ApriCartella(Path.GetDirectoryName(file)!); return; }
        Process.Start(new ProcessStartInfo("explorer.exe", $"/select,\"{file}\"") { UseShellExecute = true });
    }

    /// <summary>Apre un file di testo (es. un log) con il programma predefinito.</summary>
    public static void ApriFile(string file)
    {
        Process.Start(new ProcessStartInfo(file) { UseShellExecute = true });
    }
}
