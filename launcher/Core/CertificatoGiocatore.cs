using System.Globalization;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;

namespace VoltixClient.Core;

/// <summary>
/// Il certificato del giocatore dato da Mojang (POST api.minecraftservices.com/player/certificates).
/// - ChiavePubblicaDer: la chiave pubblica (DER X.509), da mandare a Voltix.
/// - FirmaMojang: "publicKeySignatureV2", la firma di Mojang su UUID + scadenza + chiave pubblica.
/// - ScadenzaMs: la scadenza in millisecondi (come la usa Minecraft per la firma).
/// La chiave privata NON esce mai da questo oggetto: si usa solo con <see cref="FirmaSfida"/>.
/// </summary>
public sealed class CertificatoGiocatore : IDisposable
{
    private readonly RSA _privata;

    private CertificatoGiocatore(RSA privata, byte[] pubblica, string firmaMojang, long scadenzaMs)
    {
        _privata = privata;
        ChiavePubblicaDer = pubblica;
        FirmaMojang = firmaMojang;
        ScadenzaMs = scadenzaMs;
    }

    public byte[] ChiavePubblicaDer { get; }
    public string FirmaMojang { get; }
    public long ScadenzaMs { get; }

    /// <summary>Il testo che firmiamo per Voltix (uguale a testoSfida nel server, firmeMojang.ts).</summary>
    public static string TestoSfida(string serverId, string uuid) => $"voltix-accesso:{serverId}:{uuid}";

    /// <summary>Firma la sfida di Voltix con la chiave privata (SHA256withRSA, come la chat).</summary>
    public string FirmaSfida(string serverId, string uuid) =>
        Convert.ToBase64String(_privata.SignData(Encoding.UTF8.GetBytes(TestoSfida(serverId, uuid)), HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1));

    /// <summary>
    /// Legge la risposta di Mojang. Le chiavi sono in formato PEM; Mojang scrive "RSA PRIVATE KEY"
    /// ma dentro c'è un PKCS#8 (e "RSA PUBLIC KEY" con dentro un X.509): proviamo tutti e due i formati.
    /// </summary>
    public static CertificatoGiocatore Leggi(JsonNode? j)
    {
        var privataPem = j?["keyPair"]?["privateKey"]?.GetValue<string>() ?? throw new InvalidDataException("Certificato senza chiave privata.");
        var pubblicaPem = j?["keyPair"]?["publicKey"]?.GetValue<string>() ?? throw new InvalidDataException("Certificato senza chiave pubblica.");
        var firma = j?["publicKeySignatureV2"]?.GetValue<string>() ?? throw new InvalidDataException("Certificato senza firma di Mojang.");
        var scadenza = j?["expiresAt"]?.GetValue<string>() ?? throw new InvalidDataException("Certificato senza scadenza.");

        var rsa = RSA.Create();
        var privataDer = DaPem(privataPem);
        try { rsa.ImportPkcs8PrivateKey(privataDer, out _); }
        catch (CryptographicException) { rsa.ImportRSAPrivateKey(privataDer, out _); }

        var pubblicaDer = DaPem(pubblicaPem);
        // Controllo: la chiave pubblica deve essere quella della chiave privata.
        using (var controllo = RSA.Create())
        {
            controllo.ImportSubjectPublicKeyInfo(pubblicaDer, out _);
            if (!controllo.ExportParameters(false).Modulus!.AsSpan().SequenceEqual(rsa.ExportParameters(false).Modulus))
                throw new InvalidDataException("Le chiavi del certificato non corrispondono.");
        }
        var quando = DateTimeOffset.Parse(scadenza, CultureInfo.InvariantCulture, DateTimeStyles.AssumeUniversal | DateTimeStyles.AdjustToUniversal);
        // Come Java Instant.toEpochMilli(): si tolgono le frazioni sotto il millisecondo.
        return new CertificatoGiocatore(rsa, pubblicaDer, firma, quando.ToUnixTimeMilliseconds());
    }

    private static byte[] DaPem(string pem)
    {
        var righe = pem.Replace("\r", "").Split('\n').Where(r => !r.StartsWith("-----") && r.Length > 0);
        return Convert.FromBase64String(string.Concat(righe));
    }

    public void Dispose() => _privata.Dispose();
}
