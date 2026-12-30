#!/bin/bash
# Läuft im Demo-Image (scripts/demo/Dockerfile), nicht auf dem eigenen Rechner. Dadurch
# braucht die Demo dort nur Docker: kein Git, kein Bash, kein openssl, kein psql.
#
#   demo-einrichten zertifikat   Zertifikat für das Fake-Postfach Mailpit und ein Truststore,
#                                dem die App vertraut (Volume /tls). Läuft vor App und Mailpit.
#   demo-einrichten daten        Demo-Daten in die leere Datenbank laden, PDFs erzeugen, Fotos,
#                                Belege, Logo und Briefbogen in die Upload-Ablage (/uploads)
#                                legen. Läuft, wenn die App ihre Tabellen angelegt hat.
#                                Ende 0 = geladen (App danach neu starten), 10 = war schon geladen.
#                                Ein abgebrochenes Laden setzt der nächste Aufruf fort.
#
# Aufgerufen über scripts/demo/paket/docker-compose.yml (Dienste "zertifikat" und "daten").
set -euo pipefail

SCHON_GELADEN=10
ERP_UID=10001

zertifikat() {
    local tls=/tls
    if [[ -s $tls/mailpit.crt && -s $tls/mailpit.key && -s $tls/truststore.p12 ]]; then
        echo "Zertifikat für Mailpit ist schon da."
        return 0
    fi
    echo "Zertifikat für Mailpit erzeugen ..."
    # Mailpit nimmt nur verschlüsselte Verbindungen an: Das ERP verschickt Mails immer über
    # SMTPS. Selbst signiert für den Rechnernamen "mailpit", nirgends sonst vertraut.
    openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=mailpit" \
        -addext "subjectAltName=DNS:mailpit" \
        -keyout "$tls/mailpit.key" -out "$tls/mailpit.crt" 2>/dev/null
    # Truststore der App: die üblichen Zertifizierungsstellen plus dieses eine Zertifikat.
    # -jdktrust (OpenSSL 3.2+) markiert jedes Zertifikat so, wie Java es für einen
    # Truststore erwartet; keytool aus einem JDK ist damit nicht nötig.
    cat /etc/ssl/certs/ca-certificates.crt "$tls/mailpit.crt" > /tmp/vertrauen.pem
    openssl pkcs12 -export -nokeys -in /tmp/vertrauen.pem -jdktrust anyExtendedKeyUsage \
        -passout pass:changeit -out "$tls/truststore.p12"
    rm -f /tmp/vertrauen.pem
    # Lesbar für alle: Mailpit und die App laufen unter anderen Benutzern. Der Schlüssel
    # schützt nur das Fake-Postfach dieser Demo.
    chmod 644 "$tls/mailpit.key" "$tls/mailpit.crt" "$tls/truststore.p12"
}

# PDFs zu den Demo-Dokumenten (Angebote, Rechnungen, Mail-Anhänge, Werkpläne, Lieferanten-
# rechnungen): demo-pdfs.sql gibt je Datei "Name Base64" aus. Nur Namen nach dem festen
# Muster werden geschrieben, nie ein Pfad außerhalb der Upload-Ablage.
pdfs_erzeugen() {
    local name inhalt anzahl=0 liste=/tmp/demo-pdfs.txt
    # Erst in eine Datei: So bricht ein psql-Fehler das Skript ab (set -e), statt dass die
    # Schleife still ohne PDFs endet.
    psql -q -v ON_ERROR_STOP=1 -tA -F ' ' -f demo-pdfs.sql > "$liste"
    while read -r name inhalt; do
        [[ -n $name ]] || continue
        if [[ ! $name =~ ^(attachments/)?demo-[A-Za-z0-9._-]+\.pdf$ ]]; then
            echo "Unerwarteter Dateiname aus demo-pdfs.sql: $name" >&2
            return 1
        fi
        mkdir -p "/uploads/$(dirname "$name")"
        printf '%s' "$inhalt" | base64 -d > "/uploads/$name"
        anzahl=$(( anzahl + 1 ))
    done < "$liste"
    rm -f "$liste"
    if (( anzahl == 0 )); then
        echo "demo-pdfs.sql hat keine PDFs geliefert." >&2
        return 1
    fi
    echo "$anzahl Demo-PDFs erzeugt."
}

# Fotos fürs Bautagebuch und den Wareneingang, die beiden offenen Lieferantenrechnungen, das Firmenlogo und die
# Formular-Vorlage "Standard" (Briefbogen). Die Namen müssen zu den Einträgen in
# demo-laufend.sql, demo-einkauf.sql und demo-daten.sql (logo_dateiname,
# formular_template_assignment) passen.
dateien_kopieren() {
    local quelle ziel
    mkdir -p /uploads/firma/logo /uploads/formulare/templates
    while read -r quelle ziel; do
        cp "$quelle" "/uploads/$ziel"
    done <<'PAARE'
bilder/01-aufmass-bestand.jpg     demo-bautagebuch-01.jpg
bilder/02-aufmass-zugang.jpg      demo-bautagebuch-02.jpg
bilder/03-bestand-gelaender.jpg   demo-bautagebuch-03.jpg
bilder/04-rohbau-geruest.jpg      demo-bautagebuch-04.jpg
bilder/05-treppe-bauzustand.jpg   demo-bautagebuch-05.jpg
belege/rechnung-stahlhandel.pdf   demo-rechnung-stahlhandel-SB-24518.pdf
belege/rechnung-verzinkerei.pdf   demo-rechnung-verzinkerei-VZ-8231.pdf
formular/logo.png                 firma/logo/logo.png
formular/standard.json            formulare/templates/standard.json
PAARE
    fotos_wareneingang_kopieren
}

# Fotos aus demo-wareneingang.sql: Die App sucht sie unter der ID des Lieferanten, und die steht erst
# in der Datenbank fest. Der gespeicherte Name ist zugleich der Dateiname in bilder/.
fotos_wareneingang_kopieren() {
    local lieferant name liste=/tmp/demo-fotos.txt
    psql -q -v ON_ERROR_STOP=1 -tA -F ' ' -c "SELECT lieferant_id, gespeicherter_dateiname FROM lieferant_bild
        WHERE gespeicherter_dateiname LIKE 'wareneingang-%'" > "$liste"
    if [[ ! -s $liste ]]; then
        echo "In lieferant_bild stehen keine Fotos für den Wareneingang." >&2
        return 1
    fi
    while read -r lieferant name; do
        if [[ ! "$lieferant $name" =~ ^[0-9]+\ wareneingang-[a-z0-9-]+\.jpg$ ]]; then
            echo "Unerwartetes Foto in lieferant_bild: $name" >&2
            return 1
        fi
        mkdir -p "/uploads/lieferanten/$lieferant/bilder"
        cp "bilder/$name" "/uploads/lieferanten/$lieferant/bilder/$name"
    done < "$liste"
    rm -f "$liste"
}

# Kennzeichen in system_setting: demo.instanz setzt demo-daten.sql mit den Daten (Erkennung
# "Demo-Datenbank" für demo-zeiten-auffuellen.sql), demo.fertig setzt erst dieses Skript, wenn
# auch PDFs und Dateien liegen. Bricht das Laden ab (Fenster zu, Fehler), fehlt demo.fertig,
# und der nächste Start macht dort weiter, statt eine halbe Demo als fertig zu melden.
einstellung() {
    psql -tAc "SELECT setting_value FROM system_setting WHERE setting_key = '$1'"
}

daten() {
    # Verbindung über PGHOST, PGUSER, PGPASSWORD, PGDATABASE aus der docker-compose.yml
    if [[ -n "$(einstellung demo.fertig)" ]]; then
        echo "Demo-Daten sind schon geladen."
        return "$SCHON_GELADEN"
    fi
    if [[ -z "$(einstellung demo.instanz)" ]]; then
        echo "Demo-Daten laden ..."
        # Alle Teile in EINER psql-Sitzung und EINER Transaktion: Die Hilfsfunktionen (pg_temp)
        # und die Sperre "demo.geladen" aus Teil 1 gelten nur innerhalb der Sitzung, und ein
        # Abbruch hinterlässt keine halben Daten.
        cat demo-bausteine.sql demo-daten.sql demo-signaturen.sql demo-abwesenheit.sql demo-betrieb.sql \
            demo-abgeschlossen.sql demo-jahr.sql demo-laufend.sql demo-anfragen.sql demo-einkauf.sql \
            demo-wareneingang.sql demo-kostenstellen.sql demo-termine.sql demo-zeiten-auffuellen.sql \
            | psql -q -v ON_ERROR_STOP=1 --single-transaction
    else
        echo "Demo-Daten sind in der Datenbank, PDFs und Dateien fehlen noch ..."
    fi
    pdfs_erzeugen
    dateien_kopieren
    # Die App läuft als uid 10001 und darf Logo, Vorlage und PDFs ändern.
    chown -R "$ERP_UID:$ERP_UID" /uploads
    psql -q -v ON_ERROR_STOP=1 -c "INSERT INTO system_setting (setting_key, setting_value, beschreibung)
        VALUES ('demo.fertig', 'ja', 'Demo: Daten, PDFs und Dateien vollständig geladen (scripts/demo/einrichten.sh)')"
    echo "Demo-Daten geladen."
}

cd /demo
case "${1:-}" in
    zertifikat) zertifikat ;;
    daten) daten ;;
    *) echo "Aufruf: demo-einrichten zertifikat|daten" >&2; exit 2 ;;
esac
