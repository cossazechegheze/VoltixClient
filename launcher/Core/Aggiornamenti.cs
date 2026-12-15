using System.Diagnostics;
using System.Net;
using System.Net.Http.Headers;
using System.Security.Cryptography;
using System.Text.Json.Nodes;

namespace VoltixClient.Core;

/// <summary>Una nuova versione trovata su GitHub.</summary>
public sealed record InfoAggiornamento(Version Versione, string UrlSetup, string NomeSetup, string UrlSomme);

/// <summary>
/// Controlla se su GitHub c'è un launcher più nuovo, lo scarica, controlla che non sia
/// rovinato o modificato (SHA-256) e avvia l'installazione.
/// </summary>
public sealed class Aggiornamenti(HttpClient http, Registro? log = null)
{
    /// <summary>Restituisce l'aggiornamento se c'è, altrimenti null (anche se GitHub non risponde).</summary>
    public async Task<InfoAggiornamento?> CercaAsync(CancellationToken ct)
    {
        if (Costanti.RepositoryGitHub.Contains("PROPRIETARIO")) return null; // repository non ancora impostato
        using var r = new HttpRequestMessage(HttpMethod.Get, $"https://api.github.com/repos/{Costanti.RepositoryGitHub}/releases/latest");
        r.Headers.UserAgent.Add(new ProductInfoHeaderValue(Costanti.UserAgent, Costanti.VersioneTesto));
        r.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("application/vnd.github+json"));
        using var risposta = await http.SendAsync(r, ct);
        if (risposta.StatusCode == HttpStatusCode.NotFound) return null; // nessuna versione pubblicata (o repo non ancora creato)
        if (!risposta.IsSuccessStatusCode) { log?.Avviso($"GitHub: {(int)risposta.StatusCode}"); return null; }
        return Leggi(await risposta.Content.ReadAsStringAsync(ct), Costanti.VersioneLauncher);
    }

    /// <summary>Legge la risposta di GitHub e dice se la versione è più nuova di quella attuale.</summary>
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
            if (nome.Equals(nomeSetup, StringComparison.OrdinalIgnoreCase)) urlSetup = url;
            if (nome.Equals("SHA256SUMS.txt", StringComparison.OrdinalIgnoreCase)) urlSomme = url;
        }
        if (urlSetup == null || urlSomme == null) return null; // pubblicazione incompleta: meglio non aggiornare
        return new InfoAggiornamento(nuova, urlSetup, nomeSetup, urlSomme);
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

    /// <summary>
    /// Scarica il setup in %TEMP%, controlla l'impronta SHA-256 e lo avvia con /silenzioso /avvia.
    /// Se l'impronta non torna NON avvia niente e lancia un errore in italiano.
    /// </summary>
    public async Task ScaricaEAvviaAsync(InfoAggiornamento info, IProgress<double>? progresso, CancellationToken ct)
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

        string calcolata;
        await using (var fs = File.OpenRead(file))
            calcolata = Convert.ToHexString(await SHA256.HashDataAsync(fs, ct)).ToLowerInvariant();

        if (calcolata != attesa)
        {
            try { File.Delete(file); } catch { }
            throw new InvalidDataException("Il file scaricato non è quello giusto (impronta SHA-256 diversa): aggiornamento annullato per sicurezza.");
        }

        log?.Info($"Aggiornamento {info.Versione} verificato, avvio l'installazione.");
        Process.Start(new ProcessStartInfo(file, "/silenzioso /avvia") { UseShellExecute = true });
    }
}
