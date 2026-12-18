using System.Drawing;

namespace VoltixClient.ProvaInput;

/// <summary>Le prove, una dopo l'altra, come le farebbe un giocatore (tastiera e mouse veri).</summary>
public static partial class Scenari
{
    public static int Esegui(string scenario, Gioco g, Prova p, Osservatore? altro)
    {
        if (!p.Controlla("Il gioco si apre (finestra trovata)", g.TrovaFinestra(180))) return 1;
        if (!p.Controlla("Compare il menu principale Voltix", g.AspettaSchermata("VoltixMenuScreen", 120), g.Stato)) return 1;
        Thread.Sleep(1500);
        if (!p.Controlla("Il gioco è la finestra davanti", Input.PortaAllInizio(g.Finestra),
            "se un'altra finestra è davanti la prova non preme niente")) return 1;

        MenuPrincipale(g, p);
        if (!EntraInMondo(g, p)) return 1;
        Thread.Sleep(3000);
        MenuVoltix(g, p);
        TastiInPartita(g, p);
        if (altro != null) Nametag(g, p, altro);
        MenuClic(g, p);
        ModificaHud(g, p);
        EditorMirino(g, p);
        HurtCam(g, p);
        Freelook(g, p);
        PulsantiMenuPrincipale(g, p);
        return 0;
    }

    // ------------------------------------------------------------------ utilità

    private static Point? Centro(Gioco g, string nome, int secondi = 5) => g.Centro(nome, secondi);

    private static bool Clic(Gioco g, string nome, bool destro = false)
    {
        var c = Centro(g, nome);
        if (c == null) return false;
        Input.Clic(c.Value.X, c.Value.Y, destro);
        return true;
    }

    private static void Richiedi(bool ok, string cosa)
    {
        if (!ok) throw new InvalidOperationException("non trovo " + cosa);
    }

    private static bool ApriMenu(Gioco g)
    {
        if (g.Valore("schermata") == "ClickGuiScreen") return true;
        Input.Premi(Input.SHIFT_DESTRO);
        return g.AspettaSchermata("ClickGuiScreen", 5);
    }

    private static bool ChiudiMenu(Gioco g)
    {
        // Con la ricerca attiva il primo Esc toglie solo il cursore dalla casella (come per un giocatore):
        // premiamo Esc finché il menu si chiude, al massimo 3 volte.
        for (int i = 0; i < 3; i++)
        {
            if (g.Valore("schermata") == "nessuna") return true;
            Input.Premi(Input.ESC);
            if (g.AspettaSchermata("nessuna", 2)) return true;
        }
        return g.Valore("schermata") == "nessuna";
    }

    /// <summary>Come un giocatore: Ctrl+K, scrive il nome, clic destro sulla card → impostazioni.</summary>
    private static bool ApriImpostazioni(Gioco g, string id, string cerca)
    {
        if (!ApriMenu(g)) return false;
        if (g.Valore("pannello") == id) return true;
        Input.Combinazione(Input.CTRL, Input.K);
        Thread.Sleep(250);
        Input.Scrivi(cerca);
        if (!g.Aspetta(() => g.HaBersaglio("card:" + id), 5)) return false;
        Thread.Sleep(300);
        Clic(g, "card:" + id, destro: true);
        var ok = g.Aspetta(() => g.Valore("pannello") == id, 5);
        Thread.Sleep(400);
        return ok;
    }

    /// <summary>Chiude il pannello e cancella la ricerca.</summary>
    private static void ChiudiImpostazioni(Gioco g, int lettere)
    {
        Clic(g, "pannello:chiudi");
        g.Aspetta(() => g.Valore("pannello") == "-", 3);
        Input.Combinazione(Input.CTRL, Input.K);
        for (int i = 0; i < lettere; i++) { Input.Premi(Input.BACKSPACE, 30); Thread.Sleep(50); }
        Thread.Sleep(300);
    }

    private static bool Spenta(Gioco g, string id) => ("," + g.Valore("spente") + ",").Contains("," + id + ",");

    private static Point? TrovaPulsante(Gioco g, params string[] testi)
    {
        foreach (var t in testi)
        {
            var c = g.Centro("mc:" + t, 3);
            if (c != null) return c;
        }
        return null;
    }

    // ------------------------------------------------------------------ prove

    /// <summary>Shift destro nel menu principale NON deve aprire il menu Voltix.</summary>
    private static void MenuPrincipale(Gioco g, Prova p)
    {
        g.PulisciEventi();
        p.Passo("Shift destro nel menu principale: il menu Voltix NON si apre",
            () => Input.Premi(Input.SHIFT_DESTRO),
            () => g.Eventi().Any(e => e.StartsWith("tasto ")), 5);
        Thread.Sleep(500);
        p.Controlla("…la schermata resta il menu principale", g.Valore("schermata") == "VoltixMenuScreen",
            "tasti visti dal gioco: " + string.Join(", ", g.Eventi()));
    }

    /// <summary>Giocatore singolo → Crea nuovo mondo → Crea: entra in un mondo con clic veri.</summary>
    private static bool EntraInMondo(Gioco g, Prova p)
    {
        if (!p.Passo("Clic su Giocatore singolo", () => Richiedi(Clic(g, "menu:giocatore_singolo"), "Giocatore singolo"),
            () => g.Valore("schermata") == "SelectWorldScreen")) return false;
        var crea = TrovaPulsante(g, "Create New World", "Crea nuovo mondo");
        if (!p.Passo("Clic su Crea nuovo mondo", () => { Richiedi(crea != null, "Crea nuovo mondo"); Input.Clic(crea!.Value.X, crea.Value.Y); },
            () => g.Valore("schermata") == "CreateWorldScreen")) return false;
        Thread.Sleep(800);
        // Comandi attivi (per giorno, pace e, nella prova Hurt Cam, uno zombie)
        var altre = TrovaPulsante(g, "More World Options...", "Altre opzioni mondo...");
        if (altre != null)
        {
            Input.Clic(altre.Value.X, altre.Value.Y);
            Thread.Sleep(700);
            var trucchi = TrovaPulsante(g, "Allow Cheats: OFF", "Comandi: NO");
            if (trucchi != null) { Input.Clic(trucchi.Value.X, trucchi.Value.Y); Thread.Sleep(500); }
            p.Controlla("Altre opzioni: comandi attivi", TrovaPulsante(g, "Allow Cheats: ON", "Comandi: SÌ") != null,
                string.Join(", ", g.NomiBersagli().Where(n => n.StartsWith("mc:"))));
            var fatto = TrovaPulsante(g, "Done", "Fatto");
            if (fatto != null) { Input.Clic(fatto.Value.X, fatto.Value.Y); Thread.Sleep(700); }
        }
        var conferma = TrovaPulsante(g, "Create New World", "Crea nuovo mondo");
        if (!p.Passo("Clic su Crea: si entra nel mondo",
            () => { Richiedi(conferma != null, "il pulsante Crea"); Input.Clic(conferma!.Value.X, conferma.Value.Y); },
            () => g.Valore("mondo") == "si" && g.Valore("schermata") == "nessuna", 120)) return false;
        Thread.Sleep(2000);
        Comando(g, "/difficulty peaceful");
        Comando(g, "/time set 6000");
        Comando(g, "/gamerule doDaylightCycle false");
        // Il mondo è casuale: a volte si nasce in acqua. Così il giocatore della prova non annega e non brucia
        // (i colpi dello zombie nella prova Hurt Cam arrivano lo stesso).
        Comando(g, "/effect ProvaInput water_breathing 100000 0 true");
        Comando(g, "/effect ProvaInput fire_resistance 100000 0 true");
        // Bug trovato con queste prove: un carattere senza tasto (qui "/" e lettere accentate scritte
        // come caratteri Unicode) faceva chiudere il gioco. Ora la chat deve funzionare.
        p.Passo("Chat con lettere accentate (è à ù): il gioco non si chiude",
            () => Comando(g, "/say prova lettere accentate: è à ù"),
            () => !g.Finito && g.Valore("schermata") == "nessuna" && g.Valore("mondo") == "si", 5);
        return !g.Finito;
    }

    /// <summary>T apre la chat, scrive il comando, Invio.</summary>
    public static bool Comando(Gioco g, string testo)
    {
        Input.Premi(Input.T);
        if (!g.AspettaSchermata("ChatScreen", 5)) return false;
        Thread.Sleep(250);
        Input.ScriviTesto(testo);
        Thread.Sleep(150);
        Input.Premi(Input.INVIO);
        var ok = g.AspettaSchermata("nessuna", 5);
        Thread.Sleep(400);
        return ok;
    }

    /// <summary>In partita: Shift destro apre il menu Voltix (e resta aperto), Esc lo chiude.</summary>
    private static void MenuVoltix(Gioco g, Prova p)
    {
        g.PulisciEventi();
        var ok = p.Passo("Shift destro in partita: si apre il menu Voltix",
            () => Input.Premi(Input.SHIFT_DESTRO),
            () => g.Valore("schermata") == "ClickGuiScreen", 5);
        Thread.Sleep(1500);
        p.Controlla("…e resta aperto dopo 1,5 secondi", g.Valore("schermata") == "ClickGuiScreen",
            "tasti visti dal gioco: " + string.Join(", ", g.Eventi()) + " · foto: " + p.Foto("menu_aperto_dopo_1s"));
        if (!ok) return;
        p.Passo("Esc chiude il menu Voltix", () => Input.Premi(Input.ESC), () => g.Valore("schermata") == "nessuna", 5);
        Thread.Sleep(800);
        p.Controlla("…dopo Esc si è in partita (non nel menu di pausa)", g.Valore("schermata") == "nessuna", g.Stato);
        p.Passo("Shift destro di nuovo: si apre", () => Input.Premi(Input.SHIFT_DESTRO),
            () => g.Valore("schermata") == "ClickGuiScreen", 5);
        p.Passo("Shift destro con il menu aperto: si chiude", () => Input.Premi(Input.SHIFT_DESTRO),
            () => g.Valore("schermata") == "nessuna", 5);
    }

    /// <summary>H nasconde l'HUD, C tenuto premuto fa lo zoom, F5 cambia visuale.</summary>
    private static void TastiInPartita(Gioco g, Prova p)
    {
        p.Passo("H nasconde l'HUD", () => Input.Premi(Input.H), () => g.Valore("hud") == "no", 5);
        p.Passo("H di nuovo: l'HUD torna", () => Input.Premi(Input.H), () => g.Valore("hud") == "si", 5);
        var durante = false;
        string foto = "";
        p.Passo("C tenuto premuto: zoom", () => Input.Tieni(Input.C, () =>
        {
            durante = g.Aspetta(() => g.Valore("zoom") == "si", 5);
            Thread.Sleep(600);
            foto = p.Foto("zoom_con_c");
        }), () => durante && g.Valore("zoom") == "no", 5);
        p.Controlla("…lasciando C lo zoom finisce", g.Valore("zoom") == "no", "foto durante lo zoom: " + foto);
        p.Passo("F5: terza persona da dietro", () => Input.Premi(Input.F5), () => g.Valore("prospettiva") == "1", 5);
        p.Passo("F5: terza persona davanti", () => Input.Premi(Input.F5), () => g.Valore("prospettiva") == "2", 5);
        p.Passo("F5: torna in prima persona", () => Input.Premi(Input.F5), () => g.Valore("prospettiva") == "0", 5);
    }

    /// <summary>Developer finto: in F5 corona, logo e nome; con "Mostra la mia corona" spento la corona sparisce per tutti.</summary>
    private static void Nametag(Gioco g, Prova p, Osservatore altro)
    {
        p.Controlla("La mod è collegata al server Voltix (sessione dal launcher)",
            g.Aspetta(() => g.Valore("voltix") == "si", 20), string.Join(" | ", g.RigheCon("Server Voltix: ").Select(Pulito)));
        Input.Premi(Input.F5); Thread.Sleep(300); Input.Premi(Input.F5);
        p.Controlla("F5 davanti: sul proprio nametag corona, logo e nome",
            g.Aspetta(() => g.Valore("prospettiva") == "2" && g.Valore("logo") == "si" && g.Valore("corona") == "si", 10),
            g.Stato + " · foto: " + p.Foto("nametag_corona_logo"));
        p.Controlla("Un altro giocatore Voltix vede la corona", altro.VedeCorona() == true);
        Input.Premi(Input.F5);
        g.Aspetta(() => g.Valore("prospettiva") == "0", 3);

        // Menu Voltix → Nametag (clic destro sulla card) → "Mostra la mia corona"
        p.Passo("Ctrl+K \"nametag\" e clic destro sulla card: si aprono le impostazioni",
            () => Richiedi(ApriImpostazioni(g, "nametag", "nametag"), "la card Nametag"),
            () => g.Valore("pannello") == "nametag", 5);
        p.Passo("Clic su \"Mostra la mia corona\": spenta", () => Richiedi(Clic(g, "imp:mostra_mia_corona"), "interruttore corona"),
            () => g.Valore("corona") == "no", 5);
        Thread.Sleep(1500);
        p.Controlla("…il server l'ha salvata: un altro giocatore Voltix NON vede più la corona", altro.VedeCorona() == false);
        ChiudiImpostazioni(g, "nametag".Length);
        ChiudiMenu(g);
        Input.Premi(Input.F5); Thread.Sleep(300); Input.Premi(Input.F5);
        p.Controlla("F5 davanti: niente corona, logo e nome sì",
            g.Aspetta(() => g.Valore("prospettiva") == "2" && g.Valore("corona") == "no" && g.Valore("logo") == "si", 10),
            g.Stato + " · foto: " + p.Foto("nametag_senza_corona"));
        Input.Premi(Input.F5);
        g.Aspetta(() => g.Valore("prospettiva") == "0", 3);
        Richiedi(ApriMenu(g), "il menu Voltix");
        Richiedi(ApriImpostazioni(g, "nametag", "nametag"), "la card Nametag");
        p.Passo("Clic di nuovo: la corona torna", () => Richiedi(Clic(g, "imp:mostra_mia_corona"), "interruttore corona"),
            () => g.Valore("corona") == "si", 5);
        Thread.Sleep(1500);
        p.Controlla("…un altro giocatore Voltix rivede la corona", altro.VedeCorona() == true);
        ChiudiImpostazioni(g, "nametag".Length);
        ChiudiMenu(g);
    }

    private static string Pulito(string riga)
    {
        var i = riga.IndexOf("Server Voltix", StringComparison.Ordinal);
        var r = i >= 0 ? riga[i..] : riga;
        var j = r.IndexOf("]]>", StringComparison.Ordinal);
        return j >= 0 ? r[..j] : r;
    }

    /// <summary>Ctrl+K, clic sulle card, clic destro, cursore trascinato.</summary>
    private static void MenuClic(Gioco g, Prova p)
    {
        Richiedi(ApriMenu(g), "il menu Voltix");
        Thread.Sleep(500);
        p.Passo("Ctrl+K e scrivo \"free\": restano solo le mod che c'entrano", () =>
        {
            Input.Combinazione(Input.CTRL, Input.K);
            Thread.Sleep(300);
            Input.Scrivi("free");
        }, () => g.HaBersaglio("card:freelook") && !g.HaBersaglio("card:fps"), 5);
        p.Passo("Cancello la ricerca: tornano tutte", () =>
        {
            for (int i = 0; i < 4; i++) { Input.Premi(Input.BACKSPACE, 40); Thread.Sleep(60); }
        }, () => g.HaBersaglio("card:fps"), 5);

        Input.Combinazione(Input.CTRL, Input.K);
        Thread.Sleep(200);
        Input.Scrivi("free");
        g.Aspetta(() => g.HaBersaglio("card:freelook"), 5);
        Thread.Sleep(300);
        var primaAccesa = !Spenta(g, "freelook");
        p.Passo("Clic sulla card Freelook: si " + (primaAccesa ? "spegne" : "accende"), () => Richiedi(Clic(g, "card:freelook"), "card Freelook"),
            () => Spenta(g, "freelook") == primaAccesa, 5);
        p.Passo("Clic di nuovo: torna come prima", () => Richiedi(Clic(g, "card:freelook"), "card Freelook"),
            () => Spenta(g, "freelook") != primaAccesa, 5);
        if (Spenta(g, "freelook")) Clic(g, "card:freelook"); // per la prova del tasto Freelook la vogliamo accesa
        g.Aspetta(() => !Spenta(g, "freelook"), 3);
        // Dopo il clic sulla card la casella di ricerca non ha più il cursore: Ctrl+K e poi cancello
        Input.Combinazione(Input.CTRL, Input.K);
        Thread.Sleep(200);
        for (int i = 0; i < 4; i++) { Input.Premi(Input.BACKSPACE, 30); Thread.Sleep(50); }
        Thread.Sleep(300);

        p.Passo("Ctrl+K \"zoom\" e clic destro sulla card Zoom: si aprono le impostazioni",
            () => Richiedi(ApriImpostazioni(g, "zoom", "zoom"), "la card Zoom"),
            () => g.Valore("pannello") == "zoom", 5);
        Thread.Sleep(400);
        g.PulisciEventi();
        var barra = g.Area("cursore:livello_zoom");
        p.Passo("Trascino il cursore \"Livello zoom\" fino in fondo a destra", () =>
        {
            Richiedi(barra != null, "il cursore Livello zoom");
            var b = barra!.Value;
            Input.Trascina(b.X + b.Width / 2, b.Y + b.Height / 2, b.Right + 30, b.Y + b.Height / 2);
        }, () => g.Eventi().Any(e => e == "imp livello_zoom = 10.0"), 5);
        p.Passo("…e poi tutto a sinistra", () =>
        {
            var b = barra!.Value;
            Input.Trascina(b.Right - 2, b.Y + b.Height / 2, b.X - 30, b.Y + b.Height / 2);
        }, () => g.Eventi().Any(e => e == "imp livello_zoom = 2.0"), 5);
        // Lo rimettiamo com'era (4) trascinando a un quarto: (4-2)/(10-2) = 25%
        var bb = barra!.Value;
        Input.Trascina(bb.X + 2, bb.Y + bb.Height / 2, bb.X + bb.Width / 4, bb.Y + bb.Height / 2);
        p.Passo("Chiudo il pannello", () => Richiedi(Clic(g, "pannello:chiudi"), "la X del pannello"),
            () => g.Valore("pannello") == "-", 5);
        ChiudiImpostazioni(g, "zoom".Length);
    }

    /// <summary>"Modifica HUD": trascino l'FPS in un altro punto.</summary>
    private static void ModificaHud(Gioco g, Prova p)
    {
        Richiedi(ApriMenu(g), "il menu Voltix");
        if (!p.Passo("Clic su \"Modifica HUD\"", () => Richiedi(Clic(g, "menu:modifica_hud"), "Modifica HUD"),
            () => g.Valore("schermata") == "HudEditorScreen", 5)) return;
        Thread.Sleep(500);
        g.PulisciEventi();
        var fps = g.Area("hud:fps");
        p.Passo("Trascino l'elemento FPS verso il centro", () =>
        {
            Richiedi(fps != null, "l'elemento FPS");
            var c = g.CentroFinestra();
            var f = fps!.Value;
            // Destinazione sempre lontana da dove si trova (a destra se è a sinistra del centro, e viceversa)
            int dx = f.X + f.Width / 2 < c.X ? 250 : -250;
            Input.Trascina(f.X + f.Width / 2, f.Y + f.Height / 2, f.X + f.Width / 2 + dx, f.Y + f.Height / 2 + 60, 30);
        }, () => g.Eventi().Any(e => e.StartsWith("posizione fps ")), 5);
        var nuova = g.Area("hud:fps", 2);
        p.Controlla("…l'FPS è davvero spostato", nuova != null && fps != null && Math.Abs(nuova.Value.X - fps.Value.X) > 50,
            $"prima {fps} dopo {nuova}");
        // Lo rimetto dov'era
        if (nuova != null && fps != null)
            Input.Trascina(nuova.Value.X + nuova.Value.Width / 2, nuova.Value.Y + nuova.Value.Height / 2,
                fps.Value.X + fps.Value.Width / 2, fps.Value.Y + fps.Value.Height / 2, 30);
        p.Passo("Clic su \"Fatto\": si torna al menu", () => Richiedi(Clic(g, "hud:fatto"), "Fatto"),
            () => g.Valore("schermata") != "HudEditorScreen", 5);
        ChiudiMenu(g);
        g.AspettaSchermata("nessuna", 3);
    }

    /// <summary>Tenendo premuto Alt sinistro si guarda intorno (Freelook).</summary>
    private static void Freelook(Gioco g, Prova p)
    {
        var visto = false;
        p.Passo("Alt sinistro tenuto premuto: Freelook", () => Input.Tieni(Input.ALT, () =>
        {
            visto = g.Aspetta(() => g.Valore("freelook") == "si", 5);
            var c = g.CentroFinestra();
            Input.Muovi(c.X + 200, c.Y);
            Thread.Sleep(400);
        }), () => visto && g.Valore("freelook") == "no", 5);
    }

    /// <summary>Esc → Salva ed esci → menu principale: Multigiocatore, Opzioni, X.</summary>
    private static void PulsantiMenuPrincipale(Gioco g, Prova p)
    {
        Input.Premi(Input.ESC);
        if (!g.AspettaSchermata("GameMenuScreen", 5)) { p.Controlla("Esc apre il menu di pausa", false, g.Stato); return; }
        var esci = TrovaPulsante(g, "Save and Quit to Title", "Salva ed esci al titolo");
        if (!p.Passo("Salva ed esci: si torna al menu principale Voltix",
            () => { Richiedi(esci != null, "Salva ed esci"); Input.Clic(esci!.Value.X, esci.Value.Y); },
            () => g.Valore("schermata") == "VoltixMenuScreen", 30)) return;
        Thread.Sleep(1000);
        p.Passo("Clic su Multigiocatore", () => Richiedi(Clic(g, "menu:multigiocatore"), "Multigiocatore"),
            () => g.Valore("schermata") == "MultiplayerScreen", 5);
        var annulla = TrovaPulsante(g, "Cancel", "Annulla");
        p.Passo("Annulla: si torna al menu principale", () => { Richiedi(annulla != null, "Annulla"); Input.Clic(annulla!.Value.X, annulla.Value.Y); },
            () => g.Valore("schermata") == "VoltixMenuScreen", 5);
        Thread.Sleep(800);
        p.Passo("Clic su Opzioni", () => Richiedi(Clic(g, "menu:opzioni"), "Opzioni"),
            () => g.Valore("schermata") == "SettingsScreen", 5);
        var fatto = TrovaPulsante(g, "Done", "Fatto");
        p.Passo("Fatto: si torna al menu principale", () => { Richiedi(fatto != null, "Fatto"); Input.Clic(fatto!.Value.X, fatto.Value.Y); },
            () => g.Valore("schermata") == "VoltixMenuScreen", 5);
        Thread.Sleep(800);
        // Qui niente foto "dopo": la finestra del gioco non c'è più (davanti torna un altro programma).
        var prima = p.Foto("clic_sulla_x_prima");
        Richiedi(Clic(g, "menu:chiudi"), "la X");
        var chiuso = g.Aspetta(() => g.Finito, 20);
        p.Controlla("Clic sulla X: il gioco si chiude", chiuso && g.LogContiene("Stopping!"), "processo del gioco finito: " + (chiuso ? "sì" : "no") + " · foto: " + prima);
    }
}

/// <summary>Un secondo giocatore Voltix FINTO sul server locale: guarda se vede la corona del giocatore della prova.</summary>
public sealed class Osservatore(string server, string token, string uuidDaGuardare)
{
    public bool? VedeCorona()
    {
        using var http = new HttpClient();
        var req = new HttpRequestMessage(HttpMethod.Post, server + "/v1/utenti/controlla")
        {
            Content = new StringContent($"{{\"uuids\":[\"{uuidDaGuardare}\"]}}", System.Text.Encoding.UTF8, "application/json"),
        };
        req.Headers.Authorization = new System.Net.Http.Headers.AuthenticationHeaderValue("Bearer", token);
        var testo = http.Send(req).Content.ReadAsStringAsync().GetAwaiter().GetResult();
        var voce = System.Text.Json.Nodes.JsonNode.Parse(testo)?["voltix"]?[uuidDaGuardare];
        if (voce == null) return null;
        return voce["corona"]?.GetValue<bool>() ?? false;
    }
}
