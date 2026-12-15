using System.Net;
using CmlLib.Core.Auth.Microsoft;
using CmlLib.Core.Auth.Microsoft.Authenticators;
using CmlLib.Core.Auth.Microsoft.Sessions;
using Microsoft.Extensions.Logging.Abstractions;
using Microsoft.Identity.Client;
using VoltixClient.Core.Accesso;
using XboxAuthNet.Game.Authenticators;
using XboxAuthNet.Game.SessionStorages;
using XboxAuthNet.Game.XboxAuth;
using XboxAuthNet.XboxLive;
using XboxAuthNet.XboxLive.Responses;
using Xunit;

namespace VoltixClient.Test;

/// <summary>Un finto "Internet": risponde sempre con lo stato e il testo che scegliamo noi.</summary>
internal sealed class InternetFinto(HttpStatusCode stato, string corpo) : HttpMessageHandler
{
    public List<string> Richieste { get; } = [];

    protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage r, CancellationToken ct)
    {
        Richieste.Add(r.RequestUri!.AbsolutePath);
        return Task.FromResult(new HttpResponseMessage(stato) { Content = new StringContent(corpo) });
    }
}

public class ProveAccesso
{
    private static AuthenticateContext Contesto(InMemorySessionStorage s, HttpMessageHandler h) =>
        new(s, new HttpClient(h), CancellationToken.None, NullLogger.Instance);

    /// <summary>
    /// Il caso più importante: Mojang non ha ancora approvato la nostra app e
    /// login_with_xbox risponde 403. Passiamo dal VERO codice di CmlLib con un Internet finto.
    /// </summary>
    [Theory]
    [InlineData("Invalid app registration, see https://aka.ms/AppRegInfo for more information")]
    [InlineData("{\"path\":\"/authentication/login_with_xbox\",\"errorMessage\":\"Invalid app registration, see https://aka.ms/AppRegInfo for more information\"}")]
    [InlineData("")]
    public async Task LoginWithXbox403_DiceAttesaMojang(string corpo)
    {
        var internet = new InternetFinto(HttpStatusCode.Forbidden, corpo);
        var archivio = new InMemorySessionStorage();
        XboxSessionSource.Default.Set(archivio, new XboxAuthTokens
        {
            XstsToken = new XboxAuthResponse { Token = "token-finto", XuiClaims = new XboxAuthXuiClaims { UserHash = "hash-finto" } },
        });

        var autenticatore = new JEAuthenticatorBuilder().TokenAuthenticator();
        var errore = await Assert.ThrowsAsync<JEAuthException>(() => autenticatore.ExecuteAsync(Contesto(archivio, internet)).AsTask());

        Assert.Equal(403, errore.StatusCode);
        Assert.Contains("/authentication/login_with_xbox", internet.Richieste);
        Assert.Equal("VoltixClient è in attesa di approvazione da Mojang: riprova tra qualche giorno", ErroriAccesso.Messaggio(errore));
        // Anche se l'errore arriva "impacchettato" dentro altri errori
        Assert.Equal(ErroriAccesso.AttesaMojang, ErroriAccesso.Messaggio(new AggregateException(new Exception("fuori", errore))));
    }

    [Fact]
    public async Task Profilo404_DiceSenzaMinecraft()
    {
        var internet = new InternetFinto(HttpStatusCode.NotFound, "{\"path\":\"/minecraft/profile\",\"errorType\":\"NOT_FOUND\",\"error\":\"NOT_FOUND\",\"errorMessage\":\"The server has not found anything matching the request URI\"}");
        var archivio = new InMemorySessionStorage();
        JETokenSource.Default.Set(archivio, new JEToken { AccessToken = "token-finto", ExpiresOn = DateTime.UtcNow.AddHours(1) });

        var autenticatore = new JEAuthenticatorBuilder().ProfileAuthenticator();
        var errore = await Assert.ThrowsAsync<JEAuthException>(() => autenticatore.ExecuteAsync(Contesto(archivio, internet)).AsTask());

        Assert.Equal(404, errore.StatusCode);
        Assert.Equal(ErroriAccesso.SenzaMinecraft, ErroriAccesso.Messaggio(errore));
    }

    [Fact]
    public void ErroriCostruitiAMano()
    {
        Assert.Equal(ErroriAccesso.AttesaMojang, ErroriAccesso.Messaggio(new JEAuthException("Forbidden", "", "Invalid app registration", 403)));
        Assert.Equal(ErroriAccesso.SenzaMinecraft, ErroriAccesso.Messaggio(new JEAuthException("NOT_FOUND", "NOT_FOUND", "x", 404)));
    }

    [Theory]
    [InlineData("8015dc0e", ErroriAccesso.Famiglia)]
    [InlineData("2148916238", ErroriAccesso.Famiglia)]
    [InlineData("0x8015DC0E", ErroriAccesso.Famiglia)]
    [InlineData("8015dc09", ErroriAccesso.SenzaXbox)]
    [InlineData("2148916233", ErroriAccesso.SenzaXbox)]
    [InlineData("8015dc0b", ErroriAccesso.PaeseNonSupportato)]
    public void ErroriXbox(string codice, string atteso)
    {
        var ex = new XboxAuthException(codice, "", "https://start.ui.xboxlive.com/", 401);
        Assert.Equal(atteso, ErroriAccesso.Messaggio(ex));
    }

    [Fact]
    public void ErroreXboxDallaRispostaVera()
    {
        // Così risponde davvero Xbox per un account di un minore senza famiglia.
        var ex = XboxAuthException.FromResponseBody("{\"Identity\":\"0\",\"XErr\":2148916238,\"Message\":\"\",\"Redirect\":\"https://start.ui.xboxlive.com/AddChildToFamily\"}", 401);
        Assert.Equal(ErroriAccesso.Famiglia, ErroriAccesso.Messaggio(ex));
    }

    [Fact]
    public void AccessoAnnullato()
    {
        Assert.Equal(ErroriAccesso.Annullato, ErroriAccesso.Messaggio(new MsalClientException("authentication_canceled", "L'utente ha chiuso")));
        Assert.Equal(ErroriAccesso.Annullato, ErroriAccesso.Messaggio(new OperationCanceledException()));
        Assert.Equal(ErroriAccesso.Annullato, ErroriAccesso.Messaggio(new TaskCanceledException()));
    }

    [Fact]
    public void AltriErrori()
    {
        Assert.Equal(ErroriAccesso.SenzaInternet, ErroriAccesso.Messaggio(new HttpRequestException("niente rete")));
        Assert.Equal(ErroriAccesso.Generico, ErroriAccesso.Messaggio(new InvalidOperationException("boh")));
    }

    [Fact]
    public void ArchivioProtetto_CifraERilegge()
    {
        var file = Path.Combine(Path.GetTempPath(), "voltix-prova-" + Guid.NewGuid() + ".dat");
        try
        {
            var archivio = new ArchivioProtetto(file);
            Assert.NotNull(archivio.ReadAsJsonNode()); // file mancante → oggetto vuoto
            archivio.Write(new System.Text.Json.Nodes.JsonObject { ["segreto"] = "abc123" }, null);
            Assert.DoesNotContain("abc123", File.ReadAllText(file)); // sul disco è cifrato
            Assert.Equal("abc123", archivio.ReadAsJsonNode()!["segreto"]!.GetValue<string>());
        }
        finally { File.Delete(file); }
    }
}
