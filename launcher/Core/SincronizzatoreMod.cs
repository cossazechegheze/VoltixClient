using System.Security.Cryptography;

namespace VoltixClient.Core;

/// <summary>
/// Copia le nostre mod (i file .jar che l'installatore mette in "&lt;cartella exe&gt;\mods")
/// dentro "istanze\voltix\mods".
/// - copia quelle nuove o cambiate;
/// - cancella quelle che avevamo messo NOI prima ma che non ci sono più;
/// - NON tocca mai le mod aggiunte dall'utente.
/// Per ricordarsi quali sono "nostre" usa il file ".voltix-gestite.txt".
/// </summary>
public static class SincronizzatoreMod
{
    public const string FileGestite = ".voltix-gestite.txt";

    /// <summary>Trova la cartella con le mod da distribuire (o null se non c'è).</summary>
    public static string? CartellaSorgente()
    {
        var accantoExe = Path.Combine(AppContext.BaseDirectory, "mods");
        if (Directory.Exists(accantoExe)) return accantoExe;
        // Solo per lo sviluppo: si può indicare un'altra cartella.
        var daAmbiente = Environment.GetEnvironmentVariable("VOLTIX_MODS_DIR");
        if (!string.IsNullOrWhiteSpace(daAmbiente) && Directory.Exists(daAmbiente)) return daAmbiente;
        return null;
    }

    public sealed record Risultato(int Copiate, int Rimosse, int Uguali);

    public static Risultato Sincronizza(string? sorgente, string cartellaModGioco, Registro? log = null)
    {
        Directory.CreateDirectory(cartellaModGioco);
        var fileGestite = Path.Combine(cartellaModGioco, FileGestite);
        var vecchie = File.Exists(fileGestite)
            ? File.ReadAllLines(fileGestite).Select(r => r.Trim()).Where(r => r.Length > 0).ToHashSet(StringComparer.OrdinalIgnoreCase)
            : new HashSet<string>(StringComparer.OrdinalIgnoreCase);

        var nuove = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        int copiate = 0, uguali = 0, rimosse = 0;

        if (sorgente != null && Directory.Exists(sorgente))
        {
            foreach (var jar in Directory.GetFiles(sorgente, "*.jar"))
            {
                var nome = Path.GetFileName(jar);
                nuove.Add(nome);
                var destinazione = Path.Combine(cartellaModGioco, nome);
                if (File.Exists(destinazione) && UgualiFile(jar, destinazione)) { uguali++; continue; }
                File.Copy(jar, destinazione, true);
                copiate++;
            }
        }
        else
        {
            log?.Avviso("Nessuna cartella mods trovata accanto al launcher: salto la copia delle mod.");
            return new Risultato(0, 0, 0); // non tocchiamo niente se non sappiamo cosa distribuire
        }

        // Cancelliamo SOLO le mod che erano nostre e che non distribuiamo più.
        foreach (var nome in vecchie.Except(nuove, StringComparer.OrdinalIgnoreCase))
        {
            if (nome.Contains('/') || nome.Contains('\\') || nome.Contains("..")) continue; // sicurezza
            var percorso = Path.Combine(cartellaModGioco, nome);
            if (File.Exists(percorso)) { File.Delete(percorso); rimosse++; }
        }

        File.WriteAllLines(fileGestite, nuove.OrderBy(n => n));
        log?.Info($"Mod sincronizzate: {copiate} copiate, {uguali} già a posto, {rimosse} rimosse.");
        return new Risultato(copiate, rimosse, uguali);
    }

    private static bool UgualiFile(string a, string b)
    {
        var fa = new FileInfo(a);
        var fb = new FileInfo(b);
        if (fa.Length != fb.Length) return false;
        using var sa = fa.OpenRead();
        using var sb = fb.OpenRead();
        return SHA256.HashData(sa).AsSpan().SequenceEqual(SHA256.HashData(sb));
    }
}
