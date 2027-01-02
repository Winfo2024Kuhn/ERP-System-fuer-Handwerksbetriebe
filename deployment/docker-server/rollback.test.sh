#!/usr/bin/env bash
# Test fuer alles, was ein Update zuruecknimmt oder nach einem Abbruch zu Ende
# bringt (Rollback, Neustart, NOTFALL, Import, Signal) - mit dem echten
# nachtupdate.sh und einem gefaelschten Docker (nachtupdate.testhilfe.sh):
#   bash deployment/docker-server/rollback.test.sh

set -uo pipefail

# shellcheck source=nachtupdate.testhilfe.sh
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/nachtupdate.testhilfe.sh"

SICHERUNG_ALT="sicherungen/vor-update-20270101-030000.sql.gz"

# sicherung_anlegen [kaputt] - die Sicherung des unterbrochenen Updates
sicherung_anlegen() {
    mkdir -p "$FALL/erp/sicherungen"
    if [[ "${1-}" == kaputt ]]; then
        echo "kein gzip" > "$FALL/erp/$SICHERUNG_ALT"
    else
        printf -- '-- PostgreSQL database dump\n-- Stand vor dem Update\n' | gzip > "$FALL/erp/$SICHERUNG_ALT"
    fi
}
merker()      { [[ -f "$FALL/erp/.status/update-laeuft" ]]; }
notfall()     { [[ -f "$FALL/erp/.status/notfall" ]]; }
eingespielt() { grep -q -- "$1" "$FALL/zustand/eingespielt" 2>/dev/null; }
# Schritte im Merker beim Einspielen und bei jedem App-Start, eine Zeile
phasen()      { tr '\n' ',' < "$FALL/zustand/phasen" 2>/dev/null; }
# Alte Version laeuft, und auch ein Neustart startet sie
alt_laeuft()  { [[ "$(laeuft)" == sha256:alt && "$(tag "$BILD")" == sha256:alt ]]; }

# 1. Privates Image, neue Version antwortet mit 500: Rollback, danach gesperrt
aufbauen rollback "$KUNDEN_IMAGE"
anmeldung "$(konfig_mit "$GEHEIMNIS")"
FAKE_REGISTRY=privat FAKE_NEU_KAPUTT=ja ausfuehren
if [[ $RC -eq 1 && "$(laeuft)" == sha256:alt && "$(tag "$KUNDEN_IMAGE")" == sha256:alt ]] \
    && [[ "$(anzahl ' up .* app$')" -eq 2 && "$(anzahl 'psql --single-transaction')" -eq 1 ]] \
    && [[ "$(phasen)" == "start-sha256:neu gewechselt,einspielen rollback,start-sha256:alt rollback-db-fertig," ]] \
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

# 2. Stromausfall mitten im Wechsel auf ein privates Image (Updater-Start).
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

# 3. Neustart mitten im Rollback bzw. Import: Datenbank aus der Sicherung, alte Version
for phase in rollback import; do
    aufbauen "neustart-$phase" "$CORE_IMAGE"
    sicherung_anlegen
    unterbrochen "$phase" "$FALL/erp/$SICHERUNG_ALT"
    tag_setzen "$CORE_IMAGE" sha256:neu
    ausfuehren --nach-neustart
    if [[ $RC -eq 1 && "$(anzahl 'psql --single-transaction')" -eq 1 && "$(anzahl ' pull ')" -eq 0 ]] \
        && alt_laeuft && eingespielt "Stand vor dem Update" && eingespielt "DROP SCHEMA public CASCADE" \
        && status "Datenbank auf dem gesicherten Stand" && ! merker && ! notfall; then
        ok "Neustart bei $phase: Datenbank zurueck, alte Version laeuft"
    else falsch "Neustart bei $phase"; melde; fi
done

# 4. Datenbank war schon zurueck: nicht noch einmal einspielen
aufbauen neustart-db-fertig "$CORE_IMAGE"
sicherung_anlegen
unterbrochen rollback-db-fertig "$FALL/erp/$SICHERUNG_ALT"
tag_setzen "$CORE_IMAGE" sha256:neu
ausfuehren --nach-neustart
if [[ $RC -eq 1 && "$(anzahl psql)" -eq 0 ]] && alt_laeuft \
    && status "Datenbank auf Stand vor dem Update" && ! merker && ! notfall; then
    ok "Neustart bei rollback-db-fertig: nur die alte Version gestartet"
else falsch "Neustart bei rollback-db-fertig"; melde; fi

# 5. Jemand hat das ERP inzwischen selbst gestartet: Datenbank nicht anfassen
aufbauen neustart-laeuft-schon "$CORE_IMAGE"
sicherung_anlegen
unterbrochen rollback "$FALL/erp/$SICHERUNG_ALT"
echo sha256:alt > "$FALL/zustand/laufend"
ausfuehren --nach-neustart
if [[ $RC -eq 2 && "$(anzahl psql)" -eq 0 && "$(anzahl ' rm -s ')" -eq 0 ]] && alt_laeuft \
    && status '"ergebnis": "NOTFALL"' && status "NICHT angefasst" && notfall && ! merker; then
    ok "Neustart bei rollback, ERP laeuft schon: NOTFALL, Datenbank unangetastet"
else falsch "Neustart bei rollback, ERP laeuft schon"; melde; fi

# 6. Sicherung kaputt: nichts einspielen, NOTFALL
aufbauen sicherung-kaputt "$CORE_IMAGE"
sicherung_anlegen kaputt
unterbrochen rollback "$FALL/erp/$SICHERUNG_ALT"
ausfuehren --nach-neustart
if [[ $RC -eq 2 && "$(anzahl psql)" -eq 0 ]] && enthaelt "Datenbank bleibt unangetastet" \
    && enthaelt "Nachricht [dringend]" && status '"ergebnis": "NOTFALL"' && notfall && ! merker; then
    ok "Sicherung kaputt: NOTFALL, nichts eingespielt"
else falsch "Sicherung kaputt"; melde; fi

# 7. Unbekannter Schritt im Merker: anhalten statt raten
aufbauen unbekannt "$CORE_IMAGE"
unterbrochen quatsch
ausfuehren --nach-neustart
if [[ $RC -eq 3 && "$(anzahl psql)" -eq 0 && "$(laeuft)" == "-" ]] && notfall && ! merker; then
    ok "unbekannter Schritt: angehalten"
else falsch "unbekannter Schritt"; melde; fi

# 8. Neue Version kaputt UND Zurueckspielen scheitert: NOTFALL
aufbauen rollback-scheitert "$CORE_IMAGE"
FAKE_NEU_KAPUTT=ja FAKE_EINSPIELEN=fehler ausfuehren
if [[ $RC -eq 2 && "$(anzahl ' up .* app$')" -eq 1 ]] && enthaelt "Nachricht [dringend]" \
    && status '"ergebnis": "NOTFALL"' && status "Update UND Zurückspielen sind fehlgeschlagen" \
    && notfall && ! merker; then
    ok "Rollback scheitert: Exit 2, NOTFALL festgehalten"
else falsch "Rollback scheitert"; melde; fi

# 9. ... und die Nacht danach: nur erinnern, kein einziger Docker-Aufruf
: > "$FALL/zustand/aufrufe"
ausfuehren
if [[ $RC -eq 2 && ! -s "$FALL/zustand/aufrufe" ]] && status "ERP: NOTFALL noch offen" && notfall; then
    ok "offener NOTFALL: nichts veraendert, Exit 2"
else falsch "offener NOTFALL"; melde; fi

# 10. Import einer bestehenden Datenbank
aufbauen import "$CORE_IMAGE"
printf -- '-- PostgreSQL database dump\n-- Daten vom alten Server\n' > "$FALL/erp/umzug.sql"
ausfuehren --importieren umzug.sql
if [[ $RC -eq 0 && "$(anzahl ' pull ')" -eq 0 ]] && alt_laeuft && eingespielt "Daten vom alten Server" \
    && ls "$FALL/erp/sicherungen/"vor-import-*.sql.gz >/dev/null 2>&1 && ! merker && ! notfall; then
    ok "Import: vorher gesichert, eingespielt, ERP laeuft"
else falsch "Import"; melde; fi

# 11. Import scheitert: vorheriger Stand kommt zurueck
aufbauen import-scheitert "$CORE_IMAGE"
printf -- '-- PostgreSQL database dump\n-- Daten vom alten Server\n' > "$FALL/erp/umzug.sql"
FAKE_EINSPIELEN=erst-fehler ausfuehren --importieren umzug.sql
if [[ $RC -eq 1 && "$(anzahl 'psql --single-transaction')" -eq 2 ]] && alt_laeuft \
    && eingespielt "database dump complete" && ! eingespielt "Daten vom alten Server" && ! merker && ! notfall; then
    ok "Import scheitert: vorheriger Stand zurueckgespielt"
else falsch "Import scheitert"; melde; fi

# 12. Import einer falschen Datei (MySQL) bzw. einer fehlenden: nichts anfassen
aufbauen import-falsch "$CORE_IMAGE"
echo "-- MySQL dump 10.13" > "$FALL/erp/umzug.sql"
for datei in umzug.sql gibtsnicht.sql; do
    ausfuehren --importieren "$datei"
    if [[ $RC -eq 3 && ! -s "$FALL/zustand/aufrufe" ]] && alt_laeuft && enthaelt "FEHLER: " && ! merker; then
        ok "Import von $datei abgelehnt, nichts veraendert"
    else falsch "Import von $datei"; melde; fi
done

# 13. Abbruch von aussen (TERM) waehrend der Sicherung: alte Version wieder starten
aufbauen term-sichern "$CORE_IMAGE"
FAKE_TERM_BEI=sichern ausfuehren
if [[ $RC -eq 1 && "$(anzahl 'psql --single-transaction')" -eq 0 ]] && alt_laeuft \
    && status "Abbruch von außen (Signal) vor dem Versionswechsel" && ! merker && ! notfall; then
    ok "TERM waehrend der Sicherung: alte Version laeuft wieder"
else falsch "TERM waehrend der Sicherung"; melde; fi

# 14. TERM nach dem Wechsel: Rollback, die neue Version wird aber nicht gesperrt
aufbauen term-wechseln "$CORE_IMAGE"
FAKE_TERM_BEI=wechseln ausfuehren
if [[ $RC -eq 1 && "$(anzahl 'psql --single-transaction')" -eq 1 ]] && alt_laeuft \
    && status "Abbruch von außen (Signal) nach dem Versionswechsel" && ! merker && ! notfall \
    && [[ ! -f "$FALL/erp/.status/gescheiterte-version" ]]; then
    ok "TERM nach dem Wechsel: zurueckgerollt, Version nicht gesperrt"
else falsch "TERM nach dem Wechsel"; melde; fi

# 15. TERM waehrend des Ladens: Das Tag zeigt danach schon auf die neue Version.
#     Ohne Zuruecksetzen wechselte das naechste "docker compose up" ungesichert.
aufbauen term-laden "$CORE_IMAGE"
FAKE_TERM_BEI=laden ausfuehren
if [[ $RC -eq 3 && "$(anzahl ' rm -s ')" -eq 0 && "$(anzahl ' up ')" -eq 0 ]] && alt_laeuft \
    && status "es wurde nichts verändert" && ! merker && ! notfall; then
    ok "TERM waehrend des Ladens: Tag wieder auf der laufenden Version"
else falsch "TERM waehrend des Ladens"; melde; fi

# 16. Hart beendet waehrend des Ladens (Rechner aus, Updater gestoppt): kein Merker,
#     aber das Tag steht schon auf der neuen Version - der naechste Start stellt es zurueck
aufbauen neustart-laden "$CORE_IMAGE"
tag_setzen "$CORE_IMAGE" sha256:neu
ausfuehren --nach-neustart
if [[ $RC -eq 0 && "$(anzahl ' rm -s ')" -eq 0 && "$(anzahl ' up ')" -eq 0 && "$(anzahl ' pull ')" -eq 0 ]] \
    && alt_laeuft && enthaelt "Tag zurueck auf die laufende Version"; then
    ok "Neustart nach hartem Ende beim Laden: Tag wieder auf der laufenden Version"
else falsch "Neustart nach hartem Ende beim Laden"; melde; fi
# Normalfall bei jedem Start: nichts anfassen, kein Log. Ebenso ohne Container
# (erste Einrichtung) und wenn es das Tag noch nicht gibt (ERP_IMAGE umgestellt).
for fall in normal ohne-container ohne-tag; do
    bild="$CORE_IMAGE"; [[ "$fall" != ohne-tag ]] || bild="$KUNDEN_IMAGE"
    aufbauen "neustart-$fall" "$bild"
    vorher="$(tag "$bild")"
    [[ "$fall" != ohne-container ]] || rm -f "$FALL/zustand/laufend"
    ausfuehren --nach-neustart
    if [[ $RC -eq 0 && "$(anzahl '^docker tag')" -eq 0 && "$(tag "$bild")" == "$vorher" && -z "$AUSGABE" ]] \
        && ! ls "$FALL/erp/logs/"nachtupdate-*.log >/dev/null 2>&1; then
        ok "Neustart, $fall: nichts veraendert, kein Log"
    else falsch "Neustart, $fall"; melde; fi
done

# 17. Unerwarteter Skriptfehler: Die Meldung nennt Datei und Zeile, auch wenn er in
#     einer eingebundenen Datei passiert
aufbauen skriptfehler "$CORE_IMAGE"
FAKE_TAG_FEHLER=ja ausfuehren
if [[ $RC -eq 3 && "$(anzahl ' rm -s ')" -eq 0 ]] && alt_laeuft \
    && [[ "$STATUS" =~ Skriptfehler\ in\ nachtupdate\.sh\ Zeile\ [0-9]+,\ es\ wurde\ nichts ]]; then
    ok "Skriptfehler in nachtupdate.sh: Datei und Zeile genannt"
else falsch "Skriptfehler in nachtupdate.sh"; melde; fi
aufbauen skriptfehler-eingebunden "$CORE_IMAGE"
unterbrochen gestoppt
FAKE_TAG_FEHLER=ja ausfuehren --nach-neustart
if [[ $RC -eq 1 ]] && alt_laeuft && ! merker \
    && [[ "$STATUS" =~ Skriptfehler\ in\ rollback\.sh\ Zeile\ [0-9]+\ vor\ dem\ Versionswechsel ]]; then
    ok "Skriptfehler in rollback.sh: Datei und Zeile genannt, alte Version laeuft"
else falsch "Skriptfehler in rollback.sh"; melde; fi

exit "$fehler"
