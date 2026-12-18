// Prova di installazione condivisa: la usano il launcher pubblicato ("--prova-installazione",
// eseguita da GitHub Actions prima di ogni release), ProvaAvvio (da riga di comando) e le prove
// xUnit (solo se si imposta la variabile VOLTIX_PROVA_INSTALLAZIONE, perché scarica ~200 MB).
// Nessun account: usa una sessione finta "Prova" e NON avvia il gioco (a meno di avvia=true).
using System.IO.Compression;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using CmlLib.Core.Auth;

namespace VoltixClient.Core;

public static class ProvaInstallazione
{
    /// <summary>Prepara TUTTE le versioni del catalogo (Voltix Edition e Vanilla). 0 = tutto a posto.</summary>
    public static async Task<int> EseguiTutteAsync(string cartellaDati, TextWriter o)
    {
        var falliti = 0;
        foreach (var v in CatalogoVersioni.Carica(Path.Combine(AppContext.BaseDirectory, "versioni.json")))
        {
            o.WriteLine($"===== {v.Nome} =====");
            try { if (await EseguiAsync(cartellaDati, v.Id, false, o) != 0) falliti++; }
            catch (Exception ex)
            {
                falliti++;
                o.WriteLine($"PROVA FALLITA: {ex.GetType().FullName}: {Sanificatore.Pulisci(ex.Message)}");
                if (ex is ErroreDownload ed) o.WriteLine("  " + Sanificatore.Pulisci(ed.PerLog()));
            }
            o.WriteLine();
        }
        o.WriteLine(falliti == 0 ? "RISULTATO: tutte le versioni sono pronte e integre." : $"RISULTATO: {falliti} versioni con problemi.");
        return falliti == 0 ? 0 : 1;
    }

    /// <summary>
    /// Prepara e installa la versione nella cartella dati indicata, costruisce il processo (senza avviarlo,
    /// a meno di avvia=true) e controlla classpath e natives. Restituisce 0 se tutto è a posto.
    /// </summary>
    /// <summary>
    /// Per le prove con INPUT VERI (tools/ProvaInput): prepara Voltix Edition come fa il pulsante GIOCA
    /// (stessi download, stesse mod copiate dalla cartella "mods" del launcher) con una sessione offline
    /// di prova, poi scrive in un file JSON java, argomenti e cartella, SENZA avviare il gioco.
    /// Nessun account vero: il nome è "ProvaInput".
    /// </summary>
    public static async Task<int> PreparaComandoAsync(string cartellaDati, string fileJson, TextWriter o)
    {
        var percorsi = new Percorsi(cartellaDati, Path.Combine(cartellaDati, "launcher"));
        percorsi.CreaCartelle();
        var log = new Registro(percorsi.Log) { Eco = r => o.WriteLine("  log> " + r) };
        using var http = new HttpClient(new SocketsHttpHandler { AllowAutoRedirect = true, MaxAutomaticRedirections = 10 });
        http.DefaultRequestHeaders.UserAgent.ParseAdd(Costanti.UserAgent + "/" + Costanti.VersioneTesto);
        var voce = CatalogoVersioni.Carica(Path.Combine(AppContext.BaseDirectory, "versioni.json")).First(v => v.Id == "voltix-1.8.9");
        var lanciatore = new Lanciatore(percorsi, http, log);
        var pronto = await lanciatore.PreparaAsync(voce, new OpzioniGioco
        {
            MemoriaMb = 2048,
            Sessione = MSession.CreateOfflineSession("ProvaInput"),
            Larghezza = 1280,
            Altezza = 720,
        }, null, CancellationToken.None);
        var mod = Directory.GetFiles(Path.Combine(pronto.CartellaGioco, "mods"), "voltixclient-*.jar").Select(f => new JsonObject
        {
            ["file"] = Path.GetFileName(f),
            ["sha256"] = Convert.ToHexString(System.Security.Cryptography.SHA256.HashData(File.ReadAllBytes(f))).ToLowerInvariant(),
        });
        var j = new JsonObject
        {
            ["java"] = pronto.Processo.StartInfo.FileName,
            ["argomenti"] = pronto.Processo.StartInfo.Arguments,
            ["cartella"] = pronto.Processo.StartInfo.WorkingDirectory,
            ["classePrincipale"] = pronto.Versione.MainClass,
            ["mod"] = new JsonArray(mod.ToArray<JsonNode>()),
        };
        File.WriteAllText(fileJson, j.ToJsonString(new System.Text.Json.JsonSerializerOptions { WriteIndented = true }));
        o.WriteLine("Comando del gioco scritto in " + Sanificatore.Pulisci(fileJson));
        return 0;
    }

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
        // Tutti i file (librerie, natives, asset, runtime Java, jar del gioco): ci sono e hanno l'impronta giusta?
        var problemi = Lanciatore.ControllaFile(pronto.File, controllaImpronte: true);
        o.WriteLine($"File controllati con impronta/dimensione/zip: {pronto.File.Count(f => !string.IsNullOrEmpty(f.Path) && !string.IsNullOrEmpty(f.Url))}, problemi: {problemi.Count}");
        foreach (var (f, m) in problemi.Take(20)) errori.Add($"File non integro: {Nascondi(f.Path ?? "")} ({m})");
        // Ogni voce del classpath esiste ed è un jar che si apre.
        foreach (var v in voci)
        {
            if (!File.Exists(v)) errori.Add("Voce del classpath mancante: " + Nascondi(v));
            else if (!Scaricamenti.ZipSiApre(v, out var mz)) errori.Add($"Jar del classpath rovinato: {Nascondi(v)} ({mz})");
        }
        if (!File.Exists(pronto.PercorsoJava)) errori.Add("Java mancante: " + Nascondi(pronto.PercorsoJava));
        foreach (var chiave in new[] { "--username", "--version", "--gameDir", "--assetsDir", "--assetIndex", "--uuid", "--accessToken" })
            if (!chiavi.Contains(chiave)) errori.Add("Manca l'argomento di gioco " + chiave);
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
        if (!dllNatives.Any(d => Path.GetFileName(d).Contains("lwjgl", StringComparison.OrdinalIgnoreCase))) errori.Add("Nella cartella natives non c'è la dll di LWJGL.");
        if (voce.EVoltix)
        {
            var jarNatives = Directory.GetFiles(percorsi.Librerie, "lwjgl-platform-*legacyfabric*-natives-windows.jar", SearchOption.AllDirectories).FirstOrDefault();
            if (jarNatives == null) errori.Add("Jar dei natives Legacy Fabric non trovato.");
            else
            {
                // Ogni .dll del jar di Legacy Fabric deve essere nella cartella natives, identica byte per byte.
                using var zip = ZipFile.OpenRead(jarNatives);
                var dllNelJar = zip.Entries.Where(e => e.Name.EndsWith(".dll", StringComparison.OrdinalIgnoreCase)).ToList();
                if (!dllNelJar.Any(e => e.Name.Contains("lwjgl", StringComparison.OrdinalIgnoreCase))) errori.Add("Nel jar dei natives non c'è la dll di LWJGL.");
                foreach (var dentro in dllNelJar)
                {
                    var fuori = Path.Combine(pronto.CartellaNatives, dentro.Name);
                    if (!File.Exists(fuori)) { errori.Add($"{dentro.Name} non estratta nella cartella natives."); continue; }
                    using var ms = new MemoryStream();
                    using (var st = dentro.Open()) st.CopyTo(ms);
                    if (!ms.ToArray().AsSpan().SequenceEqual(File.ReadAllBytes(fuori))) errori.Add($"{dentro.Name} estratta NON è quella di Legacy Fabric.");
                }
                o.WriteLine($"Natives di Legacy Fabric controllate: {dllNelJar.Count} dll identiche al jar.");
            }
        }

        o.WriteLine();
        if (errori.Count > 0)
        {
            o.WriteLine("PROVA FALLITA:");
            foreach (var e in errori) o.WriteLine(" - " + e);
            return 1;
        }
        o.WriteLine(voce.EVoltix
            ? "PROVA RIUSCITA: file integri, solo LWJGL di Legacy Fabric, natives corrette, riga di comando completa."
            : "PROVA RIUSCITA: file integri, classpath e natives a posto, riga di comando completa.");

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
public sealed class RegistraErrori(HttpMessageHandler interno, TextWriter o) : DelegatingHandler(interno)
{
    protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage r, CancellationToken ct)
    {
        var risposta = await base.SendAsync(r, ct);
        if ((int)risposta.StatusCode >= 400)
            o.WriteLine($"  http> {(int)risposta.StatusCode} {r.Method} {r.RequestUri}");
        return risposta;
    }
}
