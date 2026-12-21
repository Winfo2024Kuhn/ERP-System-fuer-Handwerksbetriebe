#!/usr/bin/env bash
# Test fuer dateifreigabe-aktualisieren.sh mit einem gefaelschten Docker:
#   bash deployment/docker-server/dateifreigabe-aktualisieren.test.sh
#
# Jeder Fall bekommt einen eigenen Wegwerf-Ordner mit Kopien des Skripts und
# von gemeinsam.sh, einer kleinen .env und gefaelschten Befehlen docker, flock
# und sleep vorn im PATH. Echtes Docker wird nie aufgerufen.
#
# Der falsche Docker merkt sich seinen Zustand in Dateien:
#   tags/<name>  Image-ID hinter einem Tag (z. B. erp-dateifreigabe:lokal)
#   laufend      Image-ID des Containers erp-dateifreigabe (fehlt = kein Container)
#   aufrufe      jeder Aufruf, eine Zeile
# Images: sha256:alt (laeuft am Anfang), sha256:neu (entsteht beim build).
# Steuerung je Fall ueber FAKE_NEU_STEMPEL, FAKE_GESUND (ja|fehler|haengt),
# FAKE_ALT_KAPUTT (auch der alte Stand startet nicht mehr), FAKE_BUILD_FEHLER,
# FAKE_NEU_UNLESBAR (Stempel des neuen Images nicht lesbar), FAKE_LAEUFT und
# FAKE_FLOCK_BELEGT (Sperre bleibt belegt).

set -uo pipefail

QUELLE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP_BASIS="$(mktemp -d)"
trap 'rm -rf "$TMP_BASIS"' EXIT

fehler=0
ok()     { echo "OK   $1"; }
falsch() { echo "FAIL $1"; fehler=1; }

ALT_STEMPEL="1.104.2
alpine 3.22.2
samba-server-4.21.4-r0"
NEU_STEMPEL="1.106.0
alpine 3.22.3
samba-server-4.21.5-r0"

# Legt den falschen Docker samt flock und sleep in $1/bin an.
werkzeuge_anlegen() {
    mkdir -p "$1/bin"
    cat > "$1/bin/docker" <<'FAKE'
#!/usr/bin/env bash
Z="$FAKE_DIR"
echo "docker $*" >> "$Z/aufrufe"
tag_datei() { local n="${1//:/_}"; printf '%s/tags/%s' "$Z" "${n//\//_}"; }
id_von() {
    if [[ "$1" == sha256:* ]]; then echo "$1"
    elif [[ -f "$(tag_datei "$1")" ]]; then cat "$(tag_datei "$1")"
    else return 1; fi
}
laufend() { cat "$Z/laufend" 2>/dev/null; }
gesund() {
    if [[ "$(laufend)" == sha256:alt ]]; then [[ "${FAKE_ALT_KAPUTT:-}" != ja ]]
    else [[ "${FAKE_GESUND:-ja}" == ja ]]; fi
}
enthaelt() { local w; for w in "${@:2}"; do [[ "$w" == "$1" ]] && return 0; done; return 1; }
case "$1" in
    inspect)
        [[ -f "$Z/laufend" ]] || { echo "Error: No such object" >&2; exit 1; }
        case "$3" in
            '{{.Image}}') laufend ;;
            '{{.State.Running}}') echo "${FAKE_LAEUFT:-true}" ;;
            *) exit 1 ;;
        esac ;;
    image)
        case "$2" in
            inspect) id_von "${!#}" || exit 1 ;;
            prune) ;;
        esac ;;
    tag) id="$(id_von "$2")" || exit 1; echo "$id" > "$(tag_datei "$3")" ;;
    rmi) for n in "${@:2}"; do [[ "$n" == sha256:* || "$n" == -* ]] || rm -f "$(tag_datei "$n")"; done ;;
    run)
        args=("$@"); bild="${args[${#args[@]}-3]}"
        case "$(id_von "$bild")" in
            sha256:alt) printf '%s\n' "$FAKE_ALT_STEMPEL" ;;
            sha256:neu) [[ "${FAKE_NEU_UNLESBAR:-}" == ja ]] && exit 1
                        printf '%s\n' "$FAKE_NEU_STEMPEL" ;;
            *) exit 1 ;;
        esac ;;
    exec) gesund && date +%s || exit 1 ;;
    logs) gesund || [[ "${FAKE_GESUND:-ja}" != fehler ]] || echo "FEHLER: Tailscale startet nicht" ;;
    compose)
        if enthaelt build "$@"; then
            echo "${COMPOSE_PROFILES-}" > "$Z/profile_beim_build"
            [[ "${FAKE_BUILD_FEHLER:-}" == ja ]] && exit 1
            echo sha256:neu > "$(tag_datei erp-dateifreigabe:lokal)"
        elif enthaelt up "$@"; then
            id_von erp-dateifreigabe:lokal > "$Z/laufend"
        fi ;;
esac
exit 0
FAKE
    # shellcheck disable=SC2016  # soll erst im falschen flock aufgeloest werden
    printf '#!/bin/sh\n[ "${FAKE_FLOCK_BELEGT:-}" = ja ] && exit 1\nexit 0\n' > "$1/bin/flock"
    printf '#!/bin/sh\nexit 0\n' > "$1/bin/sleep"
    chmod +x "$1/bin/docker" "$1/bin/flock" "$1/bin/sleep"
}

# aufbauen <Fall> [mit_container] - Ordner, .env, laufender Container mit sha256:alt
aufbauen() {
    FALL="$TMP_BASIS/$1"
    mkdir -p "$FALL/erp" "$FALL/zustand/tags"
    cp "$QUELLE/dateifreigabe-aktualisieren.sh" "$QUELLE/gemeinsam.sh" "$FALL/erp/"
    printf 'KUNDE_NAME=Testbetrieb\nCOMPOSE_PROFILES=dateifreigabe\n' > "$FALL/erp/.env"
    werkzeuge_anlegen "$FALL"
    echo sha256:alt > "$FALL/zustand/tags/erp-dateifreigabe_lokal"
    if [[ "${2:-ja}" == ja ]]; then
        echo sha256:alt > "$FALL/zustand/laufend"
    fi
    : > "$FALL/zustand/aufrufe"
}

ausfuehren() {
    AUSGABE="$(PATH="$FALL/bin:$PATH" FAKE_DIR="$FALL/zustand" \
        FAKE_ALT_STEMPEL="${ALT:-$ALT_STEMPEL}" FAKE_NEU_STEMPEL="${NEU:-$NEU_STEMPEL}" \
        LOCK_DATEI="$FALL/lock" "${TEST_BASH:-bash}" "$FALL/erp/dateifreigabe-aktualisieren.sh" 2>&1 </dev/null)"
    RC=$?
}

aufrufe()   { cat "$FALL/zustand/aufrufe"; }
anzahl()    { grep -c -- "$1" "$FALL/zustand/aufrufe" || true; }
tag()       { cat "$FALL/zustand/tags/${1//:/_}" 2>/dev/null || echo "-"; }
laeuft()    { cat "$FALL/zustand/laufend" 2>/dev/null || echo "-"; }
enthaelt()  { case "$AUSGABE" in *"$1"*) return 0 ;; *) return 1 ;; esac; }
melde()     { echo "     rc=$RC"; echo "$AUSGABE" | sed 's/^/     | /' | tail -n 15; }

# 1. Ordner-Freigabe nicht eingerichtet: still mit 0, nichts gebaut
aufbauen fehlt nein
ausfuehren
if [[ $RC -eq 0 && "$(anzahl build)" -eq 0 && "$(anzahl ' tag ')" -eq 0 ]] && [[ ! -d "$FALL/erp/logs" ]]; then
    ok "nicht eingerichtet: Exit 0, kein Build, kein Log"
else falsch "nicht eingerichtet"; melde; fi

# 2. Container da, aber Profil in der .env ausgeschaltet: nichts anfassen
aufbauen ausgeschaltet
printf 'KUNDE_NAME=Testbetrieb\nCOMPOSE_PROFILES=\n' > "$FALL/erp/.env"
ausfuehren
if [[ $RC -eq 0 && "$(anzahl build)" -eq 0 ]]; then ok "ausgeschaltet: Exit 0, kein Build"
else falsch "ausgeschaltet"; melde; fi

# 3. Container angehalten (bewusst gestoppt): nicht wieder starten
aufbauen gestoppt
FAKE_LAEUFT=false ausfuehren
if [[ $RC -eq 0 && "$(anzahl build)" -eq 0 && "$(anzahl ' up ')" -eq 0 ]]; then ok "gestoppt: Exit 0, kein Build"
else falsch "gestoppt"; melde; fi

# 4. Neues Image hat denselben Stand: altes behalten, nichts neu starten
aufbauen gleich
NEU="$ALT_STEMPEL" ausfuehren
if [[ $RC -eq 0 && "$(anzahl ' up ')" -eq 0 ]] \
    && grep -q -- 'build --pull --no-cache dateifreigabe' "$FALL/zustand/aufrufe" \
    && grep -q dateifreigabe "$FALL/zustand/profile_beim_build" \
    && [[ "$(tag erp-dateifreigabe:lokal)" == sha256:alt && "$(tag erp-dateifreigabe:vorher)" == "-" ]] \
    && [[ "$(anzahl 'rmi sha256:neu')" -ge 1 && "$(anzahl 'builder prune -f')" -ge 1 ]] \
    && enthaelt "Schon aktuell"; then
    ok "gleicher Stand: kein Neustart, altes Image bleibt, neues weg"
else falsch "gleicher Stand"; melde; aufrufe | sed 's/^/     > /'; fi

# 5. Neuer Stand, startet sauber: neu starten, Versionen im Log, aufraeumen
aufbauen neu-gesund
ausfuehren
if [[ $RC -eq 0 && "$(anzahl ' up ')" -eq 1 && "$(laeuft)" == sha256:neu ]] \
    && [[ "$(tag erp-dateifreigabe:lokal)" == sha256:neu && "$(tag erp-dateifreigabe:vorher)" == "-" ]] \
    && enthaelt "1.104.2 -> 1.106.0" && ! enthaelt "Nachricht [hoch]" \
    && enthaelt "neu: samba-server-4.21.5-r0" && enthaelt "alt: samba-server-4.21.4-r0" \
    && [[ "$(anzahl 'rmi erp-dateifreigabe:vorher')" -ge 1 && "$(anzahl 'image prune -f')" -ge 1 ]] \
    && [[ "$(anzahl 'builder prune -f')" -ge 1 ]] \
    && [[ "$(anzahl 'run --rm --network none --cap-drop ALL --security-opt no-new-privileges:true --read-only')" -ge 2 ]] \
    && ls "$FALL/erp/logs/"dateifreigabe-aktualisieren-*.log >/dev/null 2>&1; then
    ok "neuer Stand, gesund: neu gestartet, Pakete im Log, aufgeraeumt"
else falsch "neuer Stand, gesund"; melde; aufrufe | sed 's/^/     > /'; fi

# 6. Neuer Stand meldet FEHLER: zurueck auf das alte Image, Handy, Exit 1
aufbauen neu-fehler
FAKE_GESUND=fehler ausfuehren
if [[ $RC -eq 1 && "$(anzahl ' up ')" -eq 2 && "$(laeuft)" == sha256:alt ]] \
    && [[ "$(tag erp-dateifreigabe:lokal)" == sha256:alt ]] \
    && enthaelt "Nachricht [hoch]"; then
    ok "neuer Stand mit FEHLER: zurueckgerollt, Handy-Nachricht, Exit 1"
else falsch "neuer Stand mit FEHLER"; melde; aufrufe | sed 's/^/     > /'; fi

# 7. Neuer Stand wird nie bereit (z. B. Anmeldung verloren): nach Zeitlimit zurueck
aufbauen neu-haengt
FAKE_GESUND=haengt ausfuehren
if [[ $RC -eq 1 && "$(anzahl ' up ')" -eq 2 && "$(laeuft)" == sha256:alt ]] \
    && [[ "$(tag erp-dateifreigabe:lokal)" == sha256:alt ]] && enthaelt "Nachricht [hoch]"; then
    ok "neuer Stand nie bereit: zurueckgerollt nach Zeitlimit, Exit 1"
else falsch "neuer Stand nie bereit"; melde; aufrufe | sed 's/^/     > /'; fi

# 8. Bauen scheitert (kein Internet ...): nichts neu starten, altes Tag bleibt, Exit 1
aufbauen build-fehler
FAKE_BUILD_FEHLER=ja ausfuehren
if [[ $RC -eq 1 && "$(anzahl ' up ')" -eq 0 && "$(laeuft)" == sha256:alt ]] \
    && [[ "$(tag erp-dateifreigabe:lokal)" == sha256:alt && "$(tag erp-dateifreigabe:vorher)" == "-" ]] \
    && enthaelt "Nachricht [hoch]"; then
    ok "Bauen gescheitert: nichts neu gestartet, Handy-Nachricht, Exit 1"
else falsch "Bauen gescheitert"; melde; aufrufe | sed 's/^/     > /'; fi

# 9. Auch der alte Stand startet beim Zurueckrollen nicht: ehrliche Meldung
aufbauen alt-kaputt
FAKE_GESUND=haengt FAKE_ALT_KAPUTT=ja ausfuehren
if [[ $RC -eq 1 && "$(anzahl ' up ')" -eq 2 && "$(tag erp-dateifreigabe:lokal)" == sha256:alt ]] \
    && enthaelt "auch mit dem bisherigen Stand nicht" && enthaelt "Nachricht [hoch]"; then
    ok "Rollback, alter Stand startet auch nicht: Meldung sagt das, Exit 1"
else falsch "Rollback, alter Stand kaputt"; melde; fi

# 10. Stempel des neuen Images nicht lesbar: nichts neu starten, neues Image weg
aufbauen unlesbar
FAKE_NEU_UNLESBAR=ja ausfuehren
if [[ $RC -eq 1 && "$(anzahl ' up ')" -eq 0 && "$(tag erp-dateifreigabe:lokal)" == sha256:alt ]] \
    && [[ "$(tag erp-dateifreigabe:vorher)" == "-" && "$(anzahl 'rmi sha256:neu')" -ge 1 ]] \
    && enthaelt "Nachricht [hoch]"; then
    ok "Stempel nicht lesbar: nichts neu gestartet, Exit 1"
else falsch "Stempel nicht lesbar"; melde; aufrufe | sed 's/^/     > /'; fi

# 11. Sperre bleibt belegt (Nachtupdate haengt): heute nichts, Exit 0
aufbauen gesperrt
FAKE_FLOCK_BELEGT=ja ausfuehren
if [[ $RC -eq 0 && "$(anzahl build)" -eq 0 && "$(anzahl ' tag ')" -eq 0 ]]; then
    ok "Sperre belegt: Exit 0, kein Build"
else falsch "Sperre belegt"; melde; fi

# 12. .env fehlt: Exit 3, nichts angefasst
aufbauen ohne-env
rm -f "$FALL/erp/.env"
ausfuehren
if [[ $RC -eq 3 && "$(anzahl build)" -eq 0 && "$(anzahl ' tag ')" -eq 0 ]]; then
    ok ".env fehlt: Exit 3, kein Build"
else falsch ".env fehlt"; melde; fi

# 13. Alter Stand ohne Tailscale-Version (Zeile 1 ist keine Version): "unbekannt"
aufbauen ohne-version
ALT="alpine 3.22.2
samba-server-4.21.4-r0" ausfuehren
if [[ $RC -eq 0 ]] && enthaelt "Tailscale unbekannt -> 1.106.0"; then
    ok "keine Tailscale-Version lesbar: 'unbekannt' statt Unsinn"
else falsch "keine Tailscale-Version"; melde; fi

exit "$fehler"
