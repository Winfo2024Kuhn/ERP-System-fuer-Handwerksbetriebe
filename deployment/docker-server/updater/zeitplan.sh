#!/usr/bin/env bash
# Zeitplaene des Updaters: pruefen und als crontab ausgeben. Wird von
# updater/start.sh mit "source" eingebunden (und von zeitplan.test.sh) -
# hier wird nichts ausgefuehrt.

# Genau 5 cron-Felder aus Ziffern, * / , - (kein Platz fuer weitere Befehle
# oder Zeilen). Ungueltig -> Standard, mit Warnung im Log des Updaters.
zeitplan_pruefen() {  # zeitplan_pruefen <Name> <Wert> <Standard>
    if [[ "$2" =~ ^[0-9*/,-]+( [0-9*/,-]+){4}$ ]]; then
        printf '%s' "$2"
    else
        echo "$1='$2' ist ungueltig - nehme $3" >&2
        printf '%s' "$3"
    fi
}

# Zeitplan fuer das Update der Ordner-Freigabe (DATEIFREIGABE_UPDATE_ZEITPLAN):
#   leer oder "aus" (gross/klein egal)  -> "aus", kein crontab-Eintrag
#   ungesetzt (aeltere docker-compose.yml) -> Standard 30 4 * * *
#   ungueltig -> Standard mit Warnung: Ein Tippfehler soll die
#                Sicherheits-Updates nicht still abschalten.
freigabe_zeitplan() {
    local wert="${DATEIFREIGABE_UPDATE_ZEITPLAN-30 4 * * *}" schalter
    schalter="$(printf '%s' "$wert" | tr -d '[:space:]' | tr '[:upper:]' '[:lower:]')"
    if [[ -z "$schalter" || "$schalter" == aus ]]; then
        printf 'aus'
        return 0
    fi
    zeitplan_pruefen DATEIFREIGABE_UPDATE_ZEITPLAN "$wert" "30 4 * * *"
}

# crontab_zeilen <Nachtupdate> <Sicherung> <Ordner-Freigabe oder "aus">
crontab_zeilen() {
    echo "$1 bash /erp/nachtupdate.sh >/dev/null 2>&1"
    echo "$2 bash /erp/sicherung.sh >/dev/null 2>&1"
    if [[ "$3" != aus ]]; then
        echo "$3 bash /erp/dateifreigabe-aktualisieren.sh >/dev/null 2>&1"
    fi
}
