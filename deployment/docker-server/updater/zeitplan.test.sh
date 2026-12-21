#!/usr/bin/env bash
# Test fuer updater/zeitplan.sh (Zeitplaene und crontab des Updaters):
#   bash deployment/docker-server/updater/zeitplan.test.sh
# Bindet nur die Funktionen ein - startet weder crond noch Docker.

set -uo pipefail

# shellcheck source-path=SCRIPTDIR source=zeitplan.sh
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/zeitplan.sh"

fehler=0
ok()     { echo "OK   $1"; }
falsch() { echo "FAIL $1"; fehler=1; }

ZEILE="bash /erp/dateifreigabe-aktualisieren.sh"

# fall <Beschreibung> <erwartete Freigabe-Zeit oder "aus"> [Wert | --ungesetzt]
fall() {
    local name="$1" erwartet="$2" crontab zeit warnung
    if [[ "${3-}" == --ungesetzt ]]; then
        unset DATEIFREIGABE_UPDATE_ZEITPLAN
    else
        export DATEIFREIGABE_UPDATE_ZEITPLAN="$3"
    fi
    zeit="$(freigabe_zeitplan 2>/dev/null)"
    warnung="$(freigabe_zeitplan 2>&1 >/dev/null)"
    crontab="$(crontab_zeilen "0 3 * * *" "0 2 * * *" "$zeit")"
    if [[ "$zeit" != "$erwartet" ]]; then
        falsch "$name: Zeit '$zeit' statt '$erwartet'"; return
    fi
    if [[ "$erwartet" == aus ]]; then
        if [[ "$crontab" == *"$ZEILE"* ]]; then falsch "$name: Eintrag trotz aus"; return; fi
    elif [[ "$crontab" != *"$erwartet $ZEILE >/dev/null 2>&1"* ]]; then
        falsch "$name: crontab ohne passenden Eintrag: $crontab"; return
    fi
    # Nie mehr als drei Zeilen, nie ein eingeschleuster Befehl
    if [[ "$(printf '%s\n' "$crontab" | wc -l | tr -d ' ')" -gt 3 || "$crontab" == *gehackt* ]]; then
        falsch "$name: fremde Zeile in der crontab: $crontab"; return
    fi
    ERGEBNIS_WARNUNG="$warnung"
    ok "$name -> $erwartet"
}

fall "gueltiger Wert" "15 5 * * *" "15 5 * * *"
fall "ungesetzt (aeltere docker-compose.yml)" "30 4 * * *" --ungesetzt
fall "leer" aus ""
fall "aus" aus "aus"
fall "Aus" aus "Aus"
fall "AUS mit Leerzeichen" aus " AUS "
fall "nur vier Felder" "30 4 * * *" "30 4 * *"
if [[ -n "${ERGEBNIS_WARNUNG-}" ]]; then ok "ungueltig: Warnung im Log"; else falsch "ungueltig: keine Warnung"; fi
fall "Zeilenumbruch mit zweitem Befehl" "30 4 * * *" "30 4 * * *
* * * * * echo gehackt"
fall "Befehl hinter dem Zeitplan" "30 4 * * *" "30 4 * * * echo gehackt"

# Die anderen Zeitplaene: ungueltig -> Standard, nie ein eingeschleuster Befehl
export UPDATE_ZEITPLAN="0 3 * * *
* * * * * echo gehackt"
zeit="$(zeitplan_pruefen UPDATE_ZEITPLAN "$UPDATE_ZEITPLAN" "0 3 * * *" 2>/dev/null)"
if [[ "$zeit" == "0 3 * * *" ]]; then ok "UPDATE_ZEITPLAN mit Zeilenumbruch -> Standard"
else falsch "UPDATE_ZEITPLAN mit Zeilenumbruch: '$zeit'"; fi

exit "$fehler"
