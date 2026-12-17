// Installer e disinstallatore di VoltixClient, scritti in C# (.NET Framework 4.5+, già presente in Windows):
// così non serve installare niente prima e non servono permessi da amministratore.
//
// Lo stesso file produce due programmi (vedi tools\costruisci.ps1):
//   VoltixClient-Setup-2.0.1.exe   installer: contiene il programma come risorsa "programma.zip"
//   Disinstalla.exe                lo stesso programma senza pacchetto: col nome "Disinstalla" disinstalla
//
// Opzioni da riga di comando (per le prove automatiche e per gli aggiornamenti del launcher):
//   /silenzioso                    nessuna finestra; il disinstallatore tiene mondi e screenshot
//   /avvia                         (solo installer) alla fine riapre VoltixClient
//   /cancella-mondi                (solo disinstallatore, con /silenzioso) non tiene mondi e screenshot

using System;
using System.Collections.Generic;
using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Win32;

[assembly: AssemblyTitle("Installazione di VoltixClient")]
[assembly: AssemblyDescription("Installa e disinstalla VoltixClient")]
[assembly: AssemblyCompany("VoltixClient")]
[assembly: AssemblyProduct("VoltixClient")]
[assembly: AssemblyCopyright("Copyright (c) 2026 VoltixClient - Licenza MIT")]
[assembly: AssemblyVersion("2.0.1.0")]
[assembly: AssemblyFileVersion("2.0.1.0")]
[assembly: AssemblyInformationalVersion("2.0.1")]

namespace VoltixClient.Installazione
{
    static class Comune
    {
        public const string VERSIONE = "2.0.1";
        public const string CHIAVE_DISINSTALLA = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\VoltixClient";
        /// <summary>Dove la versione 1.x (con Prism) teneva il gioco, dentro la cartella del programma.</summary>
        public const string VECCHIA_ISTANZA = @"Prism\instances\VoltixClient\.minecraft";
        public const string CARTELLA_SALVATAGGI = "VoltixClient - mondi e screenshot";

        public static readonly Color BLU_NOTTE = Color.FromArgb(0x0B, 0x11, 0x20);
        public static readonly Color AZZURRO = Color.FromArgb(0x38, 0xBD, 0xF8);
        public static readonly Color GRIGIO = Color.FromArgb(0xB8, 0xC2, 0xD3);
        public static readonly Color GRIGIO_SCURO = Color.FromArgb(0x1C, 0x26, 0x38);

        public static bool silenzioso;

        /// <summary>La cartella di installazione: %LOCALAPPDATA%\VoltixClient (solo per questo utente).</summary>
        public static string CartellaProgramma()
        {
            return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "VoltixClient");
        }

        /// <summary>I dati del gioco (scaricati dal launcher): %APPDATA%\.voltixclient</summary>
        public static string CartellaDati()
        {
            return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".voltixclient");
        }

        /// <summary>
        /// La cartella dati scelta nel launcher (impostazioni.json, "cartellaDati"), oppure quella predefinita.
        /// </summary>
        public static string CartellaDatiScelta()
        {
            try
            {
                string file = Path.Combine(CartellaDati(), "launcher", "impostazioni.json");
                if (File.Exists(file))
                {
                    var m = System.Text.RegularExpressions.Regex.Match(File.ReadAllText(file),
                        "\"cartellaDati\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
                    if (m.Success)
                    {
                        string c = System.Text.RegularExpressions.Regex.Unescape(m.Groups[1].Value);
                        if (Path.IsPathRooted(c) && Directory.Exists(c)) return c;
                    }
                }
            }
            catch { }
            return CartellaDati();
        }

        /// <summary>La scelta attuale sulle funzioni online (se VoltixClient era già installato), altrimenti sì.</summary>
        public static bool FunzioniOnlineAttuali()
        {
            try
            {
                string file = Path.Combine(CartellaDati(), "launcher", "impostazioni.json");
                if (File.Exists(file) && System.Text.RegularExpressions.Regex.IsMatch(File.ReadAllText(file), "\"funzioniOnline\"\\s*:\\s*false"))
                    return false;
            }
            catch { }
            return true;
        }

        /// <summary>Lascia la scelta al launcher, che la legge al primo avvio (launcher\scelta-installazione.json).</summary>
        public static void SalvaSceltaOnline(bool attive)
        {
            try
            {
                string cartella = Path.Combine(CartellaDati(), "launcher");
                Directory.CreateDirectory(cartella);
                File.WriteAllText(Path.Combine(cartella, "scelta-installazione.json"),
                    "{\"funzioniOnline\": " + (attive ? "true" : "false") + "}");
            }
            catch { }
        }

        public static string IconaDesktop()
        {
            return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), "VoltixClient.lnk");
        }

        public static string IconaStart()
        {
            return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), "VoltixClient.lnk");
        }

        /// <summary>Programmi (launcher VoltixClient, vecchio Prism) che stanno girando dalla cartella installata.</summary>
        public static List<string> ProgrammiAperti(string cartella)
        {
            var aperti = new List<string>();
            string radice = cartella.TrimEnd('\\') + "\\";
            int mio = Process.GetCurrentProcess().Id;
            foreach (var p in Process.GetProcesses())
            {
                try
                {
                    if (p.Id == mio) continue;
                    string percorso = p.MainModule.FileName;
                    if (percorso.StartsWith(radice, StringComparison.OrdinalIgnoreCase)
                        && !percorso.EndsWith("Disinstalla.exe", StringComparison.OrdinalIgnoreCase))
                    {
                        aperti.Add(Path.GetFileName(percorso));
                    }
                }
                catch
                {
                    // processi di sistema o di altri utenti: non ci interessano
                }
            }
            return aperti;
        }

        /// <summary>Chiede di chiudere VoltixClient/Minecraft finché sono aperti. False = l'utente rinuncia.</summary>
        public static bool AspettaChiusura(string cartella)
        {
            while (true)
            {
                var aperti = ProgrammiAperti(cartella);
                if (aperti.Count == 0) return true;
                if (silenzioso)
                {
                    // Aggiornamento automatico: il launcher si sta chiudendo, aspettiamo fino a 30 secondi.
                    for (int i = 0; i < 60 && ProgrammiAperti(cartella).Count > 0; i++) System.Threading.Thread.Sleep(500);
                    return ProgrammiAperti(cartella).Count == 0;
                }
                var r = MessageBox.Show("VoltixClient o Minecraft sono ancora aperti (" + string.Join(", ", aperti.ToArray()) + ").\n\n" +
                    "Chiudi il gioco e premi Riprova.", "VoltixClient", MessageBoxButtons.RetryCancel, MessageBoxIcon.Warning);
                if (r != DialogResult.Retry) return false;
            }
        }

        public static void Messaggio(string testo, MessageBoxIcon icona)
        {
            if (!silenzioso) MessageBox.Show(testo, "VoltixClient", MessageBoxButtons.OK, icona);
            else Console.Error.WriteLine(testo);
        }

        public static Image Logo()
        {
            var flusso = Assembly.GetExecutingAssembly().GetManifestResourceStream("logo.png");
            return flusso == null ? null : Image.FromStream(flusso);
        }

        /// <summary>Finestra con i colori di VoltixClient, logo e titolo.</summary>
        public static Form NuovaFinestra(string titolo, string sottotitolo, out Panel corpo)
        {
            var f = new Form
            {
                Text = "VoltixClient",
                FormBorderStyle = FormBorderStyle.FixedSingle,
                MaximizeBox = false,
                StartPosition = FormStartPosition.CenterScreen,
                BackColor = BLU_NOTTE,
                ForeColor = Color.White,
                Font = new Font("Segoe UI", 10f),
                AutoScaleMode = AutoScaleMode.Dpi,
                AutoScaleDimensions = new SizeF(96f, 96f),
                ClientSize = new Size(540, 410)
            };
            try { f.Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }
            f.Controls.Add(new PictureBox { Image = Logo(), SizeMode = PictureBoxSizeMode.Zoom, Location = new Point(28, 26), Size = new Size(72, 72) });
            f.Controls.Add(new Label { Text = titolo, Font = new Font("Segoe UI Semibold", 17f), AutoSize = true, Location = new Point(116, 32) });
            f.Controls.Add(new Label { Text = sottotitolo, ForeColor = AZZURRO, AutoSize = true, Location = new Point(119, 70) });
            corpo = new Panel { Location = new Point(28, 116), Size = new Size(484, 220), BackColor = BLU_NOTTE };
            f.Controls.Add(corpo);
            return f;
        }

        public static Button Pulsante(string testo, bool principale, int x)
        {
            var b = new Button
            {
                Text = testo,
                FlatStyle = FlatStyle.Flat,
                BackColor = principale ? AZZURRO : GRIGIO_SCURO,
                ForeColor = principale ? BLU_NOTTE : GRIGIO,
                Font = new Font(principale ? "Segoe UI Semibold" : "Segoe UI", 10f),
                Location = new Point(x, 354),
                Size = new Size(principale ? 160 : 110, 36)
            };
            b.FlatAppearance.BorderSize = 0;
            return b;
        }

        /// <summary>Cancella una cartella anche se contiene file in sola lettura (es. il Java scaricato).</summary>
        public static void CancellaCartella(string cartella)
        {
            if (!Directory.Exists(cartella)) return;
            for (int tentativo = 0; tentativo < 5; tentativo++)
            {
                try
                {
                    foreach (var f in Directory.GetFiles(cartella, "*", SearchOption.AllDirectories))
                    {
                        File.SetAttributes(f, FileAttributes.Normal);
                    }
                    Directory.Delete(cartella, true);
                    return;
                }
                catch
                {
                    if (tentativo == 4) throw;
                    Thread.Sleep(800);
                }
            }
        }

        /// <summary>Copia una cartella con tutto il contenuto (per mettere al sicuro mondi e screenshot).</summary>
        public static void CopiaCartella(string da, string a)
        {
            if (!Directory.Exists(da)) return;
            Directory.CreateDirectory(a);
            foreach (var d in Directory.GetDirectories(da, "*", SearchOption.AllDirectories))
            {
                Directory.CreateDirectory(Path.Combine(a, d.Substring(da.Length + 1)));
            }
            foreach (var f in Directory.GetFiles(da, "*", SearchOption.AllDirectories))
            {
                File.Copy(f, Path.Combine(a, f.Substring(da.Length + 1)), true);
            }
        }

        public static bool HaFile(string cartella)
        {
            return Directory.Exists(cartella) && Directory.GetFileSystemEntries(cartella).Length > 0;
        }
    }

    // =====================================================================================
    // INSTALLER
    // =====================================================================================
    static class Installer
    {
        static bool avvia;
        [STAThread]
        static int Main(string[] argomenti)
        {
            // Un solo programma fa due lavori: se si chiama "Disinstalla.exe" (o la sua copia in TEMP)
            // disinstalla. Così il disinstallatore è identico a un file che Windows conosce già.
            string nomeExe = Path.GetFileNameWithoutExtension(Application.ExecutablePath);
            foreach (var a in argomenti)
            {
                if (a.Equals("/disinstalla", StringComparison.OrdinalIgnoreCase) || a.Equals("/da-temp", StringComparison.OrdinalIgnoreCase))
                    return Disinstallatore.Esegui(argomenti);
            }
            if (nomeExe.Equals("Disinstalla", StringComparison.OrdinalIgnoreCase)) return Disinstallatore.Esegui(argomenti);

            foreach (var a in argomenti)
            {
                if (a.Equals("/silenzioso", StringComparison.OrdinalIgnoreCase)) Comune.silenzioso = true;
                else if (a.Equals("/avvia", StringComparison.OrdinalIgnoreCase)) avvia = true;
            }
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);

            if (Comune.silenzioso)
            {
                try
                {
                    if (!Comune.AspettaChiusura(Comune.CartellaProgramma())) return 3;
                    Installa(null);
                    // Aggiornamento partito dal launcher: alla fine lo riapriamo.
                    if (avvia)
                    {
                        string exe = Path.Combine(Comune.CartellaProgramma(), "VoltixClient.exe");
                        Process.Start(new ProcessStartInfo(exe) { WorkingDirectory = Comune.CartellaProgramma(), UseShellExecute = true });
                    }
                    return 0;
                }
                catch (Exception e)
                {
                    Console.Error.WriteLine("Installazione non riuscita: " + e);
                    return 1;
                }
            }
            Application.Run(new FinestraInstaller());
            return 0;
        }

        /// <summary>
        /// Installa o aggiorna. Regole per gli aggiornamenti:
        ///  - impostazioni, account e gioco scaricato stanno in %APPDATA%\.voltixclient: non si toccano;
        ///  - nella cartella del programma si sostituiscono launcher, interfaccia e mod;
        ///  - se c'è la vecchia versione 1.x (con Prism) si spostano mondi, screenshot e impostazioni
        ///    delle mod nella nuova cartella del gioco, poi Prism viene cancellato.
        /// </summary>
        public static void Installa(BackgroundWorker avanzamento)
        {
            string cartella = Comune.CartellaProgramma();
            Directory.CreateDirectory(cartella);

            // 1. Prima di tutto mettiamo al sicuro i dati della vecchia versione con Prism.
            MigraDaPrism(cartella);
            if (avanzamento != null) avanzamento.ReportProgress(10);

            // 2. Le mod accanto al launcher: togliamo quelle vecchie, il pacchetto mette le nuove.
            string mods = Path.Combine(cartella, "mods");
            if (Directory.Exists(mods))
            {
                foreach (var vecchio in Directory.GetFiles(mods, "*.jar")) File.Delete(vecchio);
            }
            // Anche l'interfaccia si sostituisce tutta (così non restano file vecchi).
            Comune.CancellaCartella(Path.Combine(cartella, "wwwroot"));

            long dimensioneTotale = 0;
            string radice = Path.GetFullPath(cartella).TrimEnd('\\') + "\\";
            // Copia un file del programma nella cartella installata.
            Action<string, long, Func<Stream>> copia = delegate(string nome, long lunghezza, Func<Stream> apri)
            {
                nome = nome.Replace('\\', '/');
                string destinazione = Path.GetFullPath(Path.Combine(cartella, nome.Replace('/', '\\')));
                if (!destinazione.StartsWith(radice, StringComparison.OrdinalIgnoreCase)) return; // sicurezza
                if (nome.EndsWith("/"))
                {
                    Directory.CreateDirectory(destinazione);
                    return;
                }
                dimensioneTotale += lunghezza;
                Directory.CreateDirectory(Path.GetDirectoryName(destinazione));
                if (File.Exists(destinazione)) File.SetAttributes(destinazione, FileAttributes.Normal);
                using (var da = apri())
                using (var a = new FileStream(destinazione, FileMode.Create, FileAccess.Write))
                {
                    da.CopyTo(a);
                }
            };

            var risorsa = Assembly.GetExecutingAssembly().GetManifestResourceStream("programma.zip");
            if (risorsa != null)
            {
                // Installer in un solo file: il programma è dentro l'exe.
                using (risorsa)
                using (var zip = new ZipArchive(risorsa, ZipArchiveMode.Read))
                {
                    int fatti = 0;
                    foreach (var voce in zip.Entries)
                    {
                        copia(voce.FullName, voce.Length, voce.Open);
                        fatti++;
                        if (avanzamento != null) avanzamento.ReportProgress(10 + fatti * 80 / zip.Entries.Count);
                    }
                }
            }
            else
            {
                // Versione "zip": il programma è nella cartella "programma" accanto a questo exe.
                string sorgente = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "programma");
                if (!File.Exists(Path.Combine(sorgente, "VoltixClient.exe")))
                {
                    throw new InvalidOperationException("Non trovo la cartella \"programma\" accanto all'installer.\n" +
                        "Estrai TUTTO lo zip (tasto destro > Estrai tutto) e avvia l'installer dalla cartella estratta.");
                }
                var file = Directory.GetFiles(sorgente, "*", SearchOption.AllDirectories);
                int fatti = 0;
                foreach (var f in file)
                {
                    string percorso = f;
                    copia(percorso.Substring(sorgente.Length + 1), new FileInfo(percorso).Length, () => File.OpenRead(percorso));
                    fatti++;
                    if (avanzamento != null) avanzamento.ReportProgress(10 + fatti * 80 / file.Length);
                }
            }

            string exe = Path.Combine(cartella, "VoltixClient.exe");
            string icona = Path.Combine(cartella, "voltixclient.ico");
            CreaCollegamento(Comune.IconaDesktop(), exe, "", icona, cartella);
            CreaCollegamento(Comune.IconaStart(), exe, "", icona, cartella);
            if (avanzamento != null) avanzamento.ReportProgress(95);

            // Voce in "App installate" di Windows (solo per questo utente, nessun permesso da amministratore)
            using (var chiave = Registry.CurrentUser.CreateSubKey(Comune.CHIAVE_DISINSTALLA))
            {
                string disinstalla = Path.Combine(cartella, "Disinstalla.exe");
                chiave.SetValue("DisplayName", "VoltixClient");
                chiave.SetValue("DisplayVersion", Comune.VERSIONE);
                chiave.SetValue("Publisher", "VoltixClient");
                chiave.SetValue("DisplayIcon", icona);
                chiave.SetValue("InstallLocation", cartella);
                chiave.SetValue("UninstallString", "\"" + disinstalla + "\"");
                chiave.SetValue("QuietUninstallString", "\"" + disinstalla + "\" /silenzioso");
                chiave.SetValue("NoModify", 1, RegistryValueKind.DWord);
                chiave.SetValue("NoRepair", 1, RegistryValueKind.DWord);
                chiave.SetValue("EstimatedSize", (int)(dimensioneTotale / 1024), RegistryValueKind.DWord);
                chiave.SetValue("InstallDate", DateTime.Now.ToString("yyyyMMdd"));
            }
            if (avanzamento != null) avanzamento.ReportProgress(100);
        }

        /// <summary>
        /// Se c'è la versione 1.x (Prism dentro la cartella del programma), sposta nella nuova
        /// cartella del gioco (%APPDATA%\.voltixclient\istanze\voltix) i mondi, gli screenshot,
        /// le impostazioni di Minecraft e quelle delle mod Voltix. Poi cancella Prism.
        /// Non sovrascrive mai niente che c'è già nella cartella nuova.
        /// </summary>
        public static void MigraDaPrism(string cartella)
        {
            string prism = Path.Combine(cartella, "Prism");
            if (!Directory.Exists(prism)) return;
            string vecchio = Path.Combine(cartella, Comune.VECCHIA_ISTANZA);
            string nuovo = Path.Combine(Comune.CartellaDati(), "istanze", "voltix");
            if (Directory.Exists(vecchio))
            {
                Directory.CreateDirectory(nuovo);
                foreach (var sotto in new[] { "saves", "screenshots", "resourcepacks", @"config\voltixclient" })
                {
                    string da = Path.Combine(vecchio, sotto);
                    if (Directory.Exists(da)) CopiaSenzaSovrascrivere(da, Path.Combine(nuovo, sotto));
                }
                foreach (var f in new[] { "options.txt", "servers.dat", @"config\voltixclient.json" })
                {
                    string da = Path.Combine(vecchio, f);
                    string a = Path.Combine(nuovo, f);
                    if (File.Exists(da) && !File.Exists(a))
                    {
                        Directory.CreateDirectory(Path.GetDirectoryName(a));
                        File.Copy(da, a);
                    }
                }
            }
            // Tutto copiato: ora la vecchia versione si può togliere (l'account Microsoft andrà rifatto
            // nel nuovo launcher, perché Prism lo teneva in un formato suo).
            Comune.CancellaCartella(prism);
            foreach (var f in new[] { "LEGGIMI-LICENZE.txt" })
            {
                string vecchioFile = Path.Combine(cartella, f);
                if (File.Exists(vecchioFile)) File.Delete(vecchioFile);
            }
            Comune.CancellaCartella(Path.Combine(cartella, "licenze"));
        }

        /// <summary>Copia una cartella saltando i file che esistono già nella destinazione.</summary>
        static void CopiaSenzaSovrascrivere(string da, string a)
        {
            Directory.CreateDirectory(a);
            foreach (var f in Directory.GetFiles(da))
            {
                string dest = Path.Combine(a, Path.GetFileName(f));
                if (!File.Exists(dest)) File.Copy(f, dest);
            }
            foreach (var d in Directory.GetDirectories(da))
            {
                CopiaSenzaSovrascrivere(d, Path.Combine(a, Path.GetFileName(d)));
            }
        }

        /// <summary>Crea un collegamento .lnk con l'oggetto WScript.Shell di Windows.</summary>
        static void CreaCollegamento(string lnk, string destinazione, string argomenti, string icona, string cartellaLavoro)
        {
            Directory.CreateDirectory(Path.GetDirectoryName(lnk));
            Type tipo = Type.GetTypeFromProgID("WScript.Shell");
            object shell = Activator.CreateInstance(tipo);
            object c = tipo.InvokeMember("CreateShortcut", BindingFlags.InvokeMethod, null, shell, new object[] { lnk });
            Type tc = c.GetType();
            tc.InvokeMember("TargetPath", BindingFlags.SetProperty, null, c, new object[] { destinazione });
            tc.InvokeMember("Arguments", BindingFlags.SetProperty, null, c, new object[] { argomenti });
            tc.InvokeMember("WorkingDirectory", BindingFlags.SetProperty, null, c, new object[] { cartellaLavoro });
            tc.InvokeMember("IconLocation", BindingFlags.SetProperty, null, c, new object[] { icona + ",0" });
            tc.InvokeMember("Description", BindingFlags.SetProperty, null, c, new object[] { "Gioca a Minecraft 1.8.9 con VoltixClient" });
            tc.InvokeMember("Save", BindingFlags.InvokeMethod, null, c, null);
        }
    }

    class FinestraInstaller : Form
    {
        readonly Panel corpo;
        readonly Button principale;
        readonly Button annulla;
        readonly Label testo;
        readonly ProgressBar barra;
        readonly CheckBox avviaDopo;
        readonly CheckBox online;
        readonly Label privacy;
        readonly LinkLabel linkPrivacy;
        bool finito;

        public const string URL_PRIVACY = "https://github.com/cossazechegheze/VoltixClient/blob/main/docs/PRIVACY.md";

        public FinestraInstaller()
        {
            Panel p;
            Form modello = Comune.NuovaFinestra("Installa VoltixClient", "Minecraft 1.8.9  -  versione " + Comune.VERSIONE, out p);
            // Prendiamo aspetto e controlli dalla finestra modello
            Text = modello.Text; FormBorderStyle = modello.FormBorderStyle; MaximizeBox = false;
            StartPosition = modello.StartPosition; BackColor = modello.BackColor; ForeColor = modello.ForeColor;
            Font = modello.Font; AutoScaleMode = modello.AutoScaleMode; AutoScaleDimensions = modello.AutoScaleDimensions;
            ClientSize = modello.ClientSize; Icon = modello.Icon;
            while (modello.Controls.Count > 0) Controls.Add(modello.Controls[0]);
            corpo = p;

            testo = new Label
            {
                ForeColor = Comune.GRIGIO,
                Location = new Point(0, 0),
                Size = new Size(484, 96),
                Text = "VoltixClient avvia Minecraft con la mod VoltixClient già pronta.\n" +
                       "Si installa solo per il tuo utente, senza permessi da amministratore, con l'icona " +
                       "sul desktop e nel menu Start. Al primo avvio accedi con il tuo account Microsoft."
            };
            // Privacy: cosa manda al server Voltix, e la scelta di spegnerlo.
            privacy = new Label
            {
                ForeColor = Comune.GRIGIO,
                Location = new Point(0, 98),
                Size = new Size(484, 72),
                Text = "Funzioni online: se attive, VoltixClient manda al server Voltix solo nome e UUID di Minecraft, " +
                       "quando sei online, la versione del launcher, i cosmetici e gli amici. Mai password, token o IP; " +
                       "l'email si salva solo per i developer di Voltix. Puoi cambiare idea quando vuoi in Impostazioni."
            };
            online = new CheckBox
            {
                Text = "Attiva le funzioni online Voltix (amici, cosmetici, logo)",
                Checked = Comune.FunzioniOnlineAttuali(),
                AutoSize = true, Location = new Point(0, 172), ForeColor = Color.White
            };
            linkPrivacy = new LinkLabel
            {
                Text = "Leggi l'informativa sulla privacy completa",
                AutoSize = true, Location = new Point(0, 198),
                LinkColor = Comune.AZZURRO, ActiveLinkColor = Color.White
            };
            linkPrivacy.LinkClicked += delegate
            {
                try { Process.Start(new ProcessStartInfo(URL_PRIVACY) { UseShellExecute = true }); } catch { }
            };
            barra = new ProgressBar { Location = new Point(0, 200), Size = new Size(484, 18), Visible = false };
            avviaDopo = new CheckBox { Text = "Avvia VoltixClient adesso", Checked = true, AutoSize = true, Location = new Point(0, 200), Visible = false, ForeColor = Color.White };
            corpo.Controls.AddRange(new Control[] { testo, privacy, online, linkPrivacy, barra, avviaDopo });

            principale = Comune.Pulsante("Installa", true, 352);
            annulla = Comune.Pulsante("Annulla", false, 230);
            principale.Click += Principale_Click;
            annulla.Click += delegate { Close(); };
            Controls.Add(principale);
            Controls.Add(annulla);
            AcceptButton = principale;
            // Durante l'installazione la finestra non si può chiudere (resterebbe un'installazione a metà).
            FormClosing += delegate(object s, FormClosingEventArgs a)
            {
                if (lavorando && a.CloseReason == CloseReason.UserClosing) a.Cancel = true;
            };
        }

        bool lavorando;

        void Principale_Click(object sender, EventArgs e)
        {
            if (finito)
            {
                if (avviaDopo.Checked)
                {
                    try
                    {
                        string cartella = Comune.CartellaProgramma();
                        Process.Start(new ProcessStartInfo(Path.Combine(cartella, "VoltixClient.exe")) { WorkingDirectory = cartella, UseShellExecute = true });
                    }
                    catch (Exception ex)
                    {
                        Comune.Messaggio("VoltixClient non è partito: " + ex.Message, MessageBoxIcon.Error);
                    }
                }
                Close();
                return;
            }
            if (!Comune.AspettaChiusura(Comune.CartellaProgramma())) return;

            principale.Enabled = false;
            annulla.Enabled = false;
            ControlBox = false;
            Comune.SalvaSceltaOnline(online.Checked);
            privacy.Visible = false; online.Visible = false; linkPrivacy.Visible = false;
            testo.Text = "Installazione in corso...";
            barra.Visible = true;

            var lavoro = new BackgroundWorker { WorkerReportsProgress = true };
            lavoro.DoWork += delegate(object s, DoWorkEventArgs a) { Installer.Installa((BackgroundWorker)s); };
            lavoro.ProgressChanged += delegate(object s, ProgressChangedEventArgs a) { barra.Value = Math.Min(100, a.ProgressPercentage); };
            lavoro.RunWorkerCompleted += Completato;
            lavorando = true;
            lavoro.RunWorkerAsync();
        }

        void Completato(object sender, RunWorkerCompletedEventArgs e)
        {
            lavorando = false;
            barra.Visible = false;
            ControlBox = true;
            if (e.Error != null)
            {
                testo.Text = "Installazione non riuscita:\n\n" + e.Error.Message + "\n\nChiudi VoltixClient e Minecraft, poi riprova.";
                principale.Text = "Riprova";
                principale.Enabled = true;
                annulla.Enabled = true;
                return;
            }
            finito = true;
            testo.Text = "VoltixClient è installato!\n\n" +
                         "Per giocare fai doppio clic sull'icona VoltixClient sul desktop.\n\n" +
                         "Licenze dei componenti inclusi: file LEGGIMI-LICENZE.txt nella cartella del programma.";
            avviaDopo.Visible = true;
            principale.Text = "Fine";
            principale.Enabled = true;
            annulla.Visible = false;
        }
    }

    // =====================================================================================
    // DISINSTALLATORE (Disinstalla.exe, dentro la cartella installata)
    // =====================================================================================
    static class Disinstallatore
    {
        public static int Esegui(string[] argomenti)
        {
            if (argomenti.Length > 0 && argomenti[0] == "/verifica") return 0;
            bool daTemp = false, cancellaMondi = false;
            int processoPadre = 0;
            string cartella = null;
            for (int i = 0; i < argomenti.Length; i++)
            {
                string a = argomenti[i];
                if (a.Equals("/silenzioso", StringComparison.OrdinalIgnoreCase)) Comune.silenzioso = true;
                else if (a.Equals("/cancella-mondi", StringComparison.OrdinalIgnoreCase)) cancellaMondi = true;
                else if (a.Equals("/da-temp", StringComparison.OrdinalIgnoreCase) && i + 2 < argomenti.Length)
                {
                    daTemp = true;
                    cartella = argomenti[++i];
                    int.TryParse(argomenti[++i], out processoPadre);
                }
            }
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);

            if (!daTemp)
            {
                // Un programma non può cancellare la cartella da cui gira: ci copiamo in TEMP e ripartiamo da lì.
                cartella = AppDomain.CurrentDomain.BaseDirectory.TrimEnd('\\');
                if (!Comune.silenzioso &&
                    MessageBox.Show("Vuoi disinstallare VoltixClient?\n\nVerranno tolti il programma, le icone, l'account salvato e i dati del gioco.",
                        "Disinstalla VoltixClient", MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes)
                {
                    return 0;
                }
                string copia = Path.Combine(Path.GetTempPath(), "VoltixClient-Disinstalla-" + Guid.NewGuid().ToString("N").Substring(0, 8) + ".exe");
                File.Copy(Application.ExecutablePath, copia, true);
                string args = "/disinstalla /da-temp \"" + cartella + "\" " + Process.GetCurrentProcess().Id;
                if (Comune.silenzioso) args += " /silenzioso";
                if (cancellaMondi) args += " /cancella-mondi";
                // Chiudiamo subito: finché questo exe è aperto, la copia in TEMP non può cancellarlo.
                Process.Start(new ProcessStartInfo(copia, args) { UseShellExecute = false });
                return 0;
            }

            int esito = 0;
            try
            {
                if (processoPadre > 0)
                {
                    try { Process.GetProcessById(processoPadre).WaitForExit(15000); } catch { }
                }
                esito = Disinstalla(cartella, cancellaMondi);
            }
            catch (Exception e)
            {
                Comune.Messaggio("Disinstallazione non completata:\n\n" + e.Message + "\n\nPuoi cancellare a mano la cartella:\n" + cartella, MessageBoxIcon.Error);
                esito = 1;
            }
            finally
            {
                // Questa copia temporanea si cancella da sola qualche secondo dopo la chiusura.
                try
                {
                    Process.Start(new ProcessStartInfo("cmd.exe", "/c ping -n 4 127.0.0.1 >nul & del /f /q \"" + Application.ExecutablePath + "\"")
                    {
                        CreateNoWindow = true,
                        WindowStyle = ProcessWindowStyle.Hidden,
                        UseShellExecute = false
                    });
                }
                catch { }
            }
            return esito;
        }

        static int Disinstalla(string cartella, bool cancellaMondi)
        {
            // Sicurezza: si cancella solo una cartella che è davvero VoltixClient.
            if (string.IsNullOrEmpty(cartella) || !File.Exists(Path.Combine(cartella, "VoltixClient.exe"))
                || !Path.GetFileName(cartella).Equals("VoltixClient", StringComparison.OrdinalIgnoreCase))
            {
                Comune.Messaggio("Cartella di VoltixClient non valida: " + cartella, MessageBoxIcon.Error);
                return 2;
            }
            if (!Comune.AspettaChiusura(cartella)) return 3;

            // I mondi stanno nelle cartelle di gioco del launcher (Voltix Edition e Vanilla).
            string dati = Comune.CartellaDatiScelta();
            var giochi = new[] { "voltix", "vanilla" };
            bool ciSonoFile = false;
            foreach (var g in giochi)
            {
                string gioco = Path.Combine(dati, "istanze", g);
                if (Comune.HaFile(Path.Combine(gioco, "saves")) || Comune.HaFile(Path.Combine(gioco, "screenshots"))) ciSonoFile = true;
            }
            if (ciSonoFile)
            {
                bool tieni = Comune.silenzioso ? !cancellaMondi :
                    MessageBox.Show("Vuoi tenere i tuoi mondi salvati e gli screenshot?\n\n" +
                        "Sì: li copio nella cartella Documenti\\" + Comune.CARTELLA_SALVATAGGI + "\n" +
                        "No: vengono cancellati insieme a VoltixClient.",
                        "Disinstalla VoltixClient", MessageBoxButtons.YesNo, MessageBoxIcon.Question) == DialogResult.Yes;
                if (tieni)
                {
                    string dest = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), Comune.CARTELLA_SALVATAGGI);
                    foreach (var g in giochi)
                    {
                        string gioco = Path.Combine(dati, "istanze", g);
                        string nome = g == "voltix" ? "Voltix Edition" : "Vanilla";
                        Comune.CopiaCartella(Path.Combine(gioco, "saves"), Path.Combine(dest, nome, "mondi"));
                        Comune.CopiaCartella(Path.Combine(gioco, "screenshots"), Path.Combine(dest, nome, "screenshot"));
                    }
                    Comune.Messaggio("Mondi e screenshot copiati in:\n" + dest, MessageBoxIcon.Information);
                }
            }

            foreach (var lnk in new[] { Comune.IconaDesktop(), Comune.IconaStart() })
            {
                if (File.Exists(lnk)) File.Delete(lnk);
            }
            Registry.CurrentUser.DeleteSubKeyTree(Comune.CHIAVE_DISINSTALLA, false);
            Comune.CancellaCartella(cartella);
            // Dati del launcher (account protetti, impostazioni, log) e gioco scaricato.
            Comune.CancellaCartella(Path.Combine(Comune.CartellaDati(), "launcher"));
            // Per sicurezza cancelliamo i file del gioco solo nella cartella predefinita:
            // se Liam ne ha scelta un'altra, lì potrebbero esserci anche cose sue.
            bool predefinitaScelta = string.Equals(Path.GetFullPath(dati).TrimEnd('\\'),
                Path.GetFullPath(Comune.CartellaDati()).TrimEnd('\\'), StringComparison.OrdinalIgnoreCase);
            if (predefinitaScelta)
            {
                foreach (var sotto in new[] { "assets", "libraries", "versions", "runtime", "istanze" })
                    Comune.CancellaCartella(Path.Combine(dati, sotto));
                try { if (Directory.GetFileSystemEntries(dati).Length == 0) Directory.Delete(dati); } catch { }
            }
            try
            {
                string predefinita = Comune.CartellaDati();
                if (Directory.Exists(predefinita) && Directory.GetFileSystemEntries(predefinita).Length == 0) Directory.Delete(predefinita);
            }
            catch { }
            Comune.Messaggio(predefinitaScelta ? "VoltixClient è stato disinstallato." :
                "VoltixClient è stato disinstallato.\nI file del gioco sono rimasti nella cartella che avevi scelto:\n" + dati,
                MessageBoxIcon.Information);
            return 0;
        }
    }
}
