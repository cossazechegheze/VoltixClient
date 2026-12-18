using System.Diagnostics;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;

namespace VoltixClient.ProvaInput;

/// <summary>
/// Tastiera e mouse VERI: usa SendInput di Windows, come se qualcuno premesse i tasti.
/// I tasti si mandano con lo "scancode" (il numero del tasto fisico), così Shift destro è
/// davvero Shift destro (0x36) e non Shift sinistro, qualunque sia la lingua della tastiera.
/// </summary>
public static class Input
{
    // Scancode dei tasti usati nelle prove (tastiera PC, set 1).
    public const ushort ESC = 0x01, H = 0x23, C = 0x2E, K = 0x25, F5 = 0x3F, SHIFT_DESTRO = 0x36, SHIFT_SINISTRO = 0x2A,
        CTRL = 0x1D, ALT = 0x38, INVIO = 0x1C, T = 0x14, E = 0x12, SPAZIO = 0x39;

    [StructLayout(LayoutKind.Sequential)]
    private struct INPUT { public uint type; public UNION u; }

    [StructLayout(LayoutKind.Explicit)]
    private struct UNION
    {
        [FieldOffset(0)] public MOUSEINPUT mi;
        [FieldOffset(0)] public KEYBDINPUT ki;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct MOUSEINPUT { public int dx, dy; public uint mouseData, dwFlags, time; public IntPtr extra; }

    [StructLayout(LayoutKind.Sequential)]
    private struct KEYBDINPUT { public ushort wVk, wScan; public uint dwFlags, time; public IntPtr extra; }

    [StructLayout(LayoutKind.Sequential)]
    public struct RECT { public int Left, Top, Right, Bottom; }

    [StructLayout(LayoutKind.Sequential)]
    private struct POINT { public int X, Y; }

    [DllImport("user32.dll", SetLastError = true)] private static extern uint SendInput(uint n, INPUT[] inputs, int size);
    [DllImport("user32.dll")] private static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] private static extern bool ShowWindow(IntPtr h, int cmd);
    [DllImport("user32.dll")] private static extern bool GetClientRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] private static extern bool ClientToScreen(IntPtr h, ref POINT p);
    [DllImport("user32.dll")] private static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] private static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] private static extern bool EnumWindows(EnumProc f, IntPtr l);
    [DllImport("user32.dll")] private static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
    [DllImport("user32.dll")] private static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll")] private static extern int GetSystemMetrics(int i);
    [DllImport("user32.dll")] private static extern bool SetProcessDPIAware();
    private delegate bool EnumProc(IntPtr h, IntPtr l);

    private const uint KEY_SCANCODE = 0x0008, KEY_UP = 0x0002, KEY_EXTENDED = 0x0001;
    private const uint M_MOVE = 0x0001, M_LDOWN = 0x0002, M_LUP = 0x0004, M_RDOWN = 0x0008, M_RUP = 0x0010, M_WHEEL = 0x0800, M_ABS = 0x8000;

    static Input() => SetProcessDPIAware();

    /// <summary>
    /// La finestra del gioco. SICUREZZA: nessun tasto o clic parte se davanti non c'è questa
    /// finestra (altrimenti i tasti finirebbero in un altro programma dell'utente).
    /// </summary>
    public static IntPtr Finestra = IntPtr.Zero;

    /// <summary>Se diventa vero, la prova si ferma e non manda più niente.</summary>
    public static volatile bool Fermato;

    public static void Controlla()
    {
        if (Fermato) throw new FinestraPersaException("prova già fermata");
        if (Finestra == IntPtr.Zero) { Fermato = true; throw new FinestraPersaException("finestra del gioco sconosciuta"); }
        if (GetForegroundWindow() == Finestra) return;
        // Un'altra finestra è davanti: aspettiamo fino a 5 secondi SENZA premere niente
        // (può essere un lampo, es. una notifica). Se il gioco non torna davanti da solo, ci fermiamo.
        var chi = ChiEDavanti();
        for (int i = 0; i < 50 && GetForegroundWindow() != Finestra; i++) Thread.Sleep(100);
        if (GetForegroundWindow() == Finestra) { Console.WriteLine($"(avviso: per un attimo era davanti {chi}, poi è tornato il gioco)"); return; }
        Fermato = true;
        Console.WriteLine($"FERMATA: davanti c'è {ChiEDavanti()} invece del gioco.");
        throw new FinestraPersaException($"la finestra del gioco non è più davanti (davanti c'è: {chi}): mi fermo senza premere altro");
    }

    /// <summary>Il programma della finestra davanti (solo il nome del processo, per capire chi ha preso il fuoco).</summary>
    public static string ChiEDavanti()
    {
        try
        {
            var h = GetForegroundWindow();
            if (h == IntPtr.Zero) return "nessuna finestra";
            GetWindowThreadProcessId(h, out var pid);
            return System.Diagnostics.Process.GetProcessById((int)pid).ProcessName + $" (pid {pid})";
        }
        catch (Exception ex) { return "sconosciuto (" + ex.GetType().Name + ")"; }
    }

    /// <summary>Rilasciare un tasto o il mouse è sempre permesso: non deve restare niente "premuto".</summary>
    private static void Rilascia(INPUT i) => SendInput(1, [i], Marshal.SizeOf<INPUT>());

    private static void Manda(params INPUT[] i)
    {
        Controlla();
        if (SendInput((uint)i.Length, i, Marshal.SizeOf<INPUT>()) != i.Length)
            throw new InvalidOperationException("SendInput non riuscito (errore " + Marshal.GetLastWin32Error() + ")");
    }

    private static INPUT Tasto(ushort scan, bool su, bool esteso) => new()
    {
        type = 1,
        u = new UNION { ki = new KEYBDINPUT { wScan = scan, dwFlags = KEY_SCANCODE | (su ? KEY_UP : 0) | (esteso ? KEY_EXTENDED : 0) } },
    };

    public static void Giu(ushort scan, bool esteso = false) => Manda(Tasto(scan, false, esteso));
    public static void Su(ushort scan, bool esteso = false) => Rilascia(Tasto(scan, true, esteso));

    /// <summary>Preme e rilascia un tasto (tenuto giù per ms millisecondi).</summary>
    public static void Premi(ushort scan, int ms = 80, bool esteso = false)
    {
        Giu(scan, esteso);
        try { Thread.Sleep(ms); }
        finally { Su(scan, esteso); }
    }

    /// <summary>Tiene premuto un tasto mentre succede qualcosa (es. C per lo zoom).</summary>
    public static void Tieni(ushort scan, Action mentre, bool esteso = false)
    {
        Giu(scan, esteso);
        try { mentre(); }
        finally { Su(scan, esteso); }
    }

    private static readonly Dictionary<char, ushort> Lettere = new()
    {
        ['a'] = 0x1E, ['b'] = 0x30, ['c'] = 0x2E, ['d'] = 0x20, ['e'] = 0x12, ['f'] = 0x21, ['g'] = 0x22, ['h'] = 0x23,
        ['i'] = 0x17, ['j'] = 0x24, ['k'] = 0x25, ['l'] = 0x26, ['m'] = 0x32, ['n'] = 0x31, ['o'] = 0x18, ['p'] = 0x19,
        ['q'] = 0x10, ['r'] = 0x13, ['s'] = 0x1F, ['t'] = 0x14, ['u'] = 0x16, ['v'] = 0x2F, ['w'] = 0x11, ['x'] = 0x2D,
        ['y'] = 0x15, ['z'] = 0x2C, ['0'] = 0x0B, ['1'] = 0x02, ['2'] = 0x03, ['3'] = 0x04, ['4'] = 0x05,
        ['5'] = 0x06, ['6'] = 0x07, ['7'] = 0x08, ['8'] = 0x09, ['9'] = 0x0A, [' '] = 0x39,
    };

    public const ushort BACKSPACE = 0x0E;

    /// <summary>Scrive lettere minuscole e numeri premendo i tasti veri (stessa posizione su tastiera italiana e inglese).</summary>
    public static void Scrivi(string testo)
    {
        foreach (var c in testo)
        {
            Premi(Lettere[c], 40);
            Thread.Sleep(60);
        }
    }

    private const uint KEY_UNICODE = 0x0004;

    /// <summary>
    /// Scrive un testo qualsiasi (anche "/" e "~") come caratteri veri di Windows (WM_CHAR):
    /// funziona con tastiera italiana o inglese. Per la chat dei comandi.
    /// </summary>
    public static void ScriviTesto(string testo)
    {
        foreach (var c in testo)
        {
            Manda(new INPUT { type = 1, u = new UNION { ki = new KEYBDINPUT { wScan = c, dwFlags = KEY_UNICODE } } });
            Rilascia(new INPUT { type = 1, u = new UNION { ki = new KEYBDINPUT { wScan = c, dwFlags = KEY_UNICODE | KEY_UP } } });
            Thread.Sleep(25);
        }
    }

    public static void Combinazione(ushort modificatore, ushort tasto)
    {
        Giu(modificatore);
        try
        {
            Thread.Sleep(60);
            Premi(tasto);
            Thread.Sleep(60);
        }
        finally { Su(modificatore); }
    }

    private static INPUT Mouse(uint flags, int x = 0, int y = 0, int dati = 0)
    {
        int lw = GetSystemMetrics(0), la = GetSystemMetrics(1);
        return new INPUT
        {
            type = 0,
            u = new UNION { mi = new MOUSEINPUT { dx = x * 65535 / Math.Max(1, lw - 1), dy = y * 65535 / Math.Max(1, la - 1), mouseData = (uint)dati, dwFlags = flags } },
        };
    }

    /// <summary>Sposta il mouse (coordinate dello SCHERMO).</summary>
    public static void Muovi(int x, int y)
    {
        // Il mouse non deve mai uscire dalla finestra del gioco.
        var a = AreaInterna(Finestra);
        x = Math.Clamp(x, a.Left + 2, a.Right - 3);
        y = Math.Clamp(y, a.Top + 2, a.Bottom - 3);
        Manda(Mouse(M_MOVE | M_ABS, x, y));
    }

    public static void Clic(int x, int y, bool destro = false)
    {
        Muovi(x, y);
        Thread.Sleep(120);
        Manda(Mouse(destro ? M_RDOWN : M_LDOWN));
        Thread.Sleep(70);
        Rilascia(Mouse(destro ? M_RUP : M_LUP));
    }

    /// <summary>Trascina con il tasto sinistro, in tanti piccoli passi (come una mano vera).</summary>
    public static void Trascina(int x1, int y1, int x2, int y2, int passi = 20)
    {
        Muovi(x1, y1);
        Thread.Sleep(120);
        Manda(Mouse(M_LDOWN));
        try
        {
            Thread.Sleep(80);
            for (int i = 1; i <= passi; i++)
            {
                Muovi(x1 + (x2 - x1) * i / passi, y1 + (y2 - y1) * i / passi);
                Thread.Sleep(25);
            }
            Thread.Sleep(80);
        }
        finally { Rilascia(Mouse(M_LUP)); }
    }

    public static void TieniMouse(bool destro, Action mentre)
    {
        Manda(Mouse(destro ? M_RDOWN : M_LDOWN));
        try { mentre(); }
        finally { Rilascia(Mouse(destro ? M_RUP : M_LUP)); }
    }

    // ------------------------------ finestra ------------------------------

    /// <summary>La finestra principale (visibile) del processo.</summary>
    public static IntPtr FinestraDi(int pid)
    {
        IntPtr trovata = IntPtr.Zero;
        EnumWindows((h, _) =>
        {
            GetWindowThreadProcessId(h, out var p);
            if (p == pid && IsWindowVisible(h) && GetClientRect(h, out var r) && r.Right > 300) { trovata = h; return false; }
            return true;
        }, IntPtr.Zero);
        return trovata;
    }

    /// <summary>
    /// Porta davanti il gioco SOLO all'inizio (prima che parta qualsiasi tasto). Durante la prova
    /// non si riprende mai la finestra: se qualcuno ne apre un'altra, la prova si ferma.
    /// </summary>
    public static bool PortaAllInizio(IntPtr finestra)
    {
        Finestra = finestra;
        ShowWindow(finestra, 9); // SW_RESTORE
        SetForegroundWindow(finestra);
        Thread.Sleep(500);
        return GetForegroundWindow() == finestra;
    }

    /// <summary>Durante la prova: controlla soltanto (non ruba la finestra).</summary>
    public static void Porta(IntPtr finestra) => Controlla();

    public static bool InPrimoPiano(IntPtr finestra) => GetForegroundWindow() == finestra;

    /// <summary>Area interna della finestra (senza bordi) in coordinate dello schermo.</summary>
    public static Rectangle AreaInterna(IntPtr finestra)
    {
        GetClientRect(finestra, out var r);
        var p = new POINT();
        ClientToScreen(finestra, ref p);
        return new Rectangle(p.X, p.Y, r.Right - r.Left, r.Bottom - r.Top);
    }

    /// <summary>Fotografa l'area interna della finestra (la finestra deve essere davanti).</summary>
    public static Bitmap Foto(IntPtr finestra)
    {
        var a = AreaInterna(finestra);
        var bmp = new Bitmap(a.Width, a.Height, PixelFormat.Format24bppRgb);
        using var g = Graphics.FromImage(bmp);
        g.CopyFromScreen(a.X, a.Y, 0, 0, a.Size);
        return bmp;
    }
}

public sealed class FinestraPersaException(string messaggio) : Exception(messaggio);
