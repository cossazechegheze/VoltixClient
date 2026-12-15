using System.IO.Compression;
using System.Text;

namespace VoltixClient.Core;

/// <summary>
/// "Segnala un problema": crea uno ZIP sul Desktop con i log (PULITI da dati privati)
/// da mandare a chi ci aiuta.
/// </summary>
public static class Segnalazione
{
    /// <summary>Crea lo ZIP e restituisce il suo percorso.</summary>
    /// <param name="nomiGiocatori">Nomi da nascondere (diventano &lt;giocatore&gt;).</param>
    /// <param name="impostazioni">Impostazioni da descrivere (senza percorsi).</param>
    /// <param name="cartellaDestinazione">null = Desktop dell'utente.</param>
    public static string Crea(Percorsi percorsi, Impostazioni impostazioni, IEnumerable<string> nomiGiocatori, string? cartellaDestinazione = null)
    {
        var nomi = nomiGiocatori.ToList();
        var desktop = cartellaDestinazione ?? Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory);
        Directory.CreateDirectory(desktop);
        var zipPath = Path.Combine(desktop, $"VoltixClient-segnalazione-{DateTime.Now:yyyyMMdd-HHmm}.zip");
        if (File.Exists(zipPath)) File.Delete(zipPath);

        using var zip = ZipFile.Open(zipPath, ZipArchiveMode.Create);

        // 1) info.txt
        var info = new StringBuilder();
        info.AppendLine($"VoltixClient launcher {Costanti.VersioneTesto}");
        info.AppendLine($"Windows: {Sistema.VersioneWindows()}");
        info.AppendLine($"RAM: {Sistema.RamTotaleMb()} MB");
        info.AppendLine($"Scheda video: {Sistema.NomeSchedaVideo()}");
        info.AppendLine($"Data: {DateTime.Now:yyyy-MM-dd HH:mm}");
        info.AppendLine();
        info.AppendLine("Impostazioni:");
        info.AppendLine($"  memoria = {(impostazioni.MemoriaMb == 0 ? "consigliata" : impostazioni.MemoriaMb + " MB")}");
        info.AppendLine($"  java automatico = {impostazioni.JavaAutomatico}");
        info.AppendLine($"  java personalizzato = {(string.IsNullOrEmpty(impostazioni.PercorsoJava) ? "no" : "sì")}");
        info.AppendLine($"  risoluzione = {impostazioni.Larghezza}x{impostazioni.Altezza} schermo intero = {impostazioni.SchermoIntero}");
        info.AppendLine($"  dopo l'avvio = {impostazioni.DopoAvvio}");
        info.AppendLine($"  lingua = {impostazioni.Lingua}");
        info.AppendLine($"  cartella dati personalizzata = {(string.IsNullOrEmpty(impostazioni.CartellaDati) ? "no" : "sì")}");
        info.AppendLine($"  versione scelta = {impostazioni.VersioneScelta}");
        AggiungiTesto(zip, "info.txt", info.ToString(), nomi);

        // 2) log del launcher
        if (Directory.Exists(percorsi.Log))
            foreach (var f in Directory.GetFiles(percorsi.Log, "*.log"))
                AggiungiFile(zip, "launcher/" + Path.GetFileName(f), f, nomi);

        // 3) per ogni istanza: logs\latest.log e i 3 crash report più recenti
        if (Directory.Exists(percorsi.Istanze))
        {
            foreach (var istanza in Directory.GetDirectories(percorsi.Istanze))
            {
                var nome = Path.GetFileName(istanza);
                var latest = Path.Combine(istanza, "logs", "latest.log");
                if (File.Exists(latest)) AggiungiFile(zip, $"{nome}/latest.log", latest, nomi);
                var crash = Path.Combine(istanza, "crash-reports");
                if (Directory.Exists(crash))
                {
                    foreach (var c in new DirectoryInfo(crash).GetFiles("*.txt").OrderByDescending(f => f.LastWriteTimeUtc).Take(3))
                        AggiungiFile(zip, $"{nome}/crash-reports/{c.Name}", c.FullName, nomi);
                }
            }
        }
        return zipPath;
    }

    private static void AggiungiFile(ZipArchive zip, string nomeNelloZip, string file, List<string> nomi)
    {
        try
        {
            // FileShare.ReadWrite: così possiamo leggere anche un log che il gioco sta ancora scrivendo.
            using var fs = new FileStream(file, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
            using var lettore = new StreamReader(fs, Encoding.UTF8, true);
            AggiungiTesto(zip, nomeNelloZip, lettore.ReadToEnd(), nomi);
        }
        catch (IOException) { }
        catch (UnauthorizedAccessException) { }
    }

    private static void AggiungiTesto(ZipArchive zip, string nomeNelloZip, string testo, List<string> nomi)
    {
        var voce = zip.CreateEntry(nomeNelloZip, CompressionLevel.Optimal);
        using var w = new StreamWriter(voce.Open(), new UTF8Encoding(false));
        w.Write(Sanificatore.Pulisci(testo, nomi));
    }
}
