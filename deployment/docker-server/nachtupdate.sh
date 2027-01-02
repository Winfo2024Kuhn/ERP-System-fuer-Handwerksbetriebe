#!/usr/bin/env bash
# =============================================================================
# ERP Handwerk - Nachtupdate mit automatischem Rollback
# =============================================================================
# Laeuft jede Nacht um 3 Uhr im Updater-Container (siehe docker-compose.yml,
# updater/). Pull-Prinzip: Der Rechner holt sich neue Versionen selbst ab,
# GitHub braucht keinen Zugang ins Firmennetz.
#
# Ablauf - erst absichern, dann schrauben:
#   1. Neue Version aus der Registry holen (image-holen.sh, auch aus einem
#      privaten Image). Ist es dieselbe wie aktiv -> fertig.
#   2. Pruefen, dass die aktuelle Version gesund laeuft (sonst kein Update).
#   3. App stoppen, DANN Datenbank sichern. In dieser Reihenfolge, damit
#      zwischen Sicherung und Update nichts mehr geschrieben wird, was ein
#      Rollback verschlucken wuerde.
#   4. Neue Version starten - sie fuehrt offene Flyway-Migrationen selbst aus.
#   5. /actuator/health abfragen, bis 200 kommt oder die Wartezeit um ist.
#   6. Fehlgeschlagen -> neue Version stoppen, Datenbank aus der Sicherung
#      zurueckholen, alte Version starten, Handy-Nachricht schicken
#      (rollback.sh, ebenso die Wiederaufnahme nach einem Abbruch).
#
# Eine Version, die schon einmal gescheitert ist, wird nicht jede Nacht neu
# versucht, sondern erst wieder, wenn eine neuere kommt (oder mit --erzwingen).
#
# Die KI-Hilfe lernt dabei mit: Ihr Wissen (die RAG-Datei aus Doku und
# Quellcode) steckt im Image unter /app/ki-hilfe/. Mit der neuen Version kommt
# das passende Wissen, mit einem Rollback wieder das alte - hier ist dafuer
# nichts zu tun (erzeugt beim Image-Bau, siehe RAG_INDEXING.md). Im Log und in
# der Erfolgsmeldung steht, wie viele Abschnitte die KI-Hilfe jetzt kennt.
#
# Das Ergebnis steht danach in betriebsstatus/nachtupdate.json - das ERP zeigt
# gescheiterte Updates Admins unter "Benachrichtigungen" an.
#
# Welche Version laeuft, steht im lokalen Tag ERP_IMAGE (z.B. ...:stable).
# Nach dem Pull wird es sofort wieder auf die laufende Version gesetzt und erst
# beim Wechsel auf die neue - so startet auch ein zwischenzeitlicher Neustart
# nie ungesichert eine neue Version.
#
# Aufruf (im Updater: docker compose exec updater bash /erp/nachtupdate.sh ...):
#   nachtupdate.sh                       normales Nachtupdate
#   nachtupdate.sh --erzwingen           auch gescheiterte Version / ungesunde Ausgangslage
#   nachtupdate.sh --nach-neustart       nur ein unterbrochenes Update zu Ende bringen bzw. das Tag richtigstellen
#   nachtupdate.sh --importieren <datei> bestehende Datenbank uebernehmen (Umzug)
# Exit-Codes:
#   0  nichts zu tun oder Update erfolgreich
#   1  Update nicht eingespielt bzw. zurueckgerollt - alte Version laeuft
#   2  NOTFALL: Rollback fehlgeschlagen, ERP laeuft evtl. nicht
#   3  Voraussetzung fehlt (Einrichtung, Docker, .env ...)
# =============================================================================

# SC2016: Die $POSTGRES_*/$ERP_DB_*-Variablen in den sh -c '...'-Aufrufen sollen
#         bewusst erst IM Datenbank-Container aufgeloest werden - das Passwort
#         verlaesst ihn nie.
# SC2012: ls -t sortiert nur unsere eigenen Sicherungsdateien (ohne Leerzeichen).
# shellcheck disable=SC2016,SC2012

set -Eeuo pipefail
# Sicherungen und Logs enthalten Kundendaten: nur fuer root lesbar
umask 077

SKRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SKRIPT_DIR"

# Pfade, .env lesen, Handy-Nachricht, Datenbank sichern
# shellcheck source=gemeinsam.sh
source "$SKRIPT_DIR/gemeinsam.sh"
STATUS_BEREICH=nachtupdate

# Hier merkt sich das Skript die Image-ID einer gescheiterten Version
GESCHEITERT_DATEI="$STATUS_DIR/gescheiterte-version"

VORHER_TAG="erp-app:vorher"
NEU_TAG="erp-app:neu"
# Steht vom Stoppen der App bis zum Ende (Phase, Versionen, Sicherung). Im
# Updater-Container ist crond PID 1 - wird der Container gestoppt (Windows-
# Neustart, Docker Desktop beendet), stirbt dieses Skript per SIGKILL, ohne dass
# ein Trap laeuft. Der naechste Start (--nach-neustart bzw. der naechste
# Nachtlauf) liest die Datei und bringt das Update sauber zu Ende.
LAUF_DATEI="$STATUS_DIR/update-laeuft"
# Ein NOTFALL (Rollback gescheitert, Eingriff von aussen ...) ist kein
# "unterbrochener Lauf": Hier darf keine Automatik mehr eine alte Sicherung
# zurueckspielen - inzwischen kann laengst wieder gearbeitet worden sein. Solange
# diese Datei existiert, veraendert das Skript nichts und erinnert nur. Ein
# Mensch prueft und loescht sie danach.
NOTFALL_DATEI="$STATUS_DIR/notfall"
NOTFALL_HINWEIS="Die Automatik ist angehalten, bis jemand nachgesehen und die Datei .status/notfall gelöscht hat."
GESCHEITERT_TAG="erp-app:gescheitert"

ERZWINGEN=nein
MODUS=update
IMPORT_DATEI=""
case "${1-}" in
    --erzwingen) ERZWINGEN=ja ;;
    --nach-neustart) MODUS=nach-neustart ;;
    --importieren) MODUS=importieren; IMPORT_DATEI="${2-}" ;;
    "") ;;
    *) echo "Unbekannte Option: $1" >&2; exit 3 ;;
esac

ZEITSTEMPEL="$(date +%Y%m%d-%H%M%S)"
mkdir -p "$SICHERUNGS_DIR" "$LOG_DIR" "$STATUS_DIR"
LOG_DATEI="$LOG_DIR/nachtupdate-$ZEITSTEMPEL.log"
exec > >(tee -a "$LOG_DATEI") 2>&1

if [[ ! -f "$ENV_DATEI" ]]; then
    log "FEHLER: $ENV_DATEI fehlt - zuerst einrichten.sh ausfuehren."
    exit 3
fi

einstellungen_lesen

# Fehlt ein Teil dieses Skripts (nicht der ganze Ordner kopiert), hoerten die
# Updates sonst still auf. Steht noch ein unterbrochener Lauf oder NOTFALL offen,
# laeuft das ERP evtl. nicht.
for teil in image-holen.sh rollback.sh; do
    [[ ! -f "$SKRIPT_DIR/$teil" ]] || continue
    unvollstaendig="Der ERP-Ordner ist unvollständig: Die Datei $teil fehlt. Bitte den ganzen Ordner neu kopieren (README, Abschnitt Alltag)."
    if [[ -f "$LAUF_DATEI" || -f "$NOTFALL_DATEI" ]]; then
        melden NOTFALL "NOTFALL ERP - $KUNDE_NAME" \
            "$unvollstaendig Ein früheres Update ist noch nicht abgeschlossen - bitte prüfen, ob das ERP läuft. Nach dem Kopieren den Updater neu starten: docker compose restart updater"
    else
        melden FEHLER "ERP-Update nicht möglich - $KUNDE_NAME" \
            "$unvollstaendig Es wurde nichts verändert, das ERP läuft weiter."
    fi
    exit 3
done
# Neue Version laden (auch aus einem privaten Image), Versionen benennen
# shellcheck source=image-holen.sh
source "$SKRIPT_DIR/image-holen.sh"
# Rollback, Reaktion auf Fehler und Signale, Wiederaufnahme nach Neustart
# shellcheck source=rollback.sh
source "$SKRIPT_DIR/rollback.sh"

ERP_IMAGE="$(env_wert ERP_IMAGE)"
APP_PORT="$(env_wert APP_PORT 8080)"
# Im Updater-Container setzt docker-compose.yml HEALTH_URL (http://app:8080/...)
HEALTH_URL="${HEALTH_URL:-$(env_wert HEALTH_URL "http://127.0.0.1:$APP_PORT/actuator/health")}"
LOCK_DATEI="${LOCK_DATEI:-$STATUS_DIR/lock}"
WARTEZEIT="$(env_wert HEALTH_WARTEZEIT_SEKUNDEN 300)"
SICHERUNGEN_BEHALTEN="$(env_wert SICHERUNGEN_BEHALTEN 14)"

# Aeltere .env-Dateien enthalten noch COMPOSE_PROFILES. "postgres" ist harmlos;
# eine Installation, die noch auf MySQL laeuft, darf nicht angefasst werden.
# Geprueft wird weiter unten (dann mit Handy-Nachricht).
ALTE_DATENBANKWAHL="$(env_wert COMPOSE_PROFILES)"

zahl_pruefen HEALTH_WARTEZEIT_SEKUNDEN "$WARTEZEIT" 30
zahl_pruefen SICHERUNGEN_BEHALTEN "$SICHERUNGEN_BEHALTEN" 1
zahl_pruefen APP_PORT "$APP_PORT" 1
WARTEZEIT=$((10#$WARTEZEIT))
SICHERUNGEN_BEHALTEN=$((10#$SICHERUNGEN_BEHALTEN))

# Netz fuer die Meldung "keine Sicherung": Laeuft dieser Ordner mit einem alten
# Updater-Image (ohne Sicherungs-Zeitplan), gibt es sonst nie eine Statusdatei
# - und das ERP schwiege. So meldet es nach einem Tag "noch nie gelaufen".
bash "$SKRIPT_DIR/sicherung.sh" --status-anlegen >/dev/null 2>&1 || true

PHASE="start"
SICHERUNG=""
ALT_ID=""
NEU_ID=""
ALT_VERSION="?"
NEU_VERSION="?"

# -----------------------------------------------------------------------------
# Bausteine
# -----------------------------------------------------------------------------

# Schreibt ins Log, was die KI-Hilfe mit der neuen Version weiss, und setzt
# KI_HILFE_TEXT fuer die Erfolgsmeldung. Nie in $(...) aufrufen (sonst landet
# die Log-Zeile im Text).
ki_hilfe_melden() {
    local n
    n="$(ki_hilfe_abschnitte "$1")"
    if [[ -n "$n" ]]; then
        log "KI-Hilfe: Wissen mit der neuen Version aktualisiert ($n Abschnitte)."
        KI_HILFE_TEXT=", KI-Hilfe kennt $n Abschnitte"
    else
        log "KI-Hilfe: Die neue Version bringt keine RAG-Datei mit - sie antwortet ohne Programmwissen."
        KI_HILFE_TEXT=""
    fi
}

app_container() {
    "${COMPOSE[@]}" ps -a -q app 2>/dev/null | head -n 1
}

# Wartet, bis /actuator/health mit 200 antwortet. Bricht frueh ab, wenn der
# Container abstuerzt oder (bei frisch gestarteten Containern) neu gestartet
# wurde. Fuer die schon laufende alte Version zaehlen alte Neustarts nicht.
# warte_auf_gesund <Sekunden> [neustarts_zaehlen: ja|nein]
warte_auf_gesund() {
    local ende=$((SECONDS + $1)) zaehlen="${2:-ja}" code container status neustarts
    while (( SECONDS < ende )); do
        code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 3 "$HEALTH_URL" || true)"
        if [[ "$code" == "200" ]]; then
            return 0
        fi
        container="$(app_container)"
        if [[ -z "$container" ]]; then
            log "App-Container fehlt."
            return 1
        fi
        status="$(docker inspect -f '{{.State.Status}}' "$container" 2>/dev/null || echo unbekannt)"
        neustarts="$(docker inspect -f '{{.RestartCount}}' "$container" 2>/dev/null || echo 0)"
        if [[ "$zaehlen" != "ja" ]]; then
            neustarts=0
        fi
        if [[ "$status" == "exited" || "$status" == "dead" || "$neustarts" -gt 0 ]]; then
            log "App-Container ist abgestuerzt (Status: $status, Neustarts: $neustarts)."
            return 1
        fi
        sleep 1
    done
    log "Keine Antwort mit 200 von $HEALTH_URL innerhalb von $1 s."
    return 1
}

app_starten() {
    "${COMPOSE[@]}" up -d --no-deps --force-recreate app
}

# App anhalten UND Container entfernen: Ein gestoppter Container mit
# restart: always liefe nach einem Docker-Neustart sonst von selbst wieder an -
# mitten in Sicherung, Rollback oder Import.
app_anhalten() {
    "${COMPOSE[@]}" rm -s -f app
}

# laufende_image_id: Image-ID, mit der der App-Container gerade laeuft
laufende_image_id() {
    local container
    container="$(app_container)"
    [[ -n "$container" ]] && docker inspect -f '{{.Image}}' "$container"
}

# Die App ist vor der Sicherung gestoppt. Eine Verbindung, die beim harten
# Entfernen ihres Containers "idle in transaction" haengen blieb, haelt aber
# evtl. noch Sperren - trennen, sonst wartet pg_dump vergeblich (und das
# Nachtupdate haengt still mit ausgeschaltetem ERP). Nur hier, NICHT in der
# taeglichen Sicherung: dort laeuft das ERP weiter.
haengende_verbindungen_trennen() {
    "${COMPOSE[@]}" exec -T postgres sh -c \
        'exec psql -q -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = current_database() AND pid <> pg_backend_pid()"' \
        >/dev/null || true
}

# Komplette Sicherung der Datenbank bei gestoppter App.
# sicherung_erstellen [Praefix]
sicherung_erstellen() {
    local ziel="$SICHERUNGS_DIR/${1:-vor-update}-$ZEITSTEMPEL.sql.gz"
    haengende_verbindungen_trennen
    datenbank_sichern "$ziel" || return 1
    SICHERUNG="$ziel"
}

aufraeumen() {
    # Nur die neuesten Sicherungen behalten (Dateinamen ohne Leerzeichen, s.o.)
    local alt
    alt="$(ls -1t "$SICHERUNGS_DIR"/vor-update-*.sql.gz 2>/dev/null | tail -n +"$((SICHERUNGEN_BEHALTEN + 1))" || true)"
    if [[ -n "$alt" ]]; then
        log "Loesche alte Sicherungen: $(echo "$alt" | wc -l) Datei(en)"
        echo "$alt" | xargs -r rm -f --
    fi
    find "$LOG_DIR" -name '*.log' -mtime +90 -delete 2>/dev/null || true
    # Reste hart abgebrochener Sicherungen
    find "$SICHERUNGS_DIR" -name '*.unfertig' -mmin +60 -delete 2>/dev/null || true
    # Nur unbenannte Image-Reste; erp-app:vorher bleibt fuer den naechsten Rollback
    docker image prune -f >/dev/null 2>&1 || true
}

# Ab hier faengt bei_fehler (rollback.sh) Skriptfehler und Abbrueche auf
trap '' PIPE
trap 'bei_fehler "Skriptfehler in ${BASH_SOURCE[0]##*/} Zeile $LINENO"' ERR
trap 'bei_fehler "Abbruch von außen (Signal)"' INT TERM HUP

# -----------------------------------------------------------------------------
# Hauptablauf
# -----------------------------------------------------------------------------

# Nie zwei Laeufe gleichzeitig. Die taegliche Sicherung haelt dieselbe Sperre
# nur waehrend pg_dump (Minuten) - darauf lohnt sich zu warten.
exec 9>"$LOCK_DATEI"
if ! flock -w 1800 9; then
    log "Ein anderes Nachtupdate oder die Sicherung laeuft seit ueber 30 Minuten - nichts zu tun."
    # Ein Import, der nicht laufen konnte, ist kein Erfolg
    [[ "$MODUS" == "importieren" ]] && exit 1
    exit 0
fi

if [[ -z "$ERP_IMAGE" ]]; then
    log "FEHLER: ERP_IMAGE ist in .env nicht gesetzt."
    exit 3
fi
if [[ "$ALTE_DATENBANKWAHL" == *mysql* ]]; then
    log "FEHLER: COMPOSE_PROFILES=$ALTE_DATENBANKWAHL in .env - diese Installation laeuft noch auf MySQL. Das ERP kennt nur noch PostgreSQL. Nichts veraendert."
    # Sonst hoerten die Nachtupdates still auf
    melden FEHLER "ERP-Update nicht möglich - $KUNDE_NAME" \
        "Die .env verlangt noch MySQL (COMPOSE_PROFILES=$ALTE_DATENBANKWAHL). Das ERP läuft nur noch mit PostgreSQL - siehe README, Abschnitt Ältere Einrichtungen. Das ERP läuft unverändert weiter."
    exit 3
fi

# --- Offener NOTFALL? Dann nichts anfassen, nur erinnern ---
if [[ -f "$NOTFALL_DATEI" ]]; then
    log "NOTFALL besteht noch ($NOTFALL_DATEI) - es wird nichts veraendert."
    melden NOTFALL "ERP: NOTFALL noch offen - $KUNDE_NAME" \
        "Ein früheres Update bzw. Zurückspielen ist gescheitert. Updates und Importe sind angehalten. $NOTFALL_HINWEIS"
    exit 2
fi

# --- Unterbrochenes Update/Rollback/Import? Erst das zu Ende bringen ---
if [[ -f "$LAUF_DATEI" ]]; then
    unterbrochenes_update_beenden
fi
if [[ "$MODUS" == "nach-neustart" ]]; then
    # Wurde das Skript beim Laden hart beendet (Rechner aus, Updater gestoppt),
    # zeigt das Tag evtl. schon auf die neue Version - das naechste "docker
    # compose up" wechselte dann ungesichert.
    ALT_ID="$(laufende_image_id || true)"
    TAG_ID="$(docker image inspect -f '{{.Id}}' "$ERP_IMAGE" 2>/dev/null || true)"
    if [[ -n "$ALT_ID" && -n "$TAG_ID" && "$ALT_ID" != "$TAG_ID" ]]; then
        log "$ERP_IMAGE zeigte nicht auf die laufende Version (Laden unterbrochen oder ERP_IMAGE umgestellt?) - setze das Tag zurueck auf die laufende Version."
        docker tag "$ALT_ID" "$ERP_IMAGE"
        exit 0
    fi
    rm -f "$LOG_DATEI"   # Normalfall bei jedem Start - kein Log noetig
    exit 0
fi

# --- Modus: bestehende Datenbank uebernehmen (Umzug vom alten Server) ---
if [[ "$MODUS" == "importieren" ]]; then
    [[ "$IMPORT_DATEI" = /* ]] || IMPORT_DATEI="$SKRIPT_DIR/$IMPORT_DATEI"
    if [[ ! -s "$IMPORT_DATEI" ]]; then
        log "FEHLER: Datei nicht gefunden: $IMPORT_DATEI (muss im ERP-Ordner liegen)"
        exit 3
    fi
    if [[ "$IMPORT_DATEI" != *.gz ]]; then
        log "Packe $IMPORT_DATEI ..."
        gzip -c "$IMPORT_DATEI" > "$STATUS_DIR/import.sql.gz"
        IMPORT_DATEI="$STATUS_DIR/import.sql.gz"
    fi
    if ! gzip -t "$IMPORT_DATEI" 2>/dev/null; then
        log "FEHLER: $(basename "$IMPORT_DATEI") ist keine lesbare Sicherung - es wurde nichts veraendert."
        exit 3
    fi
    if ! sicherung_passt "$IMPORT_DATEI"; then
        log "FEHLER: $(basename "$IMPORT_DATEI") ist keine PostgreSQL-Sicherung (pg_dump) - es wurde nichts veraendert."
        exit 3
    fi
    log "=== Datenbank-Import: $(basename "$IMPORT_DATEI") ==="
    ALT_ID="$(laufende_image_id || true)"
    merken import-vorbereitung
    app_anhalten
    # Was jetzt in der Datenbank steht, wird ueberschrieben - vorher sichern
    if ! sicherung_erstellen vor-import; then
        log "Sicherung vor dem Import fehlgeschlagen - abgebrochen."
        app_starten
        rm -f "$LAUF_DATEI"
        exit 1
    fi
    merken import
    if ! datenbank_zuruecksetzen "$IMPORT_DATEI"; then
        log "Import fehlgeschlagen - spiele den vorherigen Stand zurueck."
        if datenbank_zuruecksetzen "$SICHERUNG"; then
            rm -f "$LAUF_DATEI"
            app_starten
            exit 1
        fi
        notfall_festhalten
        melden NOTFALL "NOTFALL ERP - $KUNDE_NAME" \
            "Import UND Zurückspielen des vorherigen Stands fehlgeschlagen. Sicherung: sicherungen/$(basename "$SICHERUNG"). $NOTFALL_HINWEIS"
        exit 2
    fi
    rm -f "$STATUS_DIR/import.sql.gz" "$LAUF_DATEI"
    log "Import fertig, starte ERP (offene Migrationen laufen jetzt) ..."
    app_starten
    if warte_auf_gesund 900; then
        log "ERP laeuft mit der uebernommenen Datenbank."
        exit 0
    fi
    log "FEHLER: ERP startet mit der uebernommenen Datenbank nicht. Vorheriger Stand: sicherungen/$(basename "$SICHERUNG")"
    exit 1
fi

log "=== Nachtupdate gestartet ($KUNDE_NAME) ==="

ALT_ID="$(laufende_image_id || true)"
if [[ -z "$ALT_ID" ]]; then
    log "FEHLER: Die App laeuft noch nicht - zuerst einrichten (docker compose up -d)."
    exit 3
fi

# --- 1. Neue Version holen ---
log "Hole $ERP_IMAGE ..."
neue_version_laden
NEU_ID="$(docker image inspect -f '{{.Id}}' "$ERP_IMAGE")"
# Tag sofort zurueck auf die laufende Version - die neue merkt sich erp-app:neu
docker tag "$NEU_ID" "$NEU_TAG"
docker tag "$ALT_ID" "$ERP_IMAGE"
ALT_VERSION="$(image_version "$ALT_ID")"
NEU_VERSION="$(image_version "$NEU_ID")"

if [[ "$ALT_ID" == "$NEU_ID" ]]; then
    log "Keine neue Version (aktiv: $ALT_VERSION)."
    # Ohne Handy-Nachricht, aber eine alte Fehlermeldung (z. B. Download) ist damit erledigt
    status_schreiben OK "Keine neue Version" "Aktive Version: $ALT_VERSION"
    aufraeumen
    exit 0
fi
if [[ "$ERZWINGEN" != "ja" && -f "$GESCHEITERT_DATEI" && "$(cat "$GESCHEITERT_DATEI")" == "$NEU_ID" ]]; then
    log "Version $NEU_VERSION ist schon einmal gescheitert - uebersprungen, bis eine neuere kommt (oder --erzwingen)."
    exit 0
fi
log "Neue Version gefunden: $ALT_VERSION -> $NEU_VERSION"

# --- 2. Laeuft die aktuelle Version gesund? Nur dann gibt es einen sicheren Rueckweg ---
if [[ "$ERZWINGEN" != "ja" ]] && ! warte_auf_gesund 120 nein; then
    melden FEHLER "ERP-Update ausgelassen - $KUNDE_NAME" \
        "Das ERP lief schon VOR dem Update nicht sauber ($HEALTH_URL). Ohne gesunde Ausgangslage gibt es keinen sicheren Rückweg - bitte prüfen. Mit --erzwingen trotzdem einspielen."
    exit 1
fi

# --- 3. Platz pruefen, App stoppen, Datenbank sichern ---
frei="$(frei_mb)"
if zu_wenig_platz "$frei"; then
    melden FEHLER "ERP-Update ausgelassen - $KUNDE_NAME" \
        "Zu wenig Speicherplatz für die Sicherung (${frei} MB frei, mindestens ${MIN_FREI_MB} MB nötig). Es wurde nichts verändert."
    exit 1
fi

log "Stoppe App ..."
merken gestoppt
app_anhalten

log "Sichere Datenbank ..."
if ! sicherung_erstellen; then
    log "Sicherung fehlgeschlagen - starte alte Version wieder."
    app_starten
    rm -f "$LAUF_DATEI"
    melden FEHLER "ERP-Update ausgelassen - $KUNDE_NAME" \
        "Datenbank-Sicherung fehlgeschlagen. Ohne Sicherung kein Update - alte Version läuft weiter. Log: logs/$(basename "$LOG_DATEI")"
    exit 1
fi

# --- 4. Version wechseln ---
log "Starte neue Version $NEU_VERSION ..."
docker tag "$ALT_ID" "$VORHER_TAG"
docker tag "$NEU_ID" "$ERP_IMAGE"
merken gewechselt
app_starten

# --- 5. Health-Check ---
log "Warte auf $HEALTH_URL (max. $WARTEZEIT s) ..."
if ! warte_auf_gesund "$WARTEZEIT"; then
    zurueckrollen "Neue Version ist nicht sauber hochgefahren"
fi

# --- 6. Geschafft ---
PHASE="fertig"
log "Update erfolgreich: $ALT_VERSION -> $NEU_VERSION"
rm -f "$GESCHEITERT_DATEI" "$LAUF_DATEI"
docker rmi "$GESCHEITERT_TAG" "$NEU_TAG" >/dev/null 2>&1 || true
aufraeumen
ki_hilfe_melden "$NEU_ID"
melden OK "ERP-Update erfolgreich - $KUNDE_NAME" "Version $ALT_VERSION -> $NEU_VERSION$KI_HILFE_TEXT"
exit 0
