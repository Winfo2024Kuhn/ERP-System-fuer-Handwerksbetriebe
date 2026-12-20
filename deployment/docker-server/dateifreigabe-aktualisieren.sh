#!/usr/bin/env bash
# =============================================================================
# ERP Handwerk - Ordner-Freigabe aktuell halten (Tailscale, Samba, Alpine)
# =============================================================================
# Laeuft jede Nacht (Standard 04:30, DATEIFREIGABE_UPDATE_ZEITPLAN) im
# Updater-Container, nach Sicherung (02:00) und Nachtupdate (03:00). Von Hand:
#   docker compose exec updater bash /erp/dateifreigabe-aktualisieren.sh
#
# Das Image der Ordner-Freigabe (dateifreigabe/Dockerfile) entsteht lokal aus
# tailscale/tailscale:stable plus Samba aus Alpine. Ohne neuen Bau bliebe es
# fuer immer auf dem Stand vom Einrichten - ohne Sicherheits-Updates.
#
#   1. Ist die Ordner-Freigabe nicht eingerichtet, ausgeschaltet oder bewusst
#      angehalten: nichts tun (Exit 0).
#   2. Dieselbe Sperre wie Nachtupdate und Sicherung - nie gleichzeitig.
#   3. Laufendes Image als erp-dateifreigabe:vorher merken, dann neu bauen
#      (build --pull --no-cache: neues tailscale:stable UND neue Pakete).
#   4. Versionsstempel vergleichen (Tailscale-Version, Alpine-Release, alle
#      installierten Pakete). Gleich -> altes Image behalten, nichts neu starten.
#   5. Anders -> Container neu erstellen und warten, bis er wieder bereit ist
#      (Status-Datei neu geschrieben, kein "FEHLER:" im Log). Die Anmeldung im
#      Tailscale-Netz liegt im Volume dateifreigabe_daten und bleibt erhalten.
#   6. Nicht bereit -> zurueck auf das alte Image, Handy-Nachricht.
#
# Das ERP selbst zeigt dazu nichts an (kein eigener Betriebsstatus): Probleme
# stehen im Log logs/dateifreigabe-aktualisieren-<zeit>.log und kommen per
# Handy-Nachricht (WEBHOOK_URL), Erfolg nur mit WEBHOOK_BEI_ERFOLG=ja.
#
# Exit-Codes:
#   0  nichts zu tun, schon aktuell oder erfolgreich aktualisiert
#   1  nicht aktualisiert (Bauen gescheitert oder zurueckgerollt) - der
#      bisherige Stand laeuft weiter
#   3  Voraussetzung fehlt (.env)
# =============================================================================

set -uo pipefail
# Logs gehoeren nur root (wie bei nachtupdate.sh und sicherung.sh)
umask 077

SKRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SKRIPT_DIR" || exit 3

# shellcheck source=gemeinsam.sh
source "$SKRIPT_DIR/gemeinsam.sh"

DIENST=dateifreigabe
CONTAINER=erp-dateifreigabe
IMAGE=erp-dateifreigabe:lokal
VORHER_TAG=erp-dateifreigabe:vorher
WARTEN_SEKUNDEN=180
# Stand eines Images: erste Zeile = Tailscale-Version, dann Alpine-Release,
# alle installierten Pakete (Samba, OpenSSL, musl ...) mit Version und die
# Pruefsummen der eigenen Dateien aus dateifreigabe/ - so geht auch ein
# geaendertes start.sh oder smb.conf.vorlage ueber Nacht live.
# shellcheck disable=SC2016  # wird erst im Hilfscontainer ausgewertet
STEMPEL_BEFEHL='tailscale version 2>/dev/null | head -n 1; echo "alpine $(cat /etc/alpine-release 2>/dev/null)"; apk info -v 2>/dev/null | sort; sha256sum /usr/local/bin/dateifreigabe-start /etc/samba/smb.conf.vorlage 2>/dev/null'

# Kein Container = nie eingerichtet. Das ist bei den meisten Betrieben so,
# deshalb ohne eigene Logdatei.
if ! docker inspect -f '{{.Image}}' "$CONTAINER" >/dev/null 2>&1; then
    log "Ordner-Freigabe ist nicht eingerichtet - nichts zu tun."
    exit 0
fi

ZEITSTEMPEL="$(date +%Y%m%d-%H%M%S)"
mkdir -p "$LOG_DIR" "$STATUS_DIR"
# Alte Logs raeumt nachtupdate.sh mit weg (*.log, aelter als 90 Tage)
LOG_DATEI="$LOG_DIR/dateifreigabe-aktualisieren-$ZEITSTEMPEL.log"
exec > >(tee -a "$LOG_DATEI") 2>&1

if [[ ! -f "$ENV_DATEI" ]]; then
    log "FEHLER: $ENV_DATEI fehlt - zuerst einrichten."
    exit 3
fi
einstellungen_lesen
LOCK_DATEI="${LOCK_DATEI:-$STATUS_DIR/lock}"

profile="$(env_wert COMPOSE_PROFILES)"
if [[ ",$profile," != *",$DIENST,"* ]]; then
    log "Ordner-Freigabe ist ausgeschaltet (COMPOSE_PROFILES ohne $DIENST) - nichts zu tun."
    exit 0
fi
# Fuer die compose-Aufrufe: ohne das Profil kennt compose den Dienst nicht
export COMPOSE_PROFILES="$profile"

if [[ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER" 2>/dev/null)" != true ]]; then
    log "Ordner-Freigabe ist angehalten - bleibt so, kein Update."
    exit 0
fi

# --- Bausteine ---------------------------------------------------------------

stempel() {  # stempel <Image> - leer, wenn das Image nicht startet
    docker run --rm --network none --cap-drop ALL --security-opt no-new-privileges:true --read-only \
        --entrypoint sh "$1" -c "$STEMPEL_BEFEHL" 2>/dev/null || true
}

tailscale_version() {  # tailscale_version <Stempel> - erste Zeile, wenn sie eine Version ist
    local v="${1%%$'\n'*}"
    if [[ "$v" =~ ^[0-9]+\.[0-9]+ ]]; then printf '%s' "$v"; else printf 'unbekannt'; fi
}

# Was sich zwischen zwei Staenden geaendert hat, eine Zeile je Paket bzw. Datei.
# comm statt diff: Im Updater gibt es nur das diff von BusyBox (anderes Format).
unterschiede() {  # unterschiede <alter Stempel> <neuer Stempel>
    LC_ALL=C comm -3 <(printf '%s\n' "$1" | LC_ALL=C sort) <(printf '%s\n' "$2" | LC_ALL=C sort) \
        | awk '{ if (sub(/^\t/, "")) print "  neu: " $0; else print "  alt: " $0 }'
}

# Der Bau mit --no-cache legt jede Nacht neuen Build-Cache an - aeltere Reste weg
build_cache_aufraeumen() {
    docker builder prune -f --filter until=168h >/dev/null 2>&1 || true
}

# Bereit = laeuft mit dem neuen Image und hat seine Status-Datei NACH dem
# Neustart geschrieben (start.sh loescht sie beim Start und schreibt sie neu,
# sobald Tailscale und Samba stehen).
bereit() {  # bereit <Image-ID> <Startzeit in Sekunden>
    local geschrieben
    [[ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER" 2>/dev/null)" == true ]] || return 1
    [[ "$(docker inspect -f '{{.Image}}' "$CONTAINER" 2>/dev/null)" == "$1" ]] || return 1
    geschrieben="$(docker exec "$CONTAINER" stat -c %Y /status/dateifreigabe.json 2>/dev/null)" || return 1
    [[ "$geschrieben" =~ ^[0-9]+$ ]] && (( geschrieben >= $2 ))
}

GRUND=""
warte_auf_bereit() {  # warte_auf_bereit <Image-ID> <Startzeit>
    local i letzte
    for (( i = 0; i < WARTEN_SEKUNDEN; i += 5 )); do
        bereit "$1" "$2" && return 0
        # Erst ganz einlesen: "| grep -q" bricht die Leitung ab (pipefail)
        letzte="$(docker logs --tail 5 "$CONTAINER" 2>&1 || true)"
        if [[ "$letzte" == *"FEHLER:"* ]]; then
            GRUND="Die Ordner-Freigabe meldet einen Fehler."
            return 1
        fi
        sleep 5
    done
    GRUND="Sie war nach $((WARTEN_SEKUNDEN / 60)) Minuten nicht bereit."
    return 1
}

# Nicht aktualisiert: Handy-Nachricht und Exit 1. Den bisherigen Stand stellt
# der Aufrufer vorher wieder her.
nicht_aktualisiert() {  # nicht_aktualisiert <Text>
    melden FEHLER "Ordner-Freigabe nicht aktualisiert - $KUNDE_NAME" \
        "$1
Log auf dem Server: logs/$(basename "$LOG_DATEI")"
    exit 1
}

# Das Tag "lokal" wieder auf das laufende Image setzen, Hilfs-Tag weg
altes_tag_zurueck() {
    docker tag "$ALT_ID" "$IMAGE" || log "WARNUNG: $IMAGE konnte nicht zurueckgesetzt werden."
    docker rmi "$VORHER_TAG" >/dev/null 2>&1 || true
}

zurueckrollen() {
    local grund_neu="$GRUND" zustand protokoll rueck_start
    log "Neuer Stand nicht bereit ($grund_neu) - zurueck auf den bisherigen."
    protokoll="$(docker logs --tail 20 "$CONTAINER" 2>&1 || true)"
    printf '%s\n' "$protokoll" | grep 'FEHLER:' | sed 's/^/  | /' || true
    altes_tag_zurueck
    rueck_start="$(date +%s)"
    if "${COMPOSE[@]}" up -d --no-deps --force-recreate "$DIENST" \
        && warte_auf_bereit "$ALT_ID" "$rueck_start"; then
        zustand="Die Ordner-Freigabe läuft wieder mit dem bisherigen Stand (Tailscale $(tailscale_version "$ALT_STEMPEL"))."
    else
        zustand="Die Ordner-Freigabe läuft auch mit dem bisherigen Stand nicht. Bitte prüfen: docker compose logs dateifreigabe"
    fi
    log "$zustand"
    docker rmi "$NEU_ID" >/dev/null 2>&1 || true
    nicht_aktualisiert "Neuer Stand (Tailscale $(tailscale_version "$NEU_STEMPEL")) ist nicht sauber gestartet. $grund_neu
$zustand"
}

# --- Hauptablauf -------------------------------------------------------------

log "=== Ordner-Freigabe aktualisieren ($KUNDE_NAME) ==="

# Nicht neben Nachtupdate oder Sicherung (die halten die Sperre)
exec 9>"$LOCK_DATEI"
if ! flock -w 3600 9; then
    log "Nachtupdate oder Sicherung laeuft seit ueber einer Stunde - heute kein Update der Ordner-Freigabe."
    exit 0
fi

ALT_ID="$(docker inspect -f '{{.Image}}' "$CONTAINER")"
ALT_STEMPEL="$(stempel "$ALT_ID")"
NEU_ID=""
NEU_STEMPEL=""
log "Laeuft: Tailscale $(tailscale_version "$ALT_STEMPEL")"

# Gemerkt, bevor der Bau das Tag "lokal" umhaengt: So bleibt das laufende Image
# sicher erhalten, und der Rueckweg ist ein einfaches docker tag.
if ! docker tag "$ALT_ID" "$VORHER_TAG"; then
    nicht_aktualisiert "Das laufende Image ließ sich nicht sichern - nichts verändert."
fi

log "Baue die Ordner-Freigabe neu (neues tailscale:stable, neue Pakete) ..."
if ! "${COMPOSE[@]}" build --pull --no-cache "$DIENST"; then
    altes_tag_zurueck
    nicht_aktualisiert "Der neue Stand ließ sich nicht bauen (keine Internetverbindung?). Die Ordner-Freigabe läuft unverändert weiter."
fi

NEU_ID="$(docker image inspect -f '{{.Id}}' "$IMAGE" 2>/dev/null || true)"
NEU_STEMPEL="$(stempel "$NEU_ID")"
if [[ -z "$NEU_ID" || -z "$NEU_STEMPEL" ]]; then
    altes_tag_zurueck
    [[ -n "$NEU_ID" && "$NEU_ID" != "$ALT_ID" ]] && docker rmi "$NEU_ID" >/dev/null 2>&1
    nicht_aktualisiert "Der neue Stand ließ sich nicht prüfen. Die Ordner-Freigabe läuft unverändert weiter."
fi

if [[ "$NEU_ID" == "$ALT_ID" || "$NEU_STEMPEL" == "$ALT_STEMPEL" ]]; then
    altes_tag_zurueck
    [[ "$NEU_ID" != "$ALT_ID" ]] && docker rmi "$NEU_ID" >/dev/null 2>&1
    build_cache_aufraeumen
    log "Schon aktuell (Tailscale $(tailscale_version "$ALT_STEMPEL")) - nichts neu gestartet."
    exit 0
fi

ALT_VERSION="$(tailscale_version "$ALT_STEMPEL")"
NEU_VERSION="$(tailscale_version "$NEU_STEMPEL")"
log "Neuer Stand: Tailscale $ALT_VERSION -> $NEU_VERSION. Geaenderte Pakete:"
unterschiede "$ALT_STEMPEL" "$NEU_STEMPEL"

log "Starte die Ordner-Freigabe neu (warte bis zu $((WARTEN_SEKUNDEN / 60)) Minuten) ..."
start="$(date +%s)"
if ! "${COMPOSE[@]}" up -d --no-deps --force-recreate "$DIENST"; then
    GRUND="Der Container ließ sich nicht starten."
    zurueckrollen
fi
if ! warte_auf_bereit "$NEU_ID" "$start"; then
    zurueckrollen
fi

log "Ordner-Freigabe aktualisiert: Tailscale $ALT_VERSION -> $NEU_VERSION"
# Das alte Image benutzt jetzt niemand mehr; dazu unbenannte Reste
docker rmi "$VORHER_TAG" >/dev/null 2>&1 || true
docker image prune -f >/dev/null 2>&1 || true
build_cache_aufraeumen
melden OK "Ordner-Freigabe aktualisiert - $KUNDE_NAME" "Tailscale $ALT_VERSION -> $NEU_VERSION, Samba und Systempakete auf neuestem Stand."
exit 0
