using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.Json.Serialization;

namespace VoltixClient.Core;

/// <summary>Una mod descritta in moduli.json.</summary>
public sealed class Modulo
{
    [JsonPropertyName("id")] public string Id { get; set; } = "";
    [JsonPropertyName("nome")] public string Nome { get; set; } = "";
    [JsonPropertyName("categoria")] public string Categoria { get; set; } = "";
    [JsonPropertyName("attivo")] public bool Attivo { get; set; }
    [JsonPropertyName("descrizione")] public string Descrizione { get; set; } = "";
}

/// <summary>
/// Gestisce le mod accese/spente.
/// - moduli.json (dentro l'app) dice quali mod esistono e se sono accese di base.
/// - config\voltixclient.json (nella cartella di gioco Voltix) è il file che legge la mod nel gioco.
/// Quando cambiamo un interruttore tocchiamo SOLO "moduli.&lt;id&gt;.attivo":
/// tutte le altre impostazioni della mod (colori, posizioni...) restano come sono.
/// </summary>
public sealed class ConfigModuli
{
    private readonly string _fileModuli;
    private readonly string _fileConfig;

    public ConfigModuli(string fileModuli, string cartellaIstanzaVoltix)
    {
        _fileModuli = fileModuli;
        _fileConfig = Path.Combine(cartellaIstanzaVoltix, "config", "voltixclient.json");
    }

    public string FileConfig => _fileConfig;

    /// <summary>Legge l'elenco delle mod da moduli.json.</summary>
    public List<Modulo> LeggiModuli()
    {
        try
        {
            var radice = JsonNode.Parse(File.ReadAllText(_fileModuli));
            var arr = radice?["moduli"]?.Deserialize<List<Modulo>>();
            return arr ?? [];
        }
        catch { return []; }
    }

    /// <summary>
    /// Elenco delle mod con lo stato ATTUALE: se il file di config esiste usiamo quello,
    /// altrimenti i valori di base di moduli.json.
    /// </summary>
    public List<Modulo> StatoAttuale()
    {
        var moduli = LeggiModuli();
        var config = LeggiConfig();
        var sezione = config["moduli"] as JsonObject;
        foreach (var m in moduli)
        {
            if (sezione?[m.Id] is JsonObject o && o["attivo"] is JsonValue v && v.TryGetValue<bool>(out var attivo))
                m.Attivo = attivo;
        }
        return moduli;
    }

    /// <summary>Accende o spegne una mod e salva il file.</summary>
    public void Imposta(string id, bool attivo)
    {
        if (!LeggiModuli().Any(m => m.Id == id))
            throw new ArgumentException($"Mod sconosciuta: {id}");
        var config = LeggiConfig();
        var sezione = OttieniOggetto(config, "moduli");
        var modulo = OttieniOggetto(sezione, id);
        modulo["attivo"] = attivo;
        Scrivi(config);
    }

    /// <summary>
    /// Prima di avviare il gioco: si assicura che il file esista e che ogni mod abbia "attivo".
    /// Le mod già presenti nel file non vengono cambiate.
    /// </summary>
    public void Assicura(bool? funzioniOnline = null)
    {
        var config = LeggiConfig();
        var sezione = OttieniOggetto(config, "moduli");
        var cambiato = !File.Exists(_fileConfig);
        // La scelta "Funzioni online" del launcher vale anche nel gioco (opzioni.generale.funzioni_online).
        if (funzioniOnline is bool online)
        {
            var generale = OttieniOggetto(OttieniOggetto(config, "opzioni"), "generale");
            if (generale["funzioni_online"] is not JsonValue v || !v.TryGetValue<bool>(out var attuale) || attuale != online)
            {
                generale["funzioni_online"] = online;
                cambiato = true;
            }
        }
        foreach (var m in LeggiModuli())
        {
            var modulo = OttieniOggetto(sezione, m.Id);
            if (modulo["attivo"] is null)
            {
                modulo["attivo"] = m.Attivo;
                cambiato = true;
            }
        }
        if (cambiato) Scrivi(config);
    }

    private JsonObject LeggiConfig()
    {
        try
        {
            if (File.Exists(_fileConfig) && JsonNode.Parse(File.ReadAllText(_fileConfig)) is JsonObject o)
                return o;
        }
        catch
        {
            // File rovinato: per non perderlo ne facciamo una copia e ripartiamo.
            try { File.Copy(_fileConfig, _fileConfig + ".rotto", true); } catch { }
        }
        return new JsonObject { ["versione"] = 1, ["moduli"] = new JsonObject() };
    }

    private static JsonObject OttieniOggetto(JsonObject padre, string chiave)
    {
        if (padre[chiave] is JsonObject esistente) return esistente;
        var nuovo = new JsonObject();
        padre[chiave] = nuovo;
        return nuovo;
    }

    private void Scrivi(JsonObject config)
    {
        config["versione"] ??= 1;
        Directory.CreateDirectory(Path.GetDirectoryName(_fileConfig)!);
        var temp = _fileConfig + ".tmp";
        File.WriteAllText(temp, config.ToJsonString(new JsonSerializerOptions { WriteIndented = true }));
        File.Move(temp, _fileConfig, true);
    }
}
