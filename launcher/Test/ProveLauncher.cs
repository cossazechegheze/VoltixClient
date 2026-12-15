using System.IO.Compression;
using System.Text.Json.Nodes;
using CmlLib.Core.Version;
using VoltixClient.Core;
using Xunit;

namespace VoltixClient.Test;

/// <summary>Una cartella temporanea che si cancella da sola alla fine della prova.</summary>
internal sealed class CartellaTemp : IDisposable
{
    public string Percorso { get; } = Path.Combine(Path.GetTempPath(), "voltix-prova-" + Guid.NewGuid().ToString("N")[..8]);
    public CartellaTemp() => Directory.CreateDirectory(Percorso);
    public string this[string nome] => Path.Combine(Percorso, nome);
    public void Dispose() { try { Directory.Delete(Percorso, true); } catch { } }
}

public class ProveLauncher
{
    // ---------------- Sanificatore ----------------
    [Fact]
    public void Sanificatore_TogliDatiPrivati()
    {
        var profilo = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
        var testo = $$"""
            Avvio con --accessToken eyJhbGciOi.eyJzdWIiOi.firma --uuid abc
            {"accessToken": "segretissimo"}
            token:abcdef123
            Cartella: {{profilo}}\AppData\Roaming\.voltixclient
            Email: mario.rossi@example.com
            [CHAT] Steve123 ha vinto
            jwt eyJabc.eyJdef.ghi
            """;
        var pulito = Sanificatore.Pulisci(testo, ["Steve123"]);
        Assert.DoesNotContain("eyJ", pulito);
        Assert.DoesNotContain("segretissimo", pulito);
        Assert.DoesNotContain("abcdef123", pulito);
        Assert.DoesNotContain("mario.rossi", pulito);
        Assert.DoesNotContain(profilo, pulito, StringComparison.OrdinalIgnoreCase);
        Assert.DoesNotContain("Steve123", pulito);
        Assert.Contains("<utente>", pulito);
        Assert.Contains("<giocatore>", pulito);
    }

    // ---------------- Memoria consigliata ----------------
    [Theory]
    [InlineData(4096, 1536)]     // 35% di 4 GB = 1434 → 1536
    [InlineData(2048, 1024)]     // minimo 1024
    [InlineData(8192, 3072)]     // 2867 → 3072
    [InlineData(16384, 4096)]    // massimo 4096
    [InlineData(65536, 4096)]
    public void MemoriaConsigliata(int ram, int attesa) => Assert.Equal(attesa, Sistema.MemoriaConsigliataMb(ram));

    // ---------------- Config delle mod ----------------
    [Fact]
    public void ConfigModuli_ConservaLeAltreImpostazioni()
    {
        using var c = new CartellaTemp();
        Directory.CreateDirectory(c["config"]);
        File.WriteAllText(c[@"config\voltixclient.json"], """
            {"versione":1,"moduli":{"fps":{"attivo":true,"x":10,"y":20,"colore":"#ff0000"}},"hud":{"scala":2},"altro":[1,2,3]}
            """);
        var cm = new ConfigModuli(Path.Combine(AppContext.BaseDirectory, "moduli.json"), c.Percorso);

        cm.Imposta("fps", false);
        cm.Imposta("zoom", true);

        var j = JsonNode.Parse(File.ReadAllText(c[@"config\voltixclient.json"]))!;
        Assert.False(j["moduli"]!["fps"]!["attivo"]!.GetValue<bool>());
        Assert.Equal(10, j["moduli"]!["fps"]!["x"]!.GetValue<int>());
        Assert.Equal("#ff0000", j["moduli"]!["fps"]!["colore"]!.GetValue<string>());
        Assert.Equal(2, j["hud"]!["scala"]!.GetValue<int>());
        Assert.Equal(3, j["altro"]!.AsArray().Count);
        Assert.True(j["moduli"]!["zoom"]!["attivo"]!.GetValue<bool>());

        var stato = cm.StatoAttuale();
        Assert.False(stato.First(m => m.Id == "fps").Attivo);
        Assert.Contains(stato, m => m.Categoria == "UTILITA");
    }

    [Fact]
    public void ConfigModuli_SenzaFileUsaIValoriDiBase()
    {
        using var c = new CartellaTemp();
        var cm = new ConfigModuli(Path.Combine(AppContext.BaseDirectory, "moduli.json"), c.Percorso);
        var moduli = cm.StatoAttuale();
        Assert.True(moduli.Count > 10);
        Assert.True(moduli.First(m => m.Id == "fps").Attivo);
        Assert.False(moduli.First(m => m.Id == "fullbright").Attivo);
        cm.Assicura();
        var j = JsonNode.Parse(File.ReadAllText(cm.FileConfig))!;
        Assert.Equal(1, j["versione"]!.GetValue<int>());
        Assert.True(j["moduli"]!["fps"]!["attivo"]!.GetValue<bool>());
        Assert.Throws<ArgumentException>(() => cm.Imposta("non-esiste", true));
    }

    // ---------------- Sincronizzazione delle mod ----------------
    [Fact]
    public void Sincronizza_NonToccaLeModDellUtente()
    {
        using var c = new CartellaTemp();
        var sorgente = c["sorgente"];
        var gioco = c["gioco"];
        Directory.CreateDirectory(sorgente);
        Directory.CreateDirectory(gioco);
        File.WriteAllText(Path.Combine(sorgente, "voltix-a.jar"), "A1");
        File.WriteAllText(Path.Combine(sorgente, "voltix-b.jar"), "B1");
        File.WriteAllText(Path.Combine(gioco, "mia-mod.jar"), "UTENTE");

        var r1 = SincronizzatoreMod.Sincronizza(sorgente, gioco);
        Assert.Equal(2, r1.Copiate);

        // Nuova versione: b cambia, a sparisce, arriva c
        File.Delete(Path.Combine(sorgente, "voltix-a.jar"));
        File.WriteAllText(Path.Combine(sorgente, "voltix-b.jar"), "B2");
        File.WriteAllText(Path.Combine(sorgente, "voltix-c.jar"), "C1");
        var r2 = SincronizzatoreMod.Sincronizza(sorgente, gioco);

        Assert.Equal(2, r2.Copiate);
        Assert.Equal(1, r2.Rimosse);
        Assert.False(File.Exists(Path.Combine(gioco, "voltix-a.jar")));
        Assert.Equal("B2", File.ReadAllText(Path.Combine(gioco, "voltix-b.jar")));
        Assert.True(File.Exists(Path.Combine(gioco, "voltix-c.jar")));
        Assert.Equal("UTENTE", File.ReadAllText(Path.Combine(gioco, "mia-mod.jar"))); // mai toccata

        var r3 = SincronizzatoreMod.Sincronizza(sorgente, gioco);
        Assert.Equal(0, r3.Copiate);
        Assert.Equal(2, r3.Uguali);
    }

    // ---------------- LWJGL doppia ----------------
    private const string Vanilla = """
        {"id":"1.8.9","type":"release","mainClass":"net.minecraft.client.main.Main","minecraftArguments":"--username ${auth_player_name}",
         "libraries":[
          {"name":"com.google.guava:guava:17.0","downloads":{"artifact":{"path":"com/google/guava/guava/17.0/guava-17.0.jar","url":"https://libraries.minecraft.net/x.jar","sha1":"a","size":1}}},
          {"name":"org.lwjgl.lwjgl:lwjgl:2.9.4-nightly-20150209","downloads":{"artifact":{"path":"org/lwjgl/lwjgl/lwjgl/2.9.4-nightly-20150209/lwjgl-2.9.4-nightly-20150209.jar","url":"https://libraries.minecraft.net/l.jar","sha1":"b","size":1}}},
          {"name":"org.lwjgl.lwjgl:lwjgl_util:2.9.4-nightly-20150209","downloads":{"artifact":{"path":"org/lwjgl/lwjgl/lwjgl_util/2.9.4-nightly-20150209/lwjgl_util-2.9.4-nightly-20150209.jar","url":"https://libraries.minecraft.net/u.jar","sha1":"c","size":1}}},
          {"name":"org.lwjgl.lwjgl:lwjgl-platform:2.9.4-nightly-20150209","natives":{"windows":"natives-windows"},
           "downloads":{"classifiers":{"natives-windows":{"path":"org/lwjgl/lwjgl/lwjgl-platform/2.9.4-nightly-20150209/lwjgl-platform-2.9.4-nightly-20150209-natives-windows.jar","url":"https://libraries.minecraft.net/n.jar","sha1":"d","size":1}}}}
         ]}
        """;

    private const string Fabric = """
        {"id":"fabric-loader-0.20.1-1.8.9","inheritsFrom":"1.8.9","mainClass":"net.fabricmc.loader.impl.launch.knot.KnotClient",
         "libraries":[
          {"name":"net.fabricmc:fabric-loader:0.20.1","url":"https://maven.fabricmc.net/"},
          {"name":"org.lwjgl.lwjgl:lwjgl:2.9.4+legacyfabric.18","url":"https://maven.legacyfabric.net/"},
          {"name":"org.lwjgl.lwjgl:lwjgl_util:2.9.4+legacyfabric.18","url":"https://maven.legacyfabric.net/"},
          {"name":"org.lwjgl.lwjgl:lwjgl-platform:2.9.4+legacyfabric.18","url":"https://maven.legacyfabric.net/","natives":{"windows":"natives-windows"}}
         ]}
        """;

    [Fact]
    public void TogliLibrerieDoppie_RestaSoloLwjglLegacyFabric()
    {
        var opzioni = new JsonVersionParserOptions();
        var padre = JsonVersionParser.ParseFromJsonString(Vanilla, opzioni).ToMutableVersion();
        var figlia = JsonVersionParser.ParseFromJsonString(Fabric, opzioni).ToMutableVersion();
        figlia.ParentVersion = padre;

        var risultato = Lanciatore.TogliLibrerieDoppie(figlia);

        var tutte = risultato.EnumerateFromParent(10).SelectMany(v => v.Libraries).Select(l => l.Name).ToList();
        Assert.Contains("com.google.guava:guava:17.0", tutte);
        Assert.DoesNotContain(tutte, n => n.Contains("nightly"));
        Assert.Equal(3, tutte.Count(n => n.StartsWith("org.lwjgl")));
        Assert.All(tutte.Where(n => n.StartsWith("org.lwjgl")), n => Assert.Contains("legacyfabric", n));
        // la libreria "solo natives" non deve avere un jar normale (sul server non esiste: 404)
        var piattaforma = risultato.Libraries.First(l => l.Name.Contains("lwjgl-platform"));
        Assert.Null(piattaforma.Artifact);
        Assert.Equal("KnotClient", risultato.MainClass!.Split('.').Last());
    }

    [Fact]
    public void ChiaveLibreria_IgnoraLaVersione()
    {
        Assert.Equal(Lanciatore.ChiaveLibreria(new MLibrary("org.lwjgl.lwjgl:lwjgl:2.9.4-nightly-20150209")),
                     Lanciatore.ChiaveLibreria(new MLibrary("org.lwjgl.lwjgl:lwjgl:2.9.4+legacyfabric.18")));
        Assert.NotEqual(Lanciatore.ChiaveLibreria(new MLibrary("org.lwjgl.lwjgl:lwjgl:2.9.4")),
                        Lanciatore.ChiaveLibreria(new MLibrary("org.lwjgl.lwjgl:lwjgl_util:2.9.4")));
    }

    // ---------------- Catalogo versioni ----------------
    [Fact]
    public void Versioni_IdMinecraft()
    {
        var voltix = new VoceVersione { Id = "voltix-1.8.9", Minecraft = "1.8.9", Tipo = "voltix" };
        var vanilla = new VoceVersione { Id = "vanilla-1.8.9", Minecraft = "1.8.9", Tipo = "vanilla" };
        Assert.Equal("fabric-loader-0.20.1-1.8.9", voltix.IdMinecraft);
        Assert.Equal("1.8.9", vanilla.IdMinecraft);
        Assert.Equal(2, CatalogoVersioni.Carica("file-che-non-esiste.json").Count);
    }

    // ---------------- Aggiornamenti ----------------
    [Theory]
    [InlineData("v2.0.1", "2.0.1")]
    [InlineData("2.1.0", "2.1.0")]
    [InlineData("v2.0.1-beta", "2.0.1")]
    [InlineData("v3", null)]
    [InlineData("ciao", null)]
    public void LeggiVersione(string tag, string? attesa) =>
        Assert.Equal(attesa, Aggiornamenti.LeggiVersione(tag)?.ToString(3));

    [Fact]
    public void Aggiornamenti_SoloSePiuNuovo()
    {
        const string gh = """
            {"tag_name":"v2.0.1","assets":[
              {"name":"VoltixClient-Setup-2.0.1.exe","browser_download_url":"https://github.com/x/setup.exe"},
              {"name":"SHA256SUMS.txt","browser_download_url":"https://github.com/x/sums.txt"}]}
            """;
        var info = Aggiornamenti.Leggi(gh, new Version(2, 0, 0));
        Assert.NotNull(info);
        Assert.Equal("VoltixClient-Setup-2.0.1.exe", info!.NomeSetup);
        Assert.Null(Aggiornamenti.Leggi(gh, new Version(2, 0, 1)));
        Assert.Null(Aggiornamenti.Leggi(gh, new Version(2, 1, 0)));
        Assert.Null(Aggiornamenti.Leggi("""{"tag_name":"v9.0.0","assets":[]}""", new Version(2, 0, 0))); // mancano i file
    }

    [Fact]
    public void ImprontaDaSomme()
    {
        var hex = new string('a', 64);
        var somme = $"{new string('b', 64)}  altro.zip\r\n{hex}  VoltixClient-Setup-2.0.1.exe\n";
        Assert.Equal(hex, Aggiornamenti.ImprontaDaSomme(somme, "VoltixClient-Setup-2.0.1.exe"));
        Assert.Null(Aggiornamenti.ImprontaDaSomme(somme, "manca.exe"));
    }

    // ---------------- Skin ----------------
    private static byte[] PngFinto(int w, int h)
    {
        var b = new byte[33];
        byte[] firma = [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A];
        firma.CopyTo(b, 0);
        b[11] = 13;
        "IHDR"u8.ToArray().CopyTo(b, 12);
        b[18] = (byte)(w >> 8); b[19] = (byte)w;
        b[22] = (byte)(h >> 8); b[23] = (byte)h;
        return b;
    }

    [Theory]
    [InlineData(64, 64, true)]
    [InlineData(64, 32, true)]
    [InlineData(128, 128, false)]
    [InlineData(64, 48, false)]
    public void ControllaPngSkin(int w, int h, bool ok) => Assert.Equal(ok, ServiziMojang.ControllaPngSkin(PngFinto(w, h)).ok);

    [Fact]
    public void ControllaPngSkin_NonPng() => Assert.False(ServiziMojang.ControllaPngSkin("ciao ciao ciao ciao ciao ciao"u8.ToArray()).ok);

    // ---------------- Notizie ----------------
    [Fact]
    public void Notizie_SoloJavaLePiuRecenti()
    {
        const string json = """
            {"entries":[
             {"title":"Vecchia","date":"2024-01-01","text":"t","newsType":["Java"],"playPageImage":{"url":"/img/a.jpg"},"readMoreLink":"https://x","category":"Minecraft: Java Edition"},
             {"title":"Bedrock","date":"2026-12-10","text":"t","newsType":["Bedrock"]},
             {"title":"Nuova","date":"2026-12-11","text":"t","newsType":["News","Java"],"playPageImage":{"url":"/img/b.jpg"}},
             {"title":"Media","date":"2025-06-01","text":"t","newsType":["Java"]},
             {"title":"Media2","date":"2025-07-01","text":"t","newsType":["Java"]}
            ]}
            """;
        var n = ServiziMojang.LeggiNotizieMojang(json, 3);
        Assert.Equal(["Nuova", "Media2", "Media"], n.Select(x => x.Titolo).ToArray());
        Assert.Equal("https://launchercontent.mojang.com/img/b.jpg", n[0].Immagine);
    }

    // ---------------- Impostazioni ----------------
    [Fact]
    public void Impostazioni_SalvaECorregge()
    {
        using var c = new CartellaTemp();
        var file = c["impostazioni.json"];
        new Impostazioni { MemoriaMb = 3072, DopoAvvio = "boh", Larghezza = 10 }.Salva(file);
        var i = Impostazioni.Carica(file);
        Assert.Equal(3072, i.MemoriaMb);
        Assert.Equal("riduci", i.DopoAvvio);
        Assert.Equal(640, i.Larghezza);
        File.WriteAllText(file, "{rotto");
        Assert.Equal("it", Impostazioni.Carica(file).Lingua);
    }

    // ---------------- Segnala un problema ----------------
    [Fact]
    public void Segnalazione_CreaZipPulito()
    {
        using var c = new CartellaTemp();
        var percorsi = new Percorsi(c["dati"], c["launcher"]);
        percorsi.CreaCartelle();
        var profilo = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
        File.WriteAllText(Path.Combine(percorsi.Log, "launcher.log"), $"ciao {profilo}\\x token:segreto123 Giocatore77");
        var logGioco = Path.Combine(percorsi.Istanza("voltix"), "logs");
        Directory.CreateDirectory(logGioco);
        File.WriteAllText(Path.Combine(logGioco, "latest.log"), "Setting user: Giocatore77 --accessToken eyJa.eyJb.c");
        var crash = Path.Combine(percorsi.Istanza("voltix"), "crash-reports");
        Directory.CreateDirectory(crash);
        for (var k = 0; k < 5; k++)
        {
            var f = Path.Combine(crash, $"crash-{k}.txt");
            File.WriteAllText(f, "crash " + k);
            File.SetLastWriteTimeUtc(f, DateTime.UtcNow.AddMinutes(k));
        }

        var zip = Segnalazione.Crea(percorsi, new Impostazioni { CartellaDati = c["dati"] }, ["Giocatore77"], c["desktop"]);

        using var archivio = ZipFile.OpenRead(zip);
        var nomi = archivio.Entries.Select(e => e.FullName).ToList();
        Assert.Contains("info.txt", nomi);
        Assert.Contains("launcher/launcher.log", nomi);
        Assert.Contains("voltix/latest.log", nomi);
        Assert.Equal(3, nomi.Count(n => n.StartsWith("voltix/crash-reports/")));
        Assert.Contains("voltix/crash-reports/crash-4.txt", nomi);
        foreach (var e in archivio.Entries)
        {
            using var r = new StreamReader(e.Open());
            var testo = r.ReadToEnd();
            Assert.DoesNotContain("segreto123", testo);
            Assert.DoesNotContain("Giocatore77", testo);
            Assert.DoesNotContain("eyJ", testo);
            Assert.DoesNotContain(profilo, testo, StringComparison.OrdinalIgnoreCase);
            Assert.DoesNotContain(c["dati"], testo, StringComparison.OrdinalIgnoreCase); // niente percorsi in info.txt
        }
    }
}
