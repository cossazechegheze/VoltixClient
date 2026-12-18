using System.Drawing;
using System.Drawing.Imaging;
using System.Text;

namespace VoltixClient.ProvaInput;

/// <summary>
/// Il quaderno della prova: ogni controllo ha un nome, un esito e (se c'è) uno screenshot
/// prima e dopo l'azione. Alla fine scrive rapporto.md e rapporto.txt nella cartella dei risultati.
/// </summary>
public sealed class Prova(string cartella, Gioco gioco)
{
    private readonly List<(string Nome, bool Ok, string Nota)> _esiti = [];
    private int _foto;

    public int Errori => _esiti.Count(e => !e.Ok);
    public IReadOnlyList<(string Nome, bool Ok, string Nota)> Esiti => _esiti;

    public string Foto(string nome)
    {
        try
        {
            if (Input.Fermato) return "(nessuna foto: prova fermata)";
            Input.Porta(gioco.Finestra);
            using var bmp = Input.Foto(gioco.Finestra);
            var file = $"{++_foto:00}_{nome}.png";
            bmp.Save(Path.Combine(cartella, file), ImageFormat.Png);
            return file;
        }
        catch (FinestraPersaException) { throw; }
        catch (Exception ex) { return "(foto non riuscita: " + ex.Message + ")"; }
    }

    public Bitmap FotoInMemoria()
    {
        Input.Porta(gioco.Finestra);
        return Input.Foto(gioco.Finestra);
    }

    public bool Controlla(string nome, bool ok, string nota = "")
    {
        _esiti.Add((nome, ok, nota));
        Console.WriteLine($"{(ok ? "OK    " : "ERRORE")} {nome}{(nota.Length > 0 ? " — " + nota : "")}");
        return ok;
    }

    /// <summary>Foto prima, azione con input veri, attesa del risultato, foto dopo, controllo.</summary>
    public bool Passo(string nome, Action azione, Func<bool> risultato, int secondi = 10)
    {
        var prima = Foto(Pulisci(nome) + "_prima");
        Input.Porta(gioco.Finestra);
        Exception? errore = null;
        try { azione(); } catch (FinestraPersaException) { throw; } catch (Exception ex) { errore = ex; }
        var ok = errore == null && gioco.Aspetta(risultato, secondi);
        Thread.Sleep(250);
        var dopo = Foto(Pulisci(nome) + "_dopo");
        return Controlla(nome, ok, (errore != null ? "azione non riuscita: " + errore.Message + " · " : "")
            + $"stato: {gioco.Stato} · foto: {prima}, {dopo}");
    }

    private static string Pulisci(string s)
    {
        var b = new StringBuilder();
        foreach (var c in s.ToLowerInvariant()) b.Append(char.IsLetterOrDigit(c) ? c : '_');
        var r = b.ToString();
        return r.Length > 40 ? r[..40] : r;
    }

    public void Scrivi(string titolo)
    {
        var md = new StringBuilder($"# {titolo}\n\n| Esito | Prova | Dettagli |\n|---|---|---|\n");
        foreach (var e in _esiti) md.Append($"| {(e.Ok ? "✅" : "❌")} | {e.Nome} | {e.Nota.Replace("|", "/")} |\n");
        md.Append($"\n**{_esiti.Count - Errori} su {_esiti.Count} riuscite.**\n");
        File.WriteAllText(Path.Combine(cartella, "rapporto.md"), md.ToString());
    }
}
