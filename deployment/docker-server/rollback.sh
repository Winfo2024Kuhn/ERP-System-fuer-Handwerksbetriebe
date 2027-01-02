#!/usr/bin/env bash
# =============================================================================
# ERP Handwerk - Update zuruecknehmen oder nach Abbruch beenden (fuer nachtupdate.sh)
# =============================================================================
# Wird mit "source" eingebunden und fuehrt selbst nichts aus. Enthaelt:
#   - den Merker, wie weit ein Lauf ist (.status/update-laeuft), und den NOTFALL
#   - das Zurueckspielen einer Datenbank-Sicherung (auch fuer den Import)
#   - den Rollback auf die alte Version
#   - die Reaktion auf Skriptfehler und Signale (die traps setzt nachtupdate.sh)
#   - die Wiederaufnahme nach Stromausfall oder Neustart
#
# Die Funktionen arbeiten mit den Variablen von nachtupdate.sh (PHASE, ALT_ID,
# NEU_ID, SICHERUNG, LAUF_DATEI, NOTFALL_DATEI ...) und dessen Bausteinen
# (app_starten, app_anhalten, warte_auf_gesund ...). gemeinsam.sh und
# image-holen.sh muessen ebenfalls eingebunden sein.
# =============================================================================

# SC2016: Die $POSTGRES_*/$ERP_DB_*-Variablen in den sh -c '...'-Aufrufen sollen
#         bewusst erst IM Datenbank-Container aufgeloest werden - das Passwort
#         verlaesst ihn nie.
# SC2034: PHASE und die Versionen benutzt auch nachtupdate.sh.
# shellcheck disable=SC2016,SC2034

# -----------------------------------------------------------------------------
# Merker und NOTFALL
# -----------------------------------------------------------------------------

# merken <Phase>: Zustand fuer eine Wiederaufnahme nach Abbruch festhalten
merken() {
    PHASE="$1"
    printf 'PHASE=%s\nALT_ID=%s\nNEU_ID=%s\nSICHERUNG=%s\n' "$PHASE" "$ALT_ID" "$NEU_ID" "$SICHERUNG" > "$LAUF_DATEI"
}

lauf_wert() {
    sed -n "s/^$1=//p" "$LAUF_DATEI"
}

# Merker -> Notfall: ab jetzt keine automatische Wiederaufnahme mehr
notfall_festhalten() {
    if [[ -f "$LAUF_DATEI" ]]; then
        mv -f "$LAUF_DATEI" "$NOTFALL_DATEI"
    else
        printf 'PHASE=%s\nZEIT=%s\n' "$PHASE" "$ZEITSTEMPEL" > "$NOTFALL_DATEI"
    fi
}

# -----------------------------------------------------------------------------
# Datenbank zurueckspielen
# -----------------------------------------------------------------------------

# Ist die Datei eine PostgreSQL-Sicherung? Alte MySQL-Sicherungen lassen sich
# nicht einspielen.
sicherung_passt() {
    local kopf
    kopf="$(gzip -cd "$1" 2>/dev/null | head -c 4096 | tr -d '\0' || true)"
    [[ "$kopf" == *"PostgreSQL database dump"* ]]
}

# Setzt die Datenbank komplett auf den Stand der Sicherung zurueck.
# Leeren + neu anlegen ist noetig: eine halb gelaufene Migration hinterlaesst
# neue Tabellen/Spalten und einen Fehleintrag in flyway_schema_history.
datenbank_zuruecksetzen() {
    # Erst pruefen, ob die Sicherung lesbar ist - sonst wuerde das DROP eine
    # leere Datenbank hinterlassen.
    if [[ ! -s "$1" ]] || ! gzip -t "$1" 2>/dev/null; then
        log "Sicherung fehlt oder ist beschaedigt: $1 - Datenbank bleibt unangetastet."
        return 1
    fi
    if ! sicherung_passt "$1"; then
        log "Sicherung $1 ist keine PostgreSQL-Sicherung - Datenbank bleibt unangetastet."
        return 1
    fi
    # Die App darf nicht mehr laufen: Sie wuerde sonst in die zurueckgespielte
    # Datenbank weiterschreiben bzw. das Leeren blockieren.
    if [[ -n "$(app_container)" ]]; then
        app_anhalten || true
        if [[ -n "$(app_container)" ]]; then
            log "App laesst sich nicht anhalten - Datenbank bleibt unangetastet."
            return 1
        fi
    fi
    # PostgreSQL kapselt auch DDL in Transaktionen: Leeren und Einspielen
    # in EINER Transaktion - scheitert etwas, bleibt alles wie es war.
    # - Andere Verbindungen (z. B. ein vergessenes psql) werden getrennt,
    #   und keine Sperre darf ewig warten - sonst haengt das Nachtupdate
    #   mit ausgeschaltetem ERP, ohne je eine Nachricht zu schicken.
    # - Eingespielt wird als App-Rolle (SET ROLE): Tabellen muessen ihr
    #   gehoeren, sonst scheitern ihre spaeteren Migrationen.
    { printf '%s\n' \
        "SET lock_timeout = '120s';" \
        "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = current_database() AND pid <> pg_backend_pid();" \
        'SET ROLE :"rolle";' \
        'DROP SCHEMA public CASCADE;' \
        'CREATE SCHEMA public;'
      gzip -cd "$1"; } \
        | "${COMPOSE[@]}" exec -T postgres sh -c \
            'exec psql --single-transaction -v ON_ERROR_STOP=1 -q -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v rolle="$ERP_DB_USER"' \
            >/dev/null || return 1
    return 0
}

# -----------------------------------------------------------------------------
# Rollback
# -----------------------------------------------------------------------------

# Die aussagekraeftigsten Fehlerzeilen aus dem App-Log, ohne Kundendaten:
# geschwaerzt werden Werte in Anfuehrungszeichen (z.B. "Duplicate entry '...'"),
# Objekt-Inhalte in {...} (toString von Entities), E-Mail- und IP-Adressen.
# Das volle Log bleibt auf dem Server. Nur mit WEBHOOK_MIT_FEHLERAUSZUG=ja.
fehler_auszug() {
    grep -E "ERROR|Exception|Caused by|APPLICATION FAILED|Migration.*failed" "$1" 2>/dev/null \
        | grep -vE '^[[:space:]]+at ' \
        | sed -E "s/'[^']*'/'…'/g; s/\"[^\"]*\"/\"…\"/g; s/\{[^}]*\}/{…}/g; s/[[:alnum:]._%+-]+@[[:alnum:].-]+/…@…/g; s/[0-9]{1,3}(\.[0-9]{1,3}){3}/…/g" \
        | cut -c1-300 \
        | head -n 8 || true
}

# zurueckrollen <Grund> [Version sperren: ja|nein]
# Gesperrt (= naechste Nacht nicht erneut versucht) wird eine Version nur, wenn
# sie selbst nicht hochkam - nicht nach einem Abbruch von aussen.
zurueckrollen() {
    local grund="$1" sperren="${2:-ja}"
    trap - ERR
    set +e
    merken rollback
    log "=== ROLLBACK: $grund ==="

    local app_log="$LOG_DIR/gescheitert-$ZEITSTEMPEL-app.log"
    "${COMPOSE[@]}" logs --no-color --no-log-prefix --tail 1000 app > "$app_log" 2>&1
    local auszug
    auszug="$(fehler_auszug "$app_log")"

    app_anhalten
    if [[ "$sperren" == "ja" ]]; then
        docker tag "$NEU_ID" "$GESCHEITERT_TAG" 2>/dev/null
        printf '%s\n' "$NEU_ID" > "$GESCHEITERT_DATEI"
    fi

    local text
    text="Version $ALT_VERSION -> $NEU_VERSION
Grund: $grund

Volles Log auf dem Server: logs/$(basename "$app_log")"
    # Fehlerzeilen nur aufs Handy, nie ins ERP (melden, 4. Wert)
    local handy_auszug=""
    if [[ "$WEBHOOK_MIT_FEHLERAUSZUG" == "ja" ]]; then
        handy_auszug="Fehler:
${auszug:-(keine Fehlerzeile im Log gefunden)}"
    fi

    log "Setze Datenbank auf die Sicherung zurueck: $SICHERUNG"
    if datenbank_zuruecksetzen "$SICHERUNG"; then
        # Ab hier ist die Datenbank zurueck - eine Wiederaufnahme darf sie nicht
        # noch einmal ueberschreiben, nur noch die alte Version starten
        merken rollback-db-fertig
        if docker tag "$ALT_ID" "$ERP_IMAGE" && app_starten && warte_auf_gesund "$WARTEZEIT"; then
            rm -f "$LAUF_DATEI"
            log "Rollback erfolgreich - alte Version $ALT_VERSION laeuft wieder."
            melden FEHLER "ERP-Update fehlgeschlagen - $KUNDE_NAME" \
                "Die alte Version läuft wieder, die Daten sind auf dem Stand vor dem Update. Im Betrieb merkt niemand etwas.
$text" "$handy_auszug"
            exit 1
        fi
    fi

    log "NOTFALL: Rollback fehlgeschlagen!"
    notfall_festhalten
    melden NOTFALL "NOTFALL ERP - $KUNDE_NAME" \
        "Update UND Zurückspielen sind fehlgeschlagen - das ERP läuft vermutlich NICHT.
Sicherung: sicherungen/$(basename "$SICHERUNG")
Alte Version: $VORHER_TAG ($ALT_VERSION)
$NOTFALL_HINWEIS
$text" "$handy_auszug"
    exit 2
}

# Unerwarteter Skriptfehler (ERR) oder Abbruch von aussen (Shutdown, kill):
# je nach Schritt die alte Version wieder hochbringen. Wichtig, weil
# "compose stop" den Container als manuell gestoppt markiert - ohne diesen
# Trap bliebe das ERP nach einem Reboot mitten im Update einfach aus.
# shellcheck disable=SC2329  # wird ueber die Traps aufgerufen
bei_fehler() {
    local was="$1"
    trap - ERR INT TERM HUP
    set +e
    # Bei Shutdown/Strg+C stirbt der tee-Prozess der Ausgabeumleitung mit.
    # Die erste Ausgabe in die tote Pipe wuerde den Handler sonst abbrechen -
    # also ab hier direkt in die Logdatei schreiben.
    exec >>"$LOG_DATEI" 2>&1
    local log_name
    log_name="logs/$(basename "$LOG_DATEI")"
    log "Abbruch: $was (Schritt: $PHASE)."
    case "$PHASE" in
        gewechselt)
            zurueckrollen "$was nach dem Versionswechsel" nein
            ;;
        gestoppt|import-vorbereitung)
            docker tag "$ALT_ID" "$ERP_IMAGE"
            app_starten && rm -f "$LAUF_DATEI"
            melden FEHLER "ERP-Update abgebrochen - $KUNDE_NAME" \
                "$was vor dem Versionswechsel. Alte Version wurde wieder gestartet. Log: $log_name"
            exit 1
            ;;
        import)
            log "Import abgebrochen - setze den vorherigen Stand zurueck."
            datenbank_zuruecksetzen "$SICHERUNG" && app_starten && rm -f "$LAUF_DATEI"
            melden FEHLER "ERP: Datenbank-Import abgebrochen - $KUNDE_NAME" \
                "$was. Vorheriger Stand wurde zurückgespielt. Log: $log_name"
            exit 1
            ;;
        rollback|rollback-db-fertig)
            melden NOTFALL "NOTFALL ERP - $KUNDE_NAME" \
                "$was MITTEN beim Zurückspielen - das ERP läuft vermutlich NICHT. Beim nächsten Start des Updaters wird das Zurückspielen automatisch zu Ende gebracht. Sicherung: sicherungen/$(basename "$SICHERUNG"). Log: $log_name"
            exit 2
            ;;
        fertig)
            log "Update war schon eingespielt, nur das Aufraeumen ist abgebrochen."
            exit 0
            ;;
        *)
            # Ein "docker pull" kann das Tag schon auf die neue Version gesetzt
            # haben. Das naechste "docker compose up" wechselte dann ungesichert.
            if [[ -n "$ALT_ID" ]]; then
                docker tag "$ALT_ID" "$ERP_IMAGE"
            fi
            melden FEHLER "ERP-Update abgebrochen - $KUNDE_NAME" \
                "$was, es wurde nichts verändert. Log: $log_name"
            exit 3
            ;;
    esac
}

# -----------------------------------------------------------------------------
# Wiederaufnahme nach Abbruch (Stromausfall, Neustart, Container gestoppt)
# -----------------------------------------------------------------------------

unterbrochenes_update_beenden() {
    PHASE="$(lauf_wert PHASE)"
    ALT_ID="$(lauf_wert ALT_ID)"
    NEU_ID="$(lauf_wert NEU_ID)"
    SICHERUNG="$(lauf_wert SICHERUNG)"
    ALT_VERSION="$(image_version "$ALT_ID")"
    NEU_VERSION="$(image_version "$NEU_ID")"
    log "=== Unterbrochenes Update gefunden (Schritt: $PHASE) - wird zu Ende gebracht ==="
    "${COMPOSE[@]}" up -d --no-recreate --wait postgres || true
    case "$PHASE" in
        gestoppt|import-vorbereitung)
            # Datenbank noch unveraendert - einfach die alte Version wieder starten
            docker tag "$ALT_ID" "$ERP_IMAGE"
            if app_starten && warte_auf_gesund "$WARTEZEIT"; then
                rm -f "$LAUF_DATEI"
                melden FEHLER "ERP-Update unterbrochen - $KUNDE_NAME" \
                    "Das Update $ALT_VERSION -> $NEU_VERSION wurde vor dem Versionswechsel unterbrochen (Neustart?). Die alte Version läuft, nächste Nacht neuer Versuch."
                exit 1
            fi
            zurueckrollen "Alte Version startet nach Unterbrechung nicht" nein
            ;;
        gewechselt)
            # Die neue Version lief schon an - ist sie gesund, war das Update erfolgreich
            docker tag "$NEU_ID" "$ERP_IMAGE"
            if [[ -z "$(app_container)" ]]; then
                app_starten || true
            fi
            if warte_auf_gesund "$WARTEZEIT"; then
                rm -f "$LAUF_DATEI" "$GESCHEITERT_DATEI"
                log "Update nach Unterbrechung abgeschlossen: $ALT_VERSION -> $NEU_VERSION"
                ki_hilfe_melden "$NEU_ID"
                melden OK "ERP-Update erfolgreich - $KUNDE_NAME" "Version $ALT_VERSION -> $NEU_VERSION (nach Unterbrechung abgeschlossen)$KI_HILFE_TEXT"
                exit 0
            fi
            zurueckrollen "Neue Version nach Unterbrechung nicht gesund"
            ;;
        rollback|import)
            # Schutz: In diesen Schritten hat das Skript den App-Container selbst
            # entfernt. Laeuft trotzdem eine gesunde App, hat jemand eingegriffen
            # (z.B. morgens "docker compose up") - dann wird vielleicht schon
            # wieder gearbeitet, und die alte Sicherung darf NICHT zurueck.
            if [[ -n "$(app_container)" ]] && warte_auf_gesund 30 nein; then
                notfall_festhalten
                melden NOTFALL "NOTFALL ERP - $KUNDE_NAME" \
                    "Ein unterbrochenes Zurückspielen bzw. ein unterbrochener Import wurde gefunden, das ERP läuft aber schon wieder (jemand hat es gestartet). Die Datenbank wurde NICHT angefasst - bitte prüfen, ob der Stand stimmt. Sicherung: sicherungen/$(basename "$SICHERUNG"). $NOTFALL_HINWEIS"
                exit 2
            fi
            app_anhalten || true
            if datenbank_zuruecksetzen "$SICHERUNG" && docker tag "$ALT_ID" "$ERP_IMAGE" \
                && app_starten && warte_auf_gesund "$WARTEZEIT"; then
                rm -f "$LAUF_DATEI"
                melden FEHLER "ERP: unterbrochener Vorgang beendet - $KUNDE_NAME" \
                    "Ein Zurückspielen bzw. ein Datenbank-Import wurde durch einen Neustart unterbrochen und ist jetzt abgeschlossen. Version $ALT_VERSION läuft, Datenbank auf dem gesicherten Stand."
                exit 1
            fi
            notfall_festhalten
            melden NOTFALL "NOTFALL ERP - $KUNDE_NAME" \
                "Unterbrochener Vorgang konnte nach dem Neustart nicht beendet werden - das ERP läuft vermutlich NICHT. Sicherung: sicherungen/$(basename "$SICHERUNG"). $NOTFALL_HINWEIS"
            exit 2
            ;;
        rollback-db-fertig)
            # Datenbank ist schon zurueck - nur noch die alte Version starten
            docker tag "$ALT_ID" "$ERP_IMAGE"
            if [[ -z "$(app_container)" ]]; then
                app_starten || true
            fi
            if warte_auf_gesund "$WARTEZEIT"; then
                rm -f "$LAUF_DATEI"
                melden FEHLER "ERP: unterbrochenes Zurückspielen beendet - $KUNDE_NAME" \
                    "Version $ALT_VERSION läuft, Datenbank auf Stand vor dem Update."
                exit 1
            fi
            notfall_festhalten
            melden NOTFALL "NOTFALL ERP - $KUNDE_NAME" \
                "Alte Version $ALT_VERSION startet nach dem Zurückspielen nicht - das ERP läuft vermutlich NICHT. $NOTFALL_HINWEIS"
            exit 2
            ;;
        *)
            log "Unbekannter Schritt '$PHASE' in $LAUF_DATEI - bitte pruefen."
            notfall_festhalten
            exit 3
            ;;
    esac
}
