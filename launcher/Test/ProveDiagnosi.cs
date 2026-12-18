using System.Net;
using System.Text;
using CmlLib.Core.Auth.Microsoft;
using Microsoft.Identity.Client;
using VoltixClient.Core;
using VoltixClient.Core.Accesso;
using XboxAuthNet.XboxLive;
using Xunit;

namespace VoltixClient.Test;

/// <summary>Un finto Internet che risponde in modo diverso per ogni indirizzo (o lancia un errore di rete).</summary>
internal sealed class InternetPerIndirizzo : HttpMessageHandler
{
    public Dictionary<string, Func<HttpResponseMessage>> Risposte { get; } = new(StringComparer.OrdinalIgnoreCase);
    public List<HttpRequestMessage> Richieste { get; } = [];

    protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage r, CancellationToken ct)
    {
        Richieste.Add(r);
        foreach (var (pezzo, risposta) in Risposte)
            if (r.RequestUri!.ToString().Contains(pezzo, StringComparison.OrdinalIgnoreCase)) return Task.FromResult(risposta());
        throw new HttpRequestException("niente rete (finto)");
    }
}

public class ProveDiagnosi
{
    // ---------------- Nuovi casi riconosciuti (uno per caso) ----------------

    [Theory]
    [InlineData("8015dc05", ErroriAccesso.LimitiFamiglia)]   // limitato dai genitori
    [InlineData("8015dc0d", ErroriAccesso.LimitiFamiglia)]   // limiti di orario
    [InlineData("8015dc0c", ErroriAccesso.VerificaEta)]
    [InlineData("8015dc0a", ErroriAccesso.TerminiXbox)]
    [InlineData("8015dc03", ErroriAccesso.Bannato)]
    [InlineData("8015dc04", ErroriAccesso.Bannato)]
    [InlineData("2148916229", ErroriAccesso.LimitiFamiglia)] // 0x8015dc05 scritto in decimale
    public void Xbox_NuoviCodici(string codice, string atteso) =>
        Assert.Equal(atteso, ErroriAccesso.Messaggio(new XboxAuthException(codice, "", null, 401)));

    [Fact]
    public void Xbox_SenzaCodice_TroppeRichiesteOServizioGiu()
    {
        Assert.Equal(ErroriAccesso.TroppeRichieste, ErroriAccesso.Messaggio(new XboxAuthException(null, null, null, 429)));
        Assert.Equal(ErroriAccesso.ServizioGiu, ErroriAccesso.Messaggio(new XboxAuthException(null, null, null, 503)));
        Assert.Equal(ErroriAccesso.Generico, ErroriAccesso.Messaggio(new XboxAuthException("8015dc99", null, null, 401)));
    }

    [Fact]
    public void Xbox_RispostaVeraConParentalControl()
    {
        var ex = XboxAuthException.FromResponseBody("{\"Identity\":\"0\",\"XErr\":2148916229,\"Message\":\"\",\"Redirect\":\"https://start.ui.xboxlive.com/x\"}", 401);
        Assert.Equal(ErroriAccesso.LimitiFamiglia, ErroriAccesso.Messaggio(ex));
    }

    [Fact]
    public void Minecraft_AltriStati()
    {
        Assert.Equal(ErroriAccesso.TroppeRichieste, ErroriAccesso.Messaggio(new JEAuthException("TOO_MANY_REQUESTS", "", "", 429)));
        Assert.Equal(ErroriAccesso.ServizioGiu, ErroriAccesso.Messaggio(new JEAuthException("x", "", "", 503)));
        Assert.Equal(ErroriAccesso.Scaduto, ErroriAccesso.Messaggio(new JEAuthException("x", "", "", 401)));
    }

    [Fact]
    public void Minecraft_SenzaGiocoAncheSenza404()
    {
        // Il controllo del possesso di CmlLib lancia questo messaggio con StatusCode 0.
        Assert.Equal(ErroriAccesso.SenzaMinecraft, ErroriAccesso.Messaggio(new JEAuthException("The user doesn't own the game.")));
        // NOT_FOUND nel corpo anche con un altro codice HTTP.
        Assert.Equal(ErroriAccesso.SenzaMinecraft, ErroriAccesso.Messaggio(new JEAuthException("NOT_FOUND", "NOT_FOUND", "not found", 400)));
        // App non approvata riconosciuta dal testo anche senza 403.
        Assert.Equal(ErroriAccesso.AttesaMojang, ErroriAccesso.Messaggio(new JEAuthException("x", "", "Invalid app registration, see https://aka.ms/AppRegInfo", 400)));
    }

    [Fact]
    public void Msal_ConsensoNegato() =>
        Assert.Equal(ErroriAccesso.ConsensoNegato, ErroriAccesso.Messaggio(new MsalServiceException("access_denied", "AADSTS65004: User declined to consent to access the app.")));

    [Fact]
    public void Msal_AccessDeniedSenzaCodice() =>
        Assert.Equal(ErroriAccesso.ConsensoNegato, ErroriAccesso.Messaggio(new MsalServiceException("access_denied", "The user has denied access")));

    [Fact]
    public void Msal_GenitoreDeveApprovare()
    {
        Assert.Equal(ErroriAccesso.GenitoreApprova, ErroriAccesso.Messaggio(new MsalServiceException("access_denied", "AADSTS54000: MinorUserBlockedLegalAgeGroupRule")));
        Assert.Equal(ErroriAccesso.GenitoreApprova, ErroriAccesso.Messaggio(new MsalServiceException("access_denied", "Your parent needs to approve this app.")));
    }

    [Theory]
    [InlineData("invalid_client", "AADSTS7000218: The request body must contain client_assertion or client_secret")]
    [InlineData("unauthorized_client", "AADSTS700016: Application not found in the directory")]
    [InlineData("invalid_request", "AADSTS50011: The redirect URI specified in the request does not match")]
    [InlineData("invalid_request", "AADSTS9002332: Application is configured for use by Microsoft Entra users only")]
    public void Msal_AppConfigurataMale(string codice, string messaggio) =>
        Assert.Equal(ErroriAccesso.AppNonConfigurata, ErroriAccesso.Messaggio(new MsalServiceException(codice, messaggio)));

    [Fact]
    public void Msal_RedirectLocaleSbagliato() =>
        Assert.Equal(ErroriAccesso.AppNonConfigurata, ErroriAccesso.Messaggio(new MsalClientException(MsalError.LoopbackRedirectUri, "loopback")));

    [Fact]
    public void Msal_ServizioGiu() =>
        Assert.Equal(ErroriAccesso.ServizioGiu, ErroriAccesso.Messaggio(new MsalServiceException("temporarily_unavailable", "try later")));

    [Fact]
    public void Msal_BrowserNonAperto() =>
        Assert.Equal(ErroriAccesso.BrowserNonAperto, ErroriAccesso.Messaggio(new MsalClientException("authentication_ui_failed", "no browser")));

    [Fact]
    public void Http_ConStato_NonEDireNienteInternet() =>
        Assert.Equal(ErroriAccesso.Generico, ErroriAccesso.Messaggio(new HttpRequestException("boom", null, HttpStatusCode.BadGateway)));

    // ---------------- Diagnosi: codice corto e dettagli puliti ----------------

    [Fact]
    public void Diagnosi_CodiceCortoXbox()
    {
        var ex = new InvalidOperationException("fuori", new XboxAuthException("8015dc99", "msg", null, 401));
        var d = DiagnosiAccesso.Crea(ex);
        Assert.Equal("XboxAuthException 8015dc99 HTTP 401", d.Codice);
        Assert.Contains("XErr: 8015dc99", d.Dettagli);
        Assert.Contains("InvalidOperationException", d.Dettagli);
    }

    [Fact]
    public void Diagnosi_CodiceCortoMinecraftEMsal()
    {
        Assert.Equal("JEAuthException HTTP 403", DiagnosiAccesso.Crea(new JEAuthException("x", "", "Invalid app registration", 403)).Codice);
        Assert.Equal("MsalServiceException access_denied AADSTS65004",
            DiagnosiAccesso.Crea(new MsalServiceException("access_denied", "AADSTS65004: declined")).Codice);
    }

    [Fact]
    public void Diagnosi_NonContieneTokenCodiciEmailNomi()
    {
        var jwt = "eyJhbGciOiJSUzI1NiJ9.eyJlbWFpbCI6ImFAYi5jb20ifQ.c2lnbmF0dXJh";
        var corpo = $$"""
            {"access_token":"segreto-access","refresh_token":"M.C507_BAY.2.U.abcdefghijklmnop","id_token":"{{jwt}}",
             "email":"liam.prova@example.com","name":"Steve123","gtg":"GamerSegreto"}
            """;
        var messaggio = $"Redirect a http://localhost:51234/?code=M.C507_BAY.2.U.codice-autorizzazione&state=xyz " +
                        $"Authorization: XBL3.0 x=1234567890;tokenxboxsegretissimo utente liam.prova@example.com Steve123";
        var ex = new AggregateException(new JEAuthException("errore", "", corpo, 400), new Exception(messaggio));
        var d = DiagnosiAccesso.Crea(ex, ["Steve123"]);
        var tutto = d.Codice + "\n" + d.Dettagli;
        foreach (var segreto in new[] { "segreto-access", "abcdefghijklmnop", "eyJ", "liam.prova", "Steve123", "GamerSegreto",
                     "codice-autorizzazione", "tokenxboxsegretissimo", "1234567890", "state=xyz" })
            Assert.DoesNotContain(segreto, tutto);
        Assert.Contains("JEAuthException", tutto);
        Assert.Contains("http: 400", tutto);
    }

    [Fact]
    public void Diagnosi_CorpoTagliatoA500()
    {
        var lungo = string.Concat(Enumerable.Repeat("parola ", 300)); // 2100 caratteri con spazi
        var d = DiagnosiAccesso.Crea(new JEAuthException("x", "", lungo, 500));
        var riga = d.Dettagli.Split('\n').First(r => r.TrimStart().StartsWith("errorMessage:"));
        Assert.True(riga.Length < 540, $"riga lunga {riga.Length}");
        Assert.EndsWith("…", riga.TrimEnd());
    }

    // ---------------- Sanificatore: nuovi tipi di segreti ----------------

    [Theory]
    [InlineData("GET /callback?code=0.AAAAbbbbcccc&session_state=12ab", "0.AAAAbbbbcccc")]
    [InlineData("#id_token=abc.def.ghi&state=99", "abc.def.ghi")]
    [InlineData("{\"refresh_token\": \"1.AXYZsegreto\"}", "1.AXYZsegreto")]
    [InlineData("{\"access_token\":\"EwB4A8l6segreto\"}", "EwB4A8l6segreto")]
    [InlineData("XBL3.0 x=8888;EwAgAsegreto", "EwAgAsegreto")]
    [InlineData("codice M.R3_BAY.-CYmFOO8JBARsegreto nel testo", "M.R3_BAY")]
    [InlineData("eyJ0eXAiOiJKV1QifQ.eyJzdWIiOiIxIn0.firma.quarto.quinto", "quinto")]
    [InlineData("{\"preferred_username\":\"persona@outlook.it\"}", "persona@outlook.it")]
    public void Sanificatore_ToglieSegretiNuovi(string testo, string segreto) =>
        Assert.DoesNotContain(segreto, Sanificatore.Pulisci(testo));

    [Fact]
    public void Sanificatore_StringaLunghissima()
    {
        var token = new string('A', 120);
        Assert.DoesNotContain(token, Sanificatore.Pulisci("valore " + token + " fine"));
        Assert.Contains("fine", Sanificatore.Pulisci("valore " + token + " fine"));
    }

    // ---------------- ID token: lettura della scadenza ----------------

    private static string JwtFinto(long exp)
    {
        static string B64(string s) => Convert.ToBase64String(Encoding.UTF8.GetBytes(s)).TrimEnd('=').Replace('+', '-').Replace('/', '_');
        return $"{B64("{\"alg\":\"RS256\"}")}.{B64($"{{\"exp\":{exp}}}")}.firma";
    }

    [Fact]
    public void IdToken_ScadeTra()
    {
        var tra1Ora = DateTimeOffset.UtcNow.AddHours(1).ToUnixTimeSeconds();
        var scaduto = DateTimeOffset.UtcNow.AddMinutes(-1).ToUnixTimeSeconds();
        Assert.InRange(GestoreAccount.ScadeTra(JwtFinto(tra1Ora)).TotalMinutes, 58, 61);
        Assert.True(GestoreAccount.ScadeTra(JwtFinto(scaduto)) <= TimeSpan.Zero);
        Assert.Equal(TimeSpan.Zero, GestoreAccount.ScadeTra("non-un-token"));
        Assert.Equal(TimeSpan.Zero, GestoreAccount.ScadeTra(null));
        Assert.Contains("email", GestoreAccount.PermessiAccesso);
        Assert.Contains("XboxLive.signin", GestoreAccount.PermessiAccesso);
    }

    // ---------------- Aggiornamenti ----------------

    private static string Release(string tag, bool prerelease = false, bool completa = true, string host = "https://github.com") => $$"""
        {"tag_name":"{{tag}}","prerelease":{{(prerelease ? "true" : "false")}},"draft":false,"published_at":"2026-12-17T10:00:00Z","body":"Note {{tag}}",
         "assets":[{"name":"VoltixClient-Setup-{{tag.TrimStart('v')}}.exe","browser_download_url":"{{host}}/s.exe"}
         {{(completa ? $",{{\"name\":\"SHA256SUMS.txt\",\"browser_download_url\":\"{host}/sums.txt\"}}" : "")}}]}
        """;

    [Fact]
    public void Aggiornamenti_ElencoSoloDalla200ECompleto()
    {
        var json = "[" + string.Join(",", Release("v2.0.2", prerelease: true), Release("v2.0.1"), Release("v2.0.0"),
            Release("v1.0.0"), Release("v2.0.3", completa: false), Release("v2.0.4", host: "https://evil.example")) + "]";
        var elenco = Aggiornamenti.LeggiElenco(json);
        Assert.Equal(["2.0.1", "2.0.0"], elenco.Select(v => v.Versione.ToString(3)));
        Assert.Equal("2026-12-17", elenco[0].Data);
        Assert.Equal("Note v2.0.1", elenco[0].Note);
        Assert.Equal("2.0.1", Aggiornamenti.PiuNuova(elenco, new Version(2, 0, 0))!.Versione.ToString(3));
        Assert.Null(Aggiornamenti.PiuNuova(elenco, new Version(2, 0, 1)));
        Assert.Empty(Aggiornamenti.LeggiElenco("non è json"));
    }

    [Fact]
    public void Aggiornamenti_BetaSoloPerIDeveloper()
    {
        var json = "[" + string.Join(",", Release("v2.0.4", prerelease: true), Release("v2.0.3")) + "]";
        // Utente normale: la beta 2.0.4 non c'è proprio.
        var normale = Aggiornamenti.LeggiElenco(json);
        Assert.Equal(["2.0.3"], normale.Select(v => v.Versione.ToString(3)));
        Assert.Null(Aggiornamenti.PiuNuova(normale, new Version(2, 0, 3)));
        // Developer (il server ha detto beta=true): la 2.0.4 arriva, segnata come beta.
        var developer = Aggiornamenti.LeggiElenco(json, conBeta: true);
        Assert.Equal(["2.0.4", "2.0.3"], developer.Select(v => v.Versione.ToString(3)));
        var nuova = Aggiornamenti.PiuNuova(developer, new Version(2, 0, 3))!;
        Assert.Equal("2.0.4", nuova.Versione.ToString(3));
        Assert.True(nuova.Beta);
        Assert.False(developer[1].Beta);
    }

    /// <summary>Cartella wwwroot del launcher (nei sorgenti), cercata risalendo dalla cartella dei test.</summary>
    private static string CartellaWww()
    {
        var d = new DirectoryInfo(AppContext.BaseDirectory);
        while (d != null && !Directory.Exists(Path.Combine(d.FullName, "launcher", "wwwroot"))) d = d.Parent;
        return Path.Combine(d?.FullName ?? throw new DirectoryNotFoundException("wwwroot"), "launcher", "wwwroot");
    }

    [Fact]
    public void Aggiornamenti_PulsanteAggiorna()
    {
        var www = CartellaWww();
        var i18n = File.ReadAllText(Path.Combine(www, "js", "i18n.js"));
        var html = File.ReadAllText(Path.Combine(www, "index.html"));
        Assert.Contains("\"agg.installa\": \"Aggiorna\"", i18n);
        Assert.Contains("\"agg.installa\": \"Update\"", i18n);
        Assert.Contains("\"agg.beta\": \"Versione beta\"", i18n);
        Assert.Contains("\"agg.beta\": \"Beta version\"", i18n);
        Assert.Contains("data-i18n=\"agg.installa\">Aggiorna<", html);
        Assert.DoesNotContain("Scarica e installa", i18n + html);
    }

    [Fact]
    public void Pubblica_NessunaChiaveGitHubNelLauncher()
    {
        // La chiave GitHub sta solo sul server Voltix (segreto del Worker): nel launcher non deve esserci.
        var radice = Directory.GetParent(CartellaWww())!.FullName;
        foreach (var file in Directory.EnumerateFiles(radice, "*.*", SearchOption.AllDirectories))
        {
            if (file.Contains($"{Path.DirectorySeparatorChar}bin{Path.DirectorySeparatorChar}") || file.Contains($"{Path.DirectorySeparatorChar}obj{Path.DirectorySeparatorChar}")) continue;
            if (!(file.EndsWith(".cs") || file.EndsWith(".js") || file.EndsWith(".html") || file.EndsWith(".json"))) continue;
            if (file.EndsWith("ProveDiagnosi.cs")) continue; // questo file nomina le parole solo per cercarle
            var testo = File.ReadAllText(file);
            Assert.DoesNotContain("github_pat_", testo);
            Assert.DoesNotContain("ghp_", testo);
            Assert.DoesNotContain("GITHUB_TOKEN", testo);
        }
    }

    [Fact]
    public async Task Aggiornamenti_SenzaInternetUsaLaCache()
    {
        var cache = Path.Combine(Path.GetTempPath(), "voltix-prova-" + Guid.NewGuid().ToString("N"), "cache.json");
        try
        {
            var internet = new InternetPerIndirizzo();
            internet.Risposte["api.github.com"] = () => new HttpResponseMessage(HttpStatusCode.OK) { Content = new StringContent("[" + Release("v2.0.1") + "]") };
            var agg = new Aggiornamenti(new HttpClient(internet), null, cache);
            Assert.Single(await agg.ElencoAsync(CancellationToken.None));
            Assert.False(agg.DallaCache);

            // GitHub dice "troppe richieste" → si usa la cache, nessun errore
            internet.Risposte["api.github.com"] = () => new HttpResponseMessage((HttpStatusCode)429);
            Assert.Single(await agg.ElencoAsync(CancellationToken.None));
            Assert.True(agg.DallaCache);

            // Niente Internet → cache
            internet.Risposte.Clear();
            Assert.Single(await agg.ElencoAsync(CancellationToken.None));
            Assert.True(agg.DallaCache);

            // Niente Internet e niente cache → elenco vuoto, mai un errore
            var senzaCache = new Aggiornamenti(new HttpClient(new InternetPerIndirizzo()), null, cache + ".manca");
            Assert.Empty(await senzaCache.ElencoAsync(CancellationToken.None));
        }
        finally { try { Directory.Delete(Path.GetDirectoryName(cache)!, true); } catch { } }
    }

    [Fact]
    public async Task Aggiornamenti_ImprontaSbagliataNonInstalla()
    {
        var internet = new InternetPerIndirizzo();
        var contenuto = Encoding.UTF8.GetBytes("setup finto");
        internet.Risposte["sums.txt"] = () => new HttpResponseMessage(HttpStatusCode.OK)
            { Content = new StringContent(new string('0', 64) + "  VoltixClient-Setup-9.9.9.exe\n") };
        internet.Risposte["s.exe"] = () => new HttpResponseMessage(HttpStatusCode.OK) { Content = new ByteArrayContent(contenuto) };
        var agg = new Aggiornamenti(new HttpClient(internet));
        var info = new InfoAggiornamento(new Version(9, 9, 9), "https://github.com/s.exe", "VoltixClient-Setup-9.9.9.exe", "https://github.com/sums.txt");
        var ex = await Assert.ThrowsAsync<InvalidDataException>(() => agg.ScaricaEVerificaAsync(info, null, CancellationToken.None));
        Assert.Contains("SHA-256", ex.Message);
        Assert.False(File.Exists(Path.Combine(Path.GetTempPath(), "VoltixClient-aggiornamento", info.NomeSetup)));
    }

    [Fact]
    public async Task Aggiornamenti_ImprontaGiustaVaBene()
    {
        var internet = new InternetPerIndirizzo();
        var contenuto = Encoding.UTF8.GetBytes("setup finto giusto");
        var hex = Convert.ToHexString(System.Security.Cryptography.SHA256.HashData(contenuto)).ToLowerInvariant();
        internet.Risposte["sums.txt"] = () => new HttpResponseMessage(HttpStatusCode.OK) { Content = new StringContent($"{hex}  VoltixClient-Setup-9.9.8.exe\n") };
        internet.Risposte["s.exe"] = () => new HttpResponseMessage(HttpStatusCode.OK) { Content = new ByteArrayContent(contenuto) };
        var agg = new Aggiornamenti(new HttpClient(internet));
        var info = new InfoAggiornamento(new Version(9, 9, 8), "https://github.com/s.exe", "VoltixClient-Setup-9.9.8.exe", "https://github.com/sums.txt");
        var file = await agg.ScaricaEVerificaAsync(info, null, CancellationToken.None);
        try { Assert.Equal(contenuto, await File.ReadAllBytesAsync(file)); } finally { File.Delete(file); }
    }
}

public class ProveAutoverifica
{
    /// <summary>La stessa autoverifica che GitHub Actions esegue sul launcher pubblicato.</summary>
    [Fact]
    public void Autoverifica_SessioneCompleta()
    {
        var rapporto = Path.Combine(Path.GetTempPath(), "voltix-autoverifica-" + Guid.NewGuid().ToString("N") + ".txt");
        try
        {
            Autoverifica.Esegui(rapporto);
            var testo = File.ReadAllText(rapporto);
            Assert.Contains("OK   sessione completa", testo);
            Assert.Contains("OK   impostazioni.json", testo);
            Assert.Contains("OK   cache MSAL", testo);
            Assert.DoesNotContain("NotSupportedException", testo);
        }
        finally { File.Delete(rapporto); }
    }
}
