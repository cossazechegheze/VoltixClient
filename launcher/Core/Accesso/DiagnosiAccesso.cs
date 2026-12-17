using System.Text;
using CmlLib.Core.Auth.Microsoft;
using Microsoft.Identity.Client;
using XboxAuthNet.OAuth;
using XboxAuthNet.XboxLive;

namespace VoltixClient.Core.Accesso;

/// <summary>Il risultato della diagnosi: un codice corto da leggere e i dettagli da copiare.</summary>
public sealed record Diagnosi(string Codice, string Dettagli);

/// <summary>
/// Quando l'accesso non riesce, prepara una "diagnosi" che aiuta a capire il perché:
/// per ogni errore della catena scrive tipo, messaggio, codice HTTP, codice Xbox (XErr),
/// codici Microsoft (MSAL/AADSTS) e l'inizio della risposta del server (max 500 caratteri).
///
/// TUTTO passa dal Sanificatore: niente token, niente codici di autorizzazione,
/// niente email, niente nomi utente. Si può scrivere nel log e copiare senza rischi.
/// </summary>
public static class DiagnosiAccesso
{
    public const int MassimoCorpo = 500;
    private const int MassimoMessaggio = 300;

    public static Diagnosi Crea(Exception ex, IEnumerable<string>? nomiDaNascondere = null)
    {
        var catena = ErroriAccesso.Appiattisci(ex).ToList();
        var sb = new StringBuilder();
        sb.AppendLine($"VoltixClient {Costanti.VersioneTesto} · Windows {Environment.OSVersion.Version}");
        sb.AppendLine($"Messaggio mostrato: {ErroriAccesso.Messaggio(ex)}");
        for (var i = 0; i < catena.Count; i++)
        {
            var e = catena[i];
            sb.AppendLine($"[{i}] {e.GetType().FullName}");
            sb.AppendLine($"    messaggio: {Taglia(e.Message, MassimoMessaggio)}");
            foreach (var (nome, valore) in Campi(e))
                if (!string.IsNullOrWhiteSpace(valore)) sb.AppendLine($"    {nome}: {valore}");
        }
        var nomi = nomiDaNascondere?.ToList();
        var dettagli = Sanificatore.Pulisci(sb.ToString().TrimEnd(), nomi);
        var codice = Sanificatore.Pulisci(CodiceCorto(catena), nomi);
        return new Diagnosi(codice, dettagli);
    }

    /// <summary>
    /// Codice corto: il tipo dell'errore più "interno" che conosciamo + il codice HTTP o XErr.
    /// Es. "XboxAuthException 8015dc05", "JEAuthException HTTP 403", "MsalServiceException access_denied AADSTS65004".
    /// </summary>
    public static string CodiceCorto(IReadOnlyList<Exception> catena)
    {
        // Preferiamo l'errore di una libreria di accesso (più utile del contenitore esterno).
        var scelto = catena.LastOrDefault(e => e is JEAuthException or XboxAuthException or MsalException or MicrosoftOAuthException or HttpRequestException)
                     ?? catena.Last();
        var parti = new List<string> { scelto.GetType().Name };
        switch (scelto)
        {
            case JEAuthException je:
                if (je.StatusCode != 0) parti.Add($"HTTP {je.StatusCode}");
                if (!string.IsNullOrWhiteSpace(je.ErrorType ?? je.Error)) parti.Add(Taglia(je.ErrorType ?? je.Error, 40)!);
                break;
            case XboxAuthException xe:
                var x = ErroriAccesso.NormalizzaCodiceXbox(xe.Error);
                if (x != "") parti.Add(x);
                if (xe.StatusCode != 0) parti.Add($"HTTP {xe.StatusCode}");
                break;
            case MsalServiceException ms:
                parti.Add(ms.ErrorCode);
                var aad = ErroriAccesso.CodiciAad(ms).FirstOrDefault();
                if (aad != null) parti.Add("AADSTS" + aad);
                if (ms.StatusCode != 0) parti.Add($"HTTP {ms.StatusCode}");
                break;
            case MsalException m:
                parti.Add(m.ErrorCode);
                break;
            case MicrosoftOAuthException mo:
                if (!string.IsNullOrWhiteSpace(mo.Error)) parti.Add(mo.Error);
                if (mo.StatusCode != 0) parti.Add($"HTTP {mo.StatusCode}");
                break;
            case HttpRequestException h when h.StatusCode != null:
                parti.Add($"HTTP {(int)h.StatusCode}");
                break;
        }
        return string.Join(" ", parti.Where(p => !string.IsNullOrWhiteSpace(p)));
    }

    /// <summary>I campi utili di ogni tipo di errore (solo quelli che conosciamo dal codice delle librerie).</summary>
    private static IEnumerable<(string, string?)> Campi(Exception e)
    {
        switch (e)
        {
            case JEAuthException je:
                yield return ("http", je.StatusCode == 0 ? null : je.StatusCode.ToString());
                yield return ("error", je.Error);
                yield return ("errorType", je.ErrorType);
                yield return ("errorMessage", Taglia(je.ErrorMessage, MassimoCorpo));
                yield return ("retryAfter", je.RetryAfter?.ToString());
                break;
            case XboxAuthException xe:
                yield return ("http", xe.StatusCode == 0 ? null : xe.StatusCode.ToString());
                yield return ("XErr", string.IsNullOrWhiteSpace(xe.Error) ? null : $"{xe.Error} ({ErroriAccesso.NormalizzaCodiceXbox(xe.Error)})");
                yield return ("errorMessage", Taglia(xe.ErrorMessage, MassimoCorpo));
                // "Redirect" può contenere un indirizzo di xbox.com da aprire: lo teniamo (senza parametri).
                yield return ("redirect", TogliParametri(xe.Redirect));
                break;
            case MsalServiceException ms:
                yield return ("msal", ms.ErrorCode);
                yield return ("http", ms.StatusCode == 0 ? null : ms.StatusCode.ToString());
                yield return ("AADSTS", string.Join(",", ErroriAccesso.CodiciAad(ms)));
                string? sub = null;
                try { sub = ms.SubErrorForLogging; } catch { }
                yield return ("suberror", sub);
                yield return ("correlationId", ms.CorrelationId);
                yield return ("risposta", Taglia(ms.ResponseBody, MassimoCorpo));
                break;
            case MsalException m:
                yield return ("msal", m.ErrorCode);
                break;
            case MicrosoftOAuthException mo:
                yield return ("http", mo.StatusCode == 0 ? null : mo.StatusCode.ToString());
                yield return ("error", mo.Error);
                yield return ("descrizione", Taglia(mo.ErrorDescription, MassimoCorpo));
                yield return ("codici", mo.ErrorCodes == null ? null : string.Join(",", mo.ErrorCodes));
                break;
            case HttpRequestException h:
                yield return ("http", h.StatusCode == null ? null : ((int)h.StatusCode).ToString());
                yield return ("rete", h.HttpRequestError.ToString());
                break;
        }
    }

    private static string? TogliParametri(string? url)
    {
        if (string.IsNullOrWhiteSpace(url)) return null;
        var q = url.IndexOfAny(['?', '#']);
        return q >= 0 ? url[..q] : url;
    }

    public static string? Taglia(string? testo, int massimo)
    {
        if (string.IsNullOrEmpty(testo)) return testo;
        var t = testo.Replace("\r", " ").Replace("\n", " ");
        return t.Length <= massimo ? t : t[..massimo] + "…";
    }
}
