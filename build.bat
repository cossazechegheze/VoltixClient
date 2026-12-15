@echo off
rem Ricostruisce TUTTO VoltixClient con un solo comando (mod, launcher, installer, zip, SHA-256).
rem I file finiti vanno nella cartella dist\
rem Serve: Java 21 (JAVA_HOME) e .NET SDK 10. Dettagli in tools\costruisci.ps1
cd /d "%~dp0"
set PSModulePath=
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\costruisci.ps1"
if errorlevel 1 goto errore
dir /b dist
exit /b 0
:errore
echo.
echo Compilazione NON riuscita: guarda gli errori qui sopra.
pause
exit /b 1
