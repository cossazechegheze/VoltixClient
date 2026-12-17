using System.Text.Json;
using System.Text.Json.Serialization;

namespace VoltixClient.Core;

/// <summary>
/// Le scelte dell'utente (memoria, risoluzione, lingua...). Salvate in launcher\impostazioni.json.
/// Qui dentro NON ci sono mai token o password.
/// </summary>
public sealed class Impostazioni
{
    /// <summary>Memoria per il gioco in MB. 0 = usa quella consigliata.</summary>
    public int MemoriaMb { get; set; }

    /// <summary>true = il launcher scarica e sceglie Java da solo.</summary>
    public bool JavaAutomatico { get; set; } = true;

    /// <summary>Percorso di javaw.exe scelto a mano (usato solo se JavaAutomatico è false).</summary>
    public string? PercorsoJava { get; set; }

    public int Larghezza { get; set; } = 1280;
    public int Altezza { get; set; } = 720;
    public bool SchermoIntero { get; set; }

    /// <summary>Cosa fa il launcher dopo aver avviato il gioco: "chiudi", "riduci" o "resta".</summary>
    public string DopoAvvio { get; set; } = "riduci";

    /// <summary>"it" oppure "en".</summary>
    public string Lingua { get; set; } = "it";

    /// <summary>Cartella dati scelta dall'utente. null = %APPDATA%\.voltixclient</summary>
    public string? CartellaDati { get; set; }

    /// <summary>Id della voce scelta in versioni.json (es. "voltix-1.8.9").</summary>
    public string VersioneScelta { get; set; } = "voltix-1.8.9";

    /// <summary>Identificatore dell'account attivo (non è un token, è solo un nome interno).</summary>
    public string? AccountAttivo { get; set; }

    /// <summary>
    /// Funzioni online di Voltix (amici, cosmetici, logo accanto al nome). Se è false il launcher
    /// e la mod non contattano mai il server Voltix. Vedi docs/PRIVACY.md.
    /// </summary>
    public bool FunzioniOnline { get; set; } = true;

    /// <summary>
    /// "Resta su questa versione" (solo dalla pagina Developer): dopo un ritorno a una versione
    /// precedente il launcher non propone aggiornamenti finché non viene tolto.
    /// </summary>
    public bool RestaSuVersione { get; set; }

    /// <summary>
    /// Identificativo opaco (non è l'email) dell'ultimo account Microsoft entrato col browser:
    /// serve per riconoscere i developer anche quando Xbox o Minecraft danno errore.
    /// </summary>
    public string? UltimoAccountMicrosoft { get; set; }

    private static readonly JsonSerializerOptions Opzioni = new()
    {
        WriteIndented = true,
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
        DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull,
    };

    public static Impostazioni Carica(string file)
    {
        try
        {
            if (File.Exists(file))
                return Correggi(JsonSerializer.Deserialize<Impostazioni>(File.ReadAllText(file), Opzioni) ?? new());
        }
        catch
        {
            // File rovinato: ripartiamo dai valori normali.
        }
        return new Impostazioni();
    }

    public void Salva(string file)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(file)!);
        var temp = file + ".tmp";
        File.WriteAllText(temp, JsonSerializer.Serialize(Correggi(this), Opzioni));
        File.Move(temp, file, true);
    }

    /// <summary>Rimette nei limiti i valori strani (es. risoluzione 0x0).</summary>
    public static Impostazioni Correggi(Impostazioni i)
    {
        if (i.MemoriaMb != 0) i.MemoriaMb = Math.Clamp(i.MemoriaMb, 512, 32768);
        i.Larghezza = Math.Clamp(i.Larghezza, 640, 7680);
        i.Altezza = Math.Clamp(i.Altezza, 480, 4320);
        if (i.DopoAvvio is not ("chiudi" or "riduci" or "resta")) i.DopoAvvio = "riduci";
        if (i.Lingua is not ("it" or "en")) i.Lingua = "it";
        return i;
    }
}
