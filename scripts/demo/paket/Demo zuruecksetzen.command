#!/bin/bash
# Setzt die ERP-Demo auf Anfang (macOS und Linux): löscht alles, was in der Demo
# eingegeben wurde, und lädt die Beispieldaten frisch mit dem heutigen Datum.
# Gegenstück für Windows: "Demo zuruecksetzen.cmd".
set -u
cd "$(dirname "$0")" || exit 1

if ! docker info >/dev/null 2>&1; then
    echo "Docker läuft nicht. Ist Docker Desktop installiert und gestartet? Dann noch einmal doppelklicken."
    read -r -p "Zum Schließen Enter drücken." _ || true
    exit 1
fi

echo "Alle Eingaben in der Demo werden gelöscht ..."
if ! docker compose --profile laden down -v --remove-orphans; then
    echo "Die alte Demo ließ sich nicht löschen. Docker Desktop neu starten und noch einmal doppelklicken."
    read -r -p "Zum Schließen Enter drücken." _ || true
    exit 1
fi
exec "./Demo starten.command"
