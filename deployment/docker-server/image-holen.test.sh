#!/usr/bin/env bash
# Test fuer image-holen.sh (neue Version laden, auch aus einem privaten Image)
# mit dem echten nachtupdate.sh und einem gefaelschten Docker
# (nachtupdate.testhilfe.sh):
#   bash deployment/docker-server/image-holen.test.sh

set -uo pipefail

# shellcheck source=nachtupdate.testhilfe.sh
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/nachtupdate.testhilfe.sh"

# version <Revision> <Stand-Label> - Versionsanzeige des neuen Images
version() {
    PATH="$FALL/bin:$PATH" FAKE_DIR="$FALL/zustand" FAKE_NEU_REV="$1" FAKE_NEU_STAND="$2" \
        SKRIPT_DIR="$FALL/erp" "${TEST_BASH:-bash}" -Eeuo pipefail -c \
        'trap "echo ERR-Trap" ERR; source "$SKRIPT_DIR/image-holen.sh"; image_version sha256:neu' 2>&1
}

rechte()   { stat -c %a "$1" 2>/dev/null || stat -f %Lp "$1"; }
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

# 11. Ein Teil von nachtupdate.sh fehlt (nicht der ganze Ordner kopiert): melden
#     statt still abbrechen
for teil in image-holen.sh rollback.sh; do
    aufbauen "ohne-$teil" "$CORE_IMAGE"
    rm -f "$FALL/erp/$teil"
    ausfuehren
    if [[ $RC -eq 3 && ! -s "$FALL/zustand/aufrufe" && "$(laeuft)" == sha256:alt ]] \
        && enthaelt "Nachricht [hoch]" && status '"ergebnis": "FEHLER"' && status "Die Datei $teil fehlt" \
        && status "ganzen Ordner" && status "das ERP läuft weiter"; then
        ok "$teil fehlt: Meldung, Exit 3, nichts veraendert"
    else falsch "$teil fehlt"; melde; fi
    # ... und dazu ein unterbrochenes Update: Dann steht das ERP vermutlich
    aufbauen "ohne-$teil-unterbrochen" "$CORE_IMAGE"
    rm -f "$FALL/erp/$teil"
    unterbrochen gestoppt
    ausfuehren --nach-neustart
    if [[ $RC -eq 3 && -f "$FALL/erp/.status/update-laeuft" ]] && enthaelt "Nachricht [dringend]" \
        && status '"ergebnis": "NOTFALL"' && status "Die Datei $teil fehlt" && ! status "läuft weiter"; then
        ok "$teil fehlt, Update unterbrochen: dringende Meldung"
    else falsch "$teil fehlt, Update unterbrochen"; melde; fi
done

# 12. Versionsanzeige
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
