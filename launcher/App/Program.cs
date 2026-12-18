using Microsoft.Web.WebView2.Core;

namespace VoltixClient.App;

/// <summary>Il punto di partenza del launcher.</summary>
internal static class Program
{
    /// <summary>Pagine che si possono aprire con --pagina.</summary>
    public static readonly string[] Pagine = ["home", "amici", "cosmetici", "skin", "versioni", "mod", "impostazioni", "account"];

    /// <summary>Legge "--pagina account" dagli argomenti. Restituisce null se non c'è o non è valida.</summary>
    public static string? LeggiPagina(string[] args)
    {
        for (var i = 0; i < args.Length - 1; i++)
        {
            if (args[i].Equals("--pagina", StringComparison.OrdinalIgnoreCase))
            {
                var p = args[i + 1].Trim().ToLowerInvariant();
                return Pagine.Contains(p) ? p : null;
            }
        }
        return null;
    }

    [STAThread]
    private static void Main(string[] args)
    {
        // 0) Modalità di prova: "--autoverifica [rapporto.txt]" controlla salvataggi e file del programma
        //    con dati finti, senza finestre, ed esce con 0 (tutto ok) o 1 (errore). La usa GitHub Actions.
        // 0b) "--prova-installazione <cartella> [rapporto.txt]": scarica e prepara Voltix Edition e Vanilla
        //     in quella cartella (senza account, sessione finta), controlla impronte, classpath, natives e
        //     riga di comando. NON avvia il gioco. Esce con 0 (tutto ok) o 1. La usa GitHub Actions.
        var iInst = Array.FindIndex(args, a => a.Equals("--prova-installazione", StringComparison.OrdinalIgnoreCase));
        if (iInst >= 0 && iInst + 1 < args.Length)
        {
            var cartella = args[iInst + 1];
            var rapporto = iInst + 2 < args.Length ? args[iInst + 2] : null;
            var codice = Task.Run(async () =>
            {
                var testo = new StringWriter();
                int c;
                try { c = await VoltixClient.Core.ProvaInstallazione.EseguiTutteAsync(cartella, TextWriter.Synchronized(testo)); }
                catch (Exception ex) { testo.WriteLine("ERRORE: " + ex); c = 1; }
                if (rapporto != null) File.WriteAllText(rapporto, testo.ToString());
                return c;
            }).GetAwaiter().GetResult();
            Environment.Exit(codice);
            return;
        }

        // 0c) "--prepara-gioco <cartella> <comando.json>": per le prove con input veri (tools/ProvaInput).
        //     Prepara Voltix Edition come GIOCA, con una sessione offline di prova, e scrive il comando. Non avvia.
        var iPrep = Array.FindIndex(args, a => a.Equals("--prepara-gioco", StringComparison.OrdinalIgnoreCase));
        if (iPrep >= 0 && iPrep + 2 < args.Length)
        {
            var codice = Task.Run(async () =>
            {
                try { return await VoltixClient.Core.ProvaInstallazione.PreparaComandoAsync(args[iPrep + 1], args[iPrep + 2], Console.Out); }
                catch (Exception ex) { Console.WriteLine("ERRORE: " + ex.Message); return 1; }
            }).GetAwaiter().GetResult();
            Environment.Exit(codice);
            return;
        }

        var iProva = Array.FindIndex(args, a => a.Equals("--autoverifica", StringComparison.OrdinalIgnoreCase));
        if (iProva >= 0)
        {
            Environment.Exit(VoltixClient.Core.Autoverifica.Esegui(iProva + 1 < args.Length ? args[iProva + 1] : null));
            return;
        }

        // 1) Launcher già aperto? Gli passiamo gli argomenti e ci chiudiamo.
        using var istanza = new IstanzaSingola();
        if (!istanza.EPrima)
        {
            if (IstanzaSingola.MandaAllaPrima(args)) return;
            // Se la prima non risponde (bloccata?) partiamo comunque.
        }

        ApplicationConfiguration.Initialize();

        // 2) WebView2 c'è? Senza non possiamo mostrare l'interfaccia.
        try
        {
            CoreWebView2Environment.GetAvailableBrowserVersionString();
        }
        catch (WebView2RuntimeNotFoundException)
        {
            var scelta = MessageBox.Show(
                "Per funzionare VoltixClient ha bisogno di \"Microsoft Edge WebView2\", che su questo PC manca.\n\n" +
                "Vuoi aprire la pagina per scaricarlo? (È gratis e ufficiale Microsoft.)\n" +
                "https://go.microsoft.com/fwlink/p/?LinkId=2124703",
                "VoltixClient", MessageBoxButtons.YesNo, MessageBoxIcon.Warning);
            if (scelta == DialogResult.Yes)
            {
                try
                {
                    System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("https://go.microsoft.com/fwlink/p/?LinkId=2124703") { UseShellExecute = true });
                }
                catch { }
            }
            return;
        }

        var finestra = new FinestraPrincipale(LeggiPagina(args) ?? "home");
        istanza.ArgomentiRicevuti += a => finestra.RiceviArgomenti(a);
        istanza.Ascolta();
        Application.Run(finestra);
    }
}
