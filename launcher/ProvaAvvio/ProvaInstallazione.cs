// Prova di installazione condivisa: la usano ProvaAvvio (da riga di comando) e le prove xUnit
// (solo se si imposta la variabile VOLTIX_PROVA_INSTALLAZIONE, perché scarica ~200 MB).
using System.IO.Compression;
using System.Text.RegularExpressions;
using CmlLib.Core.Auth;
using VoltixClient.Core;

namespace VoltixClient.Prova;

public static class ProvaInstallazione
{
    /// <summary>
    /// Prepara e installa la versione nella cartella dati indicata, costruisce il processo (senza avviarlo,
    /// a meno di avvia=true) e controlla classpath e natives. Restituisce 0 se tutto è a posto.
    /// </summary>
    public static async Task<int> EseguiAsync(string cartellaDati, string idVersione, bool avvia, TextWriter o)
    {
        string Nascondi(string s) => Sanificatore.Pulisci(s);

        var percorsi = new Percorsi(cartellaDati, Path.Combine(cartellaDati, "launcher"));
        percorsi.CreaCartelle();
        var log = new Registro(percorsi.Log) { Eco = r => o.WriteLine("  log> " + r) };
        using var http = new HttpClient(new RegistraErrori(new SocketsHttpHandler { AllowAutoRedirect = true, MaxAutomaticRedirections = 10 }, o));
        http.DefaultRequestHeaders.UserAgent.ParseAdd(Costanti.UserAgent + "/" + Costanti.VersioneTesto);

        var voce = CatalogoVersioni.Carica(Path.Combine(AppContext.BaseDirectory, "versioni.json")).First(v => v.Id == idVersione);
        o.WriteLine($"Versione: {voce.Nome} → {voce.IdMinecraft}");
        o.WriteLine($"Modalità: {(avvia ? "installa e AVVIA" : "solo installazione (il gioco NON viene avviato)")}");
        o.WriteLine($"Cartella dati: {Nascondi(cartellaDati)}");
        o.WriteLine($"Mod da: {Nascondi(SincronizzatoreMod.CartellaSorgente() ?? "(nessuna)")}");

        string ultimoPasso = "";
        int ultimaDecina = -1;
        var progresso = new Progress<Avanzamento>(a =>
        {
            var decina = (int)(a.Percentuale / 10);
            if (a.Passo != ultimoPasso || decina != ultimaDecina)
            {
                o.WriteLine($"[{a.Passo,-8}] {a.Percentuale,5:0.0}%  {a.Testo} {a.File}");
                ultimoPasso = a.Passo;
                ultimaDecina = decina;
            }
        });

        var lanciatore = new Lanciatore(percorsi, http, log);
        var opzioni = new OpzioniGioco
        {
            MemoriaMb = Sistema.MemoriaConsigliataMb(Sistema.RamTotaleMb()),
            Sessione = MSession.CreateOfflineSession("Prova"), // nessun account vero
        };
        var inizio = DateTime.Now;
        var pronto = await lanciatore.PreparaAsync(voce, opzioni, progresso, CancellationToken.None);
        await Task.Delay(300); // lascia arrivare gli ultimi messaggi di avanzamento
        o.WriteLine($"Installazione finita in {(DateTime.Now - inizio).TotalSeconds:0} s");

        var argomenti = pronto.Processo.StartInfo.Arguments;
        var mainClass = pronto.Versione.MainClass ?? "";
        o.WriteLine();
        o.WriteLine("Java:              " + Nascondi(pronto.PercorsoJava));
        o.WriteLine("Classe principale: " + mainClass);
        o.WriteLine("Cartella gioco:    " + Nascondi(pronto.CartellaGioco));

        // Argomenti JVM = tutto quello che c'è PRIMA della classe principale (dopo ci sono quelli del gioco
        // con la sessione: quelli NON li stampiamo).
        var posMain = argomenti.IndexOf(" " + mainClass + " ", StringComparison.Ordinal);
        var jvm = posMain > 0 ? argomenti[..posMain] : argomenti;
        var cp = Regex.Match(jvm, "-cp\\s+(\"(?<c>[^\"]*)\"|(?<c>\\S+))");
        var voci = cp.Success ? cp.Groups["c"].Value.Split(';', StringSplitOptions.RemoveEmptyEntries) : [];
        var jvmSenzaCp = cp.Success ? jvm.Replace(cp.Value, "-cp <classpath sotto>") : jvm;
        o.WriteLine("Argomenti JVM:     " + Nascondi(jvmSenzaCp));
        o.WriteLine($"Classpath ({voci.Length} voci):");
        foreach (var v in voci) o.WriteLine("   " + Nascondi(v));

        // Controllo argomenti di gioco SENZA mostrare i valori della sessione
        var gioco = posMain > 0 ? argomenti[(posMain + mainClass.Length + 2)..] : "";
        var chiavi = Regex.Matches(gioco, "--\\w+").Select(m => m.Value).ToList();
        o.WriteLine("Chiavi argomenti di gioco (valori nascosti): " + string.Join(" ", chiavi));

        var errori = new List<string>();
        var lwjgl = voci.Where(v => v.Replace('\\', '/').Contains("/org/lwjgl/")).ToList();
        if (lwjgl.Count == 0) errori.Add("Nessuna LWJGL nel classpath.");
        if (voce.EVoltix)
        {
            foreach (var l in lwjgl.Where(l => !l.Contains("legacyfabric")))
                errori.Add("LWJGL non di Legacy Fabric nel classpath: " + Nascondi(l));
            if (!lwjgl.Any(l => l.Contains("lwjgl-2.9.4+legacyfabric"))) errori.Add("Manca lwjgl legacyfabric.");
            if (!mainClass.Contains("KnotClient")) errori.Add("La classe principale non è KnotClient.");
        }
        if (!jvm.Contains("-Dvoltix.launcher=")) errori.Add("Manca -Dvoltix.launcher.");
        if (!gioco.Contains("--gameDir")) errori.Add("Manca --gameDir.");
        var dirGioco = Regex.Match(gioco, "--gameDir\\s+(\"(?<d>[^\"]*)\"|(?<d>\\S+))").Groups["d"].Value;
        if (!string.Equals(Path.GetFullPath(dirGioco), Path.GetFullPath(percorsi.Istanza(voce.Tipo)), StringComparison.OrdinalIgnoreCase))
            errori.Add("--gameDir non è la cartella dell'istanza: " + Nascondi(dirGioco));
        o.WriteLine("--gameDir:         " + Nascondi(dirGioco));

        // Natives: devono essere quelle di Legacy Fabric (confronto byte per byte con il jar dei natives).
        o.WriteLine("Cartella natives:  " + Nascondi(pronto.CartellaNatives));
        var dllNatives = Directory.Exists(pronto.CartellaNatives) ? Directory.GetFiles(pronto.CartellaNatives, "*.dll") : [];
        o.WriteLine("Natives estratte:  " + string.Join(", ", dllNatives.Select(Path.GetFileName)));
        if (voce.EVoltix)
        {
            var jarNatives = Directory.GetFiles(percorsi.Librerie, "lwjgl-platform-*legacyfabric*-natives-windows.jar", SearchOption.AllDirectories).FirstOrDefault();
            if (jarNatives == null) errori.Add("Jar dei natives Legacy Fabric non trovato.");
            else
            {
                using var zip = ZipFile.OpenRead(jarNatives);
                var dentro = zip.Entries.FirstOrDefault(e => e.Name.Equals("lwjgl64.dll", StringComparison.OrdinalIgnoreCase));
                var fuori = dllNatives.FirstOrDefault(f => Path.GetFileName(f).Equals("lwjgl64.dll", StringComparison.OrdinalIgnoreCase));
                if (dentro == null || fuori == null) errori.Add("lwjgl64.dll mancante (nel jar o nella cartella natives).");
                else
                {
                    using var ms = new MemoryStream();
                    using (var s = dentro.Open()) s.CopyTo(ms);
                    var uguale = ms.ToArray().AsSpan().SequenceEqual(File.ReadAllBytes(fuori));
                    o.WriteLine($"lwjgl64.dll estratta = quella di Legacy Fabric? {(uguale ? "SÌ" : "NO")}");
                    if (!uguale) errori.Add("lwjgl64.dll estratta NON è quella di Legacy Fabric.");
                }
            }
        }

        o.WriteLine();
        if (errori.Count > 0)
        {
            o.WriteLine("PROVA FALLITA:");
            foreach (var e in errori) o.WriteLine(" - " + e);
            return 1;
        }
        o.WriteLine("PROVA RIUSCITA: solo LWJGL di Legacy Fabric, natives corrette.");

        if (avvia)
        {
            o.WriteLine("Avvio il gioco (sessione offline di prova)...");
            pronto.Processo.Start();
            await pronto.Processo.WaitForExitAsync();
            o.WriteLine("Il gioco è terminato con codice " + pronto.Processo.ExitCode);
        }
        else
        {
            o.WriteLine("(Processo costruito ma NON avviato. Usa --avvia per avviarlo.)");
        }
        return 0;
    }
}

/// <summary>Stampa gli indirizzi che rispondono con un errore (utile per capire cosa manca).</summary>
internal sealed class RegistraErrori(HttpMessageHandler interno, TextWriter o) : DelegatingHandler(interno)
{
    protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage r, CancellationToken ct)
    {
        var risposta = await base.SendAsync(r, ct);
        if ((int)risposta.StatusCode >= 400)
            o.WriteLine($"  http> {(int)risposta.StatusCode} {r.Method} {r.RequestUri}");
        return risposta;
    }
}
