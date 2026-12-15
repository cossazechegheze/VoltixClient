using System.Runtime.InteropServices;
using System.Text.Json.Nodes;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using VoltixClient.Core;

namespace VoltixClient.App;

/// <summary>
/// La finestra del launcher: senza bordi di Windows (li disegniamo noi in HTML),
/// con dentro WebView2 che mostra l'interfaccia della cartella wwwroot.
/// </summary>
public sealed class FinestraPrincipale : Form
{
    private const int Bordo = 5; // pixel ai lati per ridimensionare con il mouse
    private readonly WebView2 _web = new();
    private readonly string _paginaIniziale;
    private Ponte? _ponte;

    public FinestraPrincipale(string paginaIniziale)
    {
        _paginaIniziale = paginaIniziale;
        Text = "VoltixClient";
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(0x0B, 0x11, 0x20);
        AutoScaleMode = AutoScaleMode.Dpi;
        Padding = new Padding(Bordo);
        try { Icon = Icon.ExtractAssociatedIcon(Percorsi.PercorsoExe); } catch { }

        // Dimensioni: 1280x800 di base, minimo 1100x700 (adattate ai DPI dello schermo).
        var scala = DeviceDpi / 96f;
        ClientSize = new Size((int)(1280 * scala), (int)(800 * scala));
        MinimumSize = new Size((int)(1100 * scala), (int)(700 * scala));

        _web.Dock = DockStyle.Fill;
        _web.DefaultBackgroundColor = BackColor;
        Controls.Add(_web);
    }

    // ------------------------------------------------------------------
    // Avvio di WebView2
    // ------------------------------------------------------------------
    protected override async void OnLoad(EventArgs e)
    {
        base.OnLoad(e);
        AngoliArrotondati();
        try
        {
            var cartellaDatiWeb = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "VoltixClient", "WebView2");
            var ambiente = await CoreWebView2Environment.CreateAsync(null, cartellaDatiWeb);
            await _web.EnsureCoreWebView2Async(ambiente);
            var core = _web.CoreWebView2;
            var s = core.Settings;

            // Le parti con "app-region: drag" nel CSS servono per spostare la finestra.
            var regioneNonClient = true;
            try { s.IsNonClientRegionSupportEnabled = true; } catch { regioneNonClient = false; }

            s.IsStatusBarEnabled = false;
            s.IsSwipeNavigationEnabled = false;
            s.IsGeneralAutofillEnabled = false;
            s.IsPasswordAutosaveEnabled = false;
            s.IsPinchZoomEnabled = false;
#if !DEBUG
            // Nella versione finale niente strumenti per sviluppatori, menu del tasto destro, zoom e scorciatoie del browser.
            s.AreDevToolsEnabled = false;
            s.AreDefaultContextMenusEnabled = false;
            s.IsZoomControlEnabled = false;
            s.AreBrowserAcceleratorKeysEnabled = false;
#endif
            var wwwroot = Path.Combine(AppContext.BaseDirectory, "wwwroot");
            core.SetVirtualHostNameToFolderMapping(Costanti.HostInterfaccia, wwwroot, CoreWebView2HostResourceAccessKind.Deny);

            // Sicurezza: si naviga SOLO dentro la nostra interfaccia; i link esterni si aprono nel browser.
            core.NavigationStarting += (_, a) =>
            {
                if (!a.Uri.StartsWith($"https://{Costanti.HostInterfaccia}/", StringComparison.OrdinalIgnoreCase))
                {
                    a.Cancel = true;
                    Collegamenti.Apri(a.Uri);
                }
            };
            core.NewWindowRequested += (_, a) =>
            {
                a.Handled = true;
                Collegamenti.Apri(a.Uri);
            };

            _ponte = new Ponte(this, core, _paginaIniziale, regioneNonClient);
            core.WebMessageReceived += (_, a) => _ponte.Ricevi(a);
            core.Navigate($"https://{Costanti.HostInterfaccia}/index.html");
        }
        catch (Exception ex)
        {
            MessageBox.Show("Non riesco ad avviare l'interfaccia del launcher.\n\n" + ex.Message, "VoltixClient",
                MessageBoxButtons.OK, MessageBoxIcon.Error);
            Close();
        }
    }

    /// <summary>Arrivano argomenti da un secondo avvio (es. --pagina account).</summary>
    public void RiceviArgomenti(string[] argomenti)
    {
        if (IsDisposed) return;
        BeginInvoke(() =>
        {
            MostraDavanti();
            var pagina = Program.LeggiPagina(argomenti);
            if (pagina != null) _ponte?.Naviga(pagina);
        });
    }

    public void MostraDavanti()
    {
        if (WindowState == FormWindowState.Minimized) WindowState = FormWindowState.Normal;
        Show();
        Activate();
        // Trucco per portare davvero la finestra davanti alle altre.
        TopMost = true;
        TopMost = false;
        SetForegroundWindow(Handle);
    }

    // ------------------------------------------------------------------
    // Pulsanti della finestra (chiamati dall'interfaccia HTML)
    // ------------------------------------------------------------------
    public void Minimizza() => WindowState = FormWindowState.Minimized;

    public void MassimizzaORipristina()
    {
        if (WindowState == FormWindowState.Maximized) WindowState = FormWindowState.Normal;
        else
        {
            // Senza bordi Windows coprirebbe anche la barra delle applicazioni: lo evitiamo.
            MaximizedBounds = Screen.FromHandle(Handle).WorkingArea;
            WindowState = FormWindowState.Maximized;
        }
    }

    public bool EMassimizzata => WindowState == FormWindowState.Maximized;

    /// <summary>Piano B per spostare la finestra se WebView2 non supporta "app-region".</summary>
    public void IniziaTrascinamento()
    {
        ReleaseCapture();
        SendMessage(Handle, WM_NCLBUTTONDOWN, HTCAPTION, 0);
    }

    protected override void OnResize(EventArgs e)
    {
        base.OnResize(e);
        // Da massimizzata niente bordo per ridimensionare.
        Padding = WindowState == FormWindowState.Maximized ? Padding.Empty : new Padding(Bordo);
        _ponte?.MandaEvento("finestra", new JsonObject { ["massimizzata"] = EMassimizzata });
    }

    protected override void OnMove(EventArgs e)
    {
        base.OnMove(e);
        if (IsHandleCreated) MaximizedBounds = Screen.FromHandle(Handle).WorkingArea;
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        _ponte?.Chiudi();
        base.OnFormClosing(e);
    }

    // ------------------------------------------------------------------
    // Windows: angoli arrotondati, ridimensionamento dai bordi, ombra
    // ------------------------------------------------------------------
    private const int WM_NCHITTEST = 0x84;
    private const int WM_NCLBUTTONDOWN = 0xA1;
    private const int HTCLIENT = 1, HTCAPTION = 2, HTLEFT = 10, HTRIGHT = 11, HTTOP = 12, HTTOPLEFT = 13,
        HTTOPRIGHT = 14, HTBOTTOM = 15, HTBOTTOMLEFT = 16, HTBOTTOMRIGHT = 17;
    private const int CS_DROPSHADOW = 0x20000;
    private const int WS_MINIMIZEBOX = 0x20000;

    protected override CreateParams CreateParams
    {
        get
        {
            var cp = base.CreateParams;
            cp.ClassStyle |= CS_DROPSHADOW;      // un'ombra leggera attorno alla finestra
            cp.Style |= WS_MINIMIZEBOX;           // così si riduce a icona cliccando sulla barra delle applicazioni
            return cp;
        }
    }

    protected override void WndProc(ref Message m)
    {
        if (m.Msg == WM_NCHITTEST && WindowState == FormWindowState.Normal)
        {
            base.WndProc(ref m);
            if ((int)m.Result == HTCLIENT)
            {
                // Il mouse è sul bordo (la piccola cornice attorno a WebView2)? Allora si ridimensiona.
                var p = PointToClient(new Point(unchecked((short)(long)m.LParam), unchecked((short)((long)m.LParam >> 16))));
                var b = (int)(Bordo * DeviceDpi / 96f) + 2;
                bool sx = p.X <= b, dx = p.X >= ClientSize.Width - b, su = p.Y <= b, giu = p.Y >= ClientSize.Height - b;
                m.Result = (sx, dx, su, giu) switch
                {
                    (true, _, true, _) => HTTOPLEFT,
                    (_, true, true, _) => HTTOPRIGHT,
                    (true, _, _, true) => HTBOTTOMLEFT,
                    (_, true, _, true) => HTBOTTOMRIGHT,
                    (true, _, _, _) => HTLEFT,
                    (_, true, _, _) => HTRIGHT,
                    (_, _, true, _) => HTTOP,
                    (_, _, _, true) => HTBOTTOM,
                    _ => HTCLIENT,
                };
            }
            return;
        }
        base.WndProc(ref m);
    }

    private void AngoliArrotondati()
    {
        try
        {
            // DWMWA_WINDOW_CORNER_PREFERENCE (33) = DWMWCP_ROUND (2): angoli tondi di Windows 11.
            var preferenza = 2;
            DwmSetWindowAttribute(Handle, 33, ref preferenza, sizeof(int));
        }
        catch { /* Windows 10: niente angoli tondi, pazienza */ }
    }

    [DllImport("dwmapi.dll")]
    private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int attrValue, int attrSize);

    [DllImport("user32.dll")]
    private static extern bool ReleaseCapture();

    [DllImport("user32.dll")]
    private static extern IntPtr SendMessage(IntPtr hWnd, int msg, int wParam, int lParam);

    [DllImport("user32.dll")]
    private static extern bool SetForegroundWindow(IntPtr hWnd);
}
