#!/usr/bin/env bash
# Gemeinsame Grundlage der Tests fuer das Nachtupdate (image-holen.test.sh,
# rollback.test.sh): gefaelschtes Docker, Aufbau eines Falls, Abfragen. Wird mit
# "source" eingebunden - ein Testfall steht hier nicht.
#
# Jeder Fall bekommt einen eigenen Wegwerf-Ordner mit Kopien der Skripte, einer
# kleinen .env und gefaelschten Befehlen docker, flock, curl und sleep vorn im
# PATH. Echtes Docker und echtes Internet werden nie benutzt.
#
# Der falsche Docker merkt sich seinen Zustand in Dateien:
#   tags/<name>  Image-ID hinter einem Tag
#   laufend      Image-ID des App-Containers (fehlt = kein Container)
#   aufrufe      jeder Aufruf, eine Zeile
#   phasen       Schritt im Merker .status/update-laeuft, als die Datenbank
#                eingespielt bzw. die App gestartet wurde ("einspielen rollback")
#   eingespielt  was zuletzt in die Datenbank zurueckgespielt wurde (SQL)
# Images: sha256:alt (laeuft am Anfang), sha256:neu (kommt beim pull).
# Steuerung je Fall:
#   FAKE_REGISTRY  oeffentlich | privat | offline
#   FAKE_ABLEHNUNG Fehlertext der Registry bei "privat"
#   FAKE_NEU_ID    was der pull liefert (Standard sha256:neu)
#   FAKE_NEU_REV, FAKE_NEU_STAND  Labels des neuen Images
#   FAKE_NEU_KAPUTT=ja  neue Version antwortet mit 500 und stuerzt ab (ohne
#                       Absturz wartete das Skript die echte Wartezeit ab)
#   FAKE_EINSPIELEN     fehler | erst-fehler: Zurueckspielen der Datenbank
#                       scheitert immer bzw. nur beim ersten Mal
#   FAKE_TAG_FEHLER=ja  der erste "docker tag" scheitert (unerwarteter Fehler)
#   FAKE_TERM_BEI       laden | sichern | wechseln: TERM an nachtupdate.sh, waehrend
#                       das Image geladen, die Datenbank gesichert bzw. die neue
#                       Version gestartet wird

# SC2034: Die Variablen hier benutzen die Tests.
# shellcheck disable=SC2034

QUELLE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP_BASIS="$(mktemp -d)"
trap 'rm -rf "$TMP_BASIS"' EXIT

fehler=0
ok()     { echo "OK   $1"; }
falsch() { echo "FAIL $1"; fehler=1; }

CORE_IMAGE="ghcr.io/winfo2024kuhn/erp-system-fuer-handwerksbetriebe:stable"
KUNDEN_IMAGE="ghcr.io/winfo2024kuhn/erp-kunde-beispiel:stable"
# Dummy-Werte: duerfen nirgends in Ausgabe, Log oder Statusdatei auftauchen
GEHEIMNIS="dummy-geheim-gueltig"
GEHEIMNIS_ALT="dummy-geheim-abgelaufen"
KONTO="beispielkonto"

# Legt den falschen Docker samt flock, curl und sleep in $1/bin an.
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
enthaelt() { local w; for w in "${@:2}"; do [[ "$w" == "$1" ]] && return 0; done; return 1; }
label() {
    case "$1 $2" in
        "sha256:alt "*revision*) echo "aaaaaaa1111" ;;
        "sha256:neu "*revision*) echo "${FAKE_NEU_REV-bbbbbbb2222}" ;;
        "sha256:neu "*ki-hilfe*) echo 42 ;;
        "sha256:neu "*kunde.stand*) echo "${FAKE_NEU_STAND-}" ;;
        *) echo "<no value>" ;;
    esac
}
# Schickt nachtupdate.sh einmal TERM, waehrend es auf diesen Befehl wartet. Das
# Signal ist damit sicher da, bevor der Befehl endet - kein Wettlauf.
abbrechen_bei() {
    [[ "${FAKE_TERM_BEI:-}" == "$1" && ! -f "$Z/abgebrochen" ]] || return 0
    : > "$Z/abgebrochen"
    kill -TERM "$(cat "$Z/pid")"
}
# Haelt fest, welcher Schritt im Merker steht (danach richtet sich ein Neustart)
phase_notieren() {
    echo "$1 $(sed -n 's/^PHASE=//p' "$FAKE_ERP/.status/update-laeuft" 2>/dev/null)" >> "$Z/phasen"
}
konfig=""
if [[ "$1" == --config ]]; then konfig="$2"; shift 2; fi
case "$1" in
    pull)
        # Wie ghcr: Ein ungueltiges Token wird auch beim oeffentlichen Image abgelehnt
        zugang=keiner
        if [[ -n "$konfig" ]]; then
            zugang=falsch
            grep -q "$FAKE_GEHEIMNIS" "$konfig/config.json" 2>/dev/null && zugang=richtig
        fi
        case "${FAKE_REGISTRY:-oeffentlich} $zugang" in
            "oeffentlich keiner"|"oeffentlich richtig"|"privat richtig")
                echo "${FAKE_NEU_ID:-sha256:neu}" > "$(tag_datei "${!#}")"
                abbrechen_bei laden
                echo "${!#}" ;;
            offline*)
                echo 'Error response from daemon: Get "https://ghcr.io/v2/": dial tcp: lookup ghcr.io: no such host' >&2
                exit 1 ;;
            *)
                echo "${FAKE_ABLEHNUNG:-Error response from daemon: error from registry: denied}" >&2
                exit 1 ;;
        esac ;;
    inspect)
        [[ -f "$Z/laufend" ]] || { echo "Error: No such object" >&2; exit 1; }
        case "$3" in
            '{{.Image}}') cat "$Z/laufend" ;;
            '{{.RestartCount}}') echo 0 ;;
            '{{.State.Status}}')
                if [[ "${FAKE_NEU_KAPUTT:-}" == ja && "$(cat "$Z/laufend")" == sha256:neu ]]; then echo exited
                else echo running; fi ;;
            *) echo running ;;
        esac ;;
    image)
        [[ "$2" == inspect ]] || exit 0
        id="$(id_von "${!#}")" || { echo "Error: No such image" >&2; exit 1; }
        case "$4" in
            '{{.Id}}') echo "$id" ;;
            *) label "$id" "$4" ;;
        esac ;;
    tag)
        if [[ "${FAKE_TAG_FEHLER:-}" == ja && ! -f "$Z/tag-gescheitert" ]]; then
            : > "$Z/tag-gescheitert"
            exit 1
        fi
        id="$(id_von "$2")" || exit 1; echo "$id" > "$(tag_datei "$3")" ;;
    rmi) for n in "${@:2}"; do rm -f "$(tag_datei "$n")"; done ;;
    compose)
        if enthaelt ps "$@"; then [[ -f "$Z/laufend" ]] && echo app-container
        elif enthaelt rm "$@"; then rm -f "$Z/laufend"
        elif enthaelt up "$@"; then
            # Nur der Dienst "app" ist das ERP ("up ... postgres" startet es nicht)
            [[ "${!#}" == app ]] || exit 0
            bild="$(sed -n 's/^ERP_IMAGE=//p' "$FAKE_ERP/.env")"
            id_von "$bild" > "$Z/laufend" || exit 1
            phase_notieren "start-$(cat "$Z/laufend")"
            [[ "$(cat "$Z/laufend")" != sha256:neu ]] || abbrechen_bei wechseln
        elif [[ "$*" == *single-transaction* ]]; then
            cat > "$Z/eingespielt"
            phase_notieren einspielen
            case "${FAKE_EINSPIELEN:-}" in
                fehler) exit 3 ;;
                erst-fehler) [[ -f "$Z/schon-gescheitert" ]] || { : > "$Z/schon-gescheitert"; exit 3; } ;;
            esac
        elif [[ "$*" == *psql* ]]; then cat > /dev/null
        elif [[ "$*" == *pg_dump* ]]; then
            abbrechen_bei sichern
            printf -- '-- PostgreSQL database dump\n-- PostgreSQL database dump complete\n'
        fi ;;
esac
exit 0
FAKE
    printf '#!/bin/sh\nexit 0\n' > "$1/bin/flock"
    printf '#!/bin/sh\nexit 0\n' > "$1/bin/sleep"
    cat > "$1/bin/curl" <<'FAKE'
#!/bin/sh
if [ "${FAKE_NEU_KAPUTT:-}" = ja ] && [ "$(cat "$FAKE_DIR/laufend" 2>/dev/null)" = sha256:neu ]; then printf 500
else printf 200; fi
FAKE
    chmod +x "$1/bin/"*
}

# aufbauen <Fall> <Image in der .env> - App laeuft mit sha256:alt, Tag des Core-Images zeigt darauf
aufbauen() {
    FALL="$TMP_BASIS/$1"
    mkdir -p "$FALL/erp" "$FALL/zustand/tags"
    local teil
    for teil in nachtupdate.sh gemeinsam.sh image-holen.sh rollback.sh; do
        [[ -f "$QUELLE/$teil" ]] && cp "$QUELLE/$teil" "$FALL/erp/"
    done
    BILD="$2"
    printf 'KUNDE_NAME=Testbetrieb\nERP_IMAGE=%s\n' "$BILD" > "$FALL/erp/.env"
    werkzeuge_anlegen "$FALL"
    echo sha256:alt > "$FALL/zustand/laufend"
    tag_setzen "$CORE_IMAGE" sha256:alt
    : > "$FALL/zustand/aufrufe"
}

tag_setzen() { local n="${1//:/_}"; echo "$2" > "$FALL/zustand/tags/${n//\//_}"; }

# unterbrochen <Phase> [Sicherung] - Stand nach einem Stromausfall mitten im
# Update: App weg, der Merker .status/update-laeuft steht noch
unterbrochen() {
    mkdir -p "$FALL/erp/.status"
    printf 'PHASE=%s\nALT_ID=sha256:alt\nNEU_ID=sha256:neu\nSICHERUNG=%s\n' "$1" "${2-}" \
        > "$FALL/erp/.status/update-laeuft"
    rm -f "$FALL/zustand/laufend"
}

# anmeldung <Inhalt> - wie nach "docker login", absichtlich mit zu weiten Rechten
anmeldung() {
    mkdir -p "$FALL/erp/registry-anmeldung"
    printf '%s' "$1" > "$FALL/erp/registry-anmeldung/config.json"
    chmod 755 "$FALL/erp/registry-anmeldung"
    chmod 644 "$FALL/erp/registry-anmeldung/config.json"
}
konfig_mit() { printf '{"auths": {"ghcr.io": {"auth": "%s"}}}' "$1"; }

# ausfuehren [Option ...] - setzt AUSGABE, RC und STATUS. Die Prozessnummer von
# nachtupdate.sh steht in zustand/pid (fuer FAKE_TERM_BEI).
ausfuehren() {
    AUSGABE="$(PATH="$FALL/bin:$PATH" FAKE_DIR="$FALL/zustand" FAKE_ERP="$FALL/erp" \
        FAKE_GEHEIMNIS="$GEHEIMNIS" LOCK_DATEI="$FALL/lock" \
        "${TEST_BASH:-bash}" -c 'echo $$ > "$FAKE_DIR/pid"; exec "$BASH" "$@"' _ \
        "$FALL/erp/nachtupdate.sh" "$@" 2>&1 </dev/null)"
    RC=$?
    STATUS="$(cat "$FALL/erp/betriebsstatus/nachtupdate.json" 2>/dev/null)"
}

anzahl()   { grep -c -- "$1" "$FALL/zustand/aufrufe" || true; }
tag()      { local n="${1//:/_}"; cat "$FALL/zustand/tags/${n//\//_}" 2>/dev/null || echo "-"; }
laeuft()   { cat "$FALL/zustand/laufend" 2>/dev/null || echo "-"; }
enthaelt() { case "$AUSGABE" in *"$1"*) return 0 ;; *) return 1 ;; esac; }
status()   { case "$STATUS" in *"$1"*) return 0 ;; *) return 1 ;; esac; }
melde()    { echo "     rc=$RC status=$STATUS"; echo "$AUSGABE" | sed 's/^/     | /' | tail -n 20
             sed 's/^/     > /' "$FALL/zustand/aufrufe"; }
