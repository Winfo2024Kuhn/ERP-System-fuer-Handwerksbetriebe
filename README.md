<p align="center">
  <img src="assets/app_logo.png" alt="Handwerkerprogramm" width="96" />
</p>

<h1 align="center">Handwerkerprogramm</h1>

<p align="center">
  Open-Source-ERP für Handwerksbetriebe: Angebote, Projekte, Zeiterfassung, Einkauf und Rechnungen in einer Anwendung.
</p>

<p align="center">
  <a href="https://handwerkerprogramm.com/"><strong>handwerkerprogramm.com</strong></a> · <a href="#ausprobieren">Ausprobieren</a> · <a href="#installation">Installation</a> · <a href="https://handwerkerprogramm.com/anfrage/">Einrichtung anfragen</a>
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/Lizenz-AGPL_v3-blue" alt="AGPL v3" /></a>
  <img src="https://img.shields.io/badge/Java-25-orange?logo=openjdk" alt="Java 25" />
  <img src="https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot 4.1" />
  <img src="https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black" alt="React 19" />
  <img src="https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white" alt="PostgreSQL 16" />
</p>

<p align="center">
  <a href="assets/video/rundgang-desktop.mp4">
    <img src="assets/video/rundgang-desktop.gif" alt="Rundgang durch die Desktop-Oberfläche" width="100%" />
  </a>
  <br />
  <sub>Rundgang mit Demo-Daten: Projekt mit Nachkalkulation, Zeitanalyse je Produktkategorie, Angebot im Dokumenteditor, Erfolgsanalyse. <a href="assets/video/rundgang-desktop.mp4">Als MP4</a></sub>
</p>

## Worum es geht

Das Handwerkerprogramm ist ein kostenloses Open-Source-ERP für Handwerksbetriebe. Ich, Marvin Kuhn, Metallbaumeister aus Würzburg, habe es für den Metallbaubetrieb meines Vaters entwickelt. Es deckt den Ablauf eines Handwerksbetriebs von der Kundenanfrage bis zur bezahlten Schlussrechnung ab und rechnet dabei laufend nach, ob ein Auftrag Geld verdient. Die Oberfläche spricht die Sprache der Werkstatt, nicht die der Buchhaltung.

Es läuft selbst gehostet im Firmennetz, die Daten bleiben im Betrieb. Die Mitarbeiter stempeln über eine Web-App auf dem Handy, die auch ohne Netz funktioniert.

Funktionen, Fragen und Antworten sowie Hilfe bei der Einrichtung: [Website zum Handwerkerprogramm](https://handwerkerprogramm.com/).

## Ausprobieren

Voraussetzung ist nur [Docker Desktop](https://www.docker.com/products/docker-desktop/) (Windows oder macOS). Kein Git, kein Build, keine Konsole:

1. [`ERP-Demo.zip`](https://github.com/Winfo2024Kuhn/ERP-System-fuer-Handwerksbetriebe/releases/download/demo/ERP-Demo.zip) herunterladen und entpacken.
2. **Demo starten** doppelklicken (`.cmd` unter Windows, `.command` unter macOS). Beim ersten Mal lädt Docker die fertigen Images, danach öffnet sich der Browser.
3. Anmelden mit Benutzer `demo`, Passwort `demo123`.

Die Demo ist ein erfundener Metallbaubetrieb: 3 Anfragen, 5 laufende und 30 abgeschlossene Projekte, jedes mit Geschäftsdokumenten (Angebot, Auftragsbestätigung, Rechnungen), Zeiten, Material, Bautagebuch, Dateien und E-Mails, dazu Zeitkonten, Termine und Lieferantenrechnungen zum Zuordnen. Sie ist nur auf diesem Rechner erreichbar (`127.0.0.1`), denn Passwort und Handy-Anmelde-Codes sind öffentlich bekannt. Mails aus dem ERP landen nur im Fake-Postfach Mailpit (`http://localhost:8025`). **Demo zuruecksetzen** löscht alle Eingaben und lädt die Beispieldaten frisch. Schritt für Schritt für Laien: [`scripts/demo/paket/ANLEITUNG.md`](scripts/demo/paket/ANLEITUNG.md); Adressen der Handy-App, ein Vorschlag für den Rundgang und die Demo mit dem eigenen Code (`scripts/demo/demo-starten.sh`): [`scripts/demo/README.md`](scripts/demo/README.md).

## Funktionen

| Bereich | Was das Programm macht |
| --- | --- |
| **Anfragen** | Anfragen aus dem Website-Formular mit Spamfilter, Fotos und Notizen. Wird daraus ein Auftrag, wandern Notizen und Bilder ins Bautagebuch. |
| **Angebote und Rechnungen** | Dokumenteditor aus Bausteinen mit Live-PDF. Angebot, Auftragsbestätigung, Abschlags-, Teil- und Schlussrechnung, Gutschrift, Storno. GAEB-Import, ZUGFeRD/XRechnung nach EN 16931, digitale Angebotsannahme mit Bestätigungscode per E-Mail. Gebuchte Rechnungen sind GoBD-konform gesperrt. |
| **Projekte** | Laufende Nachkalkulation aus Arbeitszeit, Material, Lagerartikeln und zugeordneten Eingangsrechnungen. Bautagebuch, Dateien, E-Mails und Dokumente je Projekt. CAD- und Excel-Dateien öffnen per Klick im passenden Programm. |
| **Kalkulation** | Leistungskatalog mit Produktkategorien. Aus abgeschlossenen Projekten berechnet eine lineare Regression Fixzeit und Zeit pro Einheit, aufgeteilt nach Arbeitsgang. |
| **Zeiterfassung** | Web-App fürs Handy: stempeln auf Projekt, Kategorie und Arbeitsgang, offline mit späterem Abgleich. Zeitkonten, Urlaub und Abwesenheit, Feiertage, Monatsabschluss, Export für die Lohnabrechnung (DATEV LODAS). |
| **Einkauf** | Bedarf, Bestellanfragen und Bestellungen. Lieferantenrechnungen und Lieferscheine kommen aus dem Postfach, werden erkannt (ZUGFeRD-XML, sonst KI) und auf Projekte und Kostenstellen verteilt. |
| **Kommunikation** | E-Mail-Zentrale mit mehreren Postfächern und Sichtbarkeit nach Abteilung, Textvorlagen, Signaturen, automatische Antwort bei Abwesenheit je Benutzer und bei Firmenurlaub, FRITZ!Box-Anrufliste. Beiträge für den Bereich „Aktuelles“ auf der Firmen-Website. |
| **Finanzen** | Erfolgsanalyse mit Vorjahresvergleich, offene Posten und Mahnwesen, Kasse und Belege, Kostenstellen, Nebenkostenabrechnung für vermietete Objekte. |

## Oberfläche

<table>
  <tr>
    <td width="50%"><img src="assets/screenshots/projekt-nachkalkulation.png" alt="Projekt mit Nachkalkulation" /><br /><sub>Projekt mit Nachkalkulation: Stunden nach Arbeitsgang und Mitarbeiter, Ergebnis laufend gerechnet</sub></td>
    <td width="50%"><img src="assets/screenshots/kategorie-analyse.png" alt="Zeitanalyse je Produktkategorie" /><br /><sub>Zeitanalyse je Produktkategorie: Fixzeit und Stunden pro Meter aus abgeschlossenen Projekten</sub></td>
  </tr>
  <tr>
    <td><img src="assets/screenshots/dokumenteditor.png" alt="Dokumenteditor" /><br /><sub>Dokumenteditor: Leistungen aus dem Katalog, PDF-Vorschau daneben</sub></td>
    <td><img src="assets/screenshots/erfolgsanalyse.png" alt="Erfolgsanalyse" /><br /><sub>Erfolgsanalyse: Umsatz, Kosten und was übrig bleibt, je Jahr und Kunde</sub></td>
  </tr>
  <tr>
    <td><img src="assets/screenshots/projekte.png" alt="Projektübersicht" /><br /><sub>Projektübersicht mit Status, Auftragsnummer und Auftragswert</sub></td>
    <td><img src="assets/screenshots/zeiterfassung-kalender.png" alt="Zeiterfassung im Büro" /><br /><sub>Zeiterfassung im Büro: Soll, Ist und Stundenkonto je Mitarbeiter</sub></td>
  </tr>
</table>

### Zeiterfassung auf dem Handy

<p align="center">
  <img src="assets/screenshots/mobil.png" alt="Startseite, Projektauswahl und Salden der Handy-App" width="76%" />
  &nbsp;
  <a href="assets/video/rundgang-mobil.mp4"><img src="assets/video/rundgang-mobil.gif" alt="Stempeln in der Handy-App" width="21%" /></a>
</p>

## Installation

**Einrichten lassen:** Wer nicht selbst installieren möchte, kann die Einrichtung auf [handwerkerprogramm.com](https://handwerkerprogramm.com/anfrage/) anfragen.

**Im Betrieb (Windows-PC oder Linux-Server):** Ordner [`deployment/docker-server`](deployment/docker-server) auf den Rechner kopieren, unter Windows `Einrichten.cmd` doppelklicken, unter Linux `sudo ./einrichten.sh` ausführen. Das richtet PostgreSQL, das ERP, einen Updater und eine Netzsperre ein. Der Updater sichert jede Nacht um 2 Uhr die Datenbank (auf Wunsch zusätzlich mit den Dateien auf eine externe Festplatte oder in einen Cloud-Ordner), spielt um 3 Uhr neue Versionen ein, sichert davor noch einmal und rollt bei Fehlern zurück. Die Netzsperre lässt das ERP ins Internet (Mail, KI, Website), aber nicht ins übrige Firmennetz. Das ERP selbst kommt als fertiges Image aus der GitHub Container Registry. Anleitung: [EINRICHTEN.md](deployment/docker-server/EINRICHTEN.md).

**Zur Entwicklung:** Java 25, Node.js 20.19 oder neuer und Docker für die Datenbank (PostgreSQL 16).

```bash
docker run -d --name erp-dev-pg -p 127.0.0.1:5432:5432 -e POSTGRES_DB=kalkulationsprogramm_db -e POSTGRES_USER=erp_user -e POSTGRES_PASSWORD=erp_dev postgres:16
cp src/main/resources/application-local.properties.example src/main/resources/application-local.properties
./mvnw spring-boot:run
```

Die Datenbank-Zugangsdaten (hier `erp_user` / `erp_dev`) kommen in die `application-local.properties` (nicht versioniert). Eine leere Datenbank bekommt beim ersten Start Basis-Schema und alle Migrationen automatisch, das Backend läuft dann auf Port 8080. Später reicht `docker start erp-dev-pg`. Die Oberflächen laufen mit Hot Reload über `npm ci && npm run dev` in `react-pc-frontend` und `react-zeiterfassung`. Details, Zugriff von unterwegs (Tailscale, Cloudflare Tunnel) und Betrieb: [docs/INSTALLATION.md](docs/INSTALLATION.md).

## Technik

| Schicht | Umsetzung |
| --- | --- |
| Backend | Java 25, Spring Boot 4.1, Spring Security, JPA/Hibernate, Flyway |
| Datenbank | PostgreSQL 16 |
| Desktop | React 19, TypeScript, Vite, Tailwind CSS |
| Handy | React-PWA mit IndexedDB für den Offline-Betrieb, Web-Push |
| Dokumente | OpenPDF, PDFBox, Mustang (ZUGFeRD/XRechnung) |
| E-Mail | Jakarta Mail (IMAP und SMTP) |
| KI | Google Gemini (freiwillig) für Belegerkennung, Hilfe-Chat, Textvorschläge und Spracheingabe |
| Betrieb | Ein Docker-Image mit Backend und beiden Oberflächen, nächtliches Update mit Sicherung und Rollback |

Backend und beide Oberflächen laufen als eine Anwendung: Die Frontends werden nach `src/main/resources/static` gebaut und von Spring Boot ausgeliefert.

```text
src/main/java/.../kalkulationsprogramm/   REST-Controller, Services, Domain, Repositories
src/main/resources/db/postgresql/         Basis-Schema und Flyway-Migrationen
react-pc-frontend/                        Desktop-Oberfläche
react-zeiterfassung/                      Handy-App (PWA)
deployment/docker-server/                 Einrichtung und Updater für den Betrieb
scripts/demo/                             Demo-Paket zum Herunterladen, Demo-Image und Demo-Daten
docs/                                     Fachliche und technische Dokumentation
```

## Datenschutz und KI

- Das System läuft im eigenen Netz. Kunden-, Mitarbeiter- und Zeitdaten bleiben im Betrieb.
- Die KI-Funktionen sind freiwillig. Mit hinterlegtem Gemini-Schlüssel schicken sie Belege, Texte und Sprachaufnahmen an die Google-Gemini-API. Für personenbezogene Daten die kostenpflichtige API mit Auftragsverarbeitungsvertrag nutzen, dort werden Anfragen nicht zum Training verwendet.
- Ohne Schlüssel bleiben die KI-Funktionen aus: KI-Knöpfe sind gesperrt oder ausgeblendet, und es gehen keine Belege oder Texte an Google. Alle übrigen Abläufe funktionieren ohne KI. Pflicht in der Ersteinrichtung ist nur der Mailserver; den Schlüssel trägt ein Admin bei Bedarf später unter Einstellungen → KI-Funktionen ein.
- Für die Zeitdaten der Mitarbeiter gelten die üblichen DSGVO-Pflichten. Details: [GOBD_COMPLIANCE.md](docs/GOBD_COMPLIANCE.md), [SECURITY.md](SECURITY.md).

## Dokumentation

[Installation](docs/INSTALLATION.md) · [Architektur](docs/ARCHITEKTUR_UEBERSICHT.md) · [API](docs/API_REFERENZ.md) · [Angebote](docs/ANGEBOTSWESEN.md) · [Rechnungen](docs/RECHNUNGSWESEN.md) · [E-Rechnung](docs/ZUGFERD_E_INVOICING.md) · [Einkauf](docs/BESTELLWESEN.md) · [Zeiterfassung](docs/ZEITERFASSUNG_WORKFLOWS.md) · [GoBD](docs/GOBD_COMPLIANCE.md)

## Mitmachen

Issues sind willkommen.

## Lizenz

Copyright (C) 2026 Marvin Kuhn (Winfo2024Kuhn)

Dieses Programm ist freie Software unter der [GNU Affero General Public License, Version 3](LICENSE) (AGPL v3), ohne jede Gewährleistung. Nutzen, ändern und weitergeben ist erlaubt, auch im eigenen Betrieb. Wer eine geänderte Version als Dienst für andere anbietet, muss den Quellcode offenlegen. Eine kommerzielle Lizenz ohne diese Pflicht gibt es auf Anfrage. Verwendete Bibliotheken: [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).
