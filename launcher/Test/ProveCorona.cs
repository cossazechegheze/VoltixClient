using System.Net;
using System.Text;
using System.Text.Json.Nodes;
using VoltixClient.Core;
using Xunit;

namespace VoltixClient.Test;

/// <summary>
/// Prove 2.0.3: collegamento developer ↔ account Minecraft (dal launcher) e testa del developer.
/// Le regole vere (chi ha la corona, chi si può collegare) le controlla il server: vedi server/test/corona.test.ts.
/// </summary>
public class ProveCorona
{
    /// <summary>Un server finto che ricorda le intestazioni dell'ultima richiesta.</summary>
    private sealed class ServerCheGuarda : HttpMessageHandler
    {
        public HttpRequestMessage? Ultima;
        public Func<HttpRequestMessage, HttpResponseMessage> Risposta = _ => new HttpResponseMessage(HttpStatusCode.OK)
        {
            Content = new StringContent("{\"ok\":true,\"uuid\":\"0123456789abcdef0123456789abcdef\",\"nome\":\"DevProva\"}", Encoding.UTF8, "application/json"),
        };

        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage r, CancellationToken ct)
        {
            Ultima = r;
            return Task.FromResult(Risposta(r));
        }
    }

    [Fact]
    public async Task Collega_SenzaSessioneVoltix_NonMandaNiente()
    {
        using var c = new CartellaTemp();
        var finto = new ServerCheGuarda();
        var http = new HttpClient(finto);
        var voltix = new ServerVoltix(http, new ServiziMojang(http), Path.Combine(c.Percorso, "voltix.dat"));
        var e = await Assert.ThrowsAsync<ErroreVoltix>(() =>
            voltix.DeveloperConSessioneAsync(HttpMethod.Post, "/v1/dev/collega", new JsonObject(), "id-token-finto", CancellationToken.None));
        Assert.Equal("non_collegato", e.Codice);
        Assert.Null(finto.Ultima); // senza la sessione Voltix verificata non partiamo neanche
    }

    [Fact]
    public void UrlSkin_SoloDaTexturesMinecraft()
    {
        string Valore(string url) => Convert.ToBase64String(Encoding.UTF8.GetBytes(
            "{\"profileId\":\"x\",\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}"));
        Assert.Equal("https://textures.minecraft.net/texture/abc123",
            ServiziMojang.UrlSkinDaTextures(Valore("http://textures.minecraft.net/texture/abc123")));
        Assert.Null(ServiziMojang.UrlSkinDaTextures(Valore("https://cattivo.example/texture/abc123")));
        Assert.Null(ServiziMojang.UrlSkinDaTextures(Convert.ToBase64String(Encoding.UTF8.GetBytes("{\"textures\":{}}"))));
        Assert.Null(ServiziMojang.UrlSkinDaTextures("non-base64!!"));
    }
}
