# costruisci.ps1 — ricostruisce TUTTO VoltixClient 2.0 con un solo comando.
#
#   1. la mod (Gradle, Java 21)                 -> build\libs\voltixclient-<versione>+1.8.9.jar
#   2. il launcher (.NET 10, un solo exe)       -> build\launcher\
#   3. la cartella del programma                -> build\app\
#        VoltixClient.exe  wwwroot\  profili\  versioni.json  moduli.json
#        mods\ (la mod + Legacy Fabric API + legacy-fixes)
#        Disinstalla.exe  voltixclient.ico  LEGGIMI-LICENZE.txt  licenze\
#   4. l'installer                               -> dist\VoltixClient-Setup-<versione>.exe
#   5. lo zip alternativo                        -> dist\VoltixClient-<versione>-installazione-alternativa.zip
#   6. le impronte SHA-256                       -> dist\SHA256SUMS.txt
#
# Uso:   powershell -ExecutionPolicy Bypass -File tools\costruisci.ps1   (oppure build.bat)
# Serve: Java 21 (JAVA_HOME), .NET SDK 10. L'installer si compila con csc.exe, già presente in Windows.
# -SoloApp: si ferma al punto 3 (lo usa GitHub Actions prima di mandare i file a firmare).
# -SoloInstaller: rifà solo i punti 4-6 usando build\app già pronta (per esempio con i file firmati).
param([switch]$SoloApp, [switch]$SoloInstaller)
$ErrorActionPreference = 'Stop'
$progetto = Split-Path -Parent $PSScriptRoot
$build = Join-Path $progetto 'build'
$app = Join-Path $build 'app'
$dist = Join-Path $progetto 'dist'

function Passo($testo) { Write-Host "==> $testo" -ForegroundColor Cyan }

# La versione è scritta una volta sola, in gradle.properties.
$versione = ((Get-Content (Join-Path $progetto 'gradle.properties')) -match '^mod_version=' -replace 'mod_version=', '').Trim()
if (-not $versione) { throw "Non trovo mod_version in gradle.properties" }

# Crea uno zip con i percorsi separati da "/" (lo standard).
function Nuovo-Zip([string]$cartella, [string]$zip) {
    Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
    if (Test-Path $zip) { Remove-Item $zip -Force }
    $archivio = [IO.Compression.ZipFile]::Open($zip, [IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach ($f in Get-ChildItem $cartella -Recurse -File) {
            $nome = $f.FullName.Substring($cartella.TrimEnd('\').Length + 1).Replace('\', '/')
            [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archivio, $f.FullName, $nome, [IO.Compression.CompressionLevel]::Optimal)
        }
    } finally { $archivio.Dispose() }
}

$csc = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
if (-not (Test-Path $csc)) { throw "Non trovo il compilatore C# di Windows: $csc" }
$icona = Join-Path $progetto 'app\icona\voltixclient.ico'
$logo = Join-Path $progetto 'app\icona\voltixclient-logo-512.png'
$manifesto = Join-Path $progetto 'app\installer\app.manifest'
$sorgenteInstaller = Join-Path $progetto 'app\installer\Installa.cs'
$riferimenti = @('/r:System.Windows.Forms.dll', '/r:System.Drawing.dll', '/r:System.IO.Compression.dll')

if (-not $SoloInstaller) {
    # 1. La mod
    Passo "Compilo la mod VoltixClient $versione"
    Push-Location $progetto
    try {
        & (Join-Path $progetto 'gradlew.bat') build --console=plain
        if ($LASTEXITCODE -ne 0) { throw "La compilazione della mod non è riuscita." }
    } finally { Pop-Location }
    $jar = Join-Path $progetto "build\libs\voltixclient-$versione+1.8.9.jar"
    if (-not (Test-Path $jar)) { throw "Non trovo $jar" }

    # 2. Il launcher
    Passo "Pubblico il launcher"
    & (Join-Path $progetto 'launcher\pubblica.ps1')

    # 3. La cartella del programma
    Passo "Preparo build\app"
    if (Test-Path $app) { Remove-Item $app -Recurse -Force }
    Copy-Item (Join-Path $build 'launcher') $app -Recurse
    $mods = Join-Path $app 'mods'
    New-Item -ItemType Directory -Force $mods | Out-Null
    Copy-Item $jar $mods
    Copy-Item (Join-Path $progetto 'mods-incluse\*.jar') $mods
    Copy-Item $icona $app
    $licenze = Join-Path $app 'licenze'
    New-Item -ItemType Directory -Force $licenze | Out-Null
    Copy-Item (Join-Path $progetto 'app\licenze\*') $licenze -Exclude 'LEGGIMI-LICENZE.txt'
    Copy-Item (Join-Path $progetto 'app\licenze\LEGGIMI-LICENZE.txt') $app
    Copy-Item (Join-Path $progetto 'LICENSE') (Join-Path $licenze 'VoltixClient-LICENSE.txt')

    # Il programma piccolo (installer senza pacchetto) serve due volte: come Disinstalla.exe
    # nella cartella installata e come "Installa VoltixClient.exe" nello zip alternativo.
    Passo "Compilo l'installatore piccolo (anche Disinstalla.exe)"
    $piccolo = Join-Path $build 'Installa-piccolo.exe'
    & $csc /nologo /target:winexe /optimize+ "/out:$piccolo" "/win32icon:$icona" "/win32manifest:$manifesto" `
        "/resource:$logo,logo.png" $riferimenti $sorgenteInstaller
    if ($LASTEXITCODE -ne 0) { throw "Compilazione dell'installatore piccolo non riuscita." }
    Copy-Item $piccolo (Join-Path $app 'Disinstalla.exe')

    # Controllo privacy: nel pacchetto non devono finire file personali di questo PC.
    $vietati = Get-ChildItem $app -Recurse -File | Where-Object {
        $_.Name -match '^(account|msal|voltix)\.dat$|impostazioni\.json$|\.log$|accounts\.json$|\.pdb$'
    }
    if ($vietati) { throw "File personali nel pacchetto: $($vietati.FullName -join ', ')" }
    if ($SoloApp) { Passo "Fatto (solo build\app)"; return }
}

if (-not (Test-Path (Join-Path $app 'VoltixClient.exe'))) { throw "build\app non è pronta: esegui prima senza -SoloInstaller." }
New-Item -ItemType Directory -Force $dist | Out-Null

# 4. Installer: il programma intero va dentro l'exe come risorsa "programma.zip".
$cartellaInstaller = Join-Path $build 'installer'
New-Item -ItemType Directory -Force $cartellaInstaller | Out-Null
$zip = Join-Path $cartellaInstaller 'programma.zip'
Passo "Comprimo il programma"
Nuovo-Zip $app $zip
$setup = Join-Path $dist "VoltixClient-Setup-$versione.exe"
Passo "Compilo l'installer $(Split-Path $setup -Leaf)"
& $csc /nologo /target:winexe /optimize+ "/out:$setup" "/win32icon:$icona" "/win32manifest:$manifesto" `
    "/resource:$logo,logo.png" "/resource:$zip,programma.zip" $riferimenti $sorgenteInstaller
if ($LASTEXITCODE -ne 0) { throw "Compilazione dell'installer non riuscita." }

# 5. Installazione alternativa in zip:  "Installa VoltixClient.exe" (piccolo)  +  programma\  (= build\app)
Passo "Creo lo zip di installazione alternativa"
$alt = Join-Path $build 'zip-alternativo'
if (Test-Path $alt) { Remove-Item $alt -Recurse -Force }
New-Item -ItemType Directory -Force $alt | Out-Null
Copy-Item $app (Join-Path $alt 'programma') -Recurse
Copy-Item (Join-Path $app 'Disinstalla.exe') (Join-Path $alt 'Installa VoltixClient.exe')
$zipAlt = Join-Path $dist "VoltixClient-$versione-installazione-alternativa.zip"
Nuovo-Zip $alt $zipAlt

# 6. Impronte SHA-256 (il launcher le usa per controllare gli aggiornamenti).
Passo "Calcolo le impronte SHA-256"
$righe = foreach ($f in @($setup, $zipAlt)) {
    "{0}  {1}" -f (Get-FileHash $f -Algorithm SHA256).Hash.ToLower(), (Split-Path $f -Leaf)
}
[IO.File]::WriteAllLines((Join-Path $dist 'SHA256SUMS.txt'), $righe)
$righe | ForEach-Object { Write-Host "   $_" }
Passo "Fatto! I file sono in dist\"
