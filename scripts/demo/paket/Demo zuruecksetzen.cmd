@echo off
rem Setzt die ERP-Demo auf Anfang (Windows): loescht alles, was in der Demo eingegeben
rem wurde, und laedt die Beispieldaten frisch mit dem heutigen Datum.
rem Gegenstueck fuer macOS: "Demo zuruecksetzen.command". Nur ASCII, siehe "Demo starten.cmd".
cd /d "%~dp0"

docker info >nul 2>&1
if errorlevel 1 goto keindocker

echo Alle Eingaben in der Demo werden geloescht ...
docker compose --profile laden down -v --remove-orphans
if errorlevel 1 goto nichtgeloescht
call "Demo starten.cmd"
exit /b

:keindocker
echo Docker laeuft nicht. Ist Docker Desktop installiert und gestartet? Dann noch einmal doppelklicken.
pause
exit /b 1

:nichtgeloescht
echo Die alte Demo liess sich nicht loeschen. Docker Desktop neu starten und noch einmal doppelklicken.
pause
exit /b 1
