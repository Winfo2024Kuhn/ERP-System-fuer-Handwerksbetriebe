# Demo zum Vorführen

Ein erfundener Metallbaubetrieb („Mustermann Metallbau GmbH“) auf dem eigenen Rechner. Lieber wenige Projekte und Anfragen, dafür überall Leben drin: Was man in der Vorführung aufklickt, hat Geschäftsdokumente, Tagebuch-Einträge, Dateien und E-Mails. Mails gehen wirklich raus, landen aber nur im Fake-Postfach Mailpit. Ein Doppelklick setzt alles auf Anfang.

Nur für den eigenen Rechner: Die Demo hat ein öffentlich bekanntes Passwort, feste Handy-Anmelde-Codes und einen festen Schlüssel. Deshalb lauschen ERP (8080) und Mailpit (8025) nur auf diesem Rechner (`127.0.0.1`), die Datenbank gar nicht nach außen.

## Ausprobieren und vorführen: das fertige Paket

Für Interessenten und für die eigene Vorführung, ohne Git, Build und Konsole. Voraussetzung ist nur Docker Desktop.

1. [`ERP-Demo.zip`](https://github.com/Winfo2024Kuhn/ERP-System-fuer-Handwerksbetriebe/releases/download/demo/ERP-Demo.zip) vom Release [„demo“](https://github.com/Winfo2024Kuhn/ERP-System-fuer-Handwerksbetriebe/releases/tag/demo) herunterladen und entpacken.
2. **Demo starten** doppelklicken (`.cmd` unter Windows, `.command` unter macOS). Beim ersten Mal lädt Docker die fertigen Images, danach öffnet sich der Browser.
3. Anmelden mit Benutzer **demo**, Passwort **demo123**. Das Konto ist Admin und mit dem Mitarbeiter **Max Mustermann** verknüpft (Abteilung „Büro“, darf Rechnungen sehen und freigeben, Bautagebuch unter eigenem Namen). Der Firmenstandard für E-Mail-Signaturen ist eingerichtet: Max Mustermann und die zweite Benutzerin **Erika Musterfrau** (ohne Zugang) haben daraus ihre Signatur, automatische Mails tragen eine eigene (`demo-signaturen.sql`).

**Demo zuruecksetzen** löscht alle Eingaben und lädt die Beispieldaten frisch (etwa ein bis zwei Minuten). Weil die Demo-Daten am Ladetag hängen („Anfrage von vor 3 Tagen“, Zeitkonten bis gestern gebucht), sieht die Demo danach wieder tagesaktuell aus. **Demo beenden** hält sie an, die Eingaben bleiben. Die Anleitung für Laien, die auch im ZIP liegt, steht in [`paket/ANLEITUNG.md`](paket/ANLEITUNG.md).

So funktioniert das Paket ([`paket/docker-compose.yml`](paket/docker-compose.yml)): Die App kommt als fertiges Image aus der GitHub Container Registry (`…/erp-system-fuer-handwerksbetriebe:demo`), die Demo-Daten aus einem kleinen eigenen Image (`…/erp-system-fuer-handwerksbetriebe-demo:stable`, gebaut aus diesem Ordner, [`Dockerfile`](Dockerfile)). Beide Tags setzt die CI immer zusammen, und erst nachdem genau dieses Paar zur Probe gelaufen ist; `:demo` ist dasselbe App-Image wie `:stable`, hinkt aber hinterher, wenn der Demo-Teil der CI einmal scheitert. So landen nie alte Demo-Daten auf einem neueren Datenbank-Schema. Dieses Image erzeugt vor dem Start das Zertifikat für Mailpit und den Truststore der App (`einrichten.sh zertifikat`) und lädt nach dem ersten Start der App die Demo-Daten, erzeugt die PDFs und legt Fotos, Belege, Logo und Briefbogen in die Upload-Ablage (`einrichten.sh daten`, nur in eine leere Datenbank). Danach startet die App einmal neu: Dabei verkettet sie die Rechnungen der Demo in der GoBD-Hash-Kette (Prüfung unter Rechnungen: „intakt“) und verschlüsselt die Handy-Codes, die die Mitarbeiterverwaltung samt QR-Code anzeigt. Die GitHub Action `docker-image.yml` baut beide Images aus demselben Stand von `main`, startet das Paket zur Probe genau wie per Doppelklick und erneuert erst dann `ERP-Demo.zip` am Release. Bricht das Laden der Demo-Daten ab (Fenster geschlossen, Fehler), setzt der nächste Start dort fort: Die SQL-Teile laufen in einer Transaktion, und als fertig gilt die Demo erst, wenn auch PDFs und Dateien liegen (`demo.fertig` in `system_setting`).

**Einmalig von Hand:** Neue Pakete in der GitHub Container Registry sind zunächst privat. Nach dem ersten Lauf des Workflows auf GitHub unter Packages → `erp-system-fuer-handwerksbetriebe-demo` → Package settings die Sichtbarkeit auf **Public** stellen, dann den gescheiterten Job „Demo-Paket bauen, testen, veroeffentlichen“ neu starten. Der Schritt „Demo-Images ohne Anmeldung abrufbar?“ verhindert bis dahin, dass ein ZIP erscheint, mit dem niemand etwas laden kann.

## Mit dem eigenen Code: `demo-starten.sh`

Wer an den Demo-Daten oder am ERP arbeitet und die Demo mit dem eigenen Stand sehen will:

```bash
scripts/demo/demo-starten.sh
```

Baut App und Demo-Image aus diesem Checkout (`erp-demo-app:lokal`, `erp-demo-daten:lokal`) und startet dann dasselbe Paket. Zurücksetzen und Beenden mit denselben Images:

```bash
ERP_IMAGE=erp-demo-app:lokal ERP_DEMO_IMAGE=erp-demo-daten:lokal "scripts/demo/paket/Demo zuruecksetzen.command"
```

Die Demo läuft als Compose-Projekt `erp-demo` mit eigenen Volumes und trifft nie eine Datenbank aus der `docker-compose.yml` im Projektordner. Läuft schon eine andere Demo auf Port 8080 oder 8025, bricht der Start mit einer Meldung ab. Mehrere Demos nebeneinander (z. B. in zwei Worktrees): `COMPOSE_PROJECT_NAME` setzen und die Ports über eine zusätzliche Compose-Datei in `COMPOSE_FILE` umlegen, darin mit `ports: !override` (sonst kommen die neuen Ports zu den alten hinzu) und immer mit `127.0.0.1:` davor, z. B. `- "127.0.0.1:18080:8080"`. Ohne `127.0.0.1` stünde die Demo mit ihren öffentlich bekannten Zugängen im ganzen Netz.

**Gut zu wissen:**

- Zugangsdaten, die man in der Demo einträgt (Postfächer, Shop-Zugänge), werden nur mit dem öffentlich bekannten Demo-Schlüssel verschlüsselt. Keine echten Passwörter eintragen.
- Die PDFs der Demo-Dokumente (Angebote, Rechnungen, Werkpläne, Lieferantenrechnungen) sind schlichte einseitige Beispielbelege aus `demo-pdfs.sql`, nicht das Briefpapier der App. Ein im Dokumenteditor neu erzeugtes PDF sieht wie gewohnt aus.
- Die Images gibt es nur für `linux/amd64`. Auf Macs mit Apple-Chip läuft die Demo über die Emulation von Docker Desktop, der erste Start dauert dort etwas länger.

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
| Lieferanten (5) | Stahlhandel Beispiel KG, Verzinkerei Probe, Schrauben Muster GmbH, Glas Exempel GmbH, Werkzeug & Gase Muster GmbH. Jeder mit Rechnungen (PDF), die ersten vier mit Ansprechpartner, Notiz und E-Mail; die Verzinkerei mit einer erledigten Reklamation, der Stahlhandel mit dreien aus dem Wareneingang. |
| Wareneingang (12 Lieferungen) | Zwei von heute sind noch nicht kontrolliert, eine hat eine offene Reklamation, die übrigen sind geklärt, Teillieferungen oder in Ordnung. Dazu passende Auftragsbestätigungen und Rechnungen mit Positionen, drei Beispielfotos zu Mängeln und der Verlauf. Alle Abteilungen dürfen am Handy kontrollieren. |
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
| Stundensatz | Vorlagen & Stammdaten → **Stundensätze** → Stundensatz ausrechnen | Ohne Hinweise auf fehlende Daten: Löhne aus den Lohnabrechnungen, laufende Kosten aus den festen Kosten und den drei Fixkosten-Kostenstellen, verkaufbare Stunden aus den Zeitkonten (interne Zeit aus den Buchungen). Unternehmerlohn des Chefs 5.500 €/Monat, Gewinn 15 %, Wagnis 2 %. Laufende Kosten etwa 98.800 €, Ergebnis etwa 51,70 € Selbstkosten und 60,50 € Verkaufspreis, also rund 11 € über den heutigen 49,53 €: „Übernehmen“ zeigt, wie man die Sätze anhebt. |
| Bestellvorgang | Einkauf → **Bestellungen** | Angebot → Auftragsbestätigung → Lieferschein → Rechnung verknüpft: zwei offene Angebote, zwei Bestellungen mit Liefertermin, drei Lieferungen ohne Rechnung, die Lindenhof-Rechnungen mit ganzer Kette, Neubau Hafen erledigt. |
| Ware am Handy kontrollieren | Handy-App (Max Mustermann) → **Ware angekommen** | Zwei Lieferungen von heute. **SB-LS-77930** (Stahlhandel): alles wie bestellt. **SM-LS-795** (Schrauben): 150 von 200 Schrauben, der Rest kommt noch. Wer einen Mangel mit Foto meldet, sieht ihn gleich danach am PC. |
| Mangel klären | Einkauf → Bestellungen → Reiter **Wareneingang** → **SB-LS-77901** | 8 von 10 Rohren sind da, mit Foto und Bemerkung. Unter **Offene Posten** ist die Rechnung SB-24630 deshalb zurückgestellt. „Mangel klären“ → „Nachgeliefert“ → „Speichern“: Die Rechnung ist wieder frei. |
| Weitere Fälle im Wareneingang | derselbe Reiter | **SB-LS-77866**: verbogener Flachstahl mit zwei Fotos, mit Gutschrift geklärt. **SM-LS-772**: 60 von 100 Ankern, die Rechnung SM-772 über 100 ist zurückgestellt, weil Ware fehlt. **SB-LS-77820** und **SB-LS-77852**: zwei Teillieferungen, zusammen vollständig, Rechnung SB-24540 frei. **SB-LS-77840**: nachträglich berichtigt, alter und neuer Wert mit Grund im Verlauf. |
| Nachweis für den Prüfer (EN 1090) | Projekt **Neubau Wohnanlage Hafen, Haus B** → Reiter **Wareneingang** | Sechs Lieferungen des Projekts mit Werkstoff, Charge, Belegen, Fotos und Verlauf, ohne Papier. |
| Termine | **Terminkalender** am PC und Kalender der Handy-App (als Max Mustermann) | Zwölf Termine in dieser und den nächsten zwei Wochen: Baubesprechungen Neubau Hafen, Aufmaß und Besprechungen zu den Anfragen, Lieferung der Verzinkerei, Abnahme und Montage Lindenhof, Montage Vordach, Tor setzen am Bauhof, Gespräch mit Familie Muster, ein Firmentermin für alle. |
| Handy-Zeiterfassung | iOS-Simulator, Adresse oben (Max Mustermann) | Einstempeln, Projekt wählen, Bautagebuch am Projekt ansehen, Termine im Kalender. Die Buchung erscheint am PC im Zeitkalender. Das Stundenkonto zeigt man besser mit Jonas Beispiel. |

## Dateien

| Datei | Zweck |
| --- | --- |
| `paket/` | Das fertige Paket zum Herunterladen (`ERP-Demo.zip`): `docker-compose.yml`, „Demo starten/zuruecksetzen/beenden“ als `.cmd` (Windows) und `.command` (macOS), `ANLEITUNG.md` |
| `Dockerfile`, `.dockerignore` | Demo-Image: SQL, Fotos, Belege, Logo und Briefbogen, dazu psql und openssl |
| `einrichten.sh` | Läuft im Demo-Image: `zertifikat` (Mailpit-Zertifikat und Truststore der App), `daten` (Demo-Daten laden, PDFs erzeugen, Dateien in die Upload-Ablage) |
| `demo-starten.sh` | Baut App und Demo-Image aus diesem Checkout und startet das Paket damit |
| `demo-bausteine.sql` | Hilfsfunktionen für die übrigen Teile: Nummern wie die App, Dokument mit Positionen (Rechnungen gebucht, mit Offenem Posten und Audit-Zeilen), E-Mail |
| `demo-daten.sql` | Teil 1: Firma, Mitarbeiter, Stundensätze (aktuelles Jahr 49,53 €, Vorjahre 43 €), fünf Leistungsordner mit je ein bis zwei Leistungen, Lieferanten, Kostenstellen, Kunden, Zeitkonten, feste Kosten; Sperre gegen nicht leere Datenbanken |
| `demo-signaturen.sql` | E-Mail-Signaturen: Firmenstandard, zweite Benutzerin Erika Musterfrau ohne Zugang, Durchwahlen und Handynummern der beiden, Signatur für automatische Mails. Die Signaturen der Benutzer erzeugt das ERP beim Neustart nach dem Laden |
| `demo-abwesenheit.sql` | Eigenes Postfach für Max Mustermann (ohne Zugang, versendet über das Standard-Konto), sein Urlaub mit geplanter Abwesenheit, ein weiterer genehmigter Urlaub ohne Abwesenheit (Vorschlag in der Glocke) und ein Firmenurlaub für alle Postfächer; Tage relativ zu heute |
| `demo-betrieb.sql` | Echte Stammdaten des Betriebs (öffentlich gewollt): 43 Textbausteine samt Standard-Vor-/Nachtexten, weitere Arbeitsgänge mit Sätzen, Stundensatz-Kalkulation, Arbeitszeitarten. Ohne die Textbausteine mit Unterschriften. Leistungen bewusst nicht, damit die Demo nur Ordner mit Zeit-Vorhersage zeigt. Aus der Live-Datenbank erzeugt (nur lesend). |
| `demo-abgeschlossen.sql` | 30 abgeschlossene Projekte in fünf Ordnern mit Dokumentkette (Kategorie-Analyse, Umsatz) |
| `demo-jahr.sql` | Volles Geschäftsjahr ab 1. Januar des Vorjahres: je Monat zwei Regie-Aufträge (Wohnbau Exempel, Gemeinde Musterdorf) mit Rechnung über alle Stunden und Material mit 20 % Aufschlag, Materialeinkauf, ein internes Projekt, Zeiten jedes Arbeitstags, Urlaub und Krankheit |
| `demo-laufend.sql` | Laufende Projekte mit Dokumentkette, Material, Tagebuch, Dateien, E-Mails |
| `demo-anfragen.sql` | Drei Anfragen mit Angebot, Notizen, Datei, E-Mails |
| `demo-einkauf.sql` | Lieferantenrechnungen (zwei offen zum Zuordnen), verknüpfte Bestellvorgänge (Angebot, AB mit Liefertermin, Lieferschein), Ansprechpartner, Notizen, Lieferanten-Mails |
| `demo-wareneingang.sql` | Schaltet die Wareneingangskontrolle ein und legt die Fälle für die Vorführung an (Tabelle im Kopf der Datei): Belege mit Positionen, Kontrollen, Reklamationen, Fotos, Verlauf. `DemoWareneingangPostgresTest` lädt die ganze Demo und prüft jeden Fall |
| `demo-kostenstellen.sql` | Bezahlte Rechnungen auf die vier Kostenstellen und die Aufteilung der Schrauben-Rechnungen zwischen Auftrag und Lager |
| `demo-termine.sql` | Termine im Kalender (PC und Handy-App) |
| `demo-pdfs.sql` | Erzeugt die PDFs zu den Demo-Dokumenten (beim Laden) |
| `demo-zeiten-auffuellen.sql` | Bucht die Arbeitstage seit Beginn der laufenden Projekte bis gestern (jeder Block aufs laufende Projekt mit dem meisten Budget, sonst aufs interne Projekt) und legt fehlende Lohnabrechnungen bis zum Vormonat an (beim Laden) |
| `formular/` | Firmenlogo (`logo.png`), Briefbogen (`briefbogen-*.png`) und die Formular-Vorlage `standard.json`. Erzeugt mit `formular/erzeugen.sh` aus den HTML-Dateien in `formular/quelle/` (Google Chrome headless, Python 3); nur nach Änderungen dort nötig. Der Briefbogen ist ein Bild: Ändert man in der Demo die Firmendaten (Bank, Adresse), bleibt er alt, bis man ihn in `quelle/` anpasst und neu erzeugt. |
| `bilder/`, `belege/` | Fotos fürs Bautagebuch (bereinigt, ohne Ortsdaten), drei mit KI erzeugte Beispielfotos für den Wareneingang (`wareneingang-*.jpg`), die beiden erfundenen Lieferantenrechnungen zum Zuordnen |
| `rundgang-mobil-aufnehmen.mjs` | Nimmt den Handy-Rundgang für die README auf |

Alles entfernen (Datenbank, Uploads, Zertifikat): im Ordner `scripts/demo/paket` `docker compose --profile laden down -v --remove-orphans`.
