# Demo-Image: richtet die Vorführ-Demo ein (scripts/demo/einrichten.sh) und bringt alles mit,
# was sie braucht: Demo-SQL, Fotos, Belege, Logo und Briefbogen, dazu psql und openssl.
# So läuft die Demo auf jedem Rechner, auf dem nur Docker installiert ist
# (scripts/demo/paket/docker-compose.yml). Gebaut und veröffentlicht von
# .github/workflows/docker-image.yml, immer zusammen mit dem App-Image desselben Stands,
# damit Demo-Daten und Datenbank-Schema zusammenpassen.
#
# Lokal bauen (aus dem Projektordner): docker build -t erp-demo-daten:lokal scripts/demo
FROM alpine:3.22

# psql für die Demo-Daten, openssl (ab 3.2, wegen -jdktrust) für das Mailpit-Zertifikat
RUN apk add --no-cache bash ca-certificates openssl postgresql16-client

LABEL org.opencontainers.image.title="ERP Handwerk Demo-Daten"

WORKDIR /demo
COPY *.sql ./
COPY bilder/ bilder/
COPY belege/ belege/
COPY formular/logo.png formular/standard.json formular/
COPY --chmod=0755 einrichten.sh /usr/local/bin/demo-einrichten

# Läuft als root: schreibt Zertifikat und Upload-Dateien in Volumes und übergibt die
# Upload-Dateien danach dem App-Benutzer (uid 10001). Der Container läuft nur kurz.
ENTRYPOINT ["demo-einrichten"]
