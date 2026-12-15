using CmlLib.Core.Auth.Microsoft;
using Microsoft.Identity.Client;
using XboxAuthNet.XboxLive;

namespace VoltixClient.Core.Accesso;

/// <summary>
/// Trasforma gli errori "tecnici" dell'accesso Microsoft/Xbox/Minecraft
/// in frasi in italiano che tutti capiscono.
/// </summary>
public static class ErroriAccesso
{
    public const string AttesaMojang = Costanti.MessaggioAttesaMojang;
    public const string Famiglia = "Questo account è di un minore: un adulto deve aggiungerlo a una famiglia Microsoft (account.microsoft.com/family), poi riprova.";
    public const string SenzaXbox = "Questo account non ha ancora un profilo Xbox: crealo gratis su xbox.com, poi riprova.";
    public const string PaeseNonSupportato = "Xbox Live non è disponibile nel paese di questo account.";
    public const string SenzaMinecraft = "Questo account non possiede Minecraft Java Edition.";
    public const string Annullato = "Accesso annullato.";
    public const string SenzaInternet = "Non riesco a collegarmi a Internet. Controlla la connessione e riprova.";
    public const string Generico = "Accesso non riuscito. Riprova tra poco.";
    public const string Scaduto = "La sessione è scaduta: entra di nuovo con il tuo account Microsoft.";

    /// <summary>Restituisce il messaggio in italiano per un errore di accesso.</summary>
    public static string Messaggio(Exception ex)
    {
        foreach (var e in Appiattisci(ex))
        {
            var m = MessaggioSingolo(e);
            if (m != null) return m;
        }
        return Generico;
    }

    private static string? MessaggioSingolo(Exception e)
    {
        switch (e)
        {
            case JEAuthException je when je.StatusCode == 403:
                // Mojang risponde 403 a login_with_xbox finché non approva la nostra app.
                return AttesaMojang;
            case JEAuthException je when je.StatusCode == 404:
                return SenzaMinecraft;
            case JEAuthException je when je.StatusCode == 401:
                return Scaduto;
            case XboxAuthException xe:
                var codice = NormalizzaCodiceXbox(xe.Error);
                return codice switch
                {
                    "8015dc0e" => Famiglia,
                    "8015dc09" => SenzaXbox,
                    "8015dc0b" => PaeseNonSupportato,
                    "8015dc0c" or "8015dc0d" => Famiglia, // verifica dell'età / adulto richiesto
                    _ => null,
                };
            case MsalClientException mc when mc.ErrorCode is "authentication_canceled" or MsalError.AuthenticationCanceledError:
                return Annullato;
            case MsalServiceException ms when ms.ErrorCode is "access_denied":
                return Annullato;
            case OperationCanceledException:
                return Annullato; // anche il tempo scaduto (5 minuti) arriva qui
            case HttpRequestException:
                return SenzaInternet;
        }
        return null;
    }

    /// <summary>L'errore Xbox può arrivare come "8015dc0e", "0x8015DC0E" o "2148916238".</summary>
    public static string NormalizzaCodiceXbox(string? errore)
    {
        if (string.IsNullOrWhiteSpace(errore)) return "";
        var t = errore.Trim().ToLowerInvariant();
        if (t.StartsWith("0x")) t = t[2..];
        if (long.TryParse(t, out var numero) && numero > 0xFFFF)
            return ((uint)numero).ToString("x8");
        return t;
    }

    /// <summary>Elenca l'errore e tutti quelli "dentro" (InnerException, AggregateException).</summary>
    private static IEnumerable<Exception> Appiattisci(Exception ex)
    {
        var coda = new Queue<Exception>();
        coda.Enqueue(ex);
        var visti = 0;
        while (coda.Count > 0 && visti++ < 50)
        {
            var e = coda.Dequeue();
            yield return e;
            if (e is AggregateException ag)
                foreach (var i in ag.InnerExceptions) coda.Enqueue(i);
            else if (e.InnerException != null)
                coda.Enqueue(e.InnerException);
        }
    }
}
