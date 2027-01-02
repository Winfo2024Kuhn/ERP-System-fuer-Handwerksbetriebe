#!/usr/bin/env bash
# =============================================================================
# ERP Handwerk - Neue Version laden und Versionen benennen (fuer nachtupdate.sh)
# =============================================================================
# Wird mit "source" eingebunden, nachdem das Skript SKRIPT_DIR gesetzt und
# gemeinsam.sh eingebunden hat. Legt nur Pfade und Funktionen an - ausgefuehrt
# wird hier nichts.
#
# Privates Image: Ein "docker login" auf dem Rechner erreicht den Updater-
# Container nicht. Die Anmeldung liegt deshalb im Projektordner unter
# registry-anmeldung/ (README, Abschnitt "Privates Image") und wird nur benutzt,
# wenn es ohne nicht geht. Ihr Inhalt erscheint in keiner Ausgabe.
#
# Die Funktionen laufen unter "set -Eeuo pipefail" mit dem ERR-Trap von
# nachtupdate.sh: Ein erwarteter Fehler darf ihn nicht ausloesen, auch nicht
# innerhalb von $(...).
# =============================================================================

REGISTRY_ANMELDUNG_DIR="$SKRIPT_DIR/registry-anmeldung"

# -----------------------------------------------------------------------------
# Laden
# -----------------------------------------------------------------------------

# Ist eine Anmeldung hinterlegt? Nach "docker logout" bleibt eine config.json
# ohne Zugang zurueck - die zaehlt nicht.
anmeldung_hinterlegt() {
    grep -q '"auth"' "$REGISTRY_ANMELDUNG_DIR/config.json" 2>/dev/null
}

# Nur der Besitzer darf die Anmeldung lesen. Darf scheitern (Windows-Ordner -
# dort schuetzen die Ordnerrechte aus der Einrichtung).
anmeldung_schuetzen() {
    chmod 700 "$REGISTRY_ANMELDUNG_DIR" 2>/dev/null || true
    chmod 600 "$REGISTRY_ANMELDUNG_DIR/config.json" 2>/dev/null || true
}

# Ein Ladeversuch. Was Docker dabei meldet, steht danach in LADE_MELDUNG - ohne
# den Kontonamen, den Docker in der Adresse der Registry mit ausgibt.
# lade_versuch <docker-Aufruf ...>
lade_versuch() {
    local ergebnis=0
    LADE_MELDUNG="$(trap - ERR; "$@" 2>&1 >/dev/null)" || ergebnis=$?
    LADE_MELDUNG="$(printf '%s' "$LADE_MELDUNG" | sed 's/account=[^&"[:space:]]*/account=***/g' || true)"
    return "$ergebnis"
}

lade_meldung_loggen() {
    if [[ -n "$LADE_MELDUNG" ]]; then
        log "Docker: $LADE_MELDUNG"
    fi
}

# Laedt ERP_IMAGE. Immer zuerst ohne Anmeldung: Oeffentliche Images brauchen sie
# nicht, und mit einem abgelaufenen Token lehnt ghcr.io auch diese ab.
image_laden() {
    if lade_versuch docker pull -q "$ERP_IMAGE"; then
        lade_meldung_loggen
        return 0
    fi
    if ! anmeldung_hinterlegt; then
        lade_meldung_loggen
        return 1
    fi
    local erste_meldung="$LADE_MELDUNG"
    log "Lade mit der hinterlegten Anmeldung ..."
    anmeldung_schuetzen
    if lade_versuch docker --config "$REGISTRY_ANMELDUNG_DIR" pull -q "$ERP_IMAGE"; then
        lade_meldung_loggen
        return 0
    fi
    log "Ohne Anmeldung: $erste_meldung"
    log "Mit Anmeldung: $LADE_MELDUNG"
    return 1
}

# Meldung fuer Handy und ERP. Massgeblich ist der letzte Ladeversuch.
download_fehler_text() {
    if grep -qi 'no space left on device' <<<"$LADE_MELDUNG"; then
        printf '%s' "Die neue Version konnte nicht geladen werden: Der Speicherplatz auf diesem Rechner ist voll. Bitte Platz schaffen, nächste Nacht kommt ein neuer Versuch."
    elif ! grep -qiE 'unauthorized|denied|forbidden|no basic auth credentials|authentication required' <<<"$LADE_MELDUNG"; then
        printf '%s' "Die neue Version konnte nicht geladen werden. Hat der Rechner Internet? Stimmt der Name bei ERP_IMAGE in der .env? Genaueres steht im Log: logs/$(basename "$LOG_DATEI")."
    elif anmeldung_hinterlegt; then
        printf '%s' "Die neue Version konnte nicht geladen werden: Die hinterlegte Anmeldung ist abgelaufen, oder das Konto darf dieses Image nicht laden. Bitte ein neues Token hinterlegen - siehe README, Abschnitt „Privates Image“."
    else
        printf '%s' "Die neue Version konnte nicht geladen werden: Das Image ist nicht öffentlich, und auf diesem Rechner ist keine Anmeldung dafür hinterlegt (oder der Name bei ERP_IMAGE in der .env stimmt nicht). Was zu tun ist, steht im README, Abschnitt „Privates Image“."
    fi
    printf ' %s' "Es wurde nichts verändert, das ERP läuft weiter."
}

# Laedt die neue Version oder meldet, warum das nicht ging, und beendet das
# Nachtupdate mit 1.
neue_version_laden() {
    if image_laden; then
        return 0
    fi
    # Wurde ERP_IMAGE gerade umgestellt, gibt es das Tag hier noch nicht. Auch
    # ein "docker compose up -d" soll dann die laufende Version starten.
    docker tag "$ALT_ID" "$ERP_IMAGE" 2>/dev/null || true
    melden FEHLER "ERP-Update: Download fehlgeschlagen - $KUNDE_NAME" "$(download_fehler_text)"
    exit 1
}

# -----------------------------------------------------------------------------
# Versionen benennen, Angaben aus dem Image lesen
# -----------------------------------------------------------------------------

# image_label <Image> <Label> - leer, wenn Image oder Label fehlen
image_label() {
    local wert
    wert="$(docker image inspect -f "{{index .Config.Labels \"$2\"}}" "$1" 2>/dev/null || true)"
    if [[ "$wert" != "<no value>" ]]; then
        printf '%s' "$wert"
    fi
}

# Version fuer Log und Meldungen: der Core-Stand (7 Zeichen), bei einem Image
# mit Kunden-Erweiterung <Core>-<Erweiterung>, z. B. abc1234-def5678. Ein
# vollstaendiges Label gilt auch, wenn die Revision des Images etwas anderes sagt.
image_version() {
    local core stand
    stand="$(image_label "$1" de.erp-handwerk.kunde.stand)"
    if [[ "$stand" =~ ^[0-9a-f]{7,12}-[0-9a-f]{7,12}$ ]]; then
        printf '%s' "$stand"
        return 0
    fi
    core="$(image_label "$1" org.opencontainers.image.revision)"
    if [[ -z "$core" ]]; then
        core="$(docker image inspect -f '{{.Id}}' "$1" 2>/dev/null | sed 's/^sha256://' || true)"
    fi
    core="${core:0:7}"
    if [[ ! "$stand" =~ ^[A-Za-z0-9._-]{1,40}$ ]]; then
        printf '%s' "$core"
    elif [[ "$stand" == "$core"-* ]]; then
        printf '%s' "$stand"
    else
        printf '%s-%s' "$core" "$stand"
    fi
}

# Abschnitte in der RAG-Datei der KI-Hilfe (Label vom Image-Bau, docker-image.yml).
# Leer = Image ohne (brauchbare) RAG-Datei. Gibt immer 0 zurueck (set -e, ERR-Trap).
ki_hilfe_abschnitte() {
    local n
    n="$(image_label "$1" de.erp-handwerk.ki-hilfe.abschnitte)"
    if [[ "$n" =~ ^[1-9][0-9]*$ ]]; then
        printf '%s' "$n"
    fi
}
