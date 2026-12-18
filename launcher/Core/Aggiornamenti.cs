using System.Diagnostics;
using System.Net;
using System.Net.Http.Headers;
using System.Security.Cryptography;
using System.Text.Json.Nodes;

namespace VoltixClient.Core;

/// <summary>
/// Una versione del launcher pubblicata su GitHub (con setup e impronte SHA-256).
/// Beta = pubblicata come "pre-release": la ricevono solo i developer (dalla 2.0.4).
/// </summary>
public sealed record InfoAggiornamento(Version Versione, string UrlSetup, string NomeSetup, string UrlSomme,
    string Data = "", string Note = "", bool Beta = false);

/// <summary>
/// Le versioni del launcher pubblicate su GitHub (cossazechegheze/VoltixClient).
/// - Non aggiorna MAI da solo: dice solo se c'è una versione nuova, poi decide l'utente.
/// - Le beta (pre-release di GitHub) le vede solo chi è developer: lo decide il server Voltix (/v1/canale).
/// - Ricorda l'ultima risposta di GitHub (cache) così funziona anche senza Internet
///   o se GitHub dice "troppe richieste" (limite di 60 all'ora senza account).
/// - Prima di installare controlla l'impronta SHA-256 pubblicata: se è diversa non installa niente.
/// </summary>
public sealed class Aggiornamenti(HttpClient http, Registro? log = null, string? fileCache = null)
{
    /// <summary>Le versioni prima di questa (Prism, 1.x) non si possono più installare dal launcher.</summary>
    public static readonly Version PrimaVersioneLauncher = new(2, 0, 0);

    /// <summary>true se l'ultimo elenco viene dalla cache (GitHub non ha risposto).</summary>
    public bool DallaCache { get; private set; }

    /// <summary>
    /// Tutte le versioni pubblicate dalla 2.0.0 in poi, dalla più nuova. Se GitHub non risponde
    /// usa la cache; se non c'è nemmeno quella restituisce un elenco vuoto (mai un errore).
    /// </summary>
    public async Task<List<InfoAggiornamento>> ElencoAsync(CancellationToken ct, bool conBeta = false)
    {
        var json = await ScaricaElencoAsync(ct);
        return json == null ? [] : LeggiElenco(json, conBeta);
    }

    /// <summary>La versione più nuova di quella installata, o null.</summary>
    public async Task<InfoAggiornamento?> CercaAsync(CancellationToken ct, bool conBeta = false)
    {
        var elenco = await ElencoAsync(ct, conBeta);
        return PiuNuova(elenco, Costanti.VersioneLauncher);
    }

    public static InfoAggiornamento? PiuNuova(IEnumerable<InfoAggiornamento> elenco, Version attuale) =>
        elenco.Where(v => v.Versione > attuale).OrderByDescending(v => v.Versione).FirstOrDefault();

    private async Task<string?> ScaricaElencoAsync(CancellationToken ct)
    {
        var (cacheJson, etag) = LeggiCache();
        try
        {
            using var r = new HttpRequestMessage(HttpMethod.Get, $"https://api.github.com/repos/{Costanti.RepositoryGitHub}/releases?per_page=50");
            r.Headers.UserAgent.Add(new ProductInfoHeaderValue(Costanti.UserAgent, Costanti.VersioneTesto));
            r.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("application/vnd.github+json"));
            // Con l'ETag GitHub risponde "304 non cambiato", che non conta nel limite di richieste.
            if (cacheJson != null && etag != null) r.Headers.TryAddWithoutValidation("If-None-Match", etag);
            using var tempo = CancellationTokenSource.CreateLinkedTokenSource(ct);
            tempo.CancelAfter(TimeSpan.FromSeconds(20));
            using var risposta = await http.SendAsync(r, tempo.Token);
            if (risposta.StatusCode == HttpStatusCode.NotModified && cacheJson != null)
            {
                DallaCache = false;
                return cacheJson;
            }
            if (!risposta.IsSuccessStatusCode)
            {
                // 403/429 = troppe richieste, 5xx = GitHub ha problemi: usiamo la cache.
                log?.Avviso($"GitHub: {(int)risposta.StatusCode}, uso l'ultimo elenco salvato.");
                DallaCache = true;
                return cacheJson;
            }
            var testo = await risposta.Content.ReadAsStringAsync(tempo.Token);
            JsonNode.Parse(testo); // se non è JSON valido salta al catch e usiamo la cache
            ScriviCache(testo, risposta.Headers.ETag?.ToString());
            DallaCache = false;
            return testo;
        }
        catch (OperationCanceledException) when (ct.IsCancellationRequested) { throw; }
        catch (Exception ex)
        {
            log?.Avviso($"Controllo aggiornamenti senza risposta ({ex.GetType().Name}), uso l'ultimo elenco salvato.");
            DallaCache = true;
            return cacheJson;
        }
    }

    private (string? json, string? etag) LeggiCache()
    {
        try
        {
            if (fileCache == null || !File.Exists(fileCache)) return (null, null);
            var j = JsonNode.Parse(File.ReadAllText(fileCache));
            return (j?["risposta"]?.GetValue<string>(), j?["etag"]?.GetValue<string>());
        }
        catch { return (null, null); }
    }

    private void ScriviCache(string json, string? etag)
    {
        try
        {
            if (fileCache == null) return;
            Directory.CreateDirectory(Path.GetDirectoryName(fileCache)!);
            var tmp = fileCache + ".tmp";
            File.WriteAllText(tmp, new JsonObject { ["etag"] = etag, ["risposta"] = json, ["salvato"] = DateTimeOffset.UtcNow.ToUnixTimeSeconds() }.ToJsonString());
            File.Move(tmp, fileCache, true);
        }
        catch (Exception ex) { log?.Avviso($"Cache aggiornamenti: {ex.GetType().Name}"); }
    }

    /// <summary>
    /// Legge l'elenco delle release di GitHub (solo quelle complete, dalla 2.0.0 in poi).
    /// Le pre-release (beta) ci sono solo se conBeta è vero (account developer).
    /// </summary>
    public static List<InfoAggiornamento> LeggiElenco(string jsonGitHub, bool conBeta = false)
    {
        var lista = new List<InfoAggiornamento>();
        JsonNode? radice;
        try { radice = JsonNode.Parse(jsonGitHub); } catch { return lista; }
        IEnumerable<JsonNode?> voci = radice is JsonArray a ? a : [radice];
        foreach (var r in voci)
        {
            if (r is not JsonObject) continue;
            if (r["draft"]?.GetValue<bool>() == true) continue;
            if (r["prerelease"]?.GetValue<bool>() == true && !conBeta) continue;
            var info = Leggi(r.ToJsonString(), new Version(0, 0, 0));
            if (info == null || info.Versione < PrimaVersioneLauncher) continue;
            lista.Add(info);
        }
        return lista.GroupBy(v => v.Versione).Select(g => g.First()).OrderByDescending(v => v.Versione).ToList();
    }

    /// <summary>Legge UNA release di GitHub e dice se la versione è più nuova di quella attuale.</summary>
    public static InfoAggiornamento? Leggi(string jsonGitHub, Version attuale)
    {
        var j = JsonNode.Parse(jsonGitHub);
        var tag = j?["tag_name"]?.GetValue<string>();
        var nuova = LeggiVersione(tag);
        if (nuova == null || nuova <= attuale) return null;

        var nomeSetup = $"VoltixClient-Setup-{nuova.ToString(3)}.exe";
        string? urlSetup = null, urlSomme = null;
        foreach (var a in j?["assets"]?.AsArray() ?? [])
        {
            var nome = a?["name"]?.GetValue<string>();
            var url = a?["browser_download_url"]?.GetValue<string>();
            if (nome == null || url == null) continue;
            if (!url.StartsWith("https://github.com/", StringComparison.OrdinalIgnoreCase)) continue; // solo da GitHub
            if (nome.Equals(nomeSetup, StringComparison.OrdinalIgnoreCase)) urlSetup = url;
            if (nome.Equals("SHA256SUMS.txt", StringComparison.OrdinalIgnoreCase)) urlSomme = url;
        }
        if (urlSetup == null || urlSomme == null) return null; // pubblicazione incompleta: meglio non aggiornare
        var data = "";
        try { data = DateTimeOffset.Parse(j?["published_at"]?.GetValue<string>() ?? "").ToString("yyyy-MM-dd"); } catch { }
        var note = j?["body"]?.GetValue<string>() ?? "";
        if (note.Length > 4000) note = note[..4000] + "…";
        var beta = j?["prerelease"]?.GetValue<bool>() == true;
        return new InfoAggiornamento(nuova, urlSetup, nomeSetup, urlSomme, data, note, beta);
    }

    /// <summary>"v2.0.1" → 2.0.1 (restituisce null se il testo non è una versione).</summary>
    public static Version? LeggiVersione(string? tag)
    {
        if (string.IsNullOrWhiteSpace(tag)) return null;
        var t = tag.Trim().TrimStart('v', 'V');
        var trattino = t.IndexOfAny(['-', '+']);
        if (trattino >= 0) t = t[..trattino];
        if (!Version.TryParse(t, out var v)) return null;
        return new Version(v.Major, v.Minor, Math.Max(0, v.Build));
    }

    /// <summary>Cerca nel file SHA256SUMS.txt (righe "&lt;hex&gt;  &lt;nomefile&gt;") l'impronta di un file.</summary>
    public static string? ImprontaDaSomme(string somme, string nomeFile)
    {
        foreach (var riga in somme.Split('\n'))
        {
            var r = riga.Trim();
            if (r.Length < 66) continue;
            var spazio = r.IndexOf(' ');
            if (spazio != 64) continue;
            var nome = r[spazio..].Trim().TrimStart('*');
            if (nome.Equals(nomeFile, StringComparison.OrdinalIgnoreCase))
                return r[..64].ToLowerInvariant();
        }
        return null;
    }

    /// <summary>Calcola l'impronta SHA-256 (esadecimale minuscolo) di un file.</summary>
    public static async Task<string> ImprontaFileAsync(string file, CancellationToken ct)
    {
        await using var fs = File.OpenRead(file);
        return Convert.ToHexString(await SHA256.HashDataAsync(fs, ct)).ToLowerInvariant();
    }

    /// <summary>
    /// Scarica il setup in %TEMP% e controlla l'impronta SHA-256. Restituisce il percorso del file
    /// verificato. Se l'impronta non torna cancella il file e lancia un errore in italiano.
    /// </summary>
    public async Task<string> ScaricaEVerificaAsync(InfoAggiornamento info, IProgress<double>? progresso, CancellationToken ct)
    {
        var cartella = Path.Combine(Path.GetTempPath(), "VoltixClient-aggiornamento");
        Directory.CreateDirectory(cartella);
        var file = Path.Combine(cartella, info.NomeSetup);

        var somme = await http.GetStringAsync(info.UrlSomme, ct);
        var attesa = ImprontaDaSomme(somme, info.NomeSetup)
            ?? throw new InvalidDataException("Nel file SHA256SUMS.txt manca l'impronta del nuovo setup: aggiornamento annullato.");

        using (var risposta = await http.GetAsync(info.UrlSetup, HttpCompletionOption.ResponseHeadersRead, ct))
        {
            risposta.EnsureSuccessStatusCode();
            var totale = risposta.Content.Headers.ContentLength ?? 0;
            await using var sorgente = await risposta.Content.ReadAsStreamAsync(ct);
            await using var destinazione = File.Create(file);
            var buffer = new byte[81920];
            long letti = 0;
            int n;
            while ((n = await sorgente.ReadAsync(buffer, ct)) > 0)
            {
                await destinazione.WriteAsync(buffer.AsMemory(0, n), ct);
                letti += n;
                if (totale > 0) progresso?.Report(100.0 * letti / totale);
            }
        }

        var calcolata = await ImprontaFileAsync(file, ct);
        if (calcolata != attesa)
        {
            try { File.Delete(file); } catch { }
            throw new InvalidDataException("Il file scaricato non è quello giusto (impronta SHA-256 diversa): non lo installo, per sicurezza. Riprova più tardi.");
        }
        log?.Info($"Setup {info.Versione} scaricato e verificato (SHA-256 ok).");
        return file;
    }

    /// <summary>
    /// Avvia il setup verificato: installa senza finestre e poi riapre il launcher.
    /// Account, impostazioni, mondi e screenshot restano (sono in %APPDATA%\.voltixclient).
    /// </summary>
    public void AvviaInstallazione(string fileSetup)
    {
        log?.Info("Avvio l'installazione dell'aggiornamento.");
        Process.Start(new ProcessStartInfo(fileSetup, "/silenzioso /avvia") { UseShellExecute = true });
    }
}
