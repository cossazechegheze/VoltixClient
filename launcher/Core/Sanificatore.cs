using System.Text.RegularExpressions;

namespace VoltixClient.Core;

/// <summary>
/// "Pulisce" un testo togliendo le cose private: token, email, nome utente di Windows,
/// nomi dei giocatori. Lo usiamo per i log e per il file "Segnala un problema".
/// </summary>
public static partial class Sanificatore
{
    // Un JWT (i token di Microsoft/Minecraft) inizia sempre con "eyJ" e ha 3 pezzi separati da punti.
    [GeneratedRegex(@"eyJ[\w-]+\.[\w-]+\.[\w-]*")]
    private static partial Regex Jwt();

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
