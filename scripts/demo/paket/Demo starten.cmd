@echo off
rem Startet die ERP-Demo (Windows). Doppelklick genuegt.
rem Beim ersten Mal laedt Docker die Images (etwa 1 GB) und fuellt die Demo-Daten ein.
rem Danach oeffnet sich der Browser. Gegenstueck fuer macOS: "Demo starten.command".
rem Bewusst ohne Klammer-Bloecke (eine ")" im Meldungstext wuerde sie vorzeitig schliessen)
rem und nur ASCII: cmd liest Batch-Dateien in der Codepage der Konsole, Umlaute wuerden
rem je nach Windows-Version zu Zeichensalat.
setlocal
cd /d "%~dp0"

set "GRUND=Docker laeuft nicht. Ist Docker Desktop installiert und gestartet? Warten, bis es "Engine running" meldet, dann noch einmal doppelklicken."
docker info >nul 2>&1
if errorlevel 1 goto fehler

echo ERP-Demo wird gestartet.
echo Beim ersten Mal laedt Docker etwa 1 GB herunter, das dauert einige Minuten.
echo.
rem Neueste Version holen. Ohne Internet geht es mit der vorhandenen weiter.
docker compose pull --ignore-pull-failures
set "GRUND=Die Demo ist nicht rechtzeitig hochgefahren. Einfach noch einmal doppelklicken. Kommt die Meldung wieder: Ist Port 8080 oder 8025 schon belegt, z. B. von einer anderen Demo?"
docker compose up -d --wait
if errorlevel 1 goto fehler

rem Ende 0 = gerade geladen, 10 = war schon geladen, sonst Fehler
set "GRUND=Die Demo-Daten liessen sich nicht laden. Noch einmal doppelklicken, sonst Demo zuruecksetzen."
docker compose run --rm daten
if errorlevel 11 goto fehler
if errorlevel 10 goto fertig
if errorlevel 1 goto fehler

rem Beim Neustart verkettet die App die Demo-Rechnungen (GoBD-Pruefkette) und
rem verschluesselt die Handy-Anmelde-Codes.
echo App neu starten ...
set "GRUND=Die App ist nach dem Laden der Demo-Daten nicht wieder hochgefahren. Noch einmal doppelklicken."
docker compose restart app >nul
if errorlevel 1 goto fehler
docker compose up -d --wait
if errorlevel 1 goto fehler

:fertig
echo.
echo Fertig! Die Demo laeuft unter http://localhost:8080
echo   Anmelden mit Benutzer: demo   Passwort: demo123
echo   Verschickte E-Mails landen hier: http://localhost:8025
echo.
echo Beenden: "Demo beenden" doppelklicken. Alles auf Anfang: "Demo zuruecksetzen".
start "" "http://localhost:8080"
echo.
pause
exit /b 0

:fehler
echo.
echo Das hat nicht geklappt: %GRUND%
echo Hilfe steht in der Anleitung ANLEITUNG.txt unter "Wenn etwas nicht klappt".
echo.
pause
exit /b 1
