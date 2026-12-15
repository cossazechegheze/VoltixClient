using System.Runtime.InteropServices;
using Microsoft.Win32;

namespace VoltixClient.Core;

/// <summary>
/// Informazioni sul PC: quanta RAM c'è, che scheda video, che Windows.
/// </summary>
public static class Sistema
{
    [StructLayout(LayoutKind.Sequential)]
    private struct MEMORYSTATUSEX
    {
        public uint dwLength;
        public uint dwMemoryLoad;
        public ulong ullTotalPhys;
        public ulong ullAvailPhys;
        public ulong ullTotalPageFile;
        public ulong ullAvailPageFile;
        public ulong ullTotalVirtual;
        public ulong ullAvailVirtual;
        public ulong ullAvailExtendedVirtual;
    }

    [DllImport("kernel32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool GlobalMemoryStatusEx(ref MEMORYSTATUSEX lpBuffer);

    /// <summary>RAM totale del PC in MB.</summary>
    public static int RamTotaleMb()
    {
        var stato = new MEMORYSTATUSEX { dwLength = (uint)Marshal.SizeOf<MEMORYSTATUSEX>() };
        if (GlobalMemoryStatusEx(ref stato))
            return (int)(stato.ullTotalPhys / (1024 * 1024));
        return 8192; // se non riusciamo a leggerla, facciamo finta che siano 8 GB
    }

    /// <summary>
    /// Memoria consigliata per Minecraft: il 35% della RAM, arrotondato a 512 MB,
    /// mai meno di 1024 MB e mai più di 4096 MB (1.8.9 non ne ha bisogno di più).
    /// </summary>
    public static int MemoriaConsigliataMb(int ramTotaleMb)
    {
        var grezza = ramTotaleMb * 0.35;
        var arrotondata = (int)(Math.Round(grezza / 512.0, MidpointRounding.AwayFromZero) * 512);
        return Math.Clamp(arrotondata, 1024, 4096);
    }

    /// <summary>Nome della scheda video (letto dal registro di Windows).</summary>
    public static string NomeSchedaVideo()
    {
        try
        {
            using var classe = Registry.LocalMachine.OpenSubKey(@"SYSTEM\CurrentControlSet\Control\Class\{4d36e968-e325-11ce-bfc1-08002be10318}");
            if (classe == null) return "sconosciuta";
            var nomi = new List<string>();
            foreach (var sotto in classe.GetSubKeyNames().Where(n => n.All(char.IsDigit)))
            {
                using var k = classe.OpenSubKey(sotto);
                if (k?.GetValue("DriverDesc") is string d && !string.IsNullOrWhiteSpace(d)) nomi.Add(d);
            }
            return nomi.Count == 0 ? "sconosciuta" : string.Join(" + ", nomi.Distinct());
        }
        catch { return "sconosciuta"; }
    }

    /// <summary>Versione di Windows, es. "Windows 11 24H2 (10.0.26100)".</summary>
    public static string VersioneWindows()
    {
        try
        {
            using var k = Registry.LocalMachine.OpenSubKey(@"SOFTWARE\Microsoft\Windows NT\CurrentVersion");
            var build = Environment.OSVersion.Version;
            var nome = build.Build >= 22000 ? "Windows 11" : "Windows 10";
            var display = k?.GetValue("DisplayVersion") as string ?? "";
            return $"{nome} {display} ({build.Major}.{build.Minor}.{build.Build})".Replace("  ", " ");
        }
        catch { return RuntimeInformation.OSDescription; }
    }
}
