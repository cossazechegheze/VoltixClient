using CmlLib.Core.Auth.Microsoft;
using Microsoft.Identity.Client;
using XboxAuthNet.OAuth;
using XboxAuthNet.XboxLive;

namespace VoltixClient.Core.Accesso;

/// <summary>
/// Trasforma gli errori "tecnici" dell'accesso Microsoft/Xbox/Minecraft
/// in frasi in italiano che tutti capiscono.
///
/// Da dove arrivano gli errori (controllato nel codice sorgente delle librerie usate):
/// - MSAL 4.93 (login Microsoft): MsalServiceException (ErrorCode come "access_denied",
///   "invalid_client"; i codici AADSTS nel messaggio e in ErrorCodesForLogging) e MsalClientException.
/// - XboxAuthNet 3.1.0 (Xbox Live): XboxAuthException; "Error" è il codice XErr in esadecimale
///   (es. "8015dc0e"), preso dal corpo JSON o dall'intestazione X-Err.
/// - CmlLib.Core.Auth.Microsoft 3.5.2 (Minecraft): JEAuthException con StatusCode HTTP.
///   Per login_with_xbox Mojang risponde 403 "Invalid app registration" se l'app non è approvata:
///   il corpo non ha il campo "error", quindi CmlLib crea JEAuthException("403: Forbidden", 403).
/// </summary>
public static class ErroriAccesso
{
    public const string AttesaMojang = Costanti.MessaggioAttesaMojang;
    public const string Famiglia = "Questo account è di un minore: un adulto deve aggiungerlo a una famiglia Microsoft (account.microsoft.com/family), poi riprova.";
    public const string GenitoreApprova = "Microsoft Family: un genitore deve approvare l'app VoltixClient per questo account (account.microsoft.com/family, \"Richieste\"), poi riprova.";
    public const string LimitiFamiglia = "Microsoft Family: le impostazioni della famiglia non permettono di giocare adesso (limiti di tempo o di contenuti). Chiedi a un genitore.";
    public const string VerificaEta = "Questo account deve completare la verifica dell'età su xbox.com, poi riprova.";
    public const string SenzaXbox = "Questo account non ha ancora un profilo Xbox: crealo gratis su xbox.com, poi riprova.";
    public const string TerminiXbox = "Devi accettare i termini di Xbox: entra una volta su xbox.com con questo account, poi riprova.";
    public const string Bannato = "Questo account è sospeso da Xbox Live.";
    public const string PaeseNonSupportato = "Xbox Live non è disponibile nel paese di questo account.";
    public const string SenzaMinecraft = "Questo account non possiede Minecraft Java Edition.";
    public const string ConsensoNegato = "Non hai dato il permesso a VoltixClient. Riprova e premi \"Accetta\" nella pagina di Microsoft.";
    public const string AppNonConfigurata = "L'app VoltixClient non è configurata bene su Microsoft (errore della nostra app, non tuo). Manda il codice errore con \"Copia dettagli\".";
    public const string TroppeRichieste = "Troppi tentativi di accesso: aspetta qualche minuto e riprova.";
    public const string ServizioGiu = "I server di Microsoft o Minecraft non rispondono bene adesso. Riprova tra poco.";
    public const string BrowserNonAperto = "Non riesco ad aprire il browser per l'accesso Microsoft. Controlla di avere un browser predefinito e riprova.";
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
            // ---------- Minecraft (api.minecraftservices.com) ----------
            case JEAuthException je:
                return MessaggioMinecraft(je);

            // ---------- Xbox Live (user.auth e XSTS) ----------
            case XboxAuthException xe:
                var codice = NormalizzaCodiceXbox(xe.Error);
                var daCodice = codice switch
                {
                    "8015dc0e" => Famiglia,           // minore non in una famiglia Microsoft
                    "8015dc05" => LimitiFamiglia,     // accesso limitato dai genitori
                    "8015dc0d" => LimitiFamiglia,     // "coprifuoco" (limiti di orario)
                    "8015dc0c" => VerificaEta,        // verifica dell'età richiesta
                    "8015dc09" => SenzaXbox,          // profilo Xbox da creare
                    "8015dc0a" => TerminiXbox,        // termini d'uso non accettati
                    "8015dc0b" => PaeseNonSupportato,
                    "8015dc03" or "8015dc04" => Bannato,
                    _ => null,
                };
                if (daCodice != null) return daCodice;
                return xe.StatusCode switch
                {
                    429 => TroppeRichieste,
                    >= 500 => ServizioGiu,
                    _ => null,
                };

            // ---------- Microsoft (MSAL) ----------
            case MsalServiceException ms:
                return MessaggioMsal(ms.ErrorCode, CodiciAad(ms), ms.StatusCode, ms.Message);
            case MsalClientException mc:
                return mc.ErrorCode switch
                {
                    MsalError.AuthenticationCanceledError => Annullato,
                    "authentication_ui_failed" or "system_browser_navigation_failed" or "platform_not_supported" => BrowserNonAperto,
                    MsalError.LoopbackRedirectUri or MsalError.LoopbackResponseUriMismatch or MsalError.RedirectUriValidationFailed => AppNonConfigurata,
                    _ => null,
                };
            case MicrosoftOAuthException mo:
                return MessaggioMsal(mo.Error, [], mo.StatusCode, mo.ErrorDescription ?? mo.Message);

            case OperationCanceledException:
                return Annullato; // anche il tempo scaduto (5 minuti) arriva qui
            case HttpRequestException h when h.StatusCode == null:
                return SenzaInternet; // niente risposta: rete assente
        }
        return null;
    }

    private static string? MessaggioMinecraft(JEAuthException je)
    {
        var tipo = (je.ErrorType ?? je.Error ?? "").ToUpperInvariant();
        var testo = (je.ErrorMessage ?? je.Message ?? "").ToLowerInvariant();
        // L'app non approvata: 403 su login_with_xbox (corpo "Invalid app registration").
        if (testo.Contains("invalid app registration") || testo.Contains("appreginfo")) return AttesaMojang;
        // Account senza Minecraft: 404 sul profilo, oppure "NOT_FOUND" nel corpo anche con altri codici.
        if (tipo == "NOT_FOUND" || testo.Contains("doesn't own the game") || testo.Contains("does not own")) return SenzaMinecraft;
        return je.StatusCode switch
        {
            403 => AttesaMojang,
            404 => SenzaMinecraft,
            401 => Scaduto,
            429 => TroppeRichieste,
            >= 500 and < 600 => ServizioGiu,
            _ => null,
        };
    }

    /// <summary>Errori del login Microsoft (OAuth). I codici AADSTS sono quelli della documentazione Microsoft.</summary>
    internal static string? MessaggioMsal(string? errore, IReadOnlyCollection<string> aad, int statoHttp, string? descrizione = null)
    {
        var tutto = (errore ?? "") + " " + (descrizione ?? "");
        bool Ha(params string[] codici) => codici.Any(c => aad.Contains(c));
        // Consenso dei genitori (account di minori in Microsoft Family). Microsoft non documenta un codice
        // apposta per gli account personali: riconosciamo AADSTS54000 (minore bloccato) e le parole
        // "parent"/"genitore" nel messaggio di Microsoft.
        if (Ha("54000") || tutto.Contains("parent", StringComparison.OrdinalIgnoreCase)
            || tutto.Contains("genitor", StringComparison.OrdinalIgnoreCase)) return GenitoreApprova;
        // L'utente ha detto "No" alla pagina dei permessi (65004), o il permesso manca (65001).
        if (Ha("65004", "65001")) return ConsensoNegato;
        // Problemi della NOSTRA registrazione su Microsoft Entra (reference-error-codes di Microsoft):
        // 50011 indirizzo di ritorno sbagliato, 700016 app non trovata, 7000218 "client pubblico" spento,
        // 50020/9002332/500208/650059/90130 app non abilitata per gli account personali.
        if (Ha("50011", "700016", "7000218", "50020", "9002332", "500208", "650059", "90130"))
            return AppNonConfigurata;
        switch (errore)
        {
            case MsalError.AccessDenied: return ConsensoNegato;
            case MsalError.AuthenticationCanceledError: return Annullato;
            case MsalError.InvalidClient or MsalError.UnauthorizedClient: return AppNonConfigurata;
            case "consent_required": return ConsensoNegato;
            case "temporarily_unavailable" or "server_error": return ServizioGiu;
        }
        return statoHttp switch
        {
            429 => TroppeRichieste,
            >= 500 and < 600 => ServizioGiu,
            _ => null,
        };
    }

    /// <summary>I numeri AADSTS presenti nell'errore MSAL (es. "65004").</summary>
    internal static List<string> CodiciAad(MsalServiceException ms)
    {
        var codici = new List<string>();
        try
        {
            foreach (var c in ms.ErrorCodesForLogging ?? []) codici.Add(c.Replace("AADSTS", "", StringComparison.OrdinalIgnoreCase).Trim());
        }
        catch { /* proprietà non disponibile: usiamo il testo */ }
        foreach (System.Text.RegularExpressions.Match m in System.Text.RegularExpressions.Regex.Matches(ms.Message + " " + ms.ResponseBody, @"AADSTS(\d{4,8})"))
            codici.Add(m.Groups[1].Value);
        return codici.Distinct().ToList();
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
    public static IEnumerable<Exception> Appiattisci(Exception ex)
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
