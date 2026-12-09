# Gemeinsame Bausteine für demo-starten.sh und demo-zuruecksetzen.sh.
# Wird mit "source" eingebunden, nachdem das Skript in den Projektordner gewechselt hat.
#
# Die Demo läuft als eigenes Compose-Projekt "erp-demo" aus docker-compose.yml plus
# scripts/demo/docker-compose.demo.yml (Mailpit als Fake-Postfach, App ohne Außen-
# Verbindungen). Laufzeitdateien (TLS-Zertifikat für Mailpit, gespeicherter
# Ausgangsstand) liegen im gitignorten Ordner scripts/demo/.laufzeit/.

# Git Bash unter Windows würde Container-Pfade wie /app/uploads in Windows-Pfade umschreiben
export MSYS_NO_PATHCONV=1

compose=(docker compose -p erp-demo -f docker-compose.yml -f scripts/demo/docker-compose.demo.yml)
laufzeit=scripts/demo/.laufzeit
tls_ordner="$laufzeit/tls"
ausgangsstand_ordner="$laufzeit/ausgangsstand"
# Datenbank-Kopie des Ausgangsstands im Postgres-Container (Vorlage für CREATE DATABASE … TEMPLATE)
ausgangsstand_db=demo_ausgangsstand
app_db=kalkulationsprogramm_db

# Eine APP_DB_URL aus der .env zeigte sonst auf eine fremde Datenbank. Leer
# greift der Standard aus docker-compose.yml: der Demo-Container "postgres".
export APP_DB_URL=

# psql im Postgres-Container. Erstes Argument: Datenbank, Rest geht an psql.
demo_psql() {
    local db="$1"; shift
    "${compose[@]}" exec -T postgres sh -c 'psql -q -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$0" "$@"' "$db" "$@"
}

# Wartet, bis die App auf /actuator/health mit 200 antwortet (Datenbank + Migrationen fertig).
warte_auf_app() {
    local frist=$(( SECONDS + ${1:-600} ))
    until curl -fsS -o /dev/null http://127.0.0.1:8080/actuator/health 2>/dev/null; do
        if (( SECONDS > frist )); then
            echo "Die App ist nicht bereit geworden. Logs: ${compose[*]} logs app" >&2
            return 1
        fi
        sleep 1
    done
}

# Mailpit nimmt nur verschlüsselte Verbindungen an: Das ERP verschickt Mails immer
# über SMTPS (SSL ab dem ersten Byte, mit Anmeldung). Dafür ein selbst signiertes
# Zertifikat für den Rechnernamen "mailpit" und ein Truststore, dem die Java-VM der
# App vertraut (Standard-Zertifikate des Images + dieses eine). Nur einmal nötig.
tls_vorbereiten() {
    mkdir -p "$tls_ordner"
    if [[ ! -s "$tls_ordner/mailpit.crt" || ! -s "$tls_ordner/mailpit.key" ]]; then
        echo "Zertifikat für Mailpit erzeugen ..."
        openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=mailpit" \
            -addext "subjectAltName=DNS:mailpit" \
            -keyout "$tls_ordner/mailpit.key" -out "$tls_ordner/mailpit.crt" 2>/dev/null
        # Lesbar für alle: Mailpit läuft im Container unter einem anderen Benutzer als dem,
        # dem die Datei auf dem Rechner gehört. Der Schlüssel schützt nur das Fake-Postfach
        # dieser Demo (selbst signiert, nirgends sonst vertraut).
        chmod 644 "$tls_ordner/mailpit.key" "$tls_ordner/mailpit.crt"
        rm -f "$tls_ordner/truststore.p12"
    fi
    if [[ ! -s "$tls_ordner/truststore.p12" ]]; then
        echo "Truststore für die App erzeugen ..."
        "${compose[@]}" run --rm --no-deps -e JAVA_TOOL_OPTIONS= -v "$PWD/$tls_ordner:/tls" --entrypoint sh app -c \
            'cp "$JAVA_HOME/lib/security/cacerts" /tls/truststore.p12 && chmod 644 /tls/truststore.p12 &&
             keytool -importcert -noprompt -alias mailpit -file /tls/mailpit.crt \
                     -keystore /tls/truststore.p12 -storepass changeit >/dev/null'
    fi
}

# Fotos fürs Bautagebuch, die beiden offenen Lieferantenrechnungen, das Firmenlogo und die
# Formular-Vorlage "Standard" (Briefbogen, scripts/demo/formular) in die Upload-Ablage der App.
# Die Namen müssen zu den Einträgen in demo-laufend.sql, demo-einkauf.sql und demo-daten.sql
# (logo_dateiname, formular_template_assignment) passen. Logo und Vorlage gehören dem
# App-Benutzer, damit man sie in der Demo ändern kann.
dateien_kopieren() {
    local quelle ziel
    "${compose[@]}" exec -T app mkdir -p /app/uploads/firma/logo /app/uploads/formulare/templates
    while read -r quelle ziel; do
        "${compose[@]}" cp "scripts/demo/$quelle" "app:/app/uploads/$ziel"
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
    "${compose[@]}" exec -T app chown -R erp:erp /app/uploads/firma /app/uploads/formulare
}

# PDFs zu den Demo-Dokumenten (Angebote, Rechnungen, Mail-Anhänge, Werkpläne, Lieferanten-
# rechnungen) aus den Daten erzeugen und in die Upload-Ablage legen: demo-pdfs.sql gibt je
# Datei "Name Base64" aus. Nur Namen nach dem festen Muster werden geschrieben.
pdfs_erzeugen() {
    local ordner name inhalt anzahl=0
    ordner=$(mktemp -d)
    mkdir -p "$ordner/dateien"
    demo_psql "$app_db" -tA -F ' ' < scripts/demo/demo-pdfs.sql > "$ordner/liste"
    while read -r name inhalt; do
        [[ -n $name ]] || continue
        if [[ ! $name =~ ^(attachments/)?demo-[A-Za-z0-9._-]+\.pdf$ ]]; then
            echo "Unerwarteter Dateiname aus demo-pdfs.sql: $name" >&2
            rm -rf "$ordner"
            return 1
        fi
        mkdir -p "$ordner/dateien/$(dirname "$name")"
        printf '%s' "$inhalt" | base64 --decode > "$ordner/dateien/$name"
        anzahl=$(( anzahl + 1 ))
    done < "$ordner/liste"
    "${compose[@]}" cp "$ordner/dateien/." app:/app/uploads/
    rm -rf "$ordner"
    echo "$anzahl Demo-PDFs erzeugt."
}
