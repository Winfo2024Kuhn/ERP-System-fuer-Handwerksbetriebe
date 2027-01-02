#!/usr/bin/env bash
# Test fuer image-holen.sh (neue Version laden, auch aus einem privaten Image)
# mit dem echten nachtupdate.sh und einem gefaelschten Docker:
#   bash deployment/docker-server/image-holen.test.sh
#
# Jeder Fall bekommt einen eigenen Wegwerf-Ordner mit Kopien der Skripte, einer
# kleinen .env und gefaelschten Befehlen docker, flock, curl und sleep vorn im
# PATH. Echtes Docker und echtes Internet werden nie benutzt.
#
# Der falsche Docker merkt sich seinen Zustand in Dateien:
#   tags/<name>  Image-ID hinter einem Tag
#   laufend      Image-ID des App-Containers (fehlt = kein Container)
#   aufrufe      jeder Aufruf, eine Zeile
# Images: sha256:alt (laeuft am Anfang), sha256:neu (kommt beim pull).
# Steuerung je Fall:
#   FAKE_REGISTRY  oeffentlich | privat | offline
#   FAKE_ABLEHNUNG Fehlertext der Registry bei "privat"
#   FAKE_NEU_ID    was der pull liefert (Standard sha256:neu)
#   FAKE_NEU_REV, FAKE_NEU_STAND  Labels des neuen Images
#   FAKE_NEU_KAPUTT=ja  neue Version antwortet mit 500 und stuerzt ab (ohne
#                       Absturz wartete das Skript die echte Wartezeit ab)

set -uo pipefail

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
    tag) id="$(id_von "$2")" || exit 1; echo "$id" > "$(tag_datei "$3")" ;;
    rmi) for n in "${@:2}"; do rm -f "$(tag_datei "$n")"; done ;;
    compose)
        if enthaelt ps "$@"; then [[ -f "$Z/laufend" ]] && echo app-container
        elif enthaelt rm "$@"; then rm -f "$Z/laufend"
        elif enthaelt up "$@"; then
            # Nur der Dienst "app" ist das ERP ("up ... postgres" startet es nicht)
            [[ "${!#}" == app ]] || exit 0
            bild="$(sed -n 's/^ERP_IMAGE=//p' "$FAKE_ERP/.env")"
            id_von "$bild" > "$Z/laufend" || exit 1
        elif [[ "$*" == *psql* ]]; then cat > /dev/null
        elif [[ "$*" == *pg_dump* ]]; then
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
    cp "$QUELLE/nachtupdate.sh" "$QUELLE/gemeinsam.sh" "$FALL/erp/"
    cp "$QUELLE/image-holen.sh" "$FALL/erp/" 2>/dev/null
    BILD="$2"
    printf 'KUNDE_NAME=Testbetrieb\nERP_IMAGE=%s\n' "$BILD" > "$FALL/erp/.env"
    werkzeuge_anlegen "$FALL"
    echo sha256:alt > "$FALL/zustand/laufend"
    tag_setzen "$CORE_IMAGE" sha256:alt
    : > "$FALL/zustand/aufrufe"
}

tag_setzen() { local n="${1//:/_}"; echo "$2" > "$FALL/zustand/tags/${n//\//_}"; }

# unterbrochen <Phase> - Stand nach einem Stromausfall mitten im Update: App weg
unterbrochen() {
    mkdir -p "$FALL/erp/.status"
    printf 'PHASE=%s\nALT_ID=sha256:alt\nNEU_ID=sha256:neu\nSICHERUNG=\n' "$1" > "$FALL/erp/.status/update-laeuft"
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

ausfuehren() {
    AUSGABE="$(PATH="$FALL/bin:$PATH" FAKE_DIR="$FALL/zustand" FAKE_ERP="$FALL/erp" \
        FAKE_GEHEIMNIS="$GEHEIMNIS" LOCK_DATEI="$FALL/lock" \
        "${TEST_BASH:-bash}" "$FALL/erp/nachtupdate.sh" "$@" 2>&1 </dev/null)"
    RC=$?
    STATUS="$(cat "$FALL/erp/betriebsstatus/nachtupdate.json" 2>/dev/null)"
}

# version <Revision> <Stand-Label> - Versionsanzeige des neuen Images
version() {
    PATH="$FALL/bin:$PATH" FAKE_DIR="$FALL/zustand" FAKE_NEU_REV="$1" FAKE_NEU_STAND="$2" \
        SKRIPT_DIR="$FALL/erp" "${TEST_BASH:-bash}" -Eeuo pipefail -c \
        'trap "echo ERR-Trap" ERR; source "$SKRIPT_DIR/image-holen.sh"; image_version sha256:neu' 2>&1
}

anzahl()   { grep -c -- "$1" "$FALL/zustand/aufrufe" || true; }
tag()      { local n="${1//:/_}"; cat "$FALL/zustand/tags/${n//\//_}" 2>/dev/null || echo "-"; }
laeuft()   { cat "$FALL/zustand/laufend" 2>/dev/null || echo "-"; }
enthaelt() { case "$AUSGABE" in *"$1"*) return 0 ;; *) return 1 ;; esac; }
status()   { case "$STATUS" in *"$1"*) return 0 ;; *) return 1 ;; esac; }
rechte()   { stat -c %a "$1" 2>/dev/null || stat -f %Lp "$1"; }
melde()    { echo "     rc=$RC status=$STATUS"; echo "$AUSGABE" | sed 's/^/     | /' | tail -n 20
             sed 's/^/     > /' "$FALL/zustand/aufrufe"; }
# Weder Ausgabe noch Logs noch Statusdatei verraten Token oder Konto
verschwiegen() {
    local w
    for w in "$GEHEIMNIS" "$GEHEIMNIS_ALT" "$KONTO"; do
        enthaelt "$w" && return 1
        grep -rq -- "$w" "$FALL/erp/logs" "$FALL/erp/betriebsstatus" "$FALL/erp/.status" && return 1
    done
    return 0
}
# Download gescheitert: Exit 1, App lief durch, Tag zeigt auf die laufende Version
nichts_veraendert() {
    [[ $RC -eq 1 && "$(laeuft)" == sha256:alt && "$(tag "$BILD")" == sha256:alt ]] \
        && [[ "$(anzahl ' rm -s -f app')" -eq 0 && "$(anzahl ' up ')" -eq 0 ]] \
        && enthaelt "Nachricht [hoch]: ERP-Update: Download fehlgeschlagen - Testbetrieb" \
        && status '"ergebnis": "FEHLER"' && status "Es wurde nichts verändert, das ERP läuft weiter.\"" \
        && ! enthaelt "Skriptfehler"
}

# 1. Oeffentliches Image ohne Anmeldung (alle bestehenden Betriebe): wie immer
aufbauen oeffentlich "$CORE_IMAGE"
ausfuehren
if [[ $RC -eq 0 && "$(anzahl ' pull ')" -eq 1 && "$(anzahl "^docker pull -q $CORE_IMAGE\$")" -eq 1 ]] \
    && [[ "$(anzahl ' --config ')" -eq 0 && "$(laeuft)" == sha256:neu && "$(tag "$CORE_IMAGE")" == sha256:neu ]] \
    && enthaelt "Update erfolgreich: aaaaaaa -> bbbbbbb" && status '"ergebnis": "OK"' && status "KI-Hilfe kennt 42 Abschnitte"; then
    ok "oeffentlich, keine Anmeldung: ein pull ohne --config, Update eingespielt"
else falsch "oeffentlich, keine Anmeldung"; melde; fi

# 2. Oeffentliches Image, abgelaufene Anmeldung liegt noch da: wird nicht benutzt
aufbauen oeffentlich-mit-anmeldung "$CORE_IMAGE"
anmeldung "$(konfig_mit "$GEHEIMNIS_ALT")"
ausfuehren
if [[ $RC -eq 0 && "$(anzahl ' pull ')" -eq 1 && "$(anzahl ' --config ')" -eq 0 && "$(laeuft)" == sha256:neu ]]; then
    ok "oeffentlich, alte Anmeldung vorhanden: Anmeldung nicht benutzt"
else falsch "oeffentlich, alte Anmeldung vorhanden"; melde; fi

# 3. Oeffentliches Image unveraendert: nichts zu tun
aufbauen unveraendert "$CORE_IMAGE"
FAKE_NEU_ID=sha256:alt ausfuehren
if [[ $RC -eq 0 && "$(anzahl ' pull ')" -eq 1 && "$(anzahl ' up ')" -eq 0 ]] \
    && enthaelt "Keine neue Version (aktiv: aaaaaaa)"; then
    ok "oeffentlich, keine neue Version: nichts neu gestartet"
else falsch "oeffentlich, keine neue Version"; melde; fi

# 4. Privates Image mit gueltiger Anmeldung: kompletter Wechsel vom Core aus
aufbauen privat "$KUNDEN_IMAGE"
anmeldung "$(konfig_mit "$GEHEIMNIS")"
FAKE_REGISTRY=privat FAKE_NEU_STAND=bbbbbbb-ccccccc ausfuehren
if [[ $RC -eq 0 && "$(anzahl ' pull ')" -eq 2 && "$(laeuft)" == sha256:neu && "$(tag "$KUNDEN_IMAGE")" == sha256:neu ]] \
    && [[ "$(anzahl "^docker --config .*/erp/registry-anmeldung pull -q $KUNDEN_IMAGE\$")" -eq 1 ]] \
    && enthaelt "Update erfolgreich: aaaaaaa -> bbbbbbb-ccccccc" \
    && status "Version aaaaaaa -> bbbbbbb-ccccccc" \
    && ls "$FALL/erp/sicherungen/"vor-update-*.sql.gz >/dev/null 2>&1 \
    && ! enthaelt "denied" && ! enthaelt "FEHLER" && verschwiegen; then
    ok "privat, gueltige Anmeldung: gesichert, gewechselt, kein Fehler im Log"
else falsch "privat, gueltige Anmeldung"; melde; fi
if [[ "$(rechte "$FALL/erp/registry-anmeldung")" == 700 \
    && "$(rechte "$FALL/erp/registry-anmeldung/config.json")" == 600 ]]; then
    ok "Anmeldung nur fuer den Besitzer lesbar (700/600)"
else falsch "Rechte der Anmeldung"; ls -la "$FALL/erp/registry-anmeldung"; fi

# 5. Privates Image ohne Anmeldung
aufbauen privat-ohne "$KUNDEN_IMAGE"
FAKE_REGISTRY=privat ausfuehren
if nichts_veraendert && [[ "$(anzahl ' pull ')" -eq 1 ]] && enthaelt "error from registry: denied" \
    && status "keine Anmeldung" && status "ERP_IMAGE" && status "Abschnitt „Privates Image“"; then
    ok "privat, keine Anmeldung: Meldung nennt fehlende Anmeldung, nichts veraendert"
else falsch "privat, keine Anmeldung"; melde; fi

# 6. Privates Image, Anmeldung abgelaufen. Docker nennt das Konto in der Adresse -
#    es darf trotzdem nirgends stehen.
aufbauen privat-abgelaufen "$KUNDEN_IMAGE"
anmeldung "$(konfig_mit "$GEHEIMNIS_ALT")"
FAKE_REGISTRY=privat \
    FAKE_ABLEHNUNG="Error response from daemon: Head \"https://ghcr.io/token?account=$KONTO&service=ghcr.io\": UNAUTHORIZED" \
    ausfuehren
if nichts_veraendert && [[ "$(anzahl ' pull ')" -eq 2 ]] && enthaelt "UNAUTHORIZED" \
    && status "abgelaufen" && status "Abschnitt „Privates Image“" && verschwiegen; then
    ok "privat, Anmeldung abgelaufen: eigene Meldung, Konto und Token verschwiegen"
else falsch "privat, Anmeldung abgelaufen"; melde; fi

# 7. Jeder Fehlertext, der "kein Zugriff" heisst, fuehrt zur Anmelde-Meldung
for text in "unauthorized: authentication failed" "403 Forbidden" "no basic auth credentials" \
    "Authentication required"; do
    aufbauen "ablehnung-${text//[^a-zA-Z0-9]/-}" "$KUNDEN_IMAGE"
    FAKE_REGISTRY=privat FAKE_ABLEHNUNG="$text" ausfuehren
    if nichts_veraendert && status "keine Anmeldung"; then ok "Ablehnung erkannt: $text"
    else falsch "Ablehnung: $text"; melde; fi
done

# 8. Kein Internet - ohne und mit hinterlegter Anmeldung
aufbauen offline "$CORE_IMAGE"
FAKE_REGISTRY=offline ausfuehren
if nichts_veraendert && [[ "$(anzahl ' pull ')" -eq 1 ]] && enthaelt "no such host" \
    && status "Internet" && status "Genaueres steht im Log: logs/nachtupdate-" && ! status "Anmeldung"; then
    ok "kein Internet: allgemeine Meldung"
else falsch "kein Internet"; melde; fi
aufbauen offline-mit-anmeldung "$KUNDEN_IMAGE"
anmeldung "$(konfig_mit "$GEHEIMNIS")"
FAKE_REGISTRY=offline ausfuehren
if nichts_veraendert && status "Internet" && ! status "Anmeldung" && verschwiegen; then
    ok "kein Internet, Anmeldung vorhanden: allgemeine Meldung"
else falsch "kein Internet, Anmeldung vorhanden"; melde; fi

# 9. Leere config.json und der Rest nach "docker logout" zaehlen als keine Anmeldung
for inhalt in "" '{"auths": {}}'; do
    aufbauen "leer-${#inhalt}" "$KUNDEN_IMAGE"
    anmeldung "$inhalt"
    FAKE_REGISTRY=privat ausfuehren
    if nichts_veraendert && [[ "$(anzahl ' pull ')" -eq 1 ]] && status "keine Anmeldung"; then
        ok "config.json '$inhalt' zaehlt als keine Anmeldung"
    else falsch "config.json '$inhalt'"; melde; fi
done

# 10. Platte voll - auch wenn eine Anmeldung hinterlegt ist
aufbauen platte-voll "$KUNDEN_IMAGE"
anmeldung "$(konfig_mit "$GEHEIMNIS_ALT")"
FAKE_REGISTRY=privat \
    FAKE_ABLEHNUNG="failed to register layer: write /app/app.jar: No space left on device" ausfuehren
if nichts_veraendert && status "Speicherplatz" && ! status "Anmeldung" && ! status "Internet"; then
    ok "Platte voll: eigene Meldung"
else falsch "Platte voll"; melde; fi

# 11. Privates Image, neue Version antwortet mit 500: Rollback, danach gesperrt
aufbauen rollback "$KUNDEN_IMAGE"
anmeldung "$(konfig_mit "$GEHEIMNIS")"
FAKE_REGISTRY=privat FAKE_NEU_KAPUTT=ja ausfuehren
if [[ $RC -eq 1 && "$(laeuft)" == sha256:alt && "$(tag "$KUNDEN_IMAGE")" == sha256:alt ]] \
    && [[ "$(anzahl ' up .* app$')" -eq 2 && "$(anzahl 'psql --single-transaction')" -eq 1 ]] \
    && enthaelt "Rollback erfolgreich" && status "Die alte Version läuft wieder" \
    && [[ ! -f "$FALL/erp/.status/update-laeuft" && ! -f "$FALL/erp/.status/notfall" ]]; then
    ok "privat, neue Version kaputt: zurueckgerollt, Tag auf der alten Version"
else falsch "privat, neue Version kaputt"; melde; fi
: > "$FALL/zustand/aufrufe"
FAKE_REGISTRY=privat FAKE_NEU_KAPUTT=ja ausfuehren
if [[ $RC -eq 0 && "$(anzahl ' up ')" -eq 0 && "$(anzahl ' rm -s ')" -eq 0 ]] \
    && [[ "$(laeuft)" == sha256:alt && "$(tag "$KUNDEN_IMAGE")" == sha256:alt ]] \
    && enthaelt "schon einmal gescheitert"; then
    ok "privat, naechste Nacht: gescheiterte Version uebersprungen"
else falsch "privat, naechste Nacht"; melde; fi

# 12. Stromausfall mitten im Wechsel auf ein privates Image (Updater-Start).
#     Das Tag steht absichtlich auf der jeweils falschen Version.
aufbauen neustart-gestoppt "$KUNDEN_IMAGE"
unterbrochen gestoppt
tag_setzen "$KUNDEN_IMAGE" sha256:neu
FAKE_REGISTRY=privat ausfuehren --nach-neustart
if [[ $RC -eq 1 && "$(laeuft)" == sha256:alt && "$(tag "$KUNDEN_IMAGE")" == sha256:alt ]] \
    && [[ "$(anzahl ' pull ')" -eq 0 && "$(anzahl ' up .* postgres$')" -eq 1 ]] \
    && [[ ! -f "$FALL/erp/.status/update-laeuft" ]] && status "Die alte Version läuft"; then
    ok "Neustart vor dem Wechsel: alte Version laeuft, kein pull"
else falsch "Neustart vor dem Wechsel"; melde; fi
aufbauen neustart-gewechselt "$KUNDEN_IMAGE"
unterbrochen gewechselt
tag_setzen "$KUNDEN_IMAGE" sha256:alt
FAKE_REGISTRY=privat FAKE_NEU_STAND=bbbbbbb-ccccccc ausfuehren --nach-neustart
if [[ $RC -eq 0 && "$(laeuft)" == sha256:neu && "$(tag "$KUNDEN_IMAGE")" == sha256:neu ]] \
    && [[ "$(anzahl ' pull ')" -eq 0 && ! -f "$FALL/erp/.status/update-laeuft" ]] \
    && status "Version aaaaaaa -> bbbbbbb-ccccccc (nach Unterbrechung abgeschlossen)"; then
    ok "Neustart nach dem Wechsel: neue Version laeuft, kein pull"
else falsch "Neustart nach dem Wechsel"; melde; fi

# 13. image-holen.sh fehlt (nur nachtupdate.sh kopiert): melden statt still abbrechen
aufbauen unvollstaendig "$CORE_IMAGE"
rm -f "$FALL/erp/image-holen.sh"
ausfuehren
if [[ $RC -eq 3 && ! -s "$FALL/zustand/aufrufe" && "$(laeuft)" == sha256:alt ]] \
    && enthaelt "Nachricht [hoch]" && status '"ergebnis": "FEHLER"' && status "image-holen.sh" \
    && status "ganzen Ordner" && status "das ERP läuft weiter"; then
    ok "image-holen.sh fehlt: Meldung, Exit 3, nichts veraendert"
else falsch "image-holen.sh fehlt"; melde; fi
# ... und dazu ein unterbrochenes Update: Dann steht das ERP vermutlich
aufbauen unvollstaendig-unterbrochen "$CORE_IMAGE"
rm -f "$FALL/erp/image-holen.sh"
unterbrochen gestoppt
ausfuehren --nach-neustart
if [[ $RC -eq 3 && -f "$FALL/erp/.status/update-laeuft" ]] && enthaelt "Nachricht [dringend]" \
    && status '"ergebnis": "NOTFALL"' && status "ganzen Ordner" && ! status "läuft weiter"; then
    ok "image-holen.sh fehlt, Update unterbrochen: dringende Meldung"
else falsch "image-holen.sh fehlt, Update unterbrochen"; melde; fi

# 14. Versionsanzeige
# versionsfall <Revision> <Label> <erwartet>
versionsfall() {
    local ist
    ist="$(version "$1" "$2")"
    if [[ "$ist" == "$3" ]]; then ok "Version '$1' mit Stand '$2' -> $3"
    else falsch "Version '$1' mit Stand '$2': '$ist' statt '$3'"; fi
}
aufbauen version "$CORE_IMAGE"
versionsfall abc1234567 "" abc1234
versionsfall abc1234567 "<no value>" abc1234
versionsfall abc1234567 abc1234-def5678 abc1234-def5678
versionsfall abc1234567 def5678 abc1234-def5678
versionsfall fff9999999 abc1234-def5678 abc1234-def5678
versionsfall unbekannt abc1234-def5678 abc1234-def5678
versionsfall fff9999999 test-def5678 fff9999-test-def5678
versionsfall abc1234567 'def"; rm -rf' abc1234
versionsfall abc1234567 "$(printf '%041d' 0)" abc1234
versionsfall "" "" neu

exit "$fehler"
