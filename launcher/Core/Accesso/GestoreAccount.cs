using CmlLib.Core.Auth;
using CmlLib.Core.Auth.Microsoft;
using CmlLib.Core.Auth.Microsoft.Sessions;
using Microsoft.Identity.Client;
using XboxAuthNet.Game.Accounts;
using XboxAuthNet.Game.Msal;
using XboxAuthNet.Game.Msal.OAuth;
using XboxAuthNet.Game.XboxAuth;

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
        var elenco = new JsonXboxGameAccountManager(
            archivio, JEGameAccount.FromSessionStorage, JsonXboxGameAccountManager.DefaultSerializerOption);

        _gestore = new JELoginHandlerBuilder()
            .WithHttpClient(_http)
            .WithOAuthProvider(new MsalCodeFlowProvider(_msal))
            // Xbox "Basic": l'unica modalità permessa con un ID applicazione nostro (Sisu no).
            .WithXboxAuthProvider(new BasicXboxProvider(JELoginHandler.RelyingParty))
            .WithAccountManager(elenco)
            .Build();
    }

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

        var auth = Gestore.CreateAuthenticatorWithNewAccount(tempo.Token);
        auth.AddMsalOAuth(_msal!, msal => msal.SystemBrowser());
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
