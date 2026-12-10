@echo off
rem Haelt die ERP-Demo an (Windows). Die Eingaben bleiben erhalten; "Demo starten"
rem macht dort weiter. Gegenstueck fuer macOS: "Demo beenden.command". Nur ASCII.
cd /d "%~dp0"
docker compose --profile laden stop
echo Die Demo ist angehalten.
pause
