using System.Text;
using System.Text.Json.Nodes;
using CmlLib.Core.Auth.Microsoft;
using CmlLib.Core.Auth.Microsoft.Sessions;
using VoltixClient.Core.Accesso;
using XboxAuthNet.Game;
using XboxAuthNet.Game.Msal.OAuth;
using XboxAuthNet.Game.OAuth;
using XboxAuthNet.Game.XboxAuth;
using XboxAuthNet.XboxLive.Responses;

namespace VoltixClient.Core;

/// <summary>
/// "Autoverifica": il launcher PUBBLICATO controlla da solo le cose che nei test normali potrebbero
/// funzionare per caso (come l'errore JEToken della 2.0.1). Si avvia con:
///     VoltixClient.exe --autoverifica [file-rapporto.txt]
/// Usa SOLO cartelle temporanee e dati finti (nessun account vero, nessun file dell'utente),
/// non apre finestre e non va su Internet. Esce con codice 0 se tutto va bene, 1 se no.
/// GitHub Actions la esegue sul launcher pubblicato prima di creare la release.
/// </summary>
public static class Autoverifica
{
    public static int Esegui(string? fileRapporto)
    {
        var rapporto = new StringBuilder();
        rapporto.AppendLine($"Autoverifica VoltixClient {Costanti.VersioneTesto} · {Environment.OSVersion.VersionString}");
        var cartella = Path.Combine(Path.GetTempPath(), "voltix-autoverifica-" + Guid.NewGuid().ToString("N"));
        var falliti = 0;

        void Prova(string nome, Action azione)
        {
            try { azione(); rapporto.AppendLine($"OK   {nome}"); }
            catch (Exception ex)
            {
                falliti++;
                // Anche il rapporto passa dal Sanificatore (qui ci sono solo dati finti, ma per abitudine).
                rapporto.AppendLine($"ERRORE {nome}: {ex.GetType().FullName}: {Sanificatore.Pulisci(ex.Message)}");
                rapporto.AppendLine(Sanificatore.Pulisci(ex.StackTrace));
            }
        }

        try
        {
            var percorsi = new Percorsi(Path.Combine(cartella, "dati"), Path.Combine(cartella, "launcher"));
            percorsi.CreaCartelle();

            Prova("sessione completa: salvataggio e rilettura account (JEToken, profilo, token Xbox, MSAL)", () => ProvaSessione(percorsi));
            Prova("cache MSAL cifrata (msal.dat)", () => ProvaMsal(percorsi));
            Prova("impostazioni.json", () => ProvaImpostazioni(percorsi));
            Prova("versioni.json e moduli.json accanto al programma", () => ProvaFileProgramma(percorsi));
            Prova("lettura release GitHub e impronte SHA-256", ProvaAggiornamenti);
            Prova("diagnosi errori di accesso senza dati privati", ProvaDiagnosi);
        }
        catch (Exception ex)
        {
            falliti++;
            rapporto.AppendLine($"ERRORE preparazione: {ex.GetType().FullName}: {ex.Message}");
        }
        finally
        {
            try { Directory.Delete(cartella, true); } catch { }
        }

        rapporto.AppendLine(falliti == 0 ? "RISULTATO: tutto ok" : $"RISULTATO: {falliti} controlli falliti");
        if (!string.IsNullOrWhiteSpace(fileRapporto))
        {
            try { File.WriteAllText(fileRapporto, rapporto.ToString()); } catch { }
        }
        return falliti == 0 ? 0 : 1;
    }

    private static void Verifica(bool condizione, string cosa)
    {
        if (!condizione) throw new InvalidOperationException("controllo non superato: " + cosa);
    }

    /// <summary>Lo stesso percorso dell'accesso vero: GestoreAccount → elenco account → archivio cifrato.</summary>
    private static void ProvaSessione(Percorsi percorsi)
    {
        using var http = new HttpClient();
        var gestore = new GestoreAccount(percorsi, http);
        gestore.Inizializza();
        var elenco = gestore.ArchivioAccount;
        _ = elenco.GetAccounts();
        var account = elenco.NewAccount();
        var s = account.SessionStorage;

        // Tutto quello che CmlLib/XboxAuthNet salvano dopo un accesso riuscito (con valori finti).
        MicrosoftOAuthLoginHintSource.Default.Set(s, "prova@esempio.it");
        MsalHomeAccountIdSource.Default.Set(s, "00000000-0000-0000-0000-000000000000.9188040d-6c67-4c5b-b112-36a304b66dad");
        XboxSessionSource.Default.Set(s, new XboxAuthTokens
        {
            UserToken = new XboxAuthResponse { Token = "user-token-finto", IssueInstant = DateTime.UtcNow.ToString("o"), ExpireOn = DateTime.UtcNow.AddHours(1).ToString("o") },
            XstsToken = new XboxAuthResponse
            {
                Token = "xsts-token-finto", IssueInstant = DateTime.UtcNow.ToString("o"), ExpireOn = DateTime.UtcNow.AddHours(1).ToString("o"),
                XuiClaims = new XboxAuthXuiClaims { UserHash = "1234567890", Gamertag = "GamerFinto", XboxUserId = "2535400000000000" },
            },
        });
        JETokenSource.Default.Set(s, new JEToken { AccessToken = "minecraft-token-finto", ExpiresOn = DateTime.UtcNow.AddHours(1) });
        JEProfileSource.Default.Set(s, new JEProfile
        {
            UUID = "0123456789abcdef0123456789abcdef",
            Username = "ProvaVoltix",
            Skins = [new JEProfileSkin("skin1", "ACTIVE", "https://textures.minecraft.net/texture/finta", "finta", "CLASSIC")],
            Capes = [new JEProfileCape("cape1", "INACTIVE", "https://textures.minecraft.net/texture/mantello", "Prova")],
            LastRefreshedAt = DateTimeOffset.UtcNow,
        });
        LastAccessSource.Default.SetToNow(s);
        elenco.SaveAccounts(); // ← qui la 2.0.1 dava NotSupportedException (JEToken)

        // Sul disco i token devono essere cifrati.
        var suDisco = File.ReadAllText(percorsi.FileAccount);
        Verifica(!suDisco.Contains("minecraft-token-finto"), "account.dat cifrato");

        // Un launcher "nuovo" (come al prossimo avvio) rilegge tutto.
        var altro = new GestoreAccount(percorsi, http);
        altro.Inizializza();
        var info = altro.Elenco();
        Verifica(info.Count == 1, "un account nell'elenco");
        Verifica(info[0].Nome == "ProvaVoltix" && info[0].Uuid == "0123456789abcdef0123456789abcdef", "profilo riletto");
        Verifica(info[0].Gamertag == "GamerFinto", "gamertag riletto");
        var riletto = altro.ArchivioAccount.GetAccounts().OfType<JEGameAccount>().Single();
        Verifica(riletto.Token?.AccessToken == "minecraft-token-finto", "JEToken riletto");
        Verifica(riletto.Profile?.Skins.Count == 1 && riletto.Profile.Capes.Count == 1, "skin e mantelli riletti");
        Verifica(riletto.XboxTokens?.XstsToken?.Token == "xsts-token-finto", "token Xbox riletto");
        Verifica(MsalHomeAccountIdSource.Default.Get(riletto.SessionStorage)?.EndsWith("9188040d-6c67-4c5b-b112-36a304b66dad") == true, "id account MSAL riletto");
        Verifica(altro.AccountMicrosoftDi(info[0].Id) != null, "AccountMicrosoftDi");

        // Salvare di nuovo dopo la rilettura (succede a ogni accesso) deve funzionare.
        LastAccessSource.Default.SetToNow(riletto.SessionStorage);
        altro.ArchivioAccount.SaveAccounts();
    }

    private static void ProvaMsal(Percorsi percorsi)
    {
        // La cache di MSAL è serializzata da MSAL stesso; controlliamo che la cifratura DPAPI funzioni.
        var dati = Encoding.UTF8.GetBytes("{\"prova\":\"cache-msal-finta\"}");
        Dpapi.ScriviFile(percorsi.FileMsal, dati);
        Verifica(!File.ReadAllText(percorsi.FileMsal).Contains("cache-msal-finta"), "msal.dat cifrato");
        Verifica(Dpapi.LeggiFile(percorsi.FileMsal)?.SequenceEqual(dati) == true, "msal.dat riletto");
    }

    private static void ProvaImpostazioni(Percorsi percorsi)
    {
        var file = percorsi.FileImpostazioni;
        var imp = new Impostazioni { MemoriaMb = 3072, Lingua = "en", RestaSuVersione = true, UltimoAccountMicrosoft = "id-finto", AccountAttivo = "1234567890" };
        imp.Salva(file);
        var letta = Impostazioni.Carica(file);
        Verifica(letta.MemoriaMb == 3072 && letta.Lingua == "en" && letta.RestaSuVersione && letta.UltimoAccountMicrosoft == "id-finto"
                 && letta.AccountAttivo == "1234567890", "impostazioni rilette");
    }

    private static void ProvaFileProgramma(Percorsi percorsi)
    {
        var versioni = CatalogoVersioni.Carica(Path.Combine(AppContext.BaseDirectory, "versioni.json"));
        Verifica(versioni.Count > 0, "versioni.json letto");
        var moduli = new ConfigModuli(Path.Combine(AppContext.BaseDirectory, "moduli.json"), percorsi.Istanza("voltix"));
        Verifica(moduli.LeggiModuli().Count > 0, "moduli.json letto");
        var primo = moduli.LeggiModuli()[0];
        moduli.Imposta(primo.Id, !primo.Attivo);
        Verifica(moduli.StatoAttuale().First(m => m.Id == primo.Id).Attivo == !primo.Attivo, "config mod salvata e riletta");
    }

    private static void ProvaAggiornamenti()
    {
        const string json = """
            [{"tag_name":"v9.0.0","draft":false,"prerelease":false,"published_at":"2026-12-17T10:00:00Z","body":"note",
              "assets":[{"name":"VoltixClient-Setup-9.0.0.exe","browser_download_url":"https://github.com/x/s.exe"},
                        {"name":"SHA256SUMS.txt","browser_download_url":"https://github.com/x/sums.txt"}]}]
            """;
        var elenco = Aggiornamenti.LeggiElenco(json);
        Verifica(elenco.Count == 1 && elenco[0].Note == "note", "release letta");
        var hex = new string('a', 64);
        Verifica(Aggiornamenti.ImprontaDaSomme($"{hex}  VoltixClient-Setup-9.0.0.exe\r\n", "VoltixClient-Setup-9.0.0.exe") == hex, "SHA256SUMS letto");
        Verifica(JsonNode.Parse("{\"notizie\":[]}")?["notizie"] is JsonArray, "JSON del server");
    }

    private static void ProvaDiagnosi()
    {
        var d = DiagnosiAccesso.Crea(new JEAuthException("x", "", "{\"access_token\":\"segreto\",\"email\":\"a@b.it\"}", 400));
        Verifica(!d.Dettagli.Contains("segreto") && !d.Dettagli.Contains("a@b.it"), "diagnosi pulita");
        Verifica(d.Codice.StartsWith("JEAuthException"), "codice errore");
    }
}
