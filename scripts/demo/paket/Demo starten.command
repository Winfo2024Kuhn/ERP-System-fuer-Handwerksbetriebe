#!/bin/bash
# Startet die ERP-Demo (macOS und Linux). Doppelklick im Finder oder im Terminal:
#   bash "Demo starten.command"
# Beim ersten Mal lädt Docker die Images (etwa 1 GB) und füllt die Demo-Daten ein.
# Danach öffnet sich der Browser. Gegenstück für Windows: "Demo starten.cmd".
set -u
cd "$(dirname "$0")" || exit 1

fehler() {
    echo
    echo "Das hat nicht geklappt: $1"
    echo "Hilfe steht in der Anleitung (ANLEITUNG.txt) unter \"Wenn etwas nicht klappt\"."
    read -r -p "Zum Schließen Enter drücken." _ || true
    exit 1
}

if ! docker info >/dev/null 2>&1; then
    fehler "Docker läuft nicht. Ist Docker Desktop installiert und gestartet? Warten, bis es \"Engine running\" meldet, dann noch einmal doppelklicken."
fi

echo "ERP-Demo wird gestartet."
echo "Beim ersten Mal lädt Docker etwa 1 GB herunter, das dauert einige Minuten."
echo
# Neueste Version holen. Ohne Internet geht es mit der vorhandenen weiter.
docker compose pull --ignore-pull-failures
docker compose up -d --wait \
    || fehler "Die Demo ist nicht rechtzeitig hochgefahren. Einfach noch einmal doppelklicken. Kommt die Meldung wieder: Ist Port 8080 oder 8025 schon belegt (z. B. von einer anderen Demo)?"

docker compose run --rm daten
ergebnis=$?
if [ "$ergebnis" -eq 0 ]; then
    # Beim Neustart verkettet die App die Demo-Rechnungen (GoBD-Prüfkette) und
    # verschlüsselt die Handy-Anmelde-Codes.
    echo "App neu starten ..."
    docker compose restart app >/dev/null && docker compose up -d --wait \
        || fehler "Die App ist nach dem Laden der Demo-Daten nicht wieder hochgefahren. Noch einmal doppelklicken."
elif [ "$ergebnis" -ne 10 ]; then
    fehler "Die Demo-Daten ließen sich nicht laden. Noch einmal doppelklicken, sonst \"Demo zuruecksetzen\"."
fi

echo
echo "Fertig! Die Demo läuft unter http://localhost:8080"
echo "  Anmelden mit Benutzer: demo   Passwort: demo123"
echo "  Verschickte E-Mails landen hier: http://localhost:8025"
echo
echo "Beenden: \"Demo beenden\" doppelklicken. Alles auf Anfang: \"Demo zuruecksetzen\"."
if [ "$(uname)" = "Darwin" ]; then
    open "http://localhost:8080"
fi
