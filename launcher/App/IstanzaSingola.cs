using System.IO.Pipes;
using System.Security.Cryptography;
using System.Text;

namespace VoltixClient.App;

/// <summary>
/// Fa in modo che il launcher sia aperto UNA volta sola.
/// Se lo apri di nuovo (es. "VoltixClient.exe --pagina account" dalla mod), il secondo
/// programma manda i suoi argomenti al primo con una "pipe" (un tubo di comunicazione)
/// e poi si chiude. Il primo si mette davanti e va alla pagina chiesta.
/// </summary>
public sealed class IstanzaSingola : IDisposable
{
    private readonly Mutex _mutex;
    private readonly CancellationTokenSource _stop = new();
    private static readonly string Suffisso = CalcolaSuffisso();

    public bool EPrima { get; }

    /// <summary>Chiamato (su un altro thread) quando arrivano argomenti da un secondo avvio.</summary>
    public event Action<string[]>? ArgomentiRicevuti;

    public IstanzaSingola()
    {
        // "Local\" = vale solo per questo utente Windows.
        _mutex = new Mutex(true, @"Local\VoltixClient-Launcher-" + Suffisso, out var creato);
        EPrima = creato;
    }

    private static string NomePipe => "VoltixClient-Launcher-" + Suffisso;

    private static string CalcolaSuffisso()
    {
        // Un codice che dipende dall'utente, così due utenti sullo stesso PC non si disturbano.
        var dati = Encoding.UTF8.GetBytes(Environment.UserDomainName + "\\" + Environment.UserName);
        return Convert.ToHexString(SHA256.HashData(dati))[..16];
    }

    /// <summary>Avvia l'ascolto (solo nella prima istanza).</summary>
    public void Ascolta()
    {
        _ = Task.Run(async () =>
        {
            while (!_stop.IsCancellationRequested)
            {
                try
                {
                    await using var server = new NamedPipeServerStream(NomePipe, PipeDirection.In, 1,
                        PipeTransmissionMode.Byte, PipeOptions.Asynchronous | PipeOptions.CurrentUserOnly);
                    await server.WaitForConnectionAsync(_stop.Token);
                    using var lettore = new StreamReader(server, Encoding.UTF8);
                    var testo = await lettore.ReadToEndAsync(_stop.Token);
                    if (testo.Length > 4096) continue; // troppo lungo: ignoriamo
                    var argomenti = testo.Split('\n', StringSplitOptions.RemoveEmptyEntries);
                    ArgomentiRicevuti?.Invoke(argomenti);
                }
                catch (OperationCanceledException) { break; }
                catch { await Task.Delay(200); }
            }
        });
    }

    /// <summary>Manda gli argomenti alla prima istanza. Restituisce false se non risponde.</summary>
    public static bool MandaAllaPrima(string[] argomenti)
    {
        try
        {
            using var client = new NamedPipeClientStream(".", NomePipe, PipeDirection.Out, PipeOptions.CurrentUserOnly);
            client.Connect(3000);
            var testo = string.Join('\n', argomenti.Length == 0 ? ["--mostra"] : argomenti);
            var dati = Encoding.UTF8.GetBytes(testo);
            client.Write(dati, 0, dati.Length);
            client.Flush();
            return true;
        }
        catch { return false; }
    }

    public void Dispose()
    {
        _stop.Cancel();
        if (EPrima) { try { _mutex.ReleaseMutex(); } catch { } }
        _mutex.Dispose();
    }
}
