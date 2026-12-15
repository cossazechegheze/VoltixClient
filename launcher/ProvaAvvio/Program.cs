// ProvaAvvio: programma di prova per gli sviluppatori (NON viene distribuito).
// Usa lo STESSO codice del launcher (progetto Core) per:
//   1) preparare l'edizione Voltix 1.8.9 in una cartella dati di prova
//   2) scaricare tutto mostrando l'avanzamento
//   3) costruire il processo del gioco SENZA avviarlo (a meno di --avvia)
// Poi stampa Java, classe principale e classpath (con la cartella utente nascosta)
// e controlla che ci sia SOLO la LWJGL di Legacy Fabric.
//
// Uso:  dotnet ProvaAvvio.dll <cartellaDati> [--solo-installa] [--avvia] [--versione voltix-1.8.9]
using VoltixClient.Prova;

if (args.Length == 0 || args[0].StartsWith("--"))
{
    Console.WriteLine("Uso: dotnet ProvaAvvio.dll <cartellaDati> [--solo-installa] [--avvia] [--versione voltix-1.8.9]");
    return 2;
}

var cartellaDati = Path.GetFullPath(args[0]);
var avvia = args.Contains("--avvia");
var soloInstalla = args.Contains("--solo-installa");
if (avvia && soloInstalla)
{
    Console.WriteLine("--avvia e --solo-installa insieme non hanno senso: scegline uno.");
    return 2;
}
var idVersione = "voltix-1.8.9";
var iv = Array.IndexOf(args, "--versione");
if (iv >= 0 && iv + 1 < args.Length) idVersione = args[iv + 1];

return await ProvaInstallazione.EseguiAsync(cartellaDati, idVersione, avvia, Console.Out);
