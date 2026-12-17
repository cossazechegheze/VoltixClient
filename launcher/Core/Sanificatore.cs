using System.Text.RegularExpressions;

namespace VoltixClient.Core;

/// <summary>
/// "Pulisce" un testo togliendo le cose private: token, email, nome utente di Windows,
/// nomi dei giocatori. Lo usiamo per i log e per il file "Segnala un problema".
/// </summary>
public static partial class Sanificatore
{
    // Un JWT (i token di Microsoft/Minecraft) inizia sempre con "eyJ" e ha 3 pezzi separati da punti.
    // (anche i token "JWE" di Xbox, che hanno 5 pezzi)
    [GeneratedRegex(@"eyJ[\w-]+(?:\.[\w-]*){1,4}")]
    private static partial Regex Jwt();

    // Parametri segreti negli indirizzi: ?code=..., #id_token=..., &refresh_token=...
    [GeneratedRegex(@"\b(code|access_token|refresh_token|id_token|client_info|session_state|state|login_hint)=[^&\s""'#]+", RegexOptions.IgnoreCase)]
    private static partial Regex ParametroSegreto();

    // Campi segreti o personali in un JSON: "refresh_token": "...", "gtg": "...", "name": "..."
    [GeneratedRegex(@"""(access_token|refresh_token|id_token|code|client_info|token|idtoken|refreshtoken|uhs|xid|gtg|gamertag|name|username|preferred_username|login_hint|loginhint|displayname|email)""\s*:\s*""[^""]*""", RegexOptions.IgnoreCase)]
    private static partial Regex CampoJsonSegreto();

    // Intestazione Xbox: "XBL3.0 x=<userhash>;<token>"
    [GeneratedRegex(@"XBL3\.0\s+x=[^\s""']+", RegexOptions.IgnoreCase)]
    private static partial Regex TokenXbox();

    // Codici e token "opachi" dei Microsoft account (es. "M.C507_BAY.2.U.abc…")
    [GeneratedRegex(@"\bM\.[A-Z0-9]{1,6}_[\w!*$.\-]{8,}")]
    private static partial Regex CodiceMicrosoft();

    // Qualsiasi stringa lunghissima senza spazi (quasi sicuramente un token)
    [GeneratedRegex(@"[A-Za-z0-9_\-+/=]{80,}")]
    private static partial Regex StringaLunga();

    [GeneratedRegex(@"--accessToken\s+\S+", RegexOptions.IgnoreCase)]
    private static partial Regex ArgomentoToken();

    [GeneratedRegex(@"token:\S+", RegexOptions.IgnoreCase)]
    private static partial Regex TokenDuePunti();

    [GeneratedRegex(@"accessToken[""']?\s*[:=]\s*\S+", RegexOptions.IgnoreCase)]
    private static partial Regex AccessTokenValore();

    [GeneratedRegex(@"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}")]
    private static partial Regex Email();

    [GeneratedRegex(@"Bearer\s+[\w\-\.~+/]+=*", RegexOptions.IgnoreCase)]
    private static partial Regex Bearer();

    /// <summary>
    /// Restituisce una copia del testo senza dati privati.
    /// </summary>
    /// <param name="testo">Il testo da pulire.</param>
    /// <param name="nomiGiocatori">Nomi Minecraft/gamertag da nascondere (diventano &lt;giocatore&gt;).</param>
    public static string Pulisci(string? testo, IEnumerable<string>? nomiGiocatori = null)
    {
        if (string.IsNullOrEmpty(testo)) return testo ?? "";
        var t = testo;

        // 1) token e segreti
        t = Jwt().Replace(t, "<token>");
        t = TokenXbox().Replace(t, "XBL3.0 x=<token>");
        t = ParametroSegreto().Replace(t, m => m.Groups[1].Value + "=<nascosto>");
        t = CampoJsonSegreto().Replace(t, m => "\"" + m.Groups[1].Value + "\":\"<nascosto>\"");
        t = CodiceMicrosoft().Replace(t, "<codice>");
        t = StringaLunga().Replace(t, "<token>");
        t = ArgomentoToken().Replace(t, "--accessToken <token>");
        t = AccessTokenValore().Replace(t, "accessToken=<token>");
        t = TokenDuePunti().Replace(t, "token:<token>");
        t = Bearer().Replace(t, "Bearer <token>");
        t = Email().Replace(t, "<email>");

        // 2) cartella utente e nome utente di Windows
        var profilo = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
        if (!string.IsNullOrEmpty(profilo))
        {
            t = t.Replace(profilo, "<utente>", StringComparison.OrdinalIgnoreCase);
            t = t.Replace(profilo.Replace('\\', '/'), "<utente>", StringComparison.OrdinalIgnoreCase);
            t = t.Replace(profilo.Replace("\\", "\\\\"), "<utente>", StringComparison.OrdinalIgnoreCase);
        }
        var nomeUtente = Environment.UserName;
        if (!string.IsNullOrEmpty(nomeUtente) && nomeUtente.Length >= 3)
            t = Regex.Replace(t, @"(?<![\w])" + Regex.Escape(nomeUtente) + @"(?![\w])", "<utente>", RegexOptions.IgnoreCase);

        // 3) nomi dei giocatori
        if (nomiGiocatori != null)
        {
            foreach (var nome in nomiGiocatori.Where(n => !string.IsNullOrWhiteSpace(n) && n.Length >= 3).Distinct())
                t = Regex.Replace(t, @"(?<![\w])" + Regex.Escape(nome) + @"(?![\w])", "<giocatore>", RegexOptions.IgnoreCase);
        }
        return t;
    }
}
