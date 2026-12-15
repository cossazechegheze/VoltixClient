namespace VoltixClient.Core;

/// <summary>
/// Valori fissi del launcher. Se devi cambiare un indirizzo, cambialo SOLO qui.
/// </summary>
public static class Costanti
{
    // Indirizzo del nostro server Voltix (amici, cosmetici, notizie).
    // Per le prove si può cambiare con la variabile d'ambiente VOLTIX_SERVER.
    public const string ServerPredefinito = "https://voltix.cossazechegheze.com";

    // Repository GitHub dove pubblichiamo le nuove versioni del launcher.
    // Se contenesse ancora "PROPRIETARIO" il controllo aggiornamenti verrebbe saltato.
    // Se il repository non esiste o non ha ancora versioni (errore 404) il controllo tace.
    public const string RepositoryGitHub = "cossazechegheze/VoltixClient";

    // Dati della NOSTRA app registrata su Azure (non è un segreto: le app desktop non hanno password).
    public const string IdClienteAzure = "7dcbd44d-c682-414d-9459-9ca83a7dd833";

    // Versione di Legacy Fabric che usiamo (la "fissiamo" così non cambia da sola).
    public const string VersioneLoaderFabric = "0.20.1";
    public const string ServerLegacyFabric = "https://meta.legacyfabric.net";

    // Nome "finto" usato dentro WebView2 per servire i file dell'interfaccia.
    public const string HostInterfaccia = "app.voltix.example";

    // Nome che mandiamo ai server quando facciamo richieste.
    public const string UserAgent = "VoltixClient-Launcher";

    // Messaggio quando Mojang non ha ancora approvato la nostra app.
    public const string MessaggioAttesaMojang = "VoltixClient è in attesa di approvazione da Mojang: riprova tra qualche giorno";

    /// <summary>Indirizzo del server Voltix (può essere cambiato con VOLTIX_SERVER).</summary>
    public static string Server
    {
        get
        {
            var daAmbiente = Environment.GetEnvironmentVariable("VOLTIX_SERVER");
            return string.IsNullOrWhiteSpace(daAmbiente) ? ServerPredefinito : daAmbiente.TrimEnd('/');
        }
    }

    /// <summary>Versione del launcher, per esempio "2.0.0".</summary>
    public static Version VersioneLauncher
    {
        get
        {
            var v = typeof(Costanti).Assembly.GetName().Version ?? new Version(2, 0, 0);
            return new Version(v.Major, v.Minor, Math.Max(0, v.Build));
        }
    }

    public static string VersioneTesto => VersioneLauncher.ToString(3);
}
