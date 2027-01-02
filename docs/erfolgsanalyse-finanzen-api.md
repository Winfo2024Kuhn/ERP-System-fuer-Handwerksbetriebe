# Finanzen & Controlling, feste Kosten und Erfolgsanalyse – API

Stand: 08.12.2026 (Migration V462). Ergänzt `docs/stundensatz-rechner-api.md` (BWA, Stundensatz) und
`docs/API_REFERENZ.md`.

## Warum

Die Erfolgsanalyse rechnet „Bleibt übrig“ = gestellte Ausgangsrechnungen netto − bezahlte Eingangsrechnungen
− Kassenbons & Barausgaben − Löhne − feste Kosten (Umsatz seit Issue #503 netto aus allen gestellten Rechnungen, siehe unten). Bis V462 fehlten die Kosten, die ohne Eingangsrechnung vom Konto gehen (Miete, Versicherungen,
Kfz-Steuer, Grundsteuer, Bankgebühren …) – der Betrag lag deutlich über dem „Ergebnis vor Steuern“ der BWA. Diese Kosten trägt
der Inhaber jetzt einmal als **feste Kosten** ein. „Gewinn“ heißt es bewusst nicht: Die Zahl ist vor Steuern und ersetzt die BWA nicht. BWA-Kosten werden **nie pauschal addiert**: Strom, Tanken,
Telefon, Software kommen meist schon als Eingangsrechnung ins Programm (Doppelzählung).

## Recht „Finanzen & Controlling“

- Spalte `abteilung.darf_finanzen_sehen` (V462; Startwert einmalig `TRUE` für alle Abteilungen mit
  `darf_rechnungen_sehen`). Gepflegt über `AbteilungBerechtigungDto.darfFinanzenSehen`.
- Regel (`FinanzenSichtbarkeitService.darfFinanzenSehen`): Admin → ja; PC-Benutzer eines aktiven
  Geschäftsführers → ja; PC-Benutzer, dessen Mitarbeiter (aktiv, Mensch) in mindestens einer Abteilung mit
  dem Recht ist → ja; Handy-App, anonym, sonst → nein.
- `GET /api/finanzen/sichtbarkeit` → `200 {"darfFinanzenSehen": boolean}` für jeden Angemeldeten.
- Serverschutz `FinanzenZugriffInterceptor`: ohne Recht
  `403 {"message":"Sie haben keinen Zugriff auf Finanzen & Controlling. Fragen Sie Ihren Administrator."}`.

| Gesperrt (nur Finanzen-Seiten) | Ausnahme (bleibt frei) |
|---|---|
| `/api/feste-kosten/**` | |
| `/api/offene-posten/**` | |
| `/api/projekte/offene-posten/**`, `/api/projekte/dokumente/*/bezahlt` | |
| `/api/projekte/umsatz/**` (Erfolgsanalyse) | |
| `/api/rechnungsuebersicht/**` | |
| `/api/buchhaltung/**` (Kasse, Belege, Sachkonten, Steuerberater-Paket) | `/api/buchhaltung/mobile/**` (Handy), `/api/buchhaltung/belege/*/datei` (Link aus der Bestellübersicht), `/api/buchhaltung/me/permissions`, `/api/buchhaltung/mwst-rechner` |
| `/api/miete/**` | |
| `/api/firma/kostenstellen/**`, `/api/kostenstellen-auswertung/**`, `/api/bestellungen-uebersicht/kostenstellen/auswertung` | `/api/bestellungen-uebersicht/kostenstellen` (Kostenstellen-Auswahl in anderen Seiten) |

Offen bleiben alles, was auch Projekt-Editor, Dokumente, Glocke, Handy-App oder Stundensatz-Rechner nutzen.
`/api/bwa/**` und `/api/verrechnungslohn/**` sind ohnehin nur für Admins. Wächter:
`FinanzenSperreAbdeckungTest` (jeder Endpunkt der Finanzen-Controller ist gesperrt oder ausdrücklich frei).

## Recht „Löhne & Lohnabrechnungen“

Spalte `abteilung.darf_lohn_sehen` (V462, Startwert `FALSE`). `LohnZugriff.darfLohnSehen` gilt damit auch für
PC-Benutzer, deren Mitarbeiter (aktiv, Mensch) in einer Abteilung mit dem Recht ist. Es öffnet nur das Ansehen:

- `GET /api/lohnabrechnungen/**` (Liste, PDF, Fassungen)
  und `GET /api/lohnabrechnungen/berechtigung` (`true`),
- die Lohnfelder in `GET /api/mitarbeiter`, `/api/mitarbeiter/seite`, `/api/mitarbeiter/{id}`,
- `GET /api/mitarbeiter/*/stundenlohn-historie`,
- die Lohnkosten und fehlenden Lohnabrechnungen in `GET /api/projekte/umsatz/statistiken`.

Nicht geöffnet (nur Admins, sonst 403): alles, was Mitarbeiter, Löhne oder Lohnabrechnungen ändert, also die
schreibenden `/api/mitarbeiter/**` und `/api/lohnabrechnungen/**` samt Sammel-PDF, KI-Vorschlag und „Kein Lohn“
(auch damit sich niemand über Geschäftsführer-Haken oder Abteilungen selbst Rechte gibt), schreibende
`/api/lohn-stammdaten/**` (Krankenkassen, SV-Sätze, Gewerke,
Minijob-Grenzen; lesen dürfen alle Angemeldeten), BG-Beitragsbescheide unter `/api/firma/**`; Anmelde-Codes (nur Admin und der
Mitarbeiter selbst). Die Handy-App (Profil `/api/zeiterfassung/mein/profil`) bekommt nie Lohnfelder.

## Feste Kosten

Tabelle `feste_kosten`: `bezeichnung` (≤ 120), `betrag` (> 0, je Zahlung), `rhythmus` (`MONATLICH`,
`VIERTELJAEHRLICH`, `JAEHRLICH`), `kostengruppe` (`BwaKostengruppe`), `ab_monat`, `bis_monat` (je der 1.,
`bis_monat` leer = läuft weiter), `bwa_kontonummer` (Herkunft aus einem Vorschlag), `version`.

**Monatsbetrag** (gleichmäßig verteilt, 2 Stellen, `FesteKostenVerteilung`): monatlich = Betrag,
vierteljährlich = Betrag ÷ 3, jährlich = Betrag ÷ 12 – in jedem Monat von `ab_monat` bis `bis_monat`.
Es zählt nicht, in welchem Monat tatsächlich abgebucht wird.

| Methode | Pfad | Antwort |
|---|---|---|
| `GET` | `/api/feste-kosten?seite=0&groesse=50` | `Seite<FesteKostenDto>`; Standard 50, max 100; laufende (ohne Ende oder Ende ≥ aktueller Monat) zuerst, dann nach Bezeichnung |
| `GET` | `/api/feste-kosten/summe` | `{"jeMonatAktuell": number}` |
| `POST` | `/api/feste-kosten` | `201 FesteKostenDto` |
| `PUT` | `/api/feste-kosten/{id}` | `200 FesteKostenDto`; 404 unbekannt; 409 Versionskonflikt; 400 ohne `version` („Bitte laden Sie die Seite neu und versuchen Sie es noch einmal.“) |
| `DELETE` | `/api/feste-kosten/{id}` | `204`; 404 unbekannt |
| `GET` | `/api/feste-kosten/vorschlaege` | siehe unten |

`FesteKostenEingabe`: `bezeichnung, betrag, rhythmus, kostengruppe, abMonat ("YYYY-MM"), bisMonat
("YYYY-MM" | null), bwaKontonummer (≤ 20 Ziffern), version`. Text wird getrimmt, HTML-Tags entfernt.
400-Meldungen (`{message}`): „Bitte geben Sie an, wofür die Kosten sind.“, „Die Bezeichnung darf höchstens 120
Zeichen lang sein.“, „Der Betrag muss größer als 0 sein.“, „Der Betrag darf höchstens 9.999.999,99 € sein.“,
„Bitte wählen Sie, wie oft die Kosten anfallen.“, „Bitte wählen Sie eine Kostengruppe.“, „Bitte gib an, ab welchem
Monat die Kosten anfallen.“, „Bitte geben Sie das Ende als Monat an.“, „Das Ende darf nicht vor dem Beginn liegen.“,
„Die Kontonummer darf höchstens 20 Ziffern haben.“ IDs ≤ 0 → 400.

`FesteKostenDto`: `id, bezeichnung, betrag, rhythmus, kostengruppe, kostengruppeName, abMonat, bisMonat,
bwaKontonummer, betragJeMonat, version`.

**Vorschläge** (`FesteKostenVorschlaege`, speichert nichts): aus der neuesten Summen- und Saldenliste mit
Zeilen des aktuellen Jahres, sonst des Vorjahres (höchster Monat, Jahreswerte = 12). Nur Konten mit Betrag
seit Jahresbeginn > 0, ohne 89xx-Konten (Gutschrift/Privatanteil), ohne Konten, die schon als
`bwa_kontonummer` übernommen sind; sortiert nach Kontonummer. Antwort
`{"quelle": {"jahr", "bisMonat"} | null, "vorschlaege": [{kontonummer, bezeichnung, kostengruppe,
betragBisher, monate, betragJeMonat, meistMitRechnung}]}`. Lesbare Namen und `meistMitRechnung`
(SKR03 4240, 4250, 4530, 4540, 4600, 4805, 4806, 4920, 4925, 4930, 4985) liefert `BwaKontoNamen`.
Aus der BWA kommen nur Konten mit Kostengruppe (siehe Stundensatz-Doku, Regel 3).

## Erfolgsanalyse (`GET /api/projekte/umsatz/statistiken`)

### Umsatz (Issue #503, Stand 12.12.2026)

Alle Umsatzzahlen sind **netto** und kommen aus den **gestellten Rechnungen** – genau der Menge der
Rechnungsübersicht (`service/rechnung/GestellteRechnungen`): Ausgangsdokumente vom Typ Rechnung, Teil-,
Abschlags-, Schlussrechnung, Gutschrift oder Storno, die gebucht, versendet oder storniert sind, **egal ob
bezahlt**. Gezählt wird `ausgangs_geschaeftsdokument.betrag_netto` mit dem gespeicherten Vorzeichen nach
Rechnungsdatum: Gutschriften und Stornos einer Rechnung stehen negativ und mindern den Umsatz ihres Monats,
eine stornierte Rechnung und ihr Storno heben sich auf. Die Schlussrechnung speichert nur den Rest nach Abzug
der übrigen Rechnungen (`AusgangsGeschaeftsDokumentService.berechneSchlussrechnungsNetto`), Abschläge zählen
also nicht doppelt. Die alte Tabelle `projekt_geschaeftsdokument` (dort stehen manche Rechnungen mit und ohne
„RE-“ doppelt) wird für den Umsatz nicht mehr gelesen. Rechnungen, die nur unter Offene Posten nacherfasst oder als fremdes PDF hochgeladen wurden (ohne Dokument im Programm), zählen nicht zum Umsatz.

**Alte Doppel in Offene Posten:** Die vorhandenen Einträge mit und ohne Kürzel („RE-2025/03/00012“ und
„2025/03/00012“) bleiben stehen – es wird nichts gelöscht. Migration `V464__rechnungsdoppel_bezahlt_angleichen`
gibt dem Doppel ohne Kürzel einmalig den Bezahlt-Haken seines bezahlten Zwillings im selben Projekt, damit die
Rechnung nicht mehr unter „Kommt noch rein“ und im Mahnlauf auftaucht. Neue Doppel verhindert
`util.Rechnungsnummern` (im mitgelieferten Format Vergleich mit und ohne Kürzel, bei eigenem Muster nur die gleiche Nummer) beim Nacherfassen, beim Buchen und beim ZUGFeRD-Upload.

Gerechnet wird in `service/erfolgsanalyse/` (früher `DateiSpeicherService.holeUmsatzStatistiken`):

| Klasse | Aufgabe |
| --- | --- |
| `ErfolgsanalyseStatistik` | Einstieg, lesende Transaktion, Monatsfilter |
| `ErfolgsanalyseRechnungen` → `UmsatzRechnung` | gestellte Rechnungen eines Jahres laden (Datum, netto, Projekt, Kunde) |
| `ErfolgsanalyseMonate` | `monatsUmsaetze[]` (`diesesJahr`/`letztesJahr` netto, Einkauf, Kassenbons & Barausgaben, Kundenabzüge, Löhne) |
| `ErfolgsanalyseBelegausgaben` → `BelegausgabenRepository` | `belegausgaben`/`belegausgabenVorjahr`: eine Summen-Abfrage je Jahr, wählt netto oder brutto |
| `KundenabzugRepository` | `kundenabzuege`/`kundenabzuegeVorjahr`: eine Summen-Abfrage je Jahr, legt als einzige Stelle fest, welche Abzüge zählen |
| `TopKundenRechnung` | `topKunden[]`: `umsatzNetto` = Nettosumme je Kunde (Kunde des Dokuments, sonst des Projekts), sortiert danach, höchstens 10; Rechnungen laufender Projekte zählen nicht, Rechnungen ohne Projekt schon. `ergebnisNachkalkulation` = Summe der Projektergebnisse aus `ProjektNachkalkulationService` (siehe unten), zwei Nachkommastellen |
| `OrtHeatmapRechnung` | `ortHeatmap[].umsatz` netto je Ort des Projektkunden, nur Rechnungen mit Projekt |
| `KategorieAnzahlRechnung` | `kategorien[]`: Projekte der Rechnungen je Oberkategorie |
| `KonversionRechnung` | `konversion` (unverändert) |

Mit `monat`: Monatswerte Januar bis zu diesem Monat, Kategorien, Orte und Top-Kunden nur dieser Monat.

### Kassenbons & Barausgaben

`monatsUmsaetze[].belegausgaben` / `belegausgabenVorjahr` (Zahl mit 2 Stellen, nie `null`, 0 ohne Belege) zählen
Ausgaben, die es nur als Beleg gibt. Beispiel: Tankbon 95,20 € brutto, 80,00 € netto, geprüft, März → 80,00 im März.
Was zählt, steht nur in `repository/BelegausgabenRepository`. Es muss alles zutreffen:

1. Geprüft (`VALIDIERT`), Belegdatum im Jahr. Es zählt der Monat des Belegdatums, auch bei Belegen, die über
   mehrere Jahre verteilt sind. Ausdrücklich „noch nicht bezahlt“ (`beleg.bezahlt = false`) zählt nicht, wie beim
   „Einkauf“. Ohne Angabe (alle Belege vor V492) gilt der Beleg als bezahlt, Bares und Kassenbons immer.
2. Ausgabe der Firma (`BelegRepository.KOSTENRELEVANT`): nicht storniert und kein Storno, keine Umbuchung, keine
   Bareinnahme, keine Privateinlage oder Privatentnahme.
3. Kein Lohnkonto (4120, 4130, 4140, 4150), egal wie bezahlt wurde: Das gehört zu „Löhne“. Dort zählen nur
   Lohnabrechnungen, ein bar gezahlter Lohn ohne Abrechnung fehlt deshalb in beiden Posten.
4. Kein Konto oder eines vom Typ `AUFWAND`.
5. Keine Lieferantenrechnung oder Gutschrift im Programm, weder am Beleg noch als gleiches Papier (gleicher Lieferant,
   gleiche Nummer, gleicher Betrag). Das gilt auch, solange die Rechnung offen ist: Sie zählt unter „Einkauf“,
   sobald sie bezahlt ist. Dokumente vom Typ `SONSTIG` oder `BELEG` schließen nicht aus, denn „Einkauf“ zählt sie nicht.
6. Angebot, Auftragsbestätigung und Werkstoffzeugnis zählen nie, ein Lieferschein nur bar bezahlt (`KASSE_AUSGABE`).

Betrag: wie `Beleg.getBuchungsbetragNetto()`, beim gemischten Bon also nur der Firmenanteil und ohne Nettobetrag der
Bruttobetrag. Kleinunternehmer: brutto, für alle Jahre nach der heutigen Einstellung. Gutschriften ziehen ab.

### Skonto und Nachlässe der Kunden

`monatsUmsaetze[].kundenabzuege` / `kundenabzuegeVorjahr` (Zahl, nie `null`, 0 ohne Abzug): was Kunden weniger gezahlt
haben, netto, im Monat des Geldeingangs (§ 17 UStG). Beispiel: Rechnung 1.190 € vom Januar, am 03.02. mit 2 % Skonto
bezahlt → 20,00 im Februar. Der Umsatz bleibt unverändert, „Bleibt übrig“ zieht den Abzug extra ab. Es zählen nur
bezahlte, nicht stornierte Rechnungen; alte Zahlungen ohne Datum haben keinen Abzug. Ohne Umsatzsteuer
(Kleinunternehmer, § 13b) ist der Abzug netto gleich brutto.

### Projektergebnis: eine Rechnung für alle Seiten

`service/nachkalkulation/` rechnet das Ergebnis eines Projekts für Projektseite
(`GET /api/projekte/{projektID}/nachkalkulation`), Top-Kunden (`topKunden[].ergebnisNachkalkulation`) und
Kundenakte (`statistik.gesamtErgebnis`, Summe über alle Projekte des Kunden):

`ergebnis = netto − arbeitskosten − material − kundenabzuege`

- **netto:** Auftragspreis des Projekts netto (`Nettopreise`).
- **arbeitskosten:** Stunden × Stundensatz des Arbeitsgangs. Buchungen ohne Stunden (laufen noch) oder ohne
  Satz zählen nicht.
- **material:** von Hand erfasste Materialkosten + Artikel **aus dem eigenen Lager** + zugeordnete
  Lieferantendokumente. Bestellte Artikel zählen nicht, sie kommen über die Lieferantenrechnung.
- **Lieferantendokumente:** Netto × Prozent, je Dokument auf den Cent gerundet; ohne Netto oder bei Aufteilung
  nach Betrag der gespeicherte Betrag. Dieselbe Regel (`Lieferantenanteile.betrag`) gilt für die Liste
  `GET /api/projekte/{projektID}/eingangsrechnungen`. Alle Dokumenttypen zählen; steht ein Dokument zweimal am
  selben Projekt, zählt wie in der Liste die letzte Zuordnung.
- **kundenabzuege:** Skonto und Nachlässe auf den Rechnungen des Projekts, netto, dieselbe Auswahl wie oben.
- Gerundet wird erst am Ende auf zwei Stellen, nichts wird gespeichert.
- Die Top-Kunden rechnen nur mit abgeschlossenen Projekten, die Kundenakte mit allen.

### Nur mit Finanzen-Recht

`ErfolgsanalyseAbfrage` ergänzt die Zahlen aus `ErfolgsanalyseStatistik`, nur mit Finanzen-Recht (sonst `null`):

- `monatsUmsaetze[].festeKosten` / `festeKostenVorjahr`: Summe der Monatsbeträge im Monat (Jahr bzw. Vorjahr).
- `offeneKundenrechnungen {anzahl, summeBrutto}`: alle derzeit nicht bezahlten Kundenrechnungen, unabhängig
  vom Jahr; ohne Mahnungen und Stornos, Betrag abzüglich `gutgeschrieben` (nie unter 0). Eine
  Aggregat-Abfrage (`ProjektDokumentRepository.offeneKundenrechnungen`).
- `bwaAbgleich {jahr, bisMonat, ergebnisVorSteuern} | null`: neueste BWA-Auswertung des Jahres mit gelesenem
  Ergebnis (höchster Monat, Jahreswerte = 12).

„Bleibt übrig“ rechnet das Frontend: netto − Einkauf − Kassenbons & Barausgaben − Löhne − feste Kosten. Nichts wird gespeichert.

## BWA-Ergebnis

`bwa_upload.ergebnis_vor_steuern_kumuliert` (V462). Beim Lesen einer Auswertung (`BwaLeseService`) sucht
`BwaErgebnisLeser` die Zeile „Ergebnis vor Steuern“ (Rückfall „Vorläufiges Ergebnis“) und nimmt den Wert seit
Jahresbeginn – nur wenn die Zahlen in sich stimmen (Monat − Vorjahresmonat = Veränderung, Prozentspalten
dürfen fehlen, Minus vorn oder hinten), sonst `null`. Beispiel Vorjahresvergleich November:
`Ergebnis vor Steuern 19.991,30 8.480,63 11.510,67 135,73 91.463,19 92.533,90 -1.070,71 -1,16` → 91.463,19.
Bereits hochgeladene Auswertungen liest `BwaAltbestandNachlesen` nach dem Start einmal nach (V462 setzt dafür
`analyse_datum` zurück), nur lokal, nie per KI.
