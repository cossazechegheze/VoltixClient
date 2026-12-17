using System.Net;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace VoltixClient.Core;

/// <summary>Una notizia da mostrare nella Home.</summary>
public sealed record Notizia(string Titolo, string Data, string Testo, string? Immagine, string? Link, string Tipo);

/// <summary>La skin attuale del giocatore.</summary>
public sealed record InfoSkin(string? Url, string Variante);

/// <summary>
/// Chiamate ai servizi di Mojang/Microsoft: notizie, profilo, skin, "join" per l'identità Voltix.
/// NOTA: gli indirizzi delle skin (profile/skins) non hanno documentazione ufficiale:
/// li conosciamo da minecraft.wiki.
/// </summary>
public sealed class ServiziMojang(HttpClient http)
{
    public const string UrlNotizie = "https://launchercontent.mojang.com/v2/news.json";
    private const string BaseContenuti = "https://launchercontent.mojang.com";
    private const string ApiServizi = "https://api.minecraftservices.com";

    // ------------------------------ NOTIZIE ------------------------------

    /// <summary>Le 3 notizie più recenti di Minecraft Java (se possibile).</summary>
    public async Task<List<Notizia>> NotizieAsync(CancellationToken ct)
    {
        var json = await http.GetStringAsync(UrlNotizie, ct);
        return LeggiNotizieMojang(json, 3);
    }

    public static List<Notizia> LeggiNotizieMojang(string json, int quante)
    {
        var voci = JsonNode.Parse(json)?["entries"]?.AsArray() ?? [];
        var tutte = new List<(Notizia n, bool java)>();
        foreach (var v in voci)
        {
            if (v == null) continue;
            var tipi = v["newsType"]?.AsArray().Select(x => x?.GetValue<string>() ?? "").ToList() ?? [];
            var img = v["playPageImage"]?["url"]?.GetValue<string>();
            if (img != null && img.StartsWith('/')) img = BaseContenuti + img;
            var n = new Notizia(
                v["title"]?.GetValue<string>() ?? "",
                v["date"]?.GetValue<string>() ?? "",
                v["text"]?.GetValue<string>() ?? "",
                img,
                v["readMoreLink"]?.GetValue<string>(),
                v["category"]?.GetValue<string>() ?? "News");
            tutte.Add((n, tipi.Any(t => t.Contains("Java", StringComparison.OrdinalIgnoreCase))));
        }
        var java = tutte.Where(t => t.java).Select(t => t.n).ToList();
        var scelte = java.Count > 0 ? java : tutte.Select(t => t.n).ToList();
        return scelte.OrderByDescending(n => n.Data, StringComparer.Ordinal).Take(quante).ToList();
    }

    // ------------------------------ PROFILO E SKIN ------------------------------

    private HttpRequestMessage Richiesta(HttpMethod metodo, string percorso, string tokenMinecraft)
    {
        var r = new HttpRequestMessage(metodo, ApiServizi + percorso);
        r.Headers.Authorization = new AuthenticationHeaderValue("Bearer", tokenMinecraft);
        return r;
    }

    /// <summary>Legge la skin attiva dal profilo Minecraft.</summary>
    public async Task<InfoSkin> SkinAttualeAsync(string tokenMinecraft, CancellationToken ct)
    {
        using var r = Richiesta(HttpMethod.Get, "/minecraft/profile", tokenMinecraft);
        using var risposta = await http.SendAsync(r, ct);
        risposta.EnsureSuccessStatusCode();
        var json = JsonNode.Parse(await risposta.Content.ReadAsStringAsync(ct));
        foreach (var s in json?["skins"]?.AsArray() ?? [])
        {
            if (s?["state"]?.GetValue<string>() == "ACTIVE")
                return new InfoSkin(s["url"]?.GetValue<string>(), (s["variant"]?.GetValue<string>() ?? "CLASSIC").ToLowerInvariant());
        }
        return new InfoSkin(null, "classic");
    }

    /// <summary>Scarica un'immagine (es. la skin) e la restituisce come "data URL" per l'interfaccia.</summary>
    public async Task<string?> ImmagineComeDataUrlAsync(string? url, CancellationToken ct)
    {
        if (string.IsNullOrEmpty(url)) return null;
        if (url.StartsWith("http://", StringComparison.OrdinalIgnoreCase)) url = "https://" + url[7..];
        var byteImg = await http.GetByteArrayAsync(url, ct);
        return "data:image/png;base64," + Convert.ToBase64String(byteImg);
    }

    /// <summary>
    /// Controlla che il file sia un PNG da 64x64 o 64x32 (le misure delle skin).
    /// Legge larghezza e altezza dall'intestazione del PNG (blocco IHDR).
    /// </summary>
    public static (bool ok, int larghezza, int altezza) ControllaPngSkin(byte[] dati)
    {
        byte[] firma = [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A];
        if (dati.Length < 24 || !dati.AsSpan(0, 8).SequenceEqual(firma)) return (false, 0, 0);
        if (Encoding.ASCII.GetString(dati, 12, 4) != "IHDR") return (false, 0, 0);
        int Leggi(int i) => (dati[i] << 24) | (dati[i + 1] << 16) | (dati[i + 2] << 8) | dati[i + 3];
        int w = Leggi(16), h = Leggi(20);
        return (w == 64 && (h == 64 || h == 32), w, h);
    }

    /// <summary>Carica una nuova skin. variante = "classic" o "slim".</summary>
    public async Task CaricaSkinAsync(string tokenMinecraft, byte[] png, string variante, CancellationToken ct)
    {
        if (!ControllaPngSkin(png).ok) throw new InvalidDataException("La skin deve essere un PNG da 64x64 o 64x32.");
        using var corpo = new MultipartFormDataContent();
        corpo.Add(new StringContent(variante == "slim" ? "slim" : "classic"), "variant");
        var file = new ByteArrayContent(png);
        file.Headers.ContentType = new MediaTypeHeaderValue("image/png");
        corpo.Add(file, "file", "skin.png");
        using var r = Richiesta(HttpMethod.Post, "/minecraft/profile/skins", tokenMinecraft);
        r.Content = corpo;
        using var risposta = await http.SendAsync(r, ct);
        risposta.EnsureSuccessStatusCode();
    }

    /// <summary>Torna alla skin predefinita (Steve/Alex).</summary>
    public async Task RipristinaSkinAsync(string tokenMinecraft, CancellationToken ct)
    {
        using var r = Richiesta(HttpMethod.Delete, "/minecraft/profile/skins/active", tokenMinecraft);
        using var risposta = await http.SendAsync(r, ct);
        risposta.EnsureSuccessStatusCode();
    }

    // ------------------------------ IDENTITÀ (firme, dalla 2.0.3) ------------------------------

    /// <summary>
    /// Certificato del giocatore (lo stesso che Minecraft usa per firmare la chat): Mojang ci dà una
    /// coppia di chiavi e firma "UUID + scadenza + chiave pubblica". Il token va SOLO a Mojang.
    /// La chiave privata resta in memoria e serve solo a firmare la sfida di Voltix.
    /// </summary>
    public async Task<CertificatoGiocatore> CertificatoAsync(string tokenMinecraft, CancellationToken ct)
    {
        using var r = Richiesta(HttpMethod.Post, "/player/certificates", tokenMinecraft);
        r.Content = new ByteArrayContent([]);
        using var risposta = await http.SendAsync(r, ct);
        if (!risposta.IsSuccessStatusCode)
            throw new HttpRequestException($"Certificato Mojang: HTTP {(int)risposta.StatusCode}", null, risposta.StatusCode);
        var j = JsonNode.Parse(await risposta.Content.ReadAsStringAsync(ct));
        return CertificatoGiocatore.Leggi(j);
    }

    /// <summary>Il profilo pubblico firmato da Mojang ("textures"): contiene UUID e nome attuale.</summary>
    public async Task<(string Valore, string Firma)> ProfiloFirmatoAsync(string uuid, CancellationToken ct)
    {
        var url = $"https://sessionserver.mojang.com/session/minecraft/profile/{uuid.Replace("-", "")}?unsigned=false";
        using var risposta = await http.GetAsync(url, ct);
        if (risposta.StatusCode != HttpStatusCode.OK)
            throw new HttpRequestException($"Profilo Mojang: HTTP {(int)risposta.StatusCode}", null, risposta.StatusCode);
        var j = JsonNode.Parse(await risposta.Content.ReadAsStringAsync(ct));
        foreach (var p in j?["properties"]?.AsArray() ?? [])
        {
            if (p?["name"]?.GetValue<string>() == "textures" && p["value"]?.GetValue<string>() is { } v && p["signature"]?.GetValue<string>() is { } f)
                return (v, f);
        }
        throw new InvalidDataException("Il profilo di Mojang non contiene la firma.");
    }

    /// <summary>
    /// L'indirizzo della skin pubblica di un giocatore (dal profilo pubblico di Mojang), oppure null.
    /// Serve per disegnare la testa dei developer nella pagina Developer.
    /// </summary>
    public async Task<string?> UrlSkinPubblicaAsync(string uuid, CancellationToken ct)
    {
        var (valore, _) = await ProfiloFirmatoAsync(uuid, ct);
        return UrlSkinDaTextures(valore);
    }

    /// <summary>Legge l'URL della skin dal valore "textures" (base64 di un JSON). Solo indirizzi di Mojang.</summary>
    public static string? UrlSkinDaTextures(string valoreBase64)
    {
        try
        {
            var j = JsonNode.Parse(Encoding.UTF8.GetString(Convert.FromBase64String(valoreBase64)));
            var url = j?["textures"]?["SKIN"]?["url"]?.GetValue<string>();
            if (url == null || !Uri.TryCreate(url, UriKind.Absolute, out var u) || u.Host != "textures.minecraft.net") return null;
            return "https://textures.minecraft.net" + u.AbsolutePath;
        }
        catch (Exception ex) when (ex is FormatException or JsonException or InvalidOperationException) { return null; }
    }

    // ------------------------------ IDENTITÀ (join, metodo vecchio) ------------------------------

    /// <summary>
    /// "Entra" in un server finto con il serverId dato da Voltix: è il metodo standard dei server
    /// Minecraft per dimostrare chi sei. Il token va SOLO a Mojang.
    /// </summary>
    public async Task JoinAsync(string tokenMinecraft, string uuid, string serverId, CancellationToken ct)
    {
        var corpo = new JsonObject
        {
            ["accessToken"] = tokenMinecraft,
            ["selectedProfile"] = uuid.Replace("-", ""),
            ["serverId"] = serverId,
        };
        using var contenuto = new StringContent(corpo.ToJsonString(), Encoding.UTF8, "application/json");
        using var risposta = await http.PostAsync("https://sessionserver.mojang.com/session/minecraft/join", contenuto, ct);
        if (risposta.StatusCode != HttpStatusCode.NoContent && !risposta.IsSuccessStatusCode)
            throw new HttpRequestException($"Mojang join: {(int)risposta.StatusCode}", null, risposta.StatusCode);
    }
}
