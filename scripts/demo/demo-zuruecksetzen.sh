#!/usr/bin/env bash
# Setzt die laufende Demo (scripts/demo/demo-starten.sh) in Sekunden auf einen
# gespeicherten Ausgangsstand zurück, ohne Neu-Build.
#
#   scripts/demo/demo-zuruecksetzen.sh --speichern   jetzigen Stand als Ausgangsstand sichern
#   scripts/demo/demo-zuruecksetzen.sh               Ausgangsstand zurückspielen
#
# Ablauf: einmal demo-starten.sh, im Browser als demo / demo123 anmelden, Kleinigkeiten
# einstellen, dann --speichern. Nach jeder Vorführung ohne Argument aufrufen.
#
# Gesichert werden die Datenbank (als Kopie "demo_ausgangsstand" im Postgres-Container,
# CREATE DATABASE … TEMPLATE) und die Upload-Ablage (nach scripts/demo/.laufzeit/,
# gitignored). Zurückspielen: App anhalten, Datenbank aus der Kopie neu anlegen,
# Uploads ersetzen, Postfach in Mailpit leeren, App starten. Die Anmeldung im Browser
# ist danach weg (neu anmelden).
#
# Datumswerte: Die Demo-Daten hängen am Ladetag ("Anfrage vor 3 Tagen", Zeitkonto bis
# gestern). Ist der Ausgangsstand älter als heute, verschiebt demo-datum-verschieben.sql
# alle Datumswerte um ganze Wochen nach vorn, und demo-zeiten-auffuellen.sql bucht die
# restlichen Arbeitstage bis gestern; die Demo-PDFs werden mit den neuen Daten neu
# erzeugt (demo-pdfs.sql). So sieht die Demo an jedem Tag frisch aus.
#
# Alles entfernen (löscht auch die Datenbank-Kopie):
#   docker compose -p erp-demo -f docker-compose.yml -f scripts/demo/docker-compose.demo.yml down -v --remove-orphans
#   rm -rf scripts/demo/.laufzeit/ausgangsstand
# Danach demo-starten.sh und --speichern erneut.
set -Eeuo pipefail

cd "$(dirname "$0")/../.."
source scripts/demo/demo-gemeinsam.sh

modus=zurueckspielen
# Für die Fehlermeldung unten: genau so, wie das Skript aufgerufen wurde
aufruf_argument="${1:-}"
case "$aufruf_argument" in
    "") ;;
    --speichern) modus=speichern ;;
    *) echo "Aufruf: $0 [--speichern]" >&2; exit 2 ;;
esac

if [[ -z "$("${compose[@]}" ps -q postgres 2>/dev/null)" ]]; then
    echo "Die Demo läuft nicht. Zuerst scripts/demo/demo-starten.sh" >&2
    exit 1
fi

beginn=$SECONDS

# Bricht ein Schritt ab, während die App angehalten ist: App wieder starten und sagen,
# wie es weitergeht, statt die Demo still angehalten zu lassen.
app_nach_fehler_starten() {
    local code=$?
    trap - ERR
    echo >&2
    echo "Abgebrochen (Fehler $code), die App wird wieder gestartet ..." >&2
    "${compose[@]}" start app >/dev/null 2>&1 || true
    echo "Nächster Schritt: Meldung oben lesen und $0${aufruf_argument:+ $aufruf_argument} noch einmal aufrufen." >&2
    echo "Startet die App danach nicht (z. B. Datenbank fehlt): Logs mit" >&2
    echo "  ${compose[*]} logs app" >&2
    echo "ansehen oder die Demo neu aufsetzen (Befehle im Kopf dieses Skripts)." >&2
    exit "$code"
}

if [[ $modus == speichern ]]; then
    echo "App anhalten ..."
    "${compose[@]}" stop app >/dev/null
    trap app_nach_fehler_starten ERR
    echo "Datenbank sichern ..."
    demo_psql postgres -c "DROP DATABASE IF EXISTS $ausgangsstand_db" \
                       -c "CREATE DATABASE $ausgangsstand_db TEMPLATE $app_db"
    echo "Uploads sichern ..."
    rm -rf "$ausgangsstand_ordner"
    mkdir -p "$ausgangsstand_ordner/uploads"
    "${compose[@]}" cp app:/app/uploads/. "$ausgangsstand_ordner/uploads"
    date +%F > "$ausgangsstand_ordner/datum"
    trap - ERR
    echo "App starten ..."
    "${compose[@]}" start app >/dev/null
    warte_auf_app 300
    echo "Ausgangsstand gespeichert ($(cat "$ausgangsstand_ordner/datum"), $(( SECONDS - beginn )) s)."
    echo "Zurücksetzen nach einer Vorführung: scripts/demo/demo-zuruecksetzen.sh"
    exit 0
fi

if [[ ! -s "$ausgangsstand_ordner/datum" ]] \
   || [[ -z "$(demo_psql postgres -tAc "SELECT 1 FROM pg_database WHERE datname = '$ausgangsstand_db'")" ]]; then
    echo "Kein Ausgangsstand gespeichert. Zuerst: scripts/demo/demo-zuruecksetzen.sh --speichern" >&2
    exit 1
fi

gespeichert=$(cat "$ausgangsstand_ordner/datum")
tage_alt=$(demo_psql postgres -tAc "SELECT CURRENT_DATE - DATE '$gespeichert'")
verschieben=$(( tage_alt / 7 * 7 ))

echo "App anhalten ..."
"${compose[@]}" stop app >/dev/null
trap app_nach_fehler_starten ERR
echo "Datenbank zurückspielen (Ausgangsstand vom $gespeichert) ..."
demo_psql postgres -c "DROP DATABASE IF EXISTS $app_db WITH (FORCE)" \
                   -c "CREATE DATABASE $app_db TEMPLATE $ausgangsstand_db"
if (( verschieben > 0 )); then
    demo_psql "$app_db" -v tage="$verschieben" < scripts/demo/demo-datum-verschieben.sql
fi
if (( tage_alt > 0 )); then
    demo_psql "$app_db" < scripts/demo/demo-zeiten-auffuellen.sql
fi
echo "Uploads zurückspielen ..."
"${compose[@]}" run --rm --no-deps -v "$PWD/$ausgangsstand_ordner/uploads:/ausgangsstand:ro" \
    --entrypoint sh app -c 'find /app/uploads -mindepth 1 -delete && cp -a /ausgangsstand/. /app/uploads/' >/dev/null
if (( verschieben > 0 )); then
    # Datum und Inhalt der Demo-PDFs wieder passend zu den verschobenen Daten
    pdfs_erzeugen
fi
curl -fsS -o /dev/null -X DELETE http://127.0.0.1:8025/api/v1/messages || echo "Hinweis: Mailpit-Postfach nicht geleert." >&2
trap - ERR
echo "App starten ..."
"${compose[@]}" start app >/dev/null
warte_auf_app 300
echo "Zurückgesetzt in $(( SECONDS - beginn )) s. Bitte im Browser neu anmelden: http://localhost:8080 (demo / demo123)"
