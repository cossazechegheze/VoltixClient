using System.IO.Compression;
using System.Net;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;
using CmlLib.Core.Rules;
using CmlLib.Core.Version;
using VoltixClient.Core;
using Xunit;

namespace VoltixClient.Test;

/// <summary>Un finto server HTTP: risponde con le risposte preparate, una per chiamata.</summary>
internal sealed class ServerFinto(params Func<HttpResponseMessage>[] risposte) : HttpMessageHandler
{
    public int Chiamate { get; private set; }
    protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage r, CancellationToken ct)
    {
        var i = Math.Min(Chiamate, risposte.Length - 1);
        Chiamate++;
        return Task.FromResult(risposte[i]());
    }
}

public class ProveScaricamenti
{
    private static byte[] ZipFinto()
    {
        using var ms = new MemoryStream();
        using (var zip = new ZipArchive(ms, ZipArchiveMode.Create, true))
        {
            using var s = zip.CreateEntry("lwjgl-windows-amd64.dll").Open();
            s.Write(Encoding.UTF8.GetBytes("dll finta"));
        }
        return ms.ToArray();
    }

    private static HttpResponseMessage Ok(byte[] dati) => new(HttpStatusCode.OK) { Content = new ByteArrayContent(dati) };
    private static string Sha1(byte[] b) => Convert.ToHexString(SHA1.HashData(b)).ToLowerInvariant();

    [Fact]
    public async Task Errore404_NessunFileCreato_ErroreConUrlECodice()
    {
        using var c = new CartellaTemp();
        var server = new ServerFinto(() => new HttpResponseMessage(HttpStatusCode.NotFound) { Content = new StringContent("<Error>The specified blob does not exist.</Error>") });
        using var http = new HttpClient(server);
        var file = c["lib/natives.jar"];
        var e = await Assert.ThrowsAsync<ErroreDownload>(() => Scaricamenti.ScaricaVerificatoAsync(http, "https://esempio.test/natives.jar", file, 0, null, null, default));
        Assert.Equal(404, e.CodiceHttp);
        Assert.Equal("download", e.Passo);
        Assert.Equal("https://esempio.test/natives.jar", e.Url);
        Assert.Contains("url=https://esempio.test/natives.jar", e.PerLog());
        Assert.False(File.Exists(file));                  // la pagina di errore NON diventa un file
        Assert.False(File.Exists(file + ".scaricamento"));
        Assert.Equal(1, server.Chiamate);                 // 404: inutile riprovare
    }

    [Fact]
    public async Task Errore503_PoiOk_RiesceAlSecondoTentativo()
    {
        using var c = new CartellaTemp();
        var dati = ZipFinto();
        var server = new ServerFinto(() => new HttpResponseMessage(HttpStatusCode.ServiceUnavailable), () => Ok(dati));
        using var http = new HttpClient(server);
        await Scaricamenti.ScaricaVerificatoAsync(http, "https://esempio.test/a.jar", c["a.jar"], dati.Length, Sha1(dati), null, default);
        Assert.Equal(dati, File.ReadAllBytes(c["a.jar"]));
        Assert.Equal(2, server.Chiamate);
    }

    [Fact]
    public async Task ImprontaSbagliata_TreTentativi_PoiErroreENessunFile()
    {
        using var c = new CartellaTemp();
        var server = new ServerFinto(() => Ok(ZipFinto()));
        using var http = new HttpClient(server);
        var e = await Assert.ThrowsAsync<ErroreDownload>(() =>
            Scaricamenti.ScaricaVerificatoAsync(http, "https://esempio.test/a.jar", c["a.jar"], 0, new string('0', 40), null, default));
        Assert.Equal("verifica", e.Passo);
        Assert.Equal(Scaricamenti.Tentativi, server.Chiamate);
        Assert.False(File.Exists(c["a.jar"]));
    }

    [Fact]
    public async Task JarTroncato_SenzaImpronta_NonVieneSalvato()
    {
        using var c = new CartellaTemp();
        var mezzo = ZipFinto()[..20];
        var server = new ServerFinto(() => Ok(mezzo));
        using var http = new HttpClient(server);
        var e = await Assert.ThrowsAsync<ErroreDownload>(() =>
            Scaricamenti.ScaricaVerificatoAsync(http, "https://esempio.test/a.jar", c["a.jar"], 0, null, null, default));
        Assert.Equal("verifica", e.Passo);
        Assert.False(File.Exists(c["a.jar"]));
    }

    [Fact]
    public async Task FileGiaRovinato_VieneSostituitoSoloAFineDownload()
    {
        using var c = new CartellaTemp();
        File.WriteAllBytes(c["a.jar"], []); // il jar vuoto lasciato dalla 2.0.2
        Assert.Equal(StatoFile.Rovinato, Scaricamenti.Controlla(c["a.jar"], 0, null, false, out var motivo));
        Assert.Equal("file vuoto", motivo);
        var dati = ZipFinto();
        using var http = new HttpClient(new ServerFinto(() => Ok(dati)));
        await Scaricamenti.ScaricaVerificatoAsync(http, "https://esempio.test/a.jar", c["a.jar"], 0, null, null, default);
        Assert.Equal(StatoFile.Ok, Scaricamenti.Controlla(c["a.jar"], 0, null, false, out _));
    }

    [Fact]
    public void Controlla_DimensioneImprontaZip()
    {
        using var c = new CartellaTemp();
        var dati = ZipFinto();
        File.WriteAllBytes(c["ok.jar"], dati);
        File.WriteAllBytes(c["rotto.jar"], dati[..(dati.Length - 10)]);
        Assert.Equal(StatoFile.Ok, Scaricamenti.Controlla(c["ok.jar"], dati.Length, Sha1(dati), true, out _));
        Assert.Equal(StatoFile.Rovinato, Scaricamenti.Controlla(c["ok.jar"], dati.Length + 1, null, false, out _));
        Assert.Equal(StatoFile.Rovinato, Scaricamenti.Controlla(c["ok.jar"], 0, new string('1', 40), true, out _));
        Assert.Equal(StatoFile.Rovinato, Scaricamenti.Controlla(c["rotto.jar"], 0, null, false, out _));
        Assert.Equal(StatoFile.Manca, Scaricamenti.Controlla(c["non-c-e.jar"], 0, null, false, out _));
    }

    [Fact]
    public void PulisciUrl_NascondeLeFirme_TieneIlResto()
    {
        Assert.Equal("https://x.blob.core.windows.net/a/b.jar?sv=<nascosto>&sig=<nascosto>",
            Scaricamenti.PulisciUrl("https://x.blob.core.windows.net/a/b.jar?sv=2020-01-01&sig=AbC%2Fdef"));
        Assert.Equal("https://maven.legacyfabric.net/org/lwjgl/a.jar", Scaricamenti.PulisciUrl("https://maven.legacyfabric.net/org/lwjgl/a.jar"));
    }

    // ---------------- Legacy Fabric: indirizzi dei natives e argomenti di gioco ----------------

    private const string Vanilla = """
        {"id":"1.8.9","type":"release","mainClass":"net.minecraft.client.main.Main",
         "minecraftArguments":"--username ${auth_player_name} --version ${version_name} --accessToken ${auth_access_token}",
         "libraries":[
          {"name":"org.lwjgl.lwjgl:lwjgl-platform:2.9.4-nightly-20150209","natives":{"windows":"natives-windows"},
           "downloads":{"classifiers":{"natives-windows":{"path":"org/lwjgl/lwjgl/lwjgl-platform/2.9.4-nightly-20150209/lwjgl-platform-2.9.4-nightly-20150209-natives-windows.jar","url":"https://libraries.minecraft.net/n.jar","sha1":"d","size":1}}}}
         ]}
        """;

    // Come il profilo vero di meta.legacyfabric.net (v2/versions/loader/1.8.9/0.20.1/profile/json).
    private const string Fabric = """
        {"id":"fabric-loader-0.20.1-1.8.9","inheritsFrom":"1.8.9","mainClass":"net.fabricmc.loader.impl.launch.knot.KnotClient",
         "libraries":[
          {"name":"net.fabricmc:fabric-loader:0.20.1","url":"https://maven.fabricmc.net/"},
          {"name":"org.lwjgl.lwjgl:lwjgl-platform:2.9.4+legacyfabric.18","url":"https://maven.legacyfabric.net/","extract":{"exclude":["META-INF/"]},
           "natives":{"linux":"natives-linux","osx":"natives-osx","windows":"natives-windows"}}
         ]}
        """;

    private static IVersion Versione()
    {
        var o = new JsonVersionParserOptions();
        var padre = JsonVersionParser.ParseFromJsonString(Vanilla, o).ToMutableVersion();
        var figlia = JsonVersionParser.ParseFromJsonString(Fabric, o).ToMutableVersion();
        figlia.ParentVersion = padre;
        return Lanciatore.TogliLibrerieDoppie(figlia);
    }

    [Fact]
    public void Natives_LegacyFabric_DalSuoServer_NonDaMojang()
    {
        const string url = "https://maven.legacyfabric.net/org/lwjgl/lwjgl/lwjgl-platform/2.9.4+legacyfabric.18/lwjgl-platform-2.9.4+legacyfabric.18-natives-windows.jar";
        var indirizzi = Lanciatore.IndirizziLibrerie(Fabric);
        var impronte = new Dictionary<string, string> { [url] = "e8d2adfd584efeb837f61e2914c979fd2c40e880" };
        var v = Lanciatore.ApplicaIndirizzi(Versione(), indirizzi, impronte);

        // Come CmlLib calcola i file da scaricare (LibraryFileExtractor): l'indirizzo deve essere quello di Legacy Fabric.
        var os = new LauncherOSRule(LauncherOSRule.Windows, LauncherOSRule.X64, "");
        var lib = v.Libraries.Single(l => l.Name.Contains("lwjgl-platform"));
        var nativo = lib.GetNativeLibrary(os);
        Assert.Equal(url, nativo?.Url);
        Assert.Equal("e8d2adfd584efeb837f61e2914c979fd2c40e880", nativo?.GetSha1());
        Assert.Equal("org/lwjgl/lwjgl/lwjgl-platform/2.9.4+legacyfabric.18/lwjgl-platform-2.9.4+legacyfabric.18-natives-windows.jar",
            lib.GetNativeLibraryPath(os)!.Replace('\\', '/'));
    }

    [Fact]
    public void ArgomentiDiGioco_PresiDallaVersione189()
    {
        var v = Versione();
        var argomenti = v.ConcatInheritedGameArguments().SelectMany(a => a.Values ?? []).ToList();
        Assert.Contains("--accessToken", argomenti);
        Assert.Contains("--version", argomenti);
        Assert.Contains("--username", argomenti);
    }

    [Fact]
    public void PercorsoMaven_ComeIServerMaven()
    {
        Assert.Equal("net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar", Lanciatore.PercorsoMaven("net.fabricmc:fabric-loader:0.20.1"));
        Assert.Equal("org/lwjgl/lwjgl/lwjgl-platform/2.9.4+legacyfabric.18/lwjgl-platform-2.9.4+legacyfabric.18-natives-windows.jar",
            Lanciatore.PercorsoMaven("org.lwjgl.lwjgl:lwjgl-platform:2.9.4+legacyfabric.18", "natives-windows"));
    }

    // ---------------- Certificato del giocatore (accesso a Voltix) ----------------

    [Fact]
    public void Certificato_LeggeLeChiaviDiMojang_EFirmaLaSfida()
    {
        using var rsa = RSA.Create(2048);
        static string Pem(string etichetta, byte[] der) =>
            $"-----BEGIN {etichetta}-----\n{Convert.ToBase64String(der, Base64FormattingOptions.InsertLineBreaks)}\n-----END {etichetta}-----\n";
        // Mojang scrive "RSA PRIVATE KEY" ma dentro c'è un PKCS#8, e "RSA PUBLIC KEY" con dentro un X.509.
        var risposta = new JsonObject
        {
            ["keyPair"] = new JsonObject
            {
                ["privateKey"] = Pem("RSA PRIVATE KEY", rsa.ExportPkcs8PrivateKey()),
                ["publicKey"] = Pem("RSA PUBLIC KEY", rsa.ExportSubjectPublicKeyInfo()),
            },
            ["publicKeySignatureV2"] = "ZmlybWE=",
            ["expiresAt"] = "2026-12-19T03:12:45.123456Z",
        };
        using var cert = CertificatoGiocatore.Leggi(risposta);
        Assert.Equal(rsa.ExportSubjectPublicKeyInfo(), cert.ChiavePubblicaDer);
        Assert.Equal(DateTimeOffset.Parse("2026-12-19T03:12:45.123Z").ToUnixTimeMilliseconds(), cert.ScadenzaMs);
        var firma = Convert.FromBase64String(cert.FirmaSfida("ab12", "0123456789abcdef0123456789abcdef"));
        Assert.True(rsa.VerifyData(Encoding.UTF8.GetBytes("voltix-accesso:ab12:0123456789abcdef0123456789abcdef"), firma, HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1));
    }
}

public class ProveZipVuoto
{
    [Fact]
    public void ZipVuotoValido_VaBene_FileDiZeroByte_No()
    {
        using var c = new CartellaTemp();
        using (var z = ZipFile.Open(c["vuoto.jar"], ZipArchiveMode.Create)) { }
        File.WriteAllBytes(c["zero.jar"], []);
        Assert.Equal(StatoFile.Ok, Scaricamenti.Controlla(c["vuoto.jar"], 0, null, false, out _));
        Assert.Equal(StatoFile.Rovinato, Scaricamenti.Controlla(c["zero.jar"], 0, null, false, out _));
    }
}
