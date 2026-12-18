using System.Collections.Concurrent;
using System.Diagnostics;
using System.Drawing;
using System.Text.Json.Nodes;

namespace VoltixClient.ProvaInput;

/// <summary>
/// Il gioco avviato per la prova: lo fa partire con il comando preparato dal launcher
/// (--prepara-gioco), legge il suo log e sa dov'è la finestra.
/// La mod, in modalità "osserva", scrive nel log lo stato e dove sono i pulsanti (Osservatore.java).
/// </summary>
public sealed class Gioco : IDisposable
{
    private readonly Process _p;
    private readonly StreamWriter _log;
    private readonly object _blocco = new();
    private readonly ConcurrentDictionary<string, Rectangle> _bersagli = new();
    private readonly List<string> _eventi = [];
    private readonly List<string> _righe = [];
    public string Stato { get; private set; } = "";
    public IntPtr Finestra { get; private set; }
    public int Pid => _p.Id;

    public Gioco(string fileComando, string fileLog, IEnumerable<string> jvmExtra, IDictionary<string, string>? ambiente = null)
    {
        var c = JsonNode.Parse(File.ReadAllText(fileComando))!;
        var argomenti = string.Join(" ", jvmExtra) + " " + c["argomenti"]!.GetValue<string>();
        var info = new ProcessStartInfo(c["java"]!.GetValue<string>(), argomenti)
        {
            WorkingDirectory = c["cartella"]!.GetValue<string>(),
            UseShellExecute = false,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
        };
        foreach (var (k, v) in ambiente ?? new Dictionary<string, string>()) info.Environment[k] = v;
        _log = new StreamWriter(fileLog) { AutoFlush = true };
        _p = Process.Start(info) ?? throw new InvalidOperationException("Il gioco non parte.");
        _p.OutputDataReceived += (_, e) => Riga(e.Data);
        _p.ErrorDataReceived += (_, e) => Riga(e.Data);
        _p.BeginOutputReadLine();
        _p.BeginErrorReadLine();
    }

    private void Riga(string? r)
    {
        if (r == null) return;
        lock (_blocco)
        {
            _log.WriteLine(r);
            _righe.Add(r);
            int i;
            if ((i = r.IndexOf("[Voltix stato] ", StringComparison.Ordinal)) >= 0)
            {
                Stato = r[(i + 15)..];
                _bersagli.Clear(); // schermata nuova
            }
            else if ((i = r.IndexOf("[Voltix bersaglio] ", StringComparison.Ordinal)) >= 0)
            {
                var pezzi = r[(i + 19)..].Split(' ');
                if (pezzi.Length >= 5 && int.TryParse(pezzi[^4], out var x) && int.TryParse(pezzi[^3], out var y)
                    && int.TryParse(pezzi[^2], out var l) && int.TryParse(pezzi[^1], out var a))
                    _bersagli[string.Join(' ', pezzi[..^4])] = new Rectangle(x, y, l, a);
            }
            else if ((i = r.IndexOf("[Voltix bersaglio-via] ", StringComparison.Ordinal)) >= 0)
                _bersagli.TryRemove(r[(i + 23)..].Trim(), out _);
            else if ((i = r.IndexOf("[Voltix evento] ", StringComparison.Ordinal)) >= 0)
                _eventi.Add(r[(i + 16)..]);
        }
    }

    public bool Finito => _p.HasExited;

    /// <summary>L'UUID del giocatore di prova, preso dalla riga di comando preparata dal launcher.</summary>
    public static string UuidDalComando(string fileComando)
    {
        var a = JsonNode.Parse(File.ReadAllText(fileComando))!["argomenti"]!.GetValue<string>();
        var m = System.Text.RegularExpressions.Regex.Match(a, "--uuid\\s+\"?([0-9a-fA-F-]{32,36})");
        return m.Success ? m.Groups[1].Value.Replace("-", "") : "";
    }

    /// <summary>Un valore dello stato, es. Valore("schermata").</summary>
    public string Valore(string chiave)
    {
        foreach (var p in Stato.Split(' '))
            if (p.StartsWith(chiave + "=", StringComparison.Ordinal)) return p[(chiave.Length + 1)..];
        return "";
    }

    public List<string> Eventi() { lock (_blocco) return [.. _eventi]; }
    public void PulisciEventi() { lock (_blocco) _eventi.Clear(); }
    public bool LogContiene(string testo) { lock (_blocco) return _righe.Any(r => r.Contains(testo, StringComparison.Ordinal)); }
    public IEnumerable<string> RigheCon(string testo) { lock (_blocco) return _righe.Where(r => r.Contains(testo, StringComparison.Ordinal)).ToList(); }

    /// <summary>Aspetta che una condizione diventi vera (controlla ogni 100 ms).</summary>
    public bool Aspetta(Func<bool> condizione, int secondi)
    {
        var fine = DateTime.Now.AddSeconds(secondi);
        while (DateTime.Now < fine)
        {
            if (_p.HasExited) return condizione();
            if (condizione()) return true;
            Thread.Sleep(100);
        }
        return condizione();
    }

    public bool AspettaSchermata(string nome, int secondi = 20) => Aspetta(() => Valore("schermata") == nome, secondi);

    public bool TrovaFinestra(int secondi = 120)
    {
        return Aspetta(() =>
        {
            Finestra = Input.FinestraDi(_p.Id);
            return Finestra != IntPtr.Zero;
        }, secondi);
    }

    /// <summary>Il centro di un bersaglio in coordinate dello schermo (null se non c'è).</summary>
    public Point? Centro(string nome, int secondi = 5)
    {
        Rectangle r = default;
        if (!Aspetta(() => _bersagli.TryGetValue(nome, out r), secondi)) return null;
        var a = Input.AreaInterna(Finestra);
        return new Point(a.X + r.X + r.Width / 2, a.Y + r.Y + r.Height / 2);
    }

    public Rectangle? Area(string nome, int secondi = 5)
    {
        Rectangle r = default;
        if (!Aspetta(() => _bersagli.TryGetValue(nome, out r), secondi)) return null;
        var a = Input.AreaInterna(Finestra);
        return new Rectangle(a.X + r.X, a.Y + r.Y, r.Width, r.Height);
    }

    public IEnumerable<string> NomiBersagli() => _bersagli.Keys.ToList();
    public bool HaBersaglio(string nome) => _bersagli.ContainsKey(nome);

    /// <summary>Un punto della finestra (coordinate interne) in coordinate dello schermo.</summary>
    public Point Schermo(int x, int y)
    {
        var a = Input.AreaInterna(Finestra);
        return new Point(a.X + x, a.Y + y);
    }

    public Point CentroFinestra()
    {
        var a = Input.AreaInterna(Finestra);
        return new Point(a.X + a.Width / 2, a.Y + a.Height / 2);
    }

    public void Chiudi()
    {
        try { if (!_p.HasExited) { _p.Kill(true); _p.WaitForExit(10000); } } catch { }
    }

    public void Dispose()
    {
        Chiudi();
        _log.Dispose();
        _p.Dispose();
    }
}
