# Crea un file .ico con più dimensioni (16...256 px) partendo dal logo PNG 512x512.
# Ogni dimensione è salvata come PNG dentro l'ico (formato supportato da Windows Vista in poi).
# Uso: powershell -ExecutionPolicy Bypass -File tools\crea-icona.ps1 <logo.png> <uscita.ico>
param([string]$Logo, [string]$Uscita)
Add-Type -AssemblyName System.Drawing
$dimensioni = 16, 20, 24, 32, 40, 48, 64, 128, 256
$sorgente = [System.Drawing.Image]::FromFile((Resolve-Path $Logo))
$immagini = @()
foreach ($d in $dimensioni) {
    $bmp = New-Object System.Drawing.Bitmap $d, $d, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.Clear([System.Drawing.Color]::Transparent)
    $g.DrawImage($sorgente, 0, 0, $d, $d)
    $g.Dispose()
    $ms = New-Object System.IO.MemoryStream
    $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    $immagini += , @($d, $ms.ToArray())
}
$sorgente.Dispose()
# Struttura del file ICO: intestazione, una voce per immagine, poi i dati delle immagini.
$out = New-Object System.IO.MemoryStream
$w = New-Object System.IO.BinaryWriter $out
$w.Write([UInt16]0); $w.Write([UInt16]1); $w.Write([UInt16]$immagini.Count)
$offset = 6 + 16 * $immagini.Count
foreach ($im in $immagini) {
    $d = $im[0]; $dati = $im[1]
    $lato = if ($d -ge 256) { 0 } else { $d }   # 0 significa 256
    $w.Write([Byte]$lato); $w.Write([Byte]$lato); $w.Write([Byte]0); $w.Write([Byte]0)
    $w.Write([UInt16]1); $w.Write([UInt16]32)
    $w.Write([UInt32]$dati.Length); $w.Write([UInt32]$offset)
    $offset += $dati.Length
}
foreach ($im in $immagini) { $w.Write([byte[]]$im[1]) }
$w.Flush()
[System.IO.File]::WriteAllBytes($Uscita, $out.ToArray())
Write-Host "Icona creata: $Uscita ($($immagini.Count) dimensioni)"
