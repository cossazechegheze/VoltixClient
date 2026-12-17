using CmlLib.Core.Auth;
using CmlLib.Core.Auth.Microsoft;
using CmlLib.Core.Auth.Microsoft.Serialization;
using CmlLib.Core.Auth.Microsoft.Sessions;
using System.Text.Json;
using System.Text.Json.Serialization.Metadata;
using Microsoft.Identity.Client;
using XboxAuthNet.Game.Accounts;
using XboxAuthNet.Game.Msal;
using XboxAuthNet.Game.Msal.OAuth;
using XboxAuthNet.Game.XboxAuth;
using XboxAuthNet.Game.Serialization;

namespace VoltixClient.Core.Accesso;

/// <summary>Informazioni "sicure" su un account, da mostrare nell'interfaccia (niente token).</summary>
public sealed record InfoAccount(string Id, string? Nome, string? Uuid, string? Gamertag, DateTime UltimoAccesso);

/// <summary>Un account con cui si è appena entrati: contiene anche il token per il gioco.</summary>
public sealed class AccountAttivo
{
    public required InfoAccount Info { get; init; }
    public required MSession Sessione { get; init; }
    /// <summary>Token Minecraft: va SOLO al gioco e ai server Mojang/Microsoft. Mai a Voltix, mai nei log.</summary>
    public string TokenMinecraft => Sessione.AccessToken ?? "";
}

/// <summary>
/// Gestisce gli account Microsoft: aggiungi, usa, esci.
/// Usa MSAL (libreria ufficiale Microsoft) con la NOSTRA app Azure e il browser di sistema.
/// I token vengono salvati cifrati con DPAPI (account.dat e msal.dat).
/// </summary>
public sealed class GestoreAccount
{
    private readonly Percorsi _percorsi;
    private readonly HttpClient _http;
    private readonly Registro? _log;
    private IPublicClientApplication? _msal;
    private JELoginHandler? _gestore;

    /// <summary>
    /// Permessi chiesti a Microsoft: XboxLive.signin (per giocare) + "email" (per riconoscere i developer).
    /// MSAL aggiunge da solo openid, profile e offline_access (vedi Microsoft Learn, "scopes-oidc").
    /// </summary>
    public static readonly string[] PermessiAccesso = ["XboxLive.signin", "email"];

    // L'ultimo ID token ricevuto da Microsoft: resta SOLO in memoria (mai su disco, mai nei log).
    private string? _idToken;
    private string? _idTokenAccount;

    /// <summary>
    /// L'identificativo (opaco, non è l'email) dell'ultimo account Microsoft che è entrato col browser.
    /// Serve per riconoscere i developer anche se poi Xbox o Minecraft hanno dato errore.
    /// </summary>
    public string? UltimoAccountMicrosoft { get; private set; }

    /// <summary>Tempo massimo per completare l'accesso nel browser.</summary>
    public static readonly TimeSpan TempoMassimoAccesso = TimeSpan.FromMinutes(5);

    public GestoreAccount(Percorsi percorsi, HttpClient http, Registro? log = null)
    {
        _percorsi = percorsi;
        _http = http;
        _log = log;
    }

    /// <summary>Prepara MSAL (con la cache cifrata) e l'elenco degli account.</summary>
    public void Inizializza()
    {
        if (_gestore != null) return;
        // BuildApplication imposta già: tenant "consumers" e indirizzo di ritorno http://localhost.
        _msal = MsalClientHelper.BuildApplication(Costanti.IdClienteAzure);
        AttivaCacheCifrata(_msal.UserTokenCache, _percorsi.FileMsal);

        var archivio = new ArchivioProtetto(_percorsi.FileAccount);
        var elenco = new JsonXboxGameAccountManager(archivio, JEGameAccount.FromSessionStorage, OpzioniArchivio);

        _gestore = new JELoginHandlerBuilder()
            .WithHttpClient(_http)
            .WithOAuthProvider(new MsalCodeFlowProvider(_msal))
            // Xbox "Basic": l'unica modalità permessa con un ID applicazione nostro (Sisu no).
            .WithXboxAuthProvider(new BasicXboxProvider(JELoginHandler.RelyingParty))
            .WithAccountManager(elenco)
            .Build();
    }

    /// <summary>
    /// Come salvare gli account in JSON. La libreria usa dei "dizionari" di tipi già pronti:
    ///  1) MicrosoftAuthJsonContext (Minecraft: JEToken, JEProfile…) — CmlLib lo mette nella sua
    ///     configurazione predefinita (JELoginHandlerBuilder.cs), noi l'avevamo perso: errore della 2.0.1;
    ///  2) XboxGameJsonContext (token Xbox, dati MSAL, date);
    ///  3) per sicurezza, alla fine, il risolutore "a riflessione" di .NET (DefaultJsonTypeInfoResolver):
    ///     se un giorno la libreria salvasse un tipo nuovo che non è nei dizionari, funziona lo stesso
    ///     invece di bloccare l'accesso. Il launcher non usa il trimming, quindi la riflessione c'è sempre.
    /// </summary>
    public static JsonSerializerOptions OpzioniArchivio { get; } = new(JsonXboxGameAccountManager.DefaultSerializerOption)
    {
        TypeInfoResolver = JsonTypeInfoResolver.Combine(
            MicrosoftAuthJsonContext.Default,
            XboxGameJsonContext.Default,
            new DefaultJsonTypeInfoResolver()),
    };

    /// <summary>La cache di MSAL viene letta/scritta cifrata in msal.dat.</summary>
    private static void AttivaCacheCifrata(ITokenCache cache, string file)
    {
        var blocco = new object();
        cache.SetBeforeAccess(args =>
        {
            lock (blocco)
            {
                var dati = Dpapi.LeggiFile(file);
                if (dati != null) args.TokenCache.DeserializeMsalV3(dati);
            }
        });
        cache.SetAfterAccess(args =>
        {
            if (!args.HasStateChanged) return;
            lock (blocco) { Dpapi.ScriviFile(file, args.TokenCache.SerializeMsalV3()); }
        });
    }

    private JELoginHandler Gestore => _gestore ?? throw new InvalidOperationException("Chiama prima Inizializza().");

    /// <summary>L'elenco degli account com'è salvato (serve all'autoverifica e ai test).</summary>
    public IXboxGameAccountManager ArchivioAccount => Gestore.AccountManager;

    /// <summary>Tutti gli account salvati (dal più usato di recente).</summary>
    public List<InfoAccount> Elenco()
    {
        return Gestore.AccountManager.GetAccounts()
            .OfType<JEGameAccount>()
            .Where(a => !string.IsNullOrEmpty(a.Identifier))
            .Select(Descrivi)
            .OrderByDescending(a => a.UltimoAccesso)
            .ToList();
    }

    private static InfoAccount Descrivi(JEGameAccount a)
    {
        var gamertag = a.Gamertag ?? a.XboxTokens?.XstsToken?.XuiClaims?.Gamertag;
        return new InfoAccount(a.Identifier ?? "", a.Profile?.Username, a.Profile?.UUID, gamertag, a.LastAccess);
    }

    private JEGameAccount? Trova(string id) =>
        Gestore.AccountManager.GetAccounts().OfType<JEGameAccount>().FirstOrDefault(a => a.Identifier == id);

    /// <summary>
    /// Aggiunge un account: apre il BROWSER DI SISTEMA per l'accesso Microsoft.
    /// Se l'utente non finisce entro 5 minuti l'operazione viene annullata.
    /// </summary>
    public async Task<AccountAttivo> AggiungiAsync(CancellationToken ct)
    {
        using var tempo = CancellationTokenSource.CreateLinkedTokenSource(ct);
        tempo.CancelAfter(TempoMassimoAccesso);
        _log?.Info("Accesso Microsoft: apro il browser di sistema.");

        // 1) Login Microsoft nel browser di sistema: lo facciamo noi con MSAL, così teniamo
        //    l'ID token anche se dopo Xbox o Minecraft danno errore (serve per la pagina Developer).
        var risultato = await _msal!.AcquireTokenInteractive(PermessiAccesso)
            .WithUseEmbeddedWebView(false)
            .WithPrompt(Prompt.SelectAccount)
            .ExecuteAsync(tempo.Token);
        RicordaIdToken(risultato);
        _log?.Info("Accesso Microsoft riuscito, ora Xbox e Minecraft.");

        // 2) Xbox Live e Minecraft, con il risultato del passo 1.
        var auth = Gestore.CreateAuthenticatorWithNewAccount(tempo.Token);
        auth.AddMsalOAuth(_msal!, msal => msal.FromResult(risultato));
        // Modalità Xbox "Basic": quella permessa con un ID applicazione nostro (Sisu no).
        auth.AddForceXboxAuthForJE(xbox => xbox.Basic());
        auth.AddForceJEAuthenticator();
        var sessione = await auth.ExecuteForLauncherAsync();
        return Completa(sessione);
    }

    /// <summary>Entra con un account già salvato (senza browser, se i token sono ancora validi).</summary>
    public async Task<AccountAttivo> UsaAsync(string id, CancellationToken ct)
    {
        var account = Trova(id) ?? throw new InvalidOperationException("Account non trovato.");
        using var tempo = CancellationTokenSource.CreateLinkedTokenSource(ct);
        tempo.CancelAfter(TempoMassimoAccesso);
        // Authenticate(account): prova in silenzio; se serve, riapre il browser.
        var sessione = await Gestore.Authenticate(account, tempo.Token);
        return Completa(sessione);
    }

    /// <summary>Solo in silenzio (all'avvio del launcher): se servirebbe il browser, fallisce.</summary>
    public async Task<AccountAttivo> UsaInSilenzioAsync(string id, CancellationToken ct)
    {
        var account = Trova(id) ?? throw new InvalidOperationException("Account non trovato.");
        var sessione = await Gestore.AuthenticateSilently(account, ct);
        return Completa(sessione);
    }

    private void RicordaIdToken(AuthenticationResult r)
    {
        var home = r.Account?.HomeAccountId?.Identifier;
        if (string.IsNullOrEmpty(home)) return;
        UltimoAccountMicrosoft = home;
        _idToken = r.IdToken;
        _idTokenAccount = home;
    }

    /// <summary>L'identificativo Microsoft (opaco) di un account salvato, o null.</summary>
    public string? AccountMicrosoftDi(string id)
    {
        var a = Trova(id);
        if (a == null) return null;
        try { return MsalHomeAccountIdSource.Default.Get(a.SessionStorage); } catch { return null; }
    }

    /// <summary>
    /// Restituisce un ID token valido (almeno 5 minuti) per l'account Microsoft indicato,
    /// senza aprire il browser. Se non si può (permesso "email" mai dato, account uscito…) → null.
    /// Il token resta in memoria e va SOLO al server Voltix per la verifica developer.
    /// </summary>
    public async Task<string?> IdTokenAsync(string? accountMicrosoft, CancellationToken ct)
    {
        if (string.IsNullOrEmpty(accountMicrosoft) || _msal == null) return null;
        if (_idTokenAccount == accountMicrosoft && ScadeTra(_idToken) > TimeSpan.FromMinutes(5)) return _idToken;
        try
        {
            var account = await _msal.GetAccountAsync(accountMicrosoft);
            if (account == null) return null;
            var r = await _msal.AcquireTokenSilent(PermessiAccesso, account).ExecuteAsync(ct);
            if (ScadeTra(r.IdToken) <= TimeSpan.FromMinutes(5))
                r = await _msal.AcquireTokenSilent(PermessiAccesso, account).WithForceRefresh(true).ExecuteAsync(ct);
            RicordaIdToken(r);
            return ScadeTra(r.IdToken) > TimeSpan.Zero ? r.IdToken : null;
        }
        catch (MsalUiRequiredException ex)
        {
            // Per esempio un account aggiunto con la 2.0.0, che non aveva il permesso "email".
            _log?.Info($"ID token non disponibile senza browser ({ex.ErrorCode}).");
            return null;
        }
        catch (Exception ex)
        {
            _log?.Avviso($"ID token non disponibile: {ex.GetType().Name}");
            return null;
        }
    }

    /// <summary>Quanto manca alla scadenza di un JWT (legge solo "exp", non controlla la firma).</summary>
    public static TimeSpan ScadeTra(string? jwt)
    {
        try
        {
            var parti = jwt?.Split('.');
            if (parti is not { Length: >= 2 }) return TimeSpan.Zero;
            var b = parti[1].Replace('-', '+').Replace('_', '/');
            b = b.PadRight(b.Length + (4 - b.Length % 4) % 4, '=');
            var json = System.Text.Json.Nodes.JsonNode.Parse(Convert.FromBase64String(b));
            var exp = json?["exp"]?.GetValue<long>() ?? 0;
            return DateTimeOffset.FromUnixTimeSeconds(exp) - DateTimeOffset.UtcNow;
        }
        catch { return TimeSpan.Zero; }
    }

    private AccountAttivo Completa(MSession sessione)
    {
        // Cerchiamo l'account appena usato (quello con lo stesso UUID, o il più recente).
        var tutti = Gestore.AccountManager.GetAccounts().OfType<JEGameAccount>().ToList();
        var account = tutti.FirstOrDefault(a => a.Profile?.UUID == sessione.UUID)
                      ?? tutti.OrderByDescending(a => a.LastAccess).First();
        var info = Descrivi(account);
        if (_log != null && !string.IsNullOrEmpty(info.Nome)) _log.NomiDaNascondere.Add(info.Nome);
        _log?.Info("Accesso riuscito.");
        return new AccountAttivo { Info = info, Sessione = sessione };
    }

    /// <summary>
    /// Esce da un account: lo toglie dall'elenco E dalla cache di MSAL
    /// (la libreria da sola non lo toglie da MSAL).
    /// </summary>
    public async Task EsciAsync(string id, CancellationToken ct)
    {
        var account = Trova(id);
        if (account == null) return;
        string? homeId = null;
        try { homeId = MsalHomeAccountIdSource.Default.Get(account.SessionStorage); } catch { }
        if (homeId != null && homeId == _idTokenAccount) { _idToken = null; _idTokenAccount = null; }
        if (homeId != null && homeId == UltimoAccountMicrosoft) UltimoAccountMicrosoft = null;

        try { await Gestore.Signout(account, ct); }
        catch (Exception ex) { _log?.Avviso($"Uscita: {ex.GetType().Name}"); }

        if (_msal != null)
        {
            try
            {
                IAccount? msalAccount = null;
                if (!string.IsNullOrEmpty(homeId)) msalAccount = await _msal.GetAccountAsync(homeId);
                if (msalAccount != null) await _msal.RemoveAsync(msalAccount);
            }
            catch (Exception ex) { _log?.Avviso($"Pulizia MSAL: {ex.GetType().Name}"); }
        }

        // Se la voce è ancora nell'elenco, svuotiamo la sua sessione: senza dati non viene più salvata.
        if (Trova(id) is { } rimasto)
            foreach (var chiave in rimasto.SessionStorage.Keys.ToList()) rimasto.SessionStorage.Remove(chiave);
        Gestore.AccountManager.SaveAccounts();
        _log?.Info("Account rimosso.");
    }
}
