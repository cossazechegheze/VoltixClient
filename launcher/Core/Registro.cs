using System.Text;

namespace VoltixClient.Core;

/// <summary>
/// Il "diario" del launcher: scrive cosa succede in logs\launcher.log.
/// Quando il file supera 1 MB lo rinomina in launcher.1.log e ne inizia uno nuovo.
/// IMPORTANTE: ogni riga passa dal Sanificatore, così i token non finiscono mai nel file.
/// </summary>
public sealed class Registro
{
    private const long DimensioneMassima = 1024 * 1024; // 1 MB
    private readonly object _blocco = new();
    private readonly string _file;

    /// <summary>Nomi dei giocatori da nascondere anche nel log.</summary>
    public HashSet<string> NomiDaNascondere { get; } = new(StringComparer.OrdinalIgnoreCase);

    /// <summary>Se non è null, ogni riga viene anche passata qui (es. per stamparla a schermo).</summary>
    public Action<string>? Eco { get; set; }

    public Registro(string cartellaLog)
    {
        Directory.CreateDirectory(cartellaLog);
        _file = Path.Combine(cartellaLog, "launcher.log");
    }

    public string PercorsoFile => _file;

    public void Info(string messaggio) => Scrivi("INFO", messaggio);
    public void Avviso(string messaggio) => Scrivi("AVVISO", messaggio);

    public void Errore(string messaggio, Exception? ex = null)
    {
        // Dell'errore scriviamo solo tipo e messaggio (niente dati delle richieste).
        var testo = ex == null ? messaggio : $"{messaggio} ({ex.GetType().Name}: {ex.Message})";
        Scrivi("ERRORE", testo);
    }

    private void Scrivi(string livello, string messaggio)
    {
        string riga;
        lock (_blocco) { riga = $"{DateTime.Now:yyyy-MM-dd HH:mm:ss} [{livello}] {Sanificatore.Pulisci(messaggio, NomiDaNascondere)}"; }
        try
        {
            lock (_blocco)
            {
                Ruota();
                File.AppendAllText(_file, riga + Environment.NewLine, Encoding.UTF8);
            }
        }
        catch
        {
            // Se il log non si può scrivere non è un problema grave: andiamo avanti.
        }
        Eco?.Invoke(riga);
    }

    private void Ruota()
    {
        var info = new FileInfo(_file);
        if (!info.Exists || info.Length < DimensioneMassima) return;
        var vecchio = Path.Combine(info.DirectoryName!, "launcher.1.log");
        if (File.Exists(vecchio)) File.Delete(vecchio);
        File.Move(_file, vecchio);
    }
}
