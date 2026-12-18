using System.Drawing;

namespace VoltixClient.ProvaInput;

// Prove 2.0.4 con input veri: editor del mirino e Hurt Cam.
public static partial class Scenari
{
    /// <summary>Il centro (sullo schermo) della cella x,y della griglia dell'editor (15x15).</summary>
    private static Point Cella(Rectangle griglia, int x, int y)
    {
        double c = griglia.Width / 15.0;
        return new Point(griglia.X + (int)((x + 0.5) * c), griglia.Y + (int)((y + 0.5) * c));
    }

    /// <summary>Le celle piene secondo l'ultimo evento "mirino celle=…" del gioco.</summary>
    private static HashSet<string>? Celle(Gioco g)
    {
        var ultimo = g.Eventi().LastOrDefault(e => e.StartsWith("mirino celle=", StringComparison.Ordinal));
        if (ultimo == null) return null;
        return [.. ultimo["mirino celle=".Length..].Split(' ', StringSplitOptions.RemoveEmptyEntries)];
    }

    private static bool HaCelle(Gioco g, params string[] celle) => Celle(g) is { } c && celle.All(c.Contains);

    private static string Testo(HashSet<string>? c) => c == null ? "(nessun evento)" : c.Count == 0 ? "(vuoto)" : string.Join(" ", c.Order());

    /// <summary>Legge gli appunti di Windows (serve un thread STA).</summary>
    private static string Appunti()
    {
        string testo = "";
        var t = new Thread(() => { try { testo = System.Windows.Forms.Clipboard.GetText(); } catch { } });
        t.SetApartmentState(ApartmentState.STA);
        t.Start();
        t.Join(3000);
        return testo;
    }

    private static bool Magenta(Color c) => c.R > 180 && c.G < 90 && c.B > 180;

    /// <summary>
    /// Confronta il mirino disegnato in partita con il disegno: per ogni cella, il pixel sullo schermo
    /// deve essere magenta se la cella è piena e NON magenta se è vuota. Restituisce gli errori.
    /// </summary>
    private static (int errori, string dettaglio) ConfrontaMirino(Bitmap foto, HashSet<string> piene, int s)
    {
        int x0 = (foto.Width - 15 * s) / 2, y0 = (foto.Height - 15 * s) / 2;
        int errori = 0;
        var sbagliate = new List<string>();
        for (int y = 0; y < 15; y++)
            for (int x = 0; x < 15; x++)
            {
                var piena = piene.Contains($"{x},{y}");
                var c = foto.GetPixel(x0 + x * s + s / 2, y0 + y * s + s / 2);
                if (Magenta(c) != piena) { errori++; if (sbagliate.Count < 8) sbagliate.Add($"{x},{y}"); }
            }
        return (errori, errori == 0 ? "tutte le 225 celle tornano" : $"{errori} celle diverse: {string.Join(" ", sbagliate)}");
    }

    /// <summary>Editor del mirino: penna, gomma, linea, cerchio, specchio a quadranti, salva, copia/incolla, mirino in partita.</summary>
    private static void EditorMirino(Gioco g, Prova p)
    {
        Richiedi(ApriMenu(g), "il menu Voltix");
        Thread.Sleep(400);
        if (!p.Passo("Clic sulla pagina \"Mirino\"", () => Richiedi(Clic(g, "pagina:mirino"), "la pagina Mirino"),
            () => g.HaBersaglio("mirino:griglia"), 5)) return;
        Thread.Sleep(500);
        var gr = g.Area("mirino:griglia");
        Richiedi(gr != null, "la griglia");
        var griglia = gr!.Value;
        void Clicca(int x, int y, bool destro = false) { var c = Cella(griglia, x, y); Input.Clic(c.X, c.Y, destro); Thread.Sleep(250); }
        void Strumento(string id) { Richiedi(Clic(g, "mirino:strumento:" + id), "lo strumento " + id); Thread.Sleep(250); }
        void Specchio(string id) { Richiedi(Clic(g, "mirino:specchio:" + id), "lo specchio " + id); Thread.Sleep(250); }

        g.PulisciEventi();
        p.Passo("Pulisci: la griglia si svuota", () => Richiedi(Clic(g, "mirino:pulisci"), "Pulisci"),
            () => Celle(g) is { Count: 0 }, 5);

        p.Passo("Colore: scrivo FF00FF nel campo e premo Invio", () =>
        {
            Richiedi(Clic(g, "mirino:colore"), "il campo colore");
            Thread.Sleep(250);
            for (int i = 0; i < 9; i++) { Input.Premi(Input.BACKSPACE, 30); Thread.Sleep(40); }
            Input.ScriviTesto("FF00FF");
            Thread.Sleep(150);
            Input.Premi(Input.INVIO);
        }, () => g.Eventi().Any(e => e.StartsWith("imp colore_penna = ", StringComparison.Ordinal)), 5);

        Strumento("penna");
        Specchio("nessuno");
        p.Passo("Penna: clic sinistro sulla cella centrale (7,7)", () => Clicca(7, 7),
            () => Celle(g) is { Count: 1 } c && c.Contains("7,7"), 5);
        p.Passo("Clic destro sulla stessa cella: si cancella", () => Clicca(7, 7, destro: true),
            () => Celle(g) is { Count: 0 }, 5);
        p.Passo("Annulla: la cella torna", () => Richiedi(Clic(g, "mirino:annulla"), "Annulla"),
            () => Celle(g) is { Count: 1 } c && c.Contains("7,7"), 5);

        Strumento("linea");
        p.Passo("Linea: trascino da (0,0) a (3,3)", () =>
        {
            var a = Cella(griglia, 0, 0); var b = Cella(griglia, 3, 3);
            Input.Trascina(a.X, a.Y, b.X, b.Y, 15);
        }, () => HaCelle(g, "0,0", "1,1", "2,2", "3,3"), 5);

        Strumento("cerchio");
        p.Passo("Cerchio: trascino dal centro (7,7) a (10,7)", () =>
        {
            var a = Cella(griglia, 7, 7); var b = Cella(griglia, 10, 7);
            Input.Trascina(a.X, a.Y, b.X, b.Y, 15);
        }, () => HaCelle(g, "10,7", "4,7", "7,10", "7,4"), 5);

        Strumento("penna");
        Specchio("quadranti");
        p.Passo("Specchio a quadranti + penna su (1,12): compaiono 4 celle", () => Clicca(1, 12),
            () => HaCelle(g, "1,12", "13,12", "1,2", "13,2"), 5);
        Specchio("nessuno");
        var disegno = Celle(g) ?? [];
        p.Controlla("Disegno finale", disegno.Count > 10, Testo(disegno) + " · foto: " + p.Foto("editor_mirino"));

        p.Passo("Salva: il mirino finisce nella lista dei salvati", () => Richiedi(Clic(g, "mirino:salva"), "Salva"),
            () => g.Eventi().Contains("avviso voltix.mirino.salvato") && g.HaBersaglio("mirino:salvato:0"), 5);
        p.Passo("Copia: negli appunti c'è il codice del mirino", () => Richiedi(Clic(g, "mirino:copia"), "Copia"),
            () => Appunti().StartsWith("VOLTIX-MIRINO-1:", StringComparison.Ordinal), 5);
        p.Passo("Pulisci", () => Richiedi(Clic(g, "mirino:pulisci"), "Pulisci"), () => Celle(g) is { Count: 0 }, 5);
        p.Passo("Incolla: torna esattamente il disegno copiato", () => Richiedi(Clic(g, "mirino:incolla"), "Incolla"),
            () => Celle(g) is { } c && c.SetEquals(disegno), 5);
        Clic(g, "mirino:pulisci");
        Thread.Sleep(300);
        p.Passo("Clic sull'anteprima salvata: torna il disegno salvato", () => Richiedi(Clic(g, "mirino:salvato:0"), "l'anteprima salvata"),
            () => Celle(g) is { } c && c.SetEquals(disegno), 5);

        g.PulisciEventi();
        p.Passo("Interruttore \"Usa mirino personalizzato\": acceso", () => Richiedi(Clic(g, "mirino:usa"), "l'interruttore"),
            () => g.Eventi().Contains("imp usa_mirino_personalizzato = true"), 5);
        ChiudiMenu(g);
        Thread.Sleep(1200);

        // In partita: il mirino sullo schermo deve essere uguale al disegno, centrato (2 pixel per cella)
        using (var foto = p.FotoInMemoria())
        {
            var (errori, dettaglio) = ConfrontaMirino(foto, disegno, 2);
            p.Controlla("In partita il mirino è uguale al disegno e centrato", errori == 0, dettaglio + " · foto: " + p.Foto("mirino_in_partita"));
        }
        Input.Premi(Input.F5);
        g.Aspetta(() => g.Valore("prospettiva") == "1", 5);
        Thread.Sleep(800);
        using (var foto = p.FotoInMemoria())
        {
            var (errori, dettaglio) = ConfrontaMirino(foto, disegno, 2);
            p.Controlla("In terza persona (\"Mostra in terza persona\" acceso) il mirino c'è", errori == 0, dettaglio + " · foto: " + p.Foto("mirino_terza_persona"));
        }
        // Spengo "Mostra in terza persona" dall'editor: in F5 il mirino sparisce
        Richiedi(ApriMenu(g), "il menu Voltix");
        Clic(g, "pagina:mirino");
        g.Aspetta(() => g.HaBersaglio("mirino:griglia"), 5);
        Thread.Sleep(400);
        g.PulisciEventi();
        p.Passo("Spengo \"Mostra in terza persona\"", () => Richiedi(Clic(g, "imp:mostra_terza_persona"), "l'interruttore Mostra in terza persona"),
            () => g.Eventi().Contains("imp mostra_terza_persona = false"), 5);
        ChiudiMenu(g);
        Thread.Sleep(1000);
        using (var foto = p.FotoInMemoria())
        {
            var (errori, _) = ConfrontaMirino(foto, [], 2);
            p.Controlla("…in terza persona il mirino non c'è più", errori == 0, "foto: " + p.Foto("mirino_terza_persona_spento"));
        }
        // Lo riaccendo e torno in prima persona
        Richiedi(ApriMenu(g), "il menu Voltix");
        Clic(g, "pagina:mirino");
        g.Aspetta(() => g.HaBersaglio("mirino:griglia"), 5);
        Thread.Sleep(400);
        Clic(g, "imp:mostra_terza_persona");
        Thread.Sleep(300);
        ChiudiMenu(g);
        Input.Premi(Input.F5);
        Thread.Sleep(300);
        Input.Premi(Input.F5);
        g.Aspetta(() => g.Valore("prospettiva") == "0", 5);
    }

    /// <summary>
    /// Osserva il gioco per qualche secondo: quante volte il giocatore viene colpito e la più grande
    /// inclinazione della visuale (gradi) mentre è colpito.
    /// </summary>
    private static (int colpi, int massimo, string foto) Osserva(Gioco g, Prova p, int secondi, string nomeFoto)
    {
        int colpi = 0, massimo = 0;
        string foto = "";
        var prima = false;
        var fine = DateTime.UtcNow.AddSeconds(secondi);
        while (DateTime.UtcNow < fine && colpi < 4)
        {
            Input.Controlla();
            var colpito = g.Valore("colpito") == "si";
            if (colpito && !prima)
            {
                colpi++;
                if (foto.Length == 0) { Thread.Sleep(60); foto = p.Foto(nomeFoto); }
            }
            if (colpito && int.TryParse(g.Valore("inclinazione"), out var i)) massimo = Math.Max(massimo, Math.Abs(i));
            prima = colpito;
            Thread.Sleep(20);
        }
        return (colpi, massimo, foto);
    }

    /// <summary>Cambia l'intensità della Hurt Cam trascinando il cursore fino in fondo (0% o 100%).</summary>
    private static bool Intensita(Gioco g, Prova p, bool massima)
    {
        g.PulisciEventi();
        var ok = p.Passo($"Hurt Cam: trascino \"Intensità\" a {(massima ? "100" : "0")}%", () =>
        {
            var barra = g.Area("cursore:intensita");
            Richiedi(barra != null, "il cursore Intensità");
            var b = barra!.Value;
            int y = b.Y + b.Height / 2;
            if (massima) Input.Trascina(b.X + b.Width / 2, y, b.Right + 30, y);
            else Input.Trascina(b.X + b.Width / 2, y, b.X - 30, y);
        }, () => g.Eventi().Contains(massima ? "imp intensita = 100.0" : "imp intensita = 0.0"), 5);
        return ok;
    }

    /// <summary>Hurt Cam: accesa, a 0% la visuale non si inclina quando uno zombie ti colpisce, a 100% sì.</summary>
    private static void HurtCam(Gioco g, Prova p)
    {
        if (!p.Passo("Ctrl+K \"hurt\" e clic destro sulla card Hurt Cam: impostazioni",
            () => Richiedi(ApriImpostazioni(g, "hurt_cam", "hurt"), "la card Hurt Cam"),
            () => g.Valore("pannello") == "hurt_cam", 5)) return;
        if (Spenta(g, "hurt_cam"))
            p.Passo("Accendo la Hurt Cam", () => Richiedi(Clic(g, "pannello:interruttore"), "l'interruttore"),
                () => !Spenta(g, "hurt_cam"), 5);
        Intensita(g, p, massima: false);
        p.Controlla("Anteprima della Hurt Cam nel pannello", true, "foto: " + p.Foto("hurt_cam_anteprima"));
        ChiudiImpostazioni(g, "hurt".Length);
        ChiudiMenu(g);

        // Niente "@" nei comandi: in 1.8.9 un "@" scritto come carattere (senza tasto) viene preso per F6
        // (il tasto di Twitch) e si apre una schermata di errore. Usiamo il nome del giocatore.
        Comando(g, "/effect ProvaInput regeneration 120 4");
        void Zombie()
        {
            Comando(g, "/difficulty easy");
            Comando(g, "/summon Zombie ~2 ~ ~ {Equipment:[{},{},{},{},{id:leather_helmet,Count:1}]}");
        }
        void Via() => Comando(g, "/difficulty peaceful"); // in Pace gli zombie spariscono

        Zombie();
        var (colpi0, max0, foto0) = Osserva(g, p, 20, "hurt_cam_0_colpito");
        Via();
        p.Controlla("Hurt Cam 0%: lo zombie colpisce il giocatore", colpi0 > 0, $"colpi visti: {colpi0}");
        p.Controlla("Hurt Cam 0%: la visuale NON si inclina", colpi0 > 0 && max0 == 0, $"inclinazione massima {max0}° · foto: {foto0}");

        if (ApriImpostazioni(g, "hurt_cam", "hurt"))
        {
            Intensita(g, p, massima: true);
            ChiudiImpostazioni(g, "hurt".Length);
        }
        ChiudiMenu(g);
        Zombie();
        var (colpi1, max1, foto1) = Osserva(g, p, 20, "hurt_cam_100_colpito");
        Via();
        p.Controlla("Hurt Cam 100%: lo zombie colpisce il giocatore", colpi1 > 0, $"colpi visti: {colpi1}");
        p.Controlla("Hurt Cam 100%: la visuale si inclina come in vanilla", max1 >= 5, $"inclinazione massima {max1}° (vanilla arriva a 14°) · foto: {foto1}");
        Comando(g, "/difficulty peaceful");

        // La rimetto com'era: spenta e al 50%
        if (ApriImpostazioni(g, "hurt_cam", "hurt"))
        {
            var b = g.Area("cursore:intensita");
            if (b != null) Input.Trascina(b.Value.Right - 2, b.Value.Y + b.Value.Height / 2, b.Value.X + b.Value.Width / 2, b.Value.Y + b.Value.Height / 2);
            Thread.Sleep(300);
            if (!Spenta(g, "hurt_cam")) Clic(g, "pannello:interruttore");
            Thread.Sleep(300);
            ChiudiImpostazioni(g, "hurt".Length);
        }
        ChiudiMenu(g);
    }
}
