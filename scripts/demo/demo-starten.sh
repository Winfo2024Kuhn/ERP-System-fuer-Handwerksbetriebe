#!/usr/bin/env bash
# Startet das ERP lokal mit Docker als Vorführ-Demo und füllt die leere Datenbank mit
# Demo-Daten (erfundener Metallbaubetrieb, siehe scripts/demo/README.md).
# Aufruf aus dem Projektordner: scripts/demo/demo-starten.sh
# Zurücksetzen nach einer Vorführung: scripts/demo/demo-zuruecksetzen.sh
# Aufräumen (inkl. Daten):     docker compose -p erp-demo -f docker-compose.yml \
#                                  -f scripts/demo/docker-compose.demo.yml down -v --remove-orphans
#                              und rm -rf scripts/demo/.laufzeit/ausgangsstand
#
# Eigener Projektname "erp-demo": Die Demo bekommt eigene Volumes und trifft nie
# eine Datenbank, die mit "docker compose up" im selben Ordner läuft. Läuft schon
# ein Stack aus dieser docker-compose.yml oder ist Port 8080 belegt, bricht der
# Start ab. Dazu kommt Mailpit (scripts/demo/docker-compose.demo.yml): Mails aus
# dem ERP landen in http://127.0.0.1:8025 und gehen nicht nach außen.
#
# Die Demo-Daten landen nur in einer leeren Datenbank; eine schon gefüllte bleibt
# unverändert. Fotos und PDFs (scripts/demo/bilder, belege und die aus demo-pdfs.sql
# erzeugten) werden bei jedem Start in die Upload-Ablage gelegt.
set -euo pipefail

cd "$(dirname "$0")/../.."
source scripts/demo/demo-gemeinsam.sh

echo "ERP bauen (der erste Build dauert einige Minuten) ..."
"${compose[@]}" build app
tls_vorbereiten

echo "Datenbank, Mailpit und App starten ..."
"${compose[@]}" up -d
# Die Demo-Codes sind öffentlich bekannt: Die App darf nur auf 127.0.0.1 lauschen. Das
# hängt am "!override" in docker-compose.demo.yml (Docker Compose ab 2.24.4). Kann die
# installierte Version das nicht, stünde der Port im ganzen Netz offen: dann abbrechen.
if [[ "$("${compose[@]}" port app 8080)" != 127.0.0.1:* ]]; then
    echo "Port 8080 ist nicht auf 127.0.0.1 beschränkt (Docker Compose zu alt? Nötig ist 2.24.4 oder neuer)." >&2
    echo "Die Demo wird wieder angehalten." >&2
    "${compose[@]}" down
    exit 1
fi
warte_auf_app 600

echo "Demo-Daten laden ..."
# Alle Teile in EINER psql-Sitzung: Die Hilfsfunktionen (pg_temp) und die Sperre
# "demo.geladen" aus Teil 1 gelten nur innerhalb der Sitzung.
cat scripts/demo/demo-bausteine.sql scripts/demo/demo-daten.sql scripts/demo/demo-betrieb.sql scripts/demo/demo-abgeschlossen.sql scripts/demo/demo-jahr.sql \
    scripts/demo/demo-laufend.sql scripts/demo/demo-anfragen.sql scripts/demo/demo-einkauf.sql scripts/demo/demo-kostenstellen.sql \
    scripts/demo/demo-termine.sql scripts/demo/demo-zeiten-auffuellen.sql \
    | demo_psql "$app_db"
pdfs_erzeugen
dateien_kopieren
# Neustart: Die App verkettet die Audit-Zeilen der Demo-Rechnungen (GoBD-Hash-Kette,
# AuditChainBackfillRunner) und verschlüsselt die Handy-Anmelde-Codes. Danach ist der
# Hibernate-ID-Vorrat wieder frisch.
echo "App neu starten ..."
"${compose[@]}" restart app >/dev/null
warte_auf_app 300

echo
echo "Fertig: http://localhost:8080 (wer sich zuerst registriert, wird Admin)"
echo "Mails (Fake-Postfach): http://127.0.0.1:8025"
echo "Handy-App: http://localhost:8080/zeiterfassung/#token=de300000-0000-4000-8000-000000000002 (Max Mustermann)"
echo "Danach Ausgangsstand sichern: scripts/demo/demo-zuruecksetzen.sh --speichern"
