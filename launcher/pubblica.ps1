# pubblica.ps1 — crea il launcher pronto da distribuire.
#
# Risultato: VoltixClient\build\launcher\
#    VoltixClient.exe   (un solo file, contiene già .NET: non serve installarlo)
#    wwwroot\           (l'interfaccia: WebView2 ha bisogno di una cartella vera)
#    versioni.json  moduli.json  profili\   (dati letti dal launcher)
#
# Uso (da PowerShell):   .\pubblica.ps1
# Le mod (.jar) NON sono copiate qui: le mette l'installatore nella cartella "mods" accanto all'exe.

$ErrorActionPreference = "Stop"
$launcher = $PSScriptRoot
$radice = Split-Path $launcher -Parent
$uscita = Join-Path $radice "build\launcher"

# dotnet non è nel PATH: lo cerchiamo nella cartella dell'utente.
$dotnet = Join-Path $env:LOCALAPPDATA "Microsoft\dotnet\dotnet.exe"
if (-not (Test-Path $dotnet)) { $dotnet = "dotnet" }

Write-Host "==> Pubblico VoltixClient in $uscita" -ForegroundColor Cyan
if (Test-Path $uscita) { Remove-Item $uscita -Recurse -Force }

& $dotnet publish (Join-Path $launcher "VoltixClient.csproj") -c Release -p:PublishProfile=Windows -o $uscita -nologo
if ($LASTEXITCODE -ne 0) { throw "dotnet publish non è riuscito (codice $LASTEXITCODE)" }

# Per sicurezza ricopiamo i file di dati (il publish dovrebbe averli già messi).
Copy-Item (Join-Path $launcher "wwwroot") $uscita -Recurse -Force
Copy-Item (Join-Path $launcher "versioni.json") $uscita -Force
Copy-Item (Join-Path $radice "src\main\resources\assets\voltixclient\moduli.json") $uscita -Force
New-Item -ItemType Directory -Force (Join-Path $uscita "profili") | Out-Null
Copy-Item (Join-Path $launcher "profili\*.json") (Join-Path $uscita "profili") -Force
$mantello = Join-Path $radice "src\main\resources\assets\voltixclient\mantello.png"
if (Test-Path $mantello) { Copy-Item $mantello (Join-Path $uscita "wwwroot\img\mantello.png") -Force }

# Controllo finale: ci sono tutti i pezzi?
$necessari = @("VoltixClient.exe", "wwwroot\index.html", "wwwroot\lib\skinview3d\skinview3d.bundle.js", "versioni.json", "moduli.json", "profili\fabric-loader-0.20.1-1.8.9.json")
foreach ($f in $necessari) {
    if (-not (Test-Path (Join-Path $uscita $f))) { throw "Manca $f nella cartella pubblicata" }
}
# I file di debug (.pdb) e la documentazione (.xml) non servono.
Get-ChildItem $uscita -Filter *.pdb | Remove-Item -Force
Get-ChildItem $uscita -Filter *.xml | Remove-Item -Force   # documentazione delle librerie, non serve

$exe = Get-Item (Join-Path $uscita "VoltixClient.exe")
Write-Host ("==> Fatto! VoltixClient.exe = {0:N1} MB" -f ($exe.Length / 1MB)) -ForegroundColor Green
