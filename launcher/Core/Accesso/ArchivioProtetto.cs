using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using XboxAuthNet.Game.Accounts.JsonStorage;

namespace VoltixClient.Core.Accesso;

/// <summary>
/// Salva dei dati su file CIFRATI con DPAPI di Windows: solo questo utente Windows,
/// su questo PC, può rileggerli. Se qualcuno copia il file su un altro PC non serve a niente.
/// </summary>
public static class Dpapi
{
    // Un "sale" fisso: rende i nostri file diversi da quelli di altri programmi.
    private static readonly byte[] Entropia = Encoding.UTF8.GetBytes("VoltixClient-Launcher-v2");

    public static void ScriviFile(string file, byte[] dati)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(file)!);
        var cifrati = ProtectedData.Protect(dati, Entropia, DataProtectionScope.CurrentUser);
        var temp = file + ".tmp";
        File.WriteAllBytes(temp, cifrati);
        File.Move(temp, file, true);
    }

    /// <summary>Legge e decifra. Restituisce null se il file non c'è o non si può decifrare.</summary>
    public static byte[]? LeggiFile(string file)
    {
        try
        {
            if (!File.Exists(file)) return null;
            return ProtectedData.Unprotect(File.ReadAllBytes(file), Entropia, DataProtectionScope.CurrentUser);
        }
        catch (CryptographicException)
        {
            return null; // file di un altro utente/PC o rovinato
        }
    }
}

/// <summary>
/// Archivio degli account (account.dat) per la libreria CmlLib/XboxAuthNet, cifrato con DPAPI.
/// (Fa lo stesso lavoro di ProtectedJsonFileStorage del pacchetto XboxAuthNet.Game.WindowsSecurity,
/// che però su questo PC viene bloccato da Smart App Control perché la sua DLL non è firmata.)
/// </summary>
public sealed class ArchivioProtetto(string file) : IJsonStorage
{
    public JsonNode? ReadAsJsonNode()
    {
        var dati = Dpapi.LeggiFile(file);
        if (dati == null) return new JsonObject();
        try { return JsonNode.Parse(dati) ?? new JsonObject(); }
        catch (JsonException) { return new JsonObject(); }
    }

    public void Write(JsonNode node, JsonSerializerOptions? serializerOptions)
    {
        var testo = node.ToJsonString(serializerOptions);
        Dpapi.ScriviFile(file, Encoding.UTF8.GetBytes(testo));
    }
}
