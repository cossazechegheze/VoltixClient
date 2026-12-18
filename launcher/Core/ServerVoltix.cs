using System.Net;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using VoltixClient.Core.Accesso;

namespace VoltixClient.Core;

/// <summary>Errore restituito dal server Voltix (con il messaggio in italiano del server).</summary>
public sealed class ErroreVoltix(int stato, string codice, string messaggio, string? percorso = null, string? dettaglio = null) : Exception(messaggio)
{
    public int Stato { get; } = stato;
    public string Codice { get; } = codice;
    /// <summary>Quale indirizzo del server (es. /v1/auth/verifica), senza dati.</summary>
    public string? Percorso { get; } = percorso;
    /// <summary>Dettaglio tecnico del server (es. "firma_profilo", "mojang_http_403").</summary>
    public string? Dettaglio { get; } = dettaglio;
    /// <summary>In quale passo dell'accesso è successo (sfida, certificato, profilo, verifica…).</summary>
    public string? Passo { get; set; }

    /// <summary>Riga per il log: niente token, niente UUID.</summary>
    public string PerLog() =>
        $"passo={Passo ?? "-"} endpoint={Percorso ?? "-"} http={Stato} codice={Codice}" + (Dettaglio != null ? $" dettaglio={Dettaglio}" : "");
}

/// <summary>
/// Parla con il server Voltix (amici, cosmetici, notizie, presenza).
/// REGOLA D'ORO: a questo server NON mandiamo MAI token Microsoft o Minecraft.
/// Gli mandiamo solo il nome, l'UUID e il "token Voltix" che ci dà lui.
/// </summary>
public sealed class ServerVoltix
{
    private readonly HttpClient _http;
    private readonly ServiziMojang _mojang;
    private readonly string _fileToken;
    private readonly Registro? _log;
    private string? _token;
    private string? _uuid;

    public ServerVoltix(HttpClient http, ServiziMojang mojang, string fileToken, Registro? log = null)
    {
        _http = http;
        _mojang = mojang;
        _fileToken = fileToken;
        _log = log;
    }

    public string Base => Costanti.Server;
    /// <summary>True se l'utente ha spento le funzioni online: allora non si contatta mai il server.</summary>
    public bool Spento { get; set; }
    public bool Collegato => _token != null;
    public string? Uuid => _uuid;

    /// <summary>
    /// La sessione Voltix da dare alla mod nel gioco (variabile d'ambiente VOLTIX_SESSIONE, dalla 2.0.4),
    /// solo se è dello STESSO account con cui parte il gioco. Così la mod è collegata subito, anche
    /// se il suo accesso con le firme di Mojang non riesce. Non va mai nei log né nella riga di comando.
    /// </summary>
    public string? SessionePerIlGioco(string? uuid) =>
        !Spento && _token != null && uuid != null && string.Equals(_uuid, uuid, StringComparison.OrdinalIgnoreCase) ? _token : null;

    /// <summary>
    /// Entra nel server Voltix (dalla 2.0.3, con le FIRME di Mojang):
    /// 1) /v1/auth/inizia → serverId (la "sfida")
    /// 2) certificato del giocatore da Mojang (il token va SOLO a Mojang) + profilo pubblico firmato
    /// 3) firmiamo la sfida con la chiave privata (che resta qui) e mandiamo a /v1/auth/verifica
    ///    solo chiave pubblica e firme. Il server le controlla con le chiavi pubbliche di Mojang.
    /// Perché non più "join + hasJoined": Mojang risponde 403 alle richieste dei server Cloudflare.
    /// Se il certificato non si può avere, proviamo comunque il metodo vecchio.
    /// Se abbiamo già un token Voltix salvato (cifrato) per questo UUID e non è scaduto, usiamo quello.
    /// </summary>
    public async Task AccediAsync(string nome, string uuid, string tokenMinecraft, CancellationToken ct)
    {
        if (Spento) return;
        uuid = uuid.Replace("-", "").ToLowerInvariant();
        if (CaricaTokenSalvato(uuid)) { _uuid = uuid; return; }

        var serverId = await SfidaAsync(nome, ct);
        JsonNode? verifica;
        CertificatoGiocatore? certificato = null;
        try
        {
            try { certificato = await _mojang.CertificatoAsync(tokenMinecraft, ct); }
            catch (Exception ex) when (ex is HttpRequestException or InvalidDataException or System.Security.Cryptography.CryptographicException or FormatException)
            {
                _log?.Avviso($"Voltix: certificato Mojang non disponibile ({Sanificatore.Pulisci(ex.Message)}): provo il metodo vecchio.");
            }

            if (certificato != null)
            {
                (string Valore, string Firma) profilo;
                try { profilo = await _mojang.ProfiloFirmatoAsync(uuid, ct); }
                catch (Exception ex) when (ex is HttpRequestException or InvalidDataException)
                {
                    throw new ErroreVoltix(0, "profilo_mojang", "Non riesco a leggere il tuo profilo da Mojang. Riprova tra poco.", "sessionserver/profile", Sanificatore.Pulisci(ex.Message)) { Passo = "profilo" };
                }
                var corpo = new JsonObject
                {
                    ["nome"] = nome,
                    ["serverId"] = serverId,
                    ["uuid"] = uuid,
                    ["chiavePubblica"] = Convert.ToBase64String(certificato.ChiavePubblicaDer),
                    ["scadenzaChiave"] = certificato.ScadenzaMs,
                    ["firmaMojang"] = certificato.FirmaMojang,
                    ["firmaSfida"] = certificato.FirmaSfida(serverId, uuid),
                    ["textures"] = new JsonObject { ["valore"] = profilo.Valore, ["firma"] = profilo.Firma },
                };
                verifica = await ChiamaPassoAsync("verifica (firme)", HttpMethod.Post, "/v1/auth/verifica", corpo, ct);
            }
            else
            {
                try { await _mojang.JoinAsync(tokenMinecraft, uuid, serverId, ct); }
                catch (HttpRequestException ex)
                {
                    throw new ErroreVoltix((int?)ex.StatusCode ?? 0, "join_mojang", "Mojang non ha accettato l'accesso al server Voltix.", "sessionserver/join") { Passo = "join" };
                }
                verifica = await ChiamaPassoAsync("hasJoined", HttpMethod.Post, "/v1/auth/verifica", new JsonObject { ["nome"] = nome, ["serverId"] = serverId }, ct);
            }
        }
        finally { certificato?.Dispose(); }

        _token = verifica?["token"]?.GetValue<string>() ?? throw new ErroreVoltix(500, "risposta", "Risposta strana dal server Voltix.", "/v1/auth/verifica") { Passo = "registrazione" };
        _uuid = uuid;
        SalvaToken(uuid, _token);
        _log?.Info($"Collegato al server Voltix ({verifica?["metodo"]?.GetValue<string>() ?? "hasJoined"}).");
    }

    private async Task<string> SfidaAsync(string nome, CancellationToken ct)
    {
        var inizio = await ChiamaPassoAsync("sfida", HttpMethod.Post, "/v1/auth/inizia", new JsonObject { ["nome"] = nome }, ct);
        return inizio?["serverId"]?.GetValue<string>() ?? throw new ErroreVoltix(500, "risposta", "Risposta strana dal server Voltix.", "/v1/auth/inizia") { Passo = "sfida" };
    }

    private async Task<JsonNode?> ChiamaPassoAsync(string passo, HttpMethod metodo, string percorso, JsonNode corpo, CancellationToken ct)
    {
        try { return await ChiamaAsync(metodo, percorso, corpo, false, ct); }
        catch (ErroreVoltix e) { e.Passo ??= passo; throw; }
        catch (HttpRequestException e)
        {
            throw new ErroreVoltix((int?)e.StatusCode ?? 0, "rete", "Il server Voltix non risponde.", percorso, Sanificatore.Pulisci(e.Message)) { Passo = passo };
        }
    }

    public void Esci()
    {
        _token = null;
        _uuid = null;
    }

    public void Dimentica(string uuid)
    {
        try
        {
            var tutti = LeggiTokenSalvati();
            if (tutti.Remove(uuid.Replace("-", "").ToLowerInvariant()))
                Dpapi.ScriviFile(_fileToken, Encoding.UTF8.GetBytes(tutti.ToJsonString()));
        }
        catch { }
        if (_uuid == uuid) Esci();
    }

    // ---------- Token Voltix salvato cifrato (dura 30 giorni, noi lo teniamo 25) ----------

    private JsonObject LeggiTokenSalvati()
    {
        var dati = Dpapi.LeggiFile(_fileToken);
        if (dati == null) return new JsonObject();
        try { return JsonNode.Parse(dati) as JsonObject ?? new JsonObject(); } catch { return new JsonObject(); }
    }

    private bool CaricaTokenSalvato(string uuid)
    {
        var voce = LeggiTokenSalvati()[uuid];
        if (voce?["token"]?.GetValue<string>() is not { } t) return false;
        var data = voce["salvato"]?.GetValue<long>() ?? 0;
        if (DateTimeOffset.UtcNow.ToUnixTimeSeconds() - data > 25L * 24 * 3600) return false;
        _token = t;
        return true;
    }

    private void SalvaToken(string uuid, string token)
    {
        var tutti = LeggiTokenSalvati();
        tutti[uuid] = new JsonObject { ["token"] = token, ["salvato"] = DateTimeOffset.UtcNow.ToUnixTimeSeconds() };
        Dpapi.ScriviFile(_fileToken, Encoding.UTF8.GetBytes(tutti.ToJsonString()));
    }

    // ---------- Chiamate generiche ----------

    public Task<JsonNode?> GetAsync(string percorso, CancellationToken ct) => ChiamaAsync(HttpMethod.Get, percorso, null, true, ct);
    public Task<JsonNode?> PostAsync(string percorso, JsonNode corpo, CancellationToken ct) => ChiamaAsync(HttpMethod.Post, percorso, corpo, true, ct);
    public Task<JsonNode?> GetPubblicoAsync(string percorso, CancellationToken ct) => ChiamaAsync(HttpMethod.Get, percorso, null, false, ct);

    /// <summary>
    /// Chiamata alle funzioni Developer: al posto del token Voltix mandiamo l'ID token di Microsoft
    /// (intestazione X-Voltix-Id). Il server controlla firma, app, scadenza e solo dopo legge l'email.
    /// Il server non lo salva; il launcher non lo scrive mai nel log.
    /// </summary>
    public Task<JsonNode?> DeveloperAsync(HttpMethod metodo, string percorso, JsonNode? corpo, string idToken, CancellationToken ct) =>
        ChiamaAsync(metodo, percorso, corpo, false, ct, idToken);

    /// <summary>
    /// Chiamata con DUE prove insieme: il token Voltix (identità Minecraft verificata con le firme di Mojang)
    /// e l'ID token Microsoft (email del developer). Serve per collegare il developer al suo account Minecraft.
    /// </summary>
    public Task<JsonNode?> DeveloperConSessioneAsync(HttpMethod metodo, string percorso, JsonNode? corpo, string idToken, CancellationToken ct) =>
        ChiamaAsync(metodo, percorso, corpo, true, ct, idToken);

    private async Task<JsonNode?> ChiamaAsync(HttpMethod metodo, string percorso, JsonNode? corpo, bool protetta, CancellationToken ct, string? idToken = null)
    {
        if (Spento) throw new ErroreVoltix(403, "online_spente", "Le funzioni online di Voltix sono spente (Impostazioni).");
        if (protetta && _token == null) throw new ErroreVoltix(401, "non_collegato", "Non sei collegato a Voltix.", percorso);
        using var r = new HttpRequestMessage(metodo, Base + percorso);
        if (protetta) r.Headers.Authorization = new AuthenticationHeaderValue("Bearer", _token);
        if (idToken != null) r.Headers.TryAddWithoutValidation("X-Voltix-Id", idToken);
        if (corpo != null) r.Content = new StringContent(corpo.ToJsonString(), Encoding.UTF8, "application/json");
        using var risposta = await _http.SendAsync(r, ct);
        var testo = await risposta.Content.ReadAsStringAsync(ct);
        if (!risposta.IsSuccessStatusCode)
        {
            string codice = "errore", messaggio = "Il server Voltix ha dato un errore.";
            string? dettaglio = null;
            try
            {
                var j = JsonNode.Parse(testo);
                codice = j?["errore"]?.GetValue<string>() ?? codice;
                messaggio = j?["messaggio"]?.GetValue<string>() ?? messaggio;
                dettaglio = j?["dettaglio"]?.GetValue<string>();
            }
            catch (Exception ex) when (ex is JsonException or InvalidOperationException) { }
            if (risposta.StatusCode == HttpStatusCode.Unauthorized && protetta && _uuid != null)
            {
                // Token Voltix scaduto o non valido: lo dimentichiamo, al prossimo accesso ne chiediamo uno nuovo.
                Dimentica(_uuid);
            }
            throw new ErroreVoltix((int)risposta.StatusCode, codice, messaggio, percorso.Split('?')[0], dettaglio);
        }
        return string.IsNullOrWhiteSpace(testo) ? null : JsonNode.Parse(testo);
    }

    /// <summary>Notizie dal server Voltix (usate se quelle di Mojang non si caricano).</summary>
    public async Task<List<Notizia>> NotizieAsync(CancellationToken ct)
    {
        var j = await GetPubblicoAsync("/v1/notizie", ct);
        var lista = new List<Notizia>();
        foreach (var n in j?["notizie"]?.AsArray() ?? [])
        {
            if (n == null) continue;
            string data = "";
            try
            {
                var d = n["data"];
                data = d is JsonValue v && v.TryGetValue<long>(out var ms)
                    ? DateTimeOffset.FromUnixTimeMilliseconds(ms).ToString("yyyy-MM-dd")
                    : d?.ToString() ?? "";
            }
            catch { }
            lista.Add(new Notizia(n["titolo"]?.ToString() ?? "", data, n["testo"]?.ToString() ?? "",
                n["immagine"]?.ToString(), n["link"]?.ToString(), "Voltix"));
        }
        return lista.Take(3).ToList();
    }
}
