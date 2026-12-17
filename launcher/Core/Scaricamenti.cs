using System.IO.Compression;
using System.Net;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using CmlLib.Core;
using CmlLib.Core.Files;
using CmlLib.Core.Installers;

namespace VoltixClient.Core;

/// <summary>
/// Un download non riuscito, con tutto quello che serve per capire il perché:
/// indirizzo completo (senza eventuali firme), file di destinazione, codice HTTP e passo.
/// </summary>
public sealed class ErroreDownload(string messaggio, string url, string destinazione, int? codiceHttp, string passo, Exception? interno = null)
    : Exception(messaggio, interno)
{
    public string Url { get; } = url;
    public string Destinazione { get; } = destinazione;
    public int? CodiceHttp { get; } = codiceHttp;
    /// <summary>"download" (risposta del server), "verifica" (file rovinato), "rete" (connessione).</summary>
    public string Passo { get; } = passo;

    /// <summary>Riga per il log: indirizzo pulito, cartella utente nascosta (lo fa il Registro).</summary>
    public string PerLog() =>
        $"passo={Passo} http={(CodiceHttp?.ToString() ?? "-")} url={Scaricamenti.PulisciUrl(Url)} file={Destinazione} motivo={Message}";
}

/// <summary>Com'è un file sul disco rispetto a quello che ci aspettiamo.</summary>
public enum StatoFile { Ok, Manca, Rovinato }

public static partial class Scaricamenti
{
    /// <summary>Quante volte proviamo a scaricare un file prima di arrenderci.</summary>
    public const int Tentativi = 3;

    // Parametri che possono contenere firme o chiavi (Azure "sig", Amazon "X-Amz-Signature"…).
    [GeneratedRegex(@"([?&](?:sig|signature|se|sp|sv|st|token|key|x-amz-[a-z-]+|googleaccessid|expires|policy)=)[^&#]*", RegexOptions.IgnoreCase)]
    private static partial Regex ParametroFirma();

    /// <summary>L'indirizzo completo, ma con eventuali firme o token sostituiti da &lt;nascosto&gt;.</summary>
    public static string PulisciUrl(string? url) =>
        string.IsNullOrEmpty(url) ? "" : ParametroFirma().Replace(url, m => m.Groups[1].Value + "<nascosto>");

    /// <summary>true per i file che sono archivi zip (jar delle librerie, natives, zip).</summary>
    public static bool EArchivio(string percorso) =>
        percorso.EndsWith(".jar", StringComparison.OrdinalIgnoreCase) || percorso.EndsWith(".zip", StringComparison.OrdinalIgnoreCase);

    /// <summary>Apre lo zip e legge l'elenco dei file: se è troncato o non è uno zip, lancia un'eccezione.</summary>
    public static bool ZipSiApre(string percorso, out string? motivo)
    {
        try
        {
            // Uno zip vuoto ma valido va bene (Mojang ne ha uno vero: lwjgl-platform-…-nightly.jar).
            // Un file di 0 byte invece non si apre nemmeno: è rovinato.
            using var zip = ZipFile.OpenRead(percorso);
            // Leggiamo anche l'inizio del primo file: controlla l'intestazione locale ("EOF in header").
            if (zip.Entries.Count > 0) { using var s = zip.Entries[0].Open(); s.ReadByte(); }
            motivo = null;
            return true;
        }
        catch (Exception ex) when (ex is InvalidDataException or IOException or NotSupportedException)
        {
            motivo = ex.Message;
            return false;
        }
    }

    public static string Sha1(string percorso)
    {
        using var f = File.OpenRead(percorso);
        return Convert.ToHexString(SHA1.HashData(f)).ToLowerInvariant();
    }

    /// <summary>
    /// Controlla un file: esiste? ha la dimensione giusta (se la conosciamo)? l'impronta SHA-1 giusta
    /// (se la conosciamo e controllaImpronta)? Se è un archivio senza impronta: si apre come zip?
    /// </summary>
    public static StatoFile Controlla(string percorso, long dimensione, string? sha1, bool controllaImpronta, out string? motivo, string? nomeVero = null)
    {
        motivo = null;
        // Per il file temporaneo (".scaricamento") decide il nome del file vero se è un archivio.
        var archivio = EArchivio(nomeVero ?? percorso);
        if (!File.Exists(percorso)) { motivo = "manca"; return StatoFile.Manca; }
        var lunghezza = new FileInfo(percorso).Length;
        if (dimensione > 0 && lunghezza != dimensione) { motivo = $"dimensione {lunghezza} invece di {dimensione}"; return StatoFile.Rovinato; }
        var impronta = ImprontaValida(sha1);
        if (impronta != null && controllaImpronta)
        {
            var vera = Sha1(percorso);
            if (!vera.Equals(impronta, StringComparison.OrdinalIgnoreCase)) { motivo = "impronta SHA-1 diversa"; return StatoFile.Rovinato; }
            return StatoFile.Ok;
        }
        if (lunghezza == 0 && (dimensione > 0 || archivio)) { motivo = "file vuoto"; return StatoFile.Rovinato; }
        if (impronta == null && archivio && !ZipSiApre(percorso, out var m)) { motivo = "zip rovinato: " + m; return StatoFile.Rovinato; }
        return StatoFile.Ok;
    }

    /// <summary>Un'impronta SHA-1 vera (40 caratteri esadecimali), altrimenti null.</summary>
    public static string? ImprontaValida(string? sha1) =>
        sha1 != null && sha1.Length == 40 && sha1.All(Uri.IsHexDigit) ? sha1 : null;

    /// <summary>
    /// Scarica un file in modo sicuro:
    ///  - mai salvare la risposta di un errore HTTP (controlliamo il codice PRIMA di creare il file);
    ///  - si scrive in un file temporaneo, che diventa quello vero solo se è completo e verificato
    ///    (dimensione, SHA-1, oppure che lo zip si apra);
    ///  - fino a 3 tentativi per gli errori che possono passare da soli (rete, 5xx, file rovinato).
    /// </summary>
    public static async Task ScaricaVerificatoAsync(
        HttpClient http, string url, string percorso, long dimensione, string? sha1,
        IProgress<ByteProgress>? progresso, CancellationToken ct)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(percorso)!);
        var temporaneo = percorso + ".scaricamento";
        ErroreDownload? ultimo = null;

        for (var tentativo = 1; tentativo <= Tentativi; tentativo++)
        {
            ct.ThrowIfCancellationRequested();
            try
            {
                using (var risposta = await http.GetAsync(url, HttpCompletionOption.ResponseHeadersRead, ct))
                {
                    if (!risposta.IsSuccessStatusCode)
                    {
                        var codice = (int)risposta.StatusCode;
                        ultimo = new ErroreDownload($"il server ha risposto {codice} ({risposta.ReasonPhrase})", url, percorso, codice, "download");
                        // 404, 403, 410…: riprovare non serve. 408, 429 e 5xx invece possono passare.
                        if (codice < 500 && codice != 408 && codice != 429) break;
                        await Attendi(tentativo, ct);
                        continue;
                    }

                    var attesi = risposta.Content.Headers.ContentLength ?? (dimensione > 0 ? dimensione : -1);
                    await using (var origine = await risposta.Content.ReadAsStreamAsync(ct))
                    await using (var destinazione = new FileStream(temporaneo, FileMode.Create, FileAccess.Write, FileShare.None, 81920, true))
                    {
                        var buffer = new byte[81920];
                        long letti = 0;
                        int n;
                        while ((n = await origine.ReadAsync(buffer, ct)) > 0)
                        {
                            await destinazione.WriteAsync(buffer.AsMemory(0, n), ct);
                            letti += n;
                            progresso?.Report(new ByteProgress(Math.Max(attesi, letti), letti));
                        }
                        if (risposta.Content.Headers.ContentLength is { } cl && letti != cl)
                            throw new InvalidDataException($"download incompleto: {letti} byte su {cl}");
                    }
                }

                // Il file temporaneo è giusto? (dimensione, impronta, zip)
                var stato = Controlla(temporaneo, dimensione, sha1, true, out var motivo, percorso);
                if (stato != StatoFile.Ok)
                {
                    ultimo = new ErroreDownload($"file scaricato rovinato ({motivo})", url, percorso, 200, "verifica");
                    TryDelete(temporaneo);
                    await Attendi(tentativo, ct);
                    continue;
                }
                File.Move(temporaneo, percorso, true);
                return;
            }
            catch (OperationCanceledException) when (ct.IsCancellationRequested)
            {
                TryDelete(temporaneo);
                throw;
            }
            catch (Exception ex) when (ex is HttpRequestException or IOException or InvalidDataException or TaskCanceledException)
            {
                TryDelete(temporaneo);
                var codice = (ex as HttpRequestException)?.StatusCode is { } sc ? (int)sc : (int?)null;
                ultimo = new ErroreDownload(ex.Message, url, percorso, codice, ex is InvalidDataException ? "verifica" : "rete", ex);
                await Attendi(tentativo, ct);
            }
        }
        TryDelete(temporaneo);
        throw ultimo ?? new ErroreDownload("download non riuscito", url, percorso, null, "download");
    }

    private static Task Attendi(int tentativo, CancellationToken ct) =>
        tentativo >= Tentativi ? Task.CompletedTask : Task.Delay(TimeSpan.FromSeconds(tentativo * 2), ct);

    public static void TryDelete(string percorso)
    {
        try { if (File.Exists(percorso)) File.Delete(percorso); } catch { }
    }
}

/// <summary>
/// L'installatore di CmlLib (lo stesso "parallelo", con gli stessi numeri di download insieme),
/// ma con il nostro download sicuro al posto di quello di CmlLib. Quello di CmlLib 4.1.0 crea il
/// file PRIMA di controllare il codice HTTP: un 404 lasciava un jar vuoto che poi faceva fallire
/// l'avvio con "ZipException: EOF in header".
/// </summary>
public sealed class InstallatoreSicuro : ParallelGameInstaller
{
    private readonly HttpClient _http;

    public InstallatoreSicuro(HttpClient http)
        : base(Math.Clamp(Environment.ProcessorCount, 1, 4), Math.Max(8, Environment.ProcessorCount), 2048, http)
    {
        _http = http;
        CheckFileChecksum = true;
        CheckFileSize = true;
    }

    protected override Task Download(GameFile file, IProgress<ByteProgress>? progress, CancellationToken cancellationToken)
    {
        if (string.IsNullOrEmpty(file.Url) || string.IsNullOrEmpty(file.Path)) return Task.CompletedTask;
        // CmlLib usa Hash = "0" per i file da scaricare sempre di nuovo: non è un'impronta.
        return Scaricamenti.ScaricaVerificatoAsync(_http, file.Url, file.Path, file.Size, Scaricamenti.ImprontaValida(file.Hash), progress, cancellationToken);
    }
}
