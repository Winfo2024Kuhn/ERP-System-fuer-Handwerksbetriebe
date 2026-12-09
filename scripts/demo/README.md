# Demo zum Vorführen

Ein erfundener Metallbaubetrieb („Mustermann Metallbau GmbH“) auf dem eigenen Rechner. Lieber wenige Projekte und Anfragen, dafür überall Leben drin: Was man in der Vorführung aufklickt, hat Geschäftsdokumente, Tagebuch-Einträge, Dateien und E-Mails. Mails gehen wirklich raus, landen aber nur im Fake-Postfach Mailpit. Nach der Vorführung geht es mit einem Befehl in Sekunden zurück auf den Ausgangsstand.

Nur für den eigenen Rechner: Die Demo hat feste, öffentlich bekannte Handy-Anmelde-Codes und einen festen Schlüssel. Deshalb lauschen ERP (8080), Mailpit (8025) und Datenbank (5432) nur auf diesem Rechner (`127.0.0.1`), nicht im lokalen Netz.

## Einmal einrichten

Voraussetzung: Docker (Docker Desktop, Compose 2.24.4 oder neuer) und `openssl`. Getestet unter macOS; Linux und WSL sollten genauso laufen, Git Bash unter Windows ist ungetestet.

1. Starten (der erste Build dauert einige Minuten):

   ```bash
   scripts/demo/demo-starten.sh
   ```

2. `http://localhost:8080` öffnen und mit Benutzer **demo**, Passwort **demo123** anmelden. Das Konto ist Admin und mit dem Mitarbeiter **Max Mustermann** verknüpft (Abteilung „Büro“, darf Rechnungen sehen und freigeben, Bautagebuch unter eigenem Namen). Es hat eine eigene E-Mail-Signatur; automatische Mails tragen die Firmen-Signatur. Das Passwort ist bewusst öffentlich: die Demo nur auf dem eigenen Rechner oder hinter einer geschützten Verbindung zeigen, nie offen ins Internet stellen.
3. Bei Bedarf weitere Kleinigkeiten einstellen. Logo und Briefbogen (Formular-Vorlage „Standard“ für alle Geschäftsdokumente) sind schon eingerichtet.
4. Diesen Stand als Ausgangsstand sichern:

   ```bash
   scripts/demo/demo-zuruecksetzen.sh --speichern
   ```

## Nach jeder Vorführung

```bash
scripts/demo/demo-zuruecksetzen.sh
```

Hält die App kurz an, spielt Datenbank und Uploads zurück, leert das Mailpit-Postfach und startet die App wieder. Kein Neu-Build. Danach im Browser neu anmelden. Auch eine in der Vorführung zum Projekt gemachte Anfrage ist danach wieder da.

**Datumswerte:** Die Demo-Daten hängen am Tag, an dem sie geladen wurden („Anfrage von vor 3 Tagen“, Zeitkonten bis gestern gebucht). Ist der Ausgangsstand älter als heute, verschiebt das Zurücksetzen alle Datumswerte um ganze Wochen nach vorn (`demo-datum-verschieben.sql`) und bucht die übrigen Arbeitstage bis gestern nach (`demo-zeiten-auffuellen.sql`). Die PDFs der Demo-Dokumente werden dabei neu erzeugt, damit ihr Datum passt. Die Demo sieht so an jedem Tag frisch aus, auch Wochen nach dem Speichern. Feiertage, Audit-Einträge und alles, was ein Datum nur als Text oder Zahl trägt, bleiben, wie sie sind: Auftrags- und Dokumentnummern (`2026/12/…`) und Jahres-/Monatszahlen (z. B. Stundensätze je Jahr). Das Startjahr der Kostenstellen-Anteile setzt `demo-zeiten-auffuellen.sql` danach wieder auf das Jahr der Rechnung. Über einen Jahreswechsel hinweg passen Nummern und Datum dann nicht mehr ganz zusammen; die Auswertungen stimmen trotzdem.

**Gut zu wissen:**

- Zugangsdaten, die man in der Demo einträgt (Postfächer, Shop-Zugänge), werden nur mit dem öffentlich bekannten Demo-Schlüssel verschlüsselt. Keine echten Passwörter eintragen.
- `demo-starten.sh` startet die App nach dem Laden einmal neu: Dabei verkettet sie die Rechnungen der Demo in der GoBD-Hash-Kette (Prüfung unter Rechnungen: „intakt“) und verschlüsselt die Handy-Codes, die die Mitarbeiterverwaltung samt QR-Code anzeigt.
- Die PDFs der Demo-Dokumente (Angebote, Rechnungen, Werkpläne, Lieferantenrechnungen) sind schlichte einseitige Beispielbelege aus `demo-pdfs.sql`, nicht das Briefpapier der App. Ein im Dokumenteditor neu erzeugtes PDF sieht wie gewohnt aus.

## Adressen

| Was | Adresse |
| --- | --- |
| ERP | `http://localhost:8080` |
| Fake-Postfach (Mailpit) | `http://127.0.0.1:8025` |
| Handy-App als **Max Mustermann** (für die Vorführung) | `http://localhost:8080/zeiterfassung/#token=de300000-0000-4000-8000-000000000002` |
| Handy-App als Jonas Beispiel (Werkstatt, Zeitkonto) | `http://localhost:8080/zeiterfassung/#token=de300000-0000-4000-8000-000000000001` |

Beide Adressen öffnen die Handy-App im iOS-Simulator oder Browser auf demselben Mac. Max Mustermann sieht im Kalender seine Termine, Jonas Beispiel hat ein Stundenkonto mit gebuchten Arbeitstagen. Die App nimmt den Code aus der Adresse, merkt ihn sich und entfernt ihn aus der Adresszeile. Die Codes aller Mitarbeiter samt QR-Code zeigt die Mitarbeiterverwaltung. Ein echtes Handy im WLAN erreicht die Demo nicht, weil Port 8080 nur auf diesem Rechner offen ist: Die Demo-Codes sind öffentlich bekannt. Gezeigt wird die Handy-App im iOS-Simulator oder im Browser auf demselben Rechner.

## Was drin ist

| Bereich | Inhalt |
| --- | --- |
| Firma | Mustermann Metallbau GmbH mit erfundenem Logo und Briefbogen nach DIN 5008 (Formular-Vorlage „Standard“: Logo oben rechts, Rücksendezeile, Infoblock, Fußzeile mit Bank und Registerangaben). Alle Angebote, Auftragsbestätigungen und Rechnungen, die in der Vorführung entstehen, kommen damit heraus. |
| Anfragen (3) | **Kellertreppe Probe** (Jan Probe), **Vordach Hauseingang** (Anna Exempel), **Zaun Spielplatz** (Gemeinde Musterdorf). Jede mit Anfragenummer (Nummer des Angebots), Beschreibung, verschicktem Angebot, zwei Notizen im Tagebuch, einer PDF-Datei, zwei E-Mails (Anfrage des Kunden, Antwort mit Angebot als Anhang) und einem Termin. |
| Laufende Projekte (5) | **Neubau Wohnanlage Hafen, Haus B** (Angebot → AB → 3 Abschlagsrechnungen, eine offen), **Balkonanlage Lindenhof** (Angebot → AB → Abschlagsrechnung, Bautagebuch mit 5 Fotos), **Zaun Bauhof Musterdorf** (Angebot → AB → Abschlagsrechnung), **Vordach Beispiel** (Angebot → AB). Alle mit Zeiten, Material, Tagebuch, Werkplan, zwei E-Mails und Terminen. Dazu **Balkongeländer und Vordach Familie Muster**: nur ein Angebots-Entwurf zum Live-Umwandeln, mit Tagebuch, Aufmaßblatt, E-Mails und Termin, aber noch ohne Zeiten und Material (noch nicht beauftragt). Außerdem läuft das interne Projekt **Werkstatt, Maschinen & Büro (intern)** (Aufräumen, Rechnungen schreiben; zählt im Stundensatz-Rechner als interne Zeit). |
| Abgeschlossene Projekte (30) | Je 6 Treppengeländer, Balkongeländer, Zaunanlagen, Hoftore und Vordächer der letzten zwei Jahre, jedes mit Angebot → AB → bezahlter Rechnung (PDF), Zeiten, Material und zwei Tagebuch-Einträgen. Grundlage für die Zeit-Vorhersage und den Umsatz in der Erfolgsanalyse. |
| Kunden (6) | Erika Beispiel, Wohnbau Exempel GmbH, Familie Muster, Jan Probe, Gemeinde Musterdorf, Anna Exempel. Jeder hat Projekte, Dokumente, E-Mails und eine Notiz. |
| Lieferanten (5) | Stahlhandel Beispiel KG, Verzinkerei Probe, Schrauben Muster GmbH, Glas Exempel GmbH, Werkzeug & Gase Muster GmbH. Jeder mit Rechnungen (PDF), die ersten vier mit Ansprechpartner, Notiz und E-Mail; die Verzinkerei mit einer erledigten Reklamation. |
| Kostenstellen (4) | Werkstatt & Verbrauch (Schweißgas jeden Monat), Werkzeug & Maschinenpflege (alle zwei Monate), Neue Maschinen (Säulenbohrmaschine im März des Vorjahres, auf 5 Jahre verteilt), Lager & Kleinteile (Vorrat jedes Quartal). Jede zweite Schrauben-Rechnung der Regie-Aufträge ist geteilt: Material beim Auftrag, Vorrat auf dem Lager. |
| Mitarbeiter (5) | Max Mustermann (Chef, Büro), Erika Musterfrau (Büro, halbtags), Jonas Beispiel, Lena Probe, Paul Platzhalter (Werkstatt/Montage). Alle haben seit dem 1. Januar des Vorjahres jeden Arbeitstag gebucht (Werkstatt 8 h, Büro vormittags 4,5 h; in den letzten zwei Monaten Werkstatt 8,5 h auf die laufenden Projekte, so weit deren Budget reicht, sonst aufs interne Projekt), mit Urlaub und ein paar Krankheitstagen. Erika, Jonas, Lena und Paul führen ein Zeitkonto und haben jeden Monat eine Lohnabrechnung. Max arbeitet 20 h pro Woche selbst mit und hat einen Unternehmerlohn von 5.500 € im Monat (beides für den Stundensatz-Rechner). |

Leer bleiben nur Reiter, die Daten von außen brauchen: **Anrufe** (FRITZ!Box-Anbindung) und bei Kunden ohne offene Anfrage der Reiter **Anfragen**.

## Vorschlag für den Rundgang

| Funktion | Wo | Was zeigen |
| --- | --- | --- |
| Anfrage | **Anfragen** → Kellertreppe Probe | Anfragenummer, Beschreibung, E-Mail des Kunden und Antwort mit Angebot, Aufmaßblatt, Notizen. Aus einer Anfrage ein Projekt machen: Projekte → „Neues Projekt“ → Anfrage wählen; Angebot, Dateien, Tagebuch und E-Mails ziehen mit um. |
| Angebot → Auftragsbestätigung | Projekt **Balkongeländer und Vordach Familie Muster** → Geschäftsdokumente | Angebots-Entwurf (Balkongeländer 8,5 m, Vordach, Montage; 8.205,05 € brutto). „Folgedokument erstellen → Auftragsbestätigung“, im Editor öffnen, per E-Mail an `kunde3@example.com` schicken. |
| Mailversand | `http://127.0.0.1:8025` | Die AB-Mail mit PDF-Anhang ist sofort da. Nichts verlässt den Rechner. |
| Dokumentkette und Abschläge | Projekt **Neubau Wohnanlage Hafen, Haus B** → Geschäftsdokumente | Angebot → Auftragsbestätigung → drei Abschlagsrechnungen (zwei bezahlt, eine offen), dazu die zugeordneten Lieferantenrechnungen. Die offene Rechnung steht auch unter **Offene Posten**. |
| Eingangsrechnung zuordnen | Einkauf → **Bestellungen** → Reiter „Rechnung zuordnen“ | Zwei Rechnungen mit PDF: Stahlhandel Beispiel KG (SB-24518, 2.585,60 € netto) und Verzinkerei Probe (VZ-8231, 1.827,20 € netto), beide mit „Kommission: Balkonanlage Lindenhof“. „Projekten zuordnen“ → Balkonanlage Lindenhof, 100 %. |
| Nachkalkulation | Projekt **Balkonanlage Lindenhof** (vor und nach dem Zuordnen öffnen) | Kachel „Material“ steigt um den Nettobetrag, „Gewinn“ sinkt. Zeiten der Werkstatt laufen täglich auf das Projekt. |
| Bautagebuch | Projekt **Balkonanlage Lindenhof** → Reiter „Tagebuch“ | Sechs Einträge über sieben Wochen, fünf davon mit Fotos: Aufmaß Bestand, Zugang, Bestandsgeländer, Rohbau mit Gerüst, Montagetreppe; zuletzt „Alle Balkone montiert“ als Text. Dieselben Einträge sieht die Handy-App am Projekt. |
| Kunde | **Kunden** → Wohnbau Exempel GmbH | Zwei laufende und mehrere abgeschlossene Projekte, alle Dokumente, E-Mails, Notiz. |
| Zeit-Vorhersage je Kategorie | **Leistungen** → Ordner „Treppengeländer“, „Balkongeländer“, „Zaunanlage“, „Hoftor“ oder „Vordach“ → Reiter „Auswertung“ | Je 6 abgeschlossene Projekte unterschiedlicher Größe: Punktwolke, Gerade aus Grundzeit (Rüsten, Anfahrt, Aufmaß) und Stunden je Einheit, Aufteilung nach Arbeitsgang und Vorhersage für eine neue Menge. Die App zeigt etwa: Treppengeländer 3,2 h + 2,06 h/m, Balkongeländer 5,2 h + 1,66 h/m, Zaun 4,9 h + 0,43 h/m, Hoftor 9,5 h + 3,62 h/m Torbreite, Vordach 5,1 h + 2,40 h/m². |
| Umsatz und Gewinn | **Erfolgsanalyse**, **Rechnungsübersicht** | Ein volles Vorjahr und das laufende Jahr: Rechnungen (je mit PDF), Einkauf, Löhne und feste Kosten in jedem Monat, Vergleich mit dem Vorjahr. Jedes Kundenprojekt schließt in der Nachkalkulation mit Gewinn ab (Regie-Aufträge über den Materialaufschlag, laufende Projekte behalten mindestens 20 % des Nettopreises); nur das interne Projekt zeigt seine Stunden als Kosten. |
| Kostenstellen | Finanzen & Controlling → **Kostenstellen**, **Erfolgsanalyse** (Kostenstellen im Vorjahresvergleich) | Vier Kostenstellen mit Rechnungen in beiden Jahren; die drei Fixkosten-Stellen stehen auch als laufende Kosten im Stundensatz-Rechner. |
| Stundensatz | Vorlagen & Stammdaten → **Stundensätze** → Stundensatz ausrechnen | Ohne Hinweise auf fehlende Daten: Löhne aus den Lohnabrechnungen, laufende Kosten aus den festen Kosten und den drei Fixkosten-Kostenstellen, verkaufbare Stunden aus den Zeitkonten (interne Zeit aus den Buchungen). Unternehmerlohn des Chefs 5.500 €/Monat, Gewinn 15 %, Wagnis 2 %. Laufende Kosten etwa 98.800 €, Ergebnis etwa 51,48 € Selbstkosten und 60,23 € Verkaufspreis, also rund 10,70 € über den heutigen 49,53 €: „Übernehmen“ zeigt, wie man die Sätze anhebt. |
| Bestellvorgang | Einkauf → **Bestellungen** | Angebot → Auftragsbestätigung → Lieferschein → Rechnung verknüpft: zwei offene Angebote, zwei Bestellungen mit Liefertermin, eine Lieferung ohne Rechnung, die Lindenhof-Rechnungen mit ganzer Kette, Neubau Hafen erledigt. |
| Termine | **Terminkalender** am PC und Kalender der Handy-App (als Max Mustermann) | Zwölf Termine in dieser und den nächsten zwei Wochen: Baubesprechungen Neubau Hafen, Aufmaß und Besprechungen zu den Anfragen, Lieferung der Verzinkerei, Abnahme und Montage Lindenhof, Montage Vordach, Tor setzen am Bauhof, Gespräch mit Familie Muster, ein Firmentermin für alle. |
| Handy-Zeiterfassung | iOS-Simulator, Adresse oben (Max Mustermann) | Einstempeln, Projekt wählen, Bautagebuch am Projekt ansehen, Termine im Kalender. Die Buchung erscheint am PC im Zeitkalender. Das Stundenkonto zeigt man besser mit Jonas Beispiel. |

## Dateien

| Datei | Zweck |
| --- | --- |
| `demo-starten.sh` | Baut das Image, startet Datenbank, Mailpit und App, lädt die Demo-Daten (nur in eine leere Datenbank) und kopiert Fotos und PDFs in die Upload-Ablage |
| `demo-zuruecksetzen.sh` | `--speichern` sichert den Ausgangsstand, ohne Argument wird er zurückgespielt |
| `demo-gemeinsam.sh` | Gemeinsame Bausteine der beiden Skripte (Compose-Aufruf, Warten auf die App, Zertifikat für Mailpit, PDFs erzeugen, Dateien kopieren) |
| `docker-compose.demo.yml` | Ergänzung zu `docker-compose.yml`: Mailpit, Truststore und Schalter, damit die App nichts nach außen schickt |
| `demo-bausteine.sql` | Hilfsfunktionen für die übrigen Teile: Nummern wie die App, Dokument mit Positionen (Rechnungen gebucht, mit Offenem Posten und Audit-Zeilen), E-Mail |
| `demo-daten.sql` | Teil 1: Firma, Mitarbeiter, Stundensätze (aktuelles Jahr 49,53 €, Vorjahre 43 €), fünf Leistungsordner mit je ein bis zwei Leistungen, Lieferanten, Kostenstellen, Kunden, Zeitkonten, feste Kosten; Sperre gegen nicht leere Datenbanken |
| `demo-betrieb.sql` | Echte Stammdaten des Betriebs (öffentlich gewollt): 43 Textbausteine samt Standard-Vor-/Nachtexten, weitere Arbeitsgänge mit Sätzen, Stundensatz-Kalkulation, Arbeitszeitarten. Ohne die Textbausteine mit Unterschriften. Leistungen bewusst nicht, damit die Demo nur Ordner mit Zeit-Vorhersage zeigt. Aus der Live-Datenbank erzeugt (nur lesend). |
| `demo-abgeschlossen.sql` | 30 abgeschlossene Projekte in fünf Ordnern mit Dokumentkette (Kategorie-Analyse, Umsatz) |
| `demo-jahr.sql` | Volles Geschäftsjahr ab 1. Januar des Vorjahres: je Monat zwei Regie-Aufträge (Wohnbau Exempel, Gemeinde Musterdorf) mit Rechnung über alle Stunden und Material mit 20 % Aufschlag, Materialeinkauf, ein internes Projekt, Zeiten jedes Arbeitstags, Urlaub und Krankheit |
| `demo-laufend.sql` | Laufende Projekte mit Dokumentkette, Material, Tagebuch, Dateien, E-Mails |
| `demo-anfragen.sql` | Drei Anfragen mit Angebot, Notizen, Datei, E-Mails |
| `demo-einkauf.sql` | Lieferantenrechnungen (zwei offen zum Zuordnen), verknüpfte Bestellvorgänge (Angebot, AB mit Liefertermin, Lieferschein), Ansprechpartner, Notizen, Lieferanten-Mails |
| `demo-kostenstellen.sql` | Bezahlte Rechnungen auf die vier Kostenstellen und die Aufteilung der Schrauben-Rechnungen zwischen Auftrag und Lager |
| `demo-termine.sql` | Termine im Kalender (PC und Handy-App) |
| `demo-pdfs.sql` | Erzeugt die PDFs zu den Demo-Dokumenten (beim Laden und nach einer Datumsverschiebung) |
| `demo-zeiten-auffuellen.sql` | Bucht die Arbeitstage seit Beginn der laufenden Projekte bis gestern (jeder Block aufs laufende Projekt mit dem meisten Budget, sonst aufs interne Projekt) und legt fehlende Lohnabrechnungen bis zum Vormonat an (beim Laden und beim Zurücksetzen) |
| `formular/` | Firmenlogo (`logo.png`), Briefbogen (`briefbogen-*.png`) und die Formular-Vorlage `standard.json`. Erzeugt mit `formular/erzeugen.sh` aus den HTML-Dateien in `formular/quelle/` (Google Chrome headless, Python 3); nur nach Änderungen dort nötig. Der Briefbogen ist ein Bild: Ändert man in der Demo die Firmendaten (Bank, Adresse), bleibt er alt, bis man ihn in `quelle/` anpasst und neu erzeugt. |
| `demo-datum-verschieben.sql` | Schiebt beim Zurücksetzen alle Datumswerte um ganze Wochen |
| `bilder/`, `belege/` | Fotos fürs Bautagebuch (bereinigt, ohne Ortsdaten), die beiden erfundenen Lieferantenrechnungen zum Zuordnen |
| `rundgang-mobil-aufnehmen.mjs` | Nimmt den Handy-Rundgang für die README auf |
| `.laufzeit/` (gitignored) | Zertifikat für Mailpit, gespeicherter Ausgangsstand |

Alles entfernen (Datenbank, Uploads, Ausgangsstand in der Datenbank): `docker compose -p erp-demo -f docker-compose.yml -f scripts/demo/docker-compose.demo.yml down -v --remove-orphans`, danach `scripts/demo/.laufzeit/ausgangsstand` löschen.
