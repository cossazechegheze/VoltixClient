using System.Text.Json;
using System.Text.Json.Serialization;

namespace VoltixClient.Core;

/// <summary>
/// Una riga di versioni.json, per esempio:
/// {"id":"voltix-1.8.9","nome":"1.8.9 Voltix Edition","minecraft":"1.8.9","tipo":"voltix"}
/// </summary>
public sealed class VoceVersione
{
    [JsonPropertyName("id")] public string Id { get; set; } = "";
    [JsonPropertyName("nome")] public string Nome { get; set; } = "";
    [JsonPropertyName("minecraft")] public string Minecraft { get; set; } = "";

    /// <summary>"voltix" (con Legacy Fabric e le nostre mod) oppure "vanilla" (gioco normale).</summary>
    [JsonPropertyName("tipo")] public string Tipo { get; set; } = "vanilla";

    /// <summary>Facoltativo: versione di Legacy Fabric. Se manca usiamo quella fissata in Costanti.</summary>
    [JsonPropertyName("fabric")] public string? Fabric { get; set; }

    [JsonIgnore] public bool EVoltix => Tipo == "voltix";

    /// <summary>Versione del loader Fabric da usare.</summary>
    [JsonIgnore] public string LoaderFabric => string.IsNullOrWhiteSpace(Fabric) ? Costanti.VersioneLoaderFabric : Fabric!;

    /// <summary>
    /// Nome della versione dentro la cartella "versions".
    /// Vanilla: "1.8.9". Voltix: "fabric-loader-0.20.1-1.8.9" (è il nome scelto da Legacy Fabric).
    /// </summary>
    [JsonIgnore] public string IdMinecraft => EVoltix ? $"fabric-loader-{LoaderFabric}-{Minecraft}" : Minecraft;
}

/// <summary>Legge versioni.json (l'elenco delle versioni che il launcher sa avviare).</summary>
public static class CatalogoVersioni
{
    public static List<VoceVersione> Carica(string file)
    {
        try
        {
            var lista = JsonSerializer.Deserialize<List<VoceVersione>>(File.ReadAllText(file));
            if (lista is { Count: > 0 }) return lista;
        }
        catch
        {
            // Se il file manca o è rotto usiamo l'elenco di base qui sotto.
        }
        return
        [
            new() { Id = "voltix-1.8.9", Nome = "1.8.9 Voltix Edition", Minecraft = "1.8.9", Tipo = "voltix" },
            new() { Id = "vanilla-1.8.9", Nome = "1.8.9 Vanilla", Minecraft = "1.8.9", Tipo = "vanilla" },
        ];
    }
}
