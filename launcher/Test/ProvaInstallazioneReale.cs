using VoltixClient.Prova;
using Xunit;
using Xunit.Abstractions;

namespace VoltixClient.Test;

/// <summary>
/// Prova "vera": scarica Minecraft 1.8.9 + Legacy Fabric (~200 MB) e controlla il classpath.
/// È la stessa di ProvaAvvio. Parte SOLO se la variabile d'ambiente VOLTIX_PROVA_INSTALLAZIONE
/// contiene la cartella dati di prova; altrimenti la prova viene saltata (risulta superata).
/// </summary>
public class ProvaInstallazioneReale(ITestOutputHelper uscita)
{
    [Fact]
    public async Task Voltix189_SoloLwjglLegacyFabric()
    {
        var cartella = Environment.GetEnvironmentVariable("VOLTIX_PROVA_INSTALLAZIONE");
        if (string.IsNullOrWhiteSpace(cartella))
        {
            uscita.WriteLine("Saltata: imposta VOLTIX_PROVA_INSTALLAZIONE per eseguirla.");
            return;
        }
        var testo = new StringWriter();
        var codice = await ProvaInstallazione.EseguiAsync(cartella, "voltix-1.8.9", avvia: false, TextWriter.Synchronized(testo));
        var righe = testo.ToString().Split('\n').Where(r => !r.StartsWith("[download]"));
        foreach (var r in righe) uscita.WriteLine(r.TrimEnd());
        File.WriteAllText(Path.Combine(cartella, "risultato-prova.txt"), testo.ToString());
        Assert.Equal(0, codice);
    }
}
