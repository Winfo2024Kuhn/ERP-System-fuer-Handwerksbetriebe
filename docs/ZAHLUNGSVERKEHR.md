# Zahlungsverkehr – Zahlungsverfolgung, Offene Posten, Mahnwesen

## Übersicht

Dieses Dokument beschreibt die Zahlungsverfolgung im Kalkulationsprogramm – von der Rechnungsbuchung über die Offene-Posten-Verwaltung und Skonto bis zum automatischen Mahnwesen.

**Kurz für die Praxis:**
- Menü: Finanzen & Controlling → Buchhaltung → **„Offene Posten“** (Seite „Offene Posten – Übersicht aller unbezahlten Rechnungen“).
- Reiter **„Ausgangsrechnungen“**: deine Rechnungen an Kunden. Ist das Geld da, setzt du das Häkchen **„Bezahlt“**.
- Reiter **„Eingangsrechnungen“**: Rechnungen deiner Lieferanten – genehmigen und als bezahlt markieren.
- Automatische Zahlungserinnerungen und Mahnungen schaltest du unter **Einstellungen → Nummern & Belege → Mahnungen** ein (nur Admins).

---

## 1. Zahlungsstatus von Ausgangsrechnungen

### 1.1 Wo der Status liegt

Der Zahlungsstatus einer Ausgangsrechnung steht **nicht** am Geschäftsdokument selbst, sondern am zugehörigen Offenen-Posten-Eintrag (`ProjektGeschaeftsdokument`):

| Feld | Typ | Beschreibung |
|---|---|---|
| `dokumentid` | `String` | Rechnungsnummer (z. B. `RE-2026/10/00042`) |
| `geschaeftsdokumentart` | `String` | „Rechnung“, „Teilrechnung“, „Abschlagsrechnung“, „Schlussrechnung“ (bei Mahnungen „Mahnung“) |
| `rechnungsdatum` | `LocalDate` | Rechnungsdatum |
| `faelligkeitsdatum` | `LocalDate` | Fälligkeitsdatum; bei Mahnungen das Ende der Frist auf dem Schreiben, leer bei einer Mahnung per Post, die weder gedruckt noch gemailt ist (V497) |
| `bruttoBetrag` | `BigDecimal` | Bruttobetrag |
| `bezahlt` | `boolean` | `true` = bezahlt oder anders erledigt (Storno, ganz gutgeschrieben) |
| `skontoProzent`, `skontoTage` | `BigDecimal`, `Integer` | Skonto der Rechnung, beim Buchen übernommen, leer = keines |
| `bezahltAm`, `gezahltBrutto` | `LocalDate`, `BigDecimal` | Tag und Betrag des Geldeingangs; leer bei Zahlungen vor V495 |
| `abzugArt`, `abzugBrutto`, `abzugNetto`, `abzugSteuer` | `KundenabzugArt`, `BigDecimal` | Fehlbetrag als Skonto oder Nachlass, brutto und aufgeteilt in Netto und Steuer (§ 17 UStG) |
| `emailVersandDatum` | `LocalDate` | Versanddatum der Rechnung |
| `systemGeneriert` | `boolean` | `true` = automatisch beim Buchen angelegt (nur diese werden automatisch gemahnt) |
| `mahnstufe` | `Mahnstufe` | Nur bei Mahnungen gesetzt |
| `referenzDokument` | FK | Bei Mahnungen: Verweis auf die Original-Rechnung |
| `perPost` | `boolean` | `true` = Mahnung an einen Kunden ohne E-Mail-Adresse, wird gedruckt und per Post verschickt |
| `gedrucktAm` | `LocalDate` | Tag des ersten Drucks einer Mahnung per Post, leer = noch nicht gedruckt |
| `fristLautBrief` | `LocalDate` | Spalte `frist_laut_brief` (V497): Fristende auf der gespeicherten PDF einer Mahnung per Post; wird beim Druck oder beim Mailen von Hand zum `faelligkeitsdatum`. Nur intern, nicht in der API |

### 1.2 Bezahlt markieren

Offene Posten → Reiter „Ausgangsrechnungen“ → Häkchen **„Bezahlt“** in der Zeile der Rechnung (`PUT /api/projekte/dokumente/{id}/bezahlt`). Eingetragen werden der Tag des Geldeingangs und der gezahlte Betrag. Fehlt etwas zum offenen Betrag, gilt:

- **Skonto:** Die Rechnung nennt Skonto, der Geldeingang liegt in der Frist und es fehlt höchstens der Skontobetrag (plus 1 Cent). Die Rechnung ist erledigt.
- **Nachlass:** Jeder andere Fehlbetrag, auch Skonto nach Fristende. Erledigt ist die Rechnung nur, wenn bestätigt wird, dass der Rest nicht mehr verlangt wird.

Auf einer bezahlten Rechnung ändert derselbe Aufruf Datum und Betrag, `bezahlt: false` leert alles und öffnet sie wieder. Jede Zahlung, Änderung und Rücknahme wird mit Bearbeiter protokolliert (siehe `GOBD_COMPLIANCE.md` 10.7). Rechnungen, die vor V495 bezahlt wurden, haben weder Datum noch Betrag („Datum unbekannt“); beides lässt sich nachtragen.

- **Kasse:** Eine Barzahlung trägt Belegdatum und Kassenbetrag ein. Für einen Rest gelten dieselben Regeln: Skonto nur in der Frist, sonst Nachlass nur mit Bestätigung (`restErlassen`), sonst `400` und nichts wird gebucht. Das Storno der Barzahlung öffnet die Rechnung wieder, außer sie ist storniert oder ganz gutgeschrieben. Die Zahlung merkt sich ihren Kassenbeleg (`kassenbeleg_id`): Wird der noch offene Beleg in Tag oder Betrag korrigiert, zieht sie mit; wird er verworfen, ist die Rechnung wieder offen. Entstünde beim Korrigieren oder Zurückholen ein neuer oder größerer Rest ohne Skonto, lehnt der Server ab (`400`). Wer in den Offenen Posten nur das Datum ändert, behält die Verbindung; ein anderer Betrag oder eine neu erfasste Zahlung löst sie. Dann bleibt die Rechnung beim Storno bezahlt, und Antwort und Verlauf des Belegs weisen darauf hin. Barzahlungen von vor V495 kennen ihren Beleg nicht und gehen beim Storno zurück.
- **Mahnung:** lässt sich nicht als bezahlt markieren, nur die Rechnung dazu (`400`).
- **Gutschrift nach der Zahlung:** Die Rechnung bleibt bezahlt, der Abzug wird mit dem neuen offenen Betrag neu gerechnet und protokolliert. Das Storno der Gutschrift rechnet ihn zurück. Entsteht oder wächst dadurch ein Nachlass, steht das im `hinweis` der Antwort.
- **Storno der Rechnung nach der Zahlung:** Die Zahlung bleibt stehen, zählt aber in keiner Auswertung mehr.

Die Zahlung schreibt nur `service/kundenzahlung/KundenzahlungService`; Felder und Meldungen: [skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md).

Danach prüft das System automatisch, ob das ganze Projekt bezahlt ist (siehe 3.3).

---

## 2. Keine Teilzahlungen

Für Ausgangsrechnungen gibt es nur **bezahlt** oder **nicht bezahlt**. Datum und Betrag der Zahlung werden festgehalten, mehrere Teilzahlungen auf eine Rechnung aber nicht: Wer weniger als den offenen Betrag bekommt, erlässt den Rest oder lässt die Rechnung offen.

Wer in Raten abrechnen möchte, schreibt stattdessen **Abschlagsrechnungen** (siehe `RECHNUNGSWESEN.md`) – jede hat ihren eigenen Offenen Posten.

---

## 3. Offene-Posten-Verwaltung

### 3.1 Ausgangsrechnungen (Offene Posten Ausgang)

Beim Buchen einer Rechnung, Teil-, Abschlags- oder Schlussrechnung (Drucken & Buchen, PDF-Export oder E-Mail-Versand) wird automatisch ein `ProjektGeschaeftsdokument`-Eintrag erstellt – sofern die Rechnung einem Projekt zugeordnet ist:

| Feld | Quelle |
|---|---|
| `dokumentid` | Dokumentnummer des `AusgangsGeschaeftsDokuments` |
| `geschaeftsdokumentart` | Gemappter Typ („Rechnung“, „Abschlagsrechnung“ etc.) |
| `rechnungsdatum` | Datum des Dokuments |
| `bruttoBetrag` | Bruttobetrag des Dokuments |
| `bezahlt` | Initial `false` |
| `faelligkeitsdatum` | `datum + zahlungszielTage` (fehlt das, Zahlungsziel des Kunden) |
| `skontoProzent`, `skontoTage` | Skonto des Dokuments, leer = keines |
| `systemGeneriert` | `true` |

Wird eine Rechnung **storniert**, wird ihr Offener Posten automatisch als bezahlt markiert und verschwindet aus der Liste. Das ist keine Zahlung: Datum, Betrag und Abzug bleiben leer.

**Ansicht „Ausgangsrechnungen“:**
- Kacheln: **Offene Summe**, **Rechnungen**, **Überfällig**, **Mit Mahnung**
- Spalten: Projekt, Kunde, Rechnungsnr., Datum, Versandt, Fällig, Tage („noch X Tage“, „Heute fällig“, „Überfällig seit X Tagen“), Betrag, Dokument, Status („Bezahlt“)
- Mahnungen stehen eingerückt unter der jeweiligen Rechnung; ohne E-Mail-Adresse des Kunden zum Drucken und Verschicken per Post (siehe 5.4)
- Knopf **„Neu laden“**

### 3.2 Rechnungen nacherfassen (derzeit ohne Oberfläche)

Den Knopf „Manuell erfassen“ in den Offenen Posten gibt es seit Oktober 2026 nicht mehr – gescannte Rechnungen kommen über **Finanzen & Controlling › Buchhaltung › Belege** ins Programm und stehen nach dem Prüfen in den Offenen Posten, wenn sie noch nicht bezahlt sind. Die Schnittstelle dafür besteht weiter (`/api/offene-posten/ausgang/analyze` und `/import`):

- Rechnungsnummer und Betrag (> 0) sind Pflicht; eine bereits vorhandene Rechnungsnummer wird abgelehnt.
- Nacherfasste Rechnungen werden **nicht** automatisch gemahnt (`systemGeneriert = false`).
- Nacherfasste Rechnungen zählen zur Rechnungssumme des Auftragspreises (Regeln in `ANGEBOTSWESEN.md`, Abschnitt 5.3): ohne Angebot/AB ist sie der Auftragspreis, nach der Endabrechnung ebenso, vorher gilt der höhere Betrag aus Angebot/AB und Rechnungen.

### 3.3 Projekt automatisch „bezahlt“ und „beendet“

Ein Projekt gilt erst als bezahlt (und wird automatisch beendet), wenn
1. die nicht stornierten Rechnungen den Auftragspreis inkl. Nachträgen abdecken (nach einer Schlussrechnung ist der Auftragspreis die Rechnungssumme, siehe `ANGEBOTSWESEN.md` 5.3),
2. keine Rechnung mehr ein ungebuchter Entwurf ist,
3. kein Offener Posten des Projekts mehr unbezahlt ist und
4. die bezahlten Rechnungen den Auftragspreis erreichen (Toleranz 1 Cent). Es zählt der volle Rechnungsbetrag, auch wenn der Kunde Skonto gezogen oder einen Nachlass bekommen hat.

Hat jemand den Haken „Beendet“ am Projekt von Hand gesetzt oder entfernt, fasst die Automatik ihn nicht mehr an.

### 3.4 Eingangsrechnungen (Offene Posten Eingang)

Lieferantenrechnungen (`LieferantGeschaeftsdokument`) verwalten den Zahlungsstatus direkt:

| Feld | Beschreibung |
|---|---|
| `bezahlt` | `true` wenn bezahlt |
| `bezahltAm` | Datum der Zahlung |
| `tatsaechlichGezahlt` | Gezahlter Betrag (nach Skonto-Abzug) |
| `mitSkonto` | `true` wenn Skonto genutzt wurde |
| `bereitsGezahlt` | Nur Hinweis: automatisch als bezahlt erkannt (KI, ZUGFeRD, Lieferant mit „Zahlung im Voraus“). Dabei wird immer auch `bezahlt` gesetzt (`bezahltAm` = Rechnungsdatum, falls leer). Haken „Bezahlt“ von Hand raus setzt beide zurück. Ob eine Rechnung in den Offenen Posten steht, entscheidet nur `bezahlt`. Altbestand (Migration V456): Rechnungen, die vorher nur automatisch als „bereits gezahlt“ erkannt waren, haben jetzt den Haken; ihr „Bezahlt am“ ist das Rechnungsdatum (so auch im Steuerberater-Export). Eine Neu-Analyse oder ein erneuter Vorauskasse-Lauf ändert den Zahlstatus eines bestehenden Dokuments nicht |
| `zahlungsart` | Z. B. Vorauskasse, SEPA-Lastschrift, Kreditkarte, PayPal, Überweisung |
| `genehmigt` | Freigabe durch eine berechtigte Abteilung |

**Bankverbindung von der Rechnung:** Nennt eine eingelesene Rechnung eine IBAN (ZUGFeRD, XRechnung, KI – per E-Mail, von Hand hochgeladen oder gescannt), landet sie unbestätigt beim Lieferanten, und die Rechnung verweist darauf. Bei neuen Belegen läuft das direkt nach dem Speichern: Scheitert es, bleibt der Beleg vollständig, nur ohne Bankverbindung. Ein schon gesetzter Verweis wird nicht überschrieben. Bekommt ein gescannter Beleg einen anderen Lieferanten oder wird aus der Gutschrift eine Rechnung, wird erneut abgeglichen. Vor dem Überweisen bestätigt jemand mit dem Recht „Rechnungen genehmigen“ das Konto.

**Ansicht „Eingangsrechnungen“:** Spalten Lieferant, Rechnungsnr., Datum, Fällig, Skonto („noch X Tage“, „abgelaufen“, „✓ genutzt“), Netto, Brutto, Dokument, Genehmigt, Status. Mit **„Bezahlte anzeigen“** werden auch bezahlte Rechnungen eingeblendet.

### 3.5 API-Endpoints

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/projekte/offene-posten` | Offene Posten Ausgang (inkl. Mahnungen) |
| `PUT` | `/api/projekte/dokumente/{id}/bezahlt` | Zahlung einer Ausgangsrechnung mit Datum und Betrag erfassen, ändern oder zurücknehmen |
| `POST` | `/api/offene-posten/ausgang/analyze` | Hochgeladene Ausgangsrechnung per KI auslesen (Vorschau; derzeit ohne Oberfläche) |
| `POST` | `/api/offene-posten/ausgang/import` | Ausgangsrechnung nacherfassen (derzeit ohne Oberfläche) |
| `GET` | `/api/offene-posten/eingang` | Offene Eingangsrechnungen (gefiltert nach Abteilungsrechten) |
| `GET` | `/api/offene-posten/eingang/alle` | Alle Eingangsrechnungen, auch bezahlte (gefiltert nach Abteilungsrechten) |

**„Bitte prüfen“ (`fehlendeAngaben`):** Jede Eingangsrechnungs-Zeile der beiden GET-Endpunkte trägt `fehlendeAngaben` (Liste, nie `null`; leer = alles da). Mögliche Einträge in dieser Reihenfolge: „Rechnungsnummer fehlt“, „Rechnungsdatum fehlt“, „Betrag fehlt“ (leer oder 0), „Zahlungsziel fehlt“, „Zahlungsziel liegt nicht nach dem Rechnungsdatum“ (nur wenn es davor liegt; am Rechnungsdatum, „sofort netto“, ist es in Ordnung), „Automatisch gelesene Werte unsicher“ (`manuellePruefungErforderlich`). Bezahlte Rechnungen (`bezahlt` oder `bereitsGezahlt`) haben nie Einträge, bei Gutschriften entfallen die beiden Zahlungsziel-Punkte. Gerechnet wird nur in `service/offeneposten/EingangsrechnungPruefhinweise` (rein). Die Liste ist nicht gespeichert: Sie verschwindet von selbst, sobald die Werte stimmen. Speichert jemand die Geschäftsdaten von Hand (`PUT /api/lieferant-dokumente/{id}` über `LieferantGeschaeftsdatenUebernahme`, `PUT /api/bestellungen-uebersicht/geschaeftsdaten/{dokId}`), wird `manuellePruefungErforderlich` auf `false` gesetzt (`LieferantGeschaeftsdokument.alsVonHandGeprueftMarkieren()`).

| `PUT` | `/api/offene-posten/eingang/{id}/bezahlt` | Eingangsrechnung bezahlt/unbezahlt (mit Skonto-Berechnung) |
| `PATCH` | `/api/offene-posten/eingang/{id}/genehmigen` | Eingangsrechnung genehmigen (nur mit Recht „Rechnungen genehmigen“) |

Alle vier Eingangs-Endpunkte liefern je Rechnung zusätzlich das E-Rechnungs-Kennzeichen, gleich benannt wie auf der Belegkarte beim Lieferanten (`LieferantDokumentDto.Response`) und in der Rechnungsübersicht: `originalXmlUrl` (Download der Original-XML, `null` ohne E-Rechnung; gebaut nur über `ERechnungLinks`) und `lesefassung` (`true`, wenn das angezeigte PDF aus der XML erzeugt wurde). Die Felder stehen am Beleg selbst und kosten keine weitere Abfrage.

---

## 4. Abteilungs-Berechtigungen

### 4.1 Sichtbarkeit

Die Rechte werden unter Einstellungen → **Abteilungen & Rechte** pro Abteilung vergeben:

| Recht | Wirkung |
|---|---|
| **Rechnungen genehmigen** | Sieht alle Eingangsrechnungen, kann sie genehmigen und überweisen (Sammelüberweisung; in die Datei kommen nur genehmigte) |
| **Genehmigte Rechnungen sehen** | Sieht nur genehmigte Eingangsrechnungen, kann sie überweisen (Sammelüberweisung) und als bezahlt markieren |
| keines von beiden | Sieht keine Eingangsrechnungen |

Zusätzlich gilt, welche Lieferanten-Dokumenttypen die Abteilung überhaupt sehen darf. Typische Aufteilung: Büro genehmigt, Buchhaltung sieht nur Genehmigtes und überweist es.

### 4.2 Genehmigungsprozess

```
Eingangsrechnung eingegangen
   │
   └─[Häkchen "Genehmigt" durch berechtigte Abteilung]──► genehmigt = true
                              → sichtbar für "Genehmigte Rechnungen sehen"
                              → nur noch als PDF-Vorschau zu öffnen, nicht mehr bearbeitbar
```

---

## 5. Mahnwesen

### 5.1 Mahnstufen (`Mahnstufe`-Enum)

| Stufe | Enum-Wert | Beschreibung | Nummer der Mahnung |
|---|---|---|---|
| Stufe 1 | `ZAHLUNGSERINNERUNG` | Zahlungserinnerung (freundlicher Hinweis) | Rechnungsnummer + `-Z` |
| Stufe 2 | `ERSTE_MAHNUNG` | 1. Mahnung | Rechnungsnummer + `-M1` |
| Stufe 3 | `ZWEITE_MAHNUNG` | 2. Mahnung | Rechnungsnummer + `-M2` |

### 5.2 Automatisches Mahnverfahren einrichten

**Einstellungen → Nummern & Belege → Mahnungen** (nur Admins). Je Schreiben gibt es genau eine Zahl: die Frist, die darauf steht. Ist sie abgelaufen, folgt die nächste Stufe.

| Feld (`/api/firma/mahnverfahren`) | Bedeutung | Vorgabe |
|---|---|---|
| `aktiv` | Automatisch mahnen ein/aus | aus |
| `tageBisZahlungserinnerung` | Tage nach Fälligkeit der Rechnung bis zur Zahlungserinnerung | 7 |
| `fristZahlungserinnerung` | Frist auf der Zahlungserinnerung, danach folgt die 1. Mahnung | 7 |
| `fristErsteMahnung` | Frist auf der 1. Mahnung, danach folgt die 2. Mahnung | 7 |
| `fristZweiteMahnung` | Frist auf der 2. Mahnung | 7 |

Erlaubt sind je 1 bis 365 ganze Tage. Eine Änderung gilt für neue Schreiben und noch nicht gedruckte Briefe; das Datum auf einem schon verschickten Schreiben bleibt. Eine verlängerte Frist schiebt die nächste Stufe auch bei schon verschickten Schreiben hinaus, eine verkürzte zieht sie nicht vor.

Gespeichert wird weiter in den alten Spalten von `firmeninformation`, deren Namen aus der Zeit mit getrenntem Abstand und Zahlungsziel stammen: `tage_bis_erste_mahnung` = Frist auf der Zahlungserinnerung, `tage_bis_zweite_mahnung` = Frist auf der 1. Mahnung, `mahnverfahren_neues_zahlungsziel_tage` = Frist auf der 2. Mahnung. Zugeordnet wird nur in `Firmeninformation.mahnfristTage(Mahnstufe)`.

**Nach dem Update einmal prüfen:** Die gespeicherten Zahlen bleiben, bedeuten aber etwas anderes. Der bisherige Abstand bis zur nächsten Stufe ist jetzt die Frist auf der Zahlungserinnerung und der 1. Mahnung. Das alte Zahlungsziel für Mahnungen gilt nur noch für die 2. Mahnung.

Für den Versand per E-Mail braucht jede Stufe eine aktive E-Mail-Vorlage (Kommunikation → E-Mail → E-Mail Vorlagen). Eine Mahnung per Post braucht keine.

### 5.3 Ablauf (`AutoMahnVersandService`)

Täglich um **9:00 Uhr** prüft das System alle offenen Rechnungen:

```
Rechnung offen, systemGeneriert, mit Fälligkeitsdatum und Projekt
   │
   ├─[X Tage nach Fälligkeit]────────────► ZAHLUNGSERINNERUNG
   │                                         (referenzDokument → Original-Rechnung)
   │
   ├─[Frist auf der Erinnerung abgelaufen]─► ERSTE_MAHNUNG
   │
   └─[Frist auf der 1. Mahnung abgelaufen]─► ZWEITE_MAHNUNG
```

Pro Stufe passiert:
1. Mahn-PDF erzeugen – **ohne Leistungspositionen**, nur mit Verweis auf die offene Rechnung und der Frist dieser Stufe (heute + eingestellte Tage)
2. Mahnung als `ProjektGeschaeftsdokument` (`geschaeftsdokumentart = "Mahnung"`, `mahnstufe`, `referenzDokument`) speichern
3. Hat der Kunde eine E-Mail-Adresse: Mail an die erste Adresse senden, `emailVersandDatum` setzen und die Mail im Projekt archivieren
4. Hat er keine: nichts verschicken. Die Mahnung liegt mit `perPost = true` zum Drucken unter der Rechnung (5.4)

Regeln:
- Es wird immer nur die nächste fehlende Stufe verschickt – auch bei lange überfälligen Rechnungen folgen die Stufen nie im Tagesabstand aufeinander.
- Die nächste Stufe kommt frühestens am Tag **nach** Ablauf der Frist (Frist bis 8.1. → ab 9.1.). Es zählt das spätere von Versand- bzw. Druckdatum + eingestellter Frist und dem Datum, das auf dem Schreiben steht. So überholt keine Mahnung die Frist, die dem Kunden genannt wurde, auch wenn sie inzwischen kürzer eingestellt ist.
- Gemahnt werden nur Rechnungen, die mit dem Programm geschrieben wurden; nacherfasste Rechnungen nicht.
- Rechnung, Teil-, Abschlags- und Schlussrechnung sind mahnfähig.
- Ein Lauf kann nicht doppelt laufen; ein Admin kann ihn sofort starten mit `POST /api/mahnwesen/lauf` (Antwort nennt getrennt, wie viele Mahnungen per E-Mail verschickt wurden, zum Drucken bereitliegen und fehlgeschlagen sind).
- Rechnungen ohne Kunden am Projekt werden übersprungen.

### 5.4 Mahnung ohne E-Mail-Adresse: drucken und per Post

- **Eskalation:** Solange eine Mahnung per Post weder gedruckt noch gemailt ist (`gedrucktAm` und `emailVersandDatum` leer), folgt keine höhere Stufe und sie hat kein Fälligkeitsdatum: Die Frist läuft erst, wenn der Brief hinausgeht. Liegen mehrere Mahnungen derselben Stufe vor, gilt die späteste Frist; ein Brief, der weder gedruckt noch gemailt ist, hält immer an.
- **Druck vorbereiten** (`POST /api/mahnwesen/mahnungen/{id}/druck-vorbereiten`): Solange der Brief nicht gedruckt ist, wird die PDF bei jedem Aufruf neu erzeugt, auch mehrmals am selben Tag – mit heutigem Datum, neuer Zahlungsfrist, aktueller Anschrift und dem aktuell offenen Betrag. Die Nummer bleibt. Die neue PDF hat eine neue Adresse (`url`), die alte Datei wird erst nach dem Speichern gelöscht. Ist die Rechnung bezahlt oder nach Gutschriften nichts mehr offen, kommt `400`. Ein schon gedruckter Brief bleibt unverändert. Die Frist steht auf der PDF, `faelligkeitsdatum` bleibt leer, solange der Brief weder gedruckt noch gemailt ist.
- **Gedruckt** (`POST /api/mahnwesen/mahnungen/{id}/gedruckt`): setzt das Druckdatum auf heute und das Fälligkeitsdatum auf die Frist, die auf dem Brief steht (`fristLautBrief`, gesetzt beim Anlegen und bei jedem „Druck vorbereiten“). Eine inzwischen geänderte Einstellung ändert daran nichts; nur wenn der Wert fehlt, gilt Briefdatum + eingestellte Tage der Stufe. Ein zweiter Druck ändert weder Datum noch PDF.
- **Brief von Hand per E-Mail verschickt, bevor er gedruckt ist:** Das Fälligkeitsdatum wird ebenfalls auf `fristLautBrief` gesetzt. Das Druckdatum bleibt leer, die nächste Stufe folgt trotzdem. Wann, richtet sich nach dem späteren Datum aus 5.3 (Versand + eingestellte Frist oder Datum auf dem Schreiben).
- **E-Mail-Adresse später eingetragen:** Die nächste Stufe geht per E-Mail. Ein schon abgelegter Brief bleibt ein Brief und muss gedruckt oder von Hand gemailt werden, sonst folgt keine Stufe.
- Drucken darf jeder im Büro, der Finanzen & Controlling sehen darf (wie beim Bezahlt-Haken).

### 5.5 Anzeige

- **Offene Posten**: Mahnungen eingerückt unter der Rechnung, Kachel „Mit Mahnung“, Kennzeichnung der letzten Mahnstufe
- **Projekt → Geschäftsdokumente**: Mahnungen als virtuelle Einträge (`ZAHLUNGSERINNERUNG`, `ERSTE_MAHNUNG`, `ZWEITE_MAHNUNG`) unter der Rechnung

### 5.6 Dokumenttypen für Mahnungen

Im `Dokumenttyp`-Enum (u. a. für Textbausteine) sind Mahnungen als eigene Typen abgebildet:

| Dokumenttyp | Beschreibung |
|---|---|
| `ZAHLUNGSERINNERUNG` | Zahlungserinnerung |
| `ERSTE_MAHNUNG` | 1. Mahnung |
| `ZWEITE_MAHNUNG` | 2. Mahnung |

---

## 6. Skonto-Verwaltung

Ein Skonto sind immer Prozent und Tage ab Rechnungsdatum, der letzte Tag zählt mit. Frist und Betrag rechnet für Kunden- und Lieferantenrechnungen nur `domain/Skonto`.

**Kundenrechnungen (V495):** Ein Admin stellt in den Einstellungen ein, ob es Skonto gar nicht (`AUS`, so wird ausgeliefert), für alle Kunden gleich (`FUER_ALLE`) oder je Kunde (`JE_KUNDE`) gibt. Nur bei `JE_KUNDE` lässt es sich am Kunden ändern. Ein neues Angebot oder eine Rechnung ohne Vorgänger bekommt das Skonto von selbst; danach läuft es über die Auftragsbestätigung bis in die Rechnung mit. Auf dem einzelnen Dokument lässt es sich bis zum Buchen ändern, bei `AUS` nur abschalten, und schlechter als zugesagt nur mit Bestätigung. PDF und E-Rechnung nennen es, der offene Posten zeigt Frist und Betrag. Mahnungen verlangen immer den vollen offenen Betrag. Vertrag: [skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md).

### 6.1 Felder auf Lieferantenrechnungen

| Feld | Typ | Beschreibung |
|---|---|---|
| `skontoTage` | `Integer` | Tage für Skonto-Abzug ab Rechnungsdatum (z. B. 10 Tage) |
| `skontoProzent` | `BigDecimal` | Skonto-Prozentsatz (z. B. 2.00 für 2 %) |
| `nettoTage` | `Integer` | Zahlungsziel in Tagen (z. B. 30 Tage) |
| `mitSkonto` | `Boolean` | `true` wenn Skonto bei Zahlung genutzt wurde |
| `tatsaechlichGezahlt` | `BigDecimal` | Tatsächlich gezahlter Betrag nach Skonto |

Skonto-Angaben und Netto-Tage kommen aus der E-Rechnung (XRechnung oder ZUGFeRD, über `service/erechnung/ERechnungZahlungsbedingungen`, auch aus Freitext wie „8 Tage 2 % Skonto, 30 Tage netto“) oder aus der KI-Analyse.

### 6.2 Berechnung

Beim Setzen von „bezahlt“ prüft das System, ob **heute** noch innerhalb der Skontofrist liegt (`Rechnungsdatum + skontoTage`):

```
Innerhalb der Frist:
  Skonto-Betrag = Bruttobetrag × (skontoProzent / 100)
  tatsaechlichGezahlt = Bruttobetrag − Skonto-Betrag, mitSkonto = true
Sonst (oder ohne Skonto-Angaben):
  tatsaechlichGezahlt = Bruttobetrag, mitSkonto = false
```

Wird „bezahlt“ wieder entfernt, werden Zahldatum, gezahlter Betrag und Skonto-Kennzeichen zurückgesetzt.

### 6.3 Beispiel

```
Lieferantenrechnung: 5.000 € brutto
  Skontobedingungen: 2% bei Zahlung innerhalb 10 Tagen

  Als bezahlt markiert innerhalb der Skontofrist:
    tatsaechlichGezahlt = 4.900 €
    mitSkonto = true
```

---

## 7. Zahlungsbedingungen

### 7.1 Felder

| Feld | Typ | Wo | Beschreibung |
|---|---|---|---|
| `zahlungsziel` | `Integer` | `Kunde` | Standard-Zahlungsziel des Kunden in Tagen (Vorgabe 8), im Kundenformular „Zahlungsziel (Tage)“ |
| `zahlungszielTage` | `Integer` | `AusgangsGeschaeftsDokument` | Zahlungsziel der Rechnung in Tagen; ohne Angabe wird das des Kunden übernommen |
| `faelligkeitsdatum` | `LocalDate` | `ProjektGeschaeftsdokument` | Fälligkeit des Offenen Postens |
| `zahlungsziel` | `LocalDate` | `LieferantGeschaeftsdokument` | Fälligkeitsdatum der Lieferantenrechnung |
| `skontoProzent` / `skontoTage` | | `Firmeninformation`, `Kunde`, `AusgangsGeschaeftsDokument`, `ProjektGeschaeftsdokument` | Skonto auf Kundenrechnungen (siehe 6) |
| `skontoTage` / `skontoProzent` / `nettoTage` | | `LieferantGeschaeftsdokument` | Skonto- und Netto-Konditionen |

### 7.2 Fälligkeitsberechnung

```
faelligkeitsdatum = rechnungsdatum + zahlungszielTage
```

Beim endgültigen Drucken, PDF-Export oder E-Mail-Versand wird das Rechnungsdatum auf den heutigen Tag gesetzt – das Zahlungsziel läuft also ab dem tatsächlichen Versandtag.

---

## 8. API-Referenz

### 8.1 Offene Posten

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/projekte/offene-posten` | Offene Posten Ausgang |
| `PUT` | `/api/projekte/dokumente/{id}/bezahlt` | Ausgang bezahlt (Datum, Betrag) oder wieder offen |
| `POST` | `/api/offene-posten/ausgang/analyze` | Nacherfassung: Datei per KI auslesen (derzeit ohne Oberfläche) |
| `POST` | `/api/offene-posten/ausgang/import` | Nacherfassung: speichern (derzeit ohne Oberfläche) |
| `GET` | `/api/offene-posten/eingang` | Offene Eingangsrechnungen (abteilungsbasiert) |
| `GET` | `/api/offene-posten/eingang/alle` | Alle Eingangsrechnungen (abteilungsbasiert) |
| `PUT` | `/api/offene-posten/eingang/{id}/bezahlt` | Eingang bezahlt/unbezahlt |
| `PATCH` | `/api/offene-posten/eingang/{id}/genehmigen` | Eingang genehmigen |

### 8.2 Mahnwesen

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/api/mahnwesen/lauf` | Mahnlauf sofort starten (nur Admins) |
| `POST` | `/api/mahnwesen/mahnungen/{id}/druck-vorbereiten` | Mahnung per Post neu erzeugen (solange ungedruckt), liefert die PDF-Adresse |
| `POST` | `/api/mahnwesen/mahnungen/{id}/gedruckt` | Druckdatum merken, Zahlungsfrist beginnt |
| `GET`, `PUT` | `/api/firma/mahnverfahren` | Automatisch mahnen und Fristen lesen, speichern (nur Admins) |

---

## 9. Entitäten-Übersicht

| Entity | Zweck |
|---|---|
| `AusgangsGeschaeftsDokument` | Ausgangsdokumente (Angebot, AB, Rechnungen) mit Zahlungsziel |
| `ProjektGeschaeftsdokument` | Offener Posten mit Zahlung (Datum, Betrag, Abzug), Skonto und Mahnstufen-Tracking |
| `KundenzahlungProtokoll` | Zahlungsprotokoll für Rechnungen, die nicht im Programm geschrieben wurden |
| `Mahnstufe` (Enum) | Mahnstufen: Zahlungserinnerung, 1. Mahnung, 2. Mahnung |
| `Dokumenttyp` (Enum) | Dokumenttypen inkl. Mahnungsdokumente |
| `LieferantGeschaeftsdokument` | Eingangsrechnungen mit Skonto-/Zahlungsverwaltung |
| `Firmeninformation` | Einstellungen des automatischen Mahnverfahrens und Skonto-Vorgabe |
| `Zahlungsart` | Stammdaten der Zahlungsarten für Belege/Kasse (Bar, EC-Karte, Überweisung …) |

| Service | Verantwortung |
|---|---|
| `AusgangsGeschaeftsDokumentService` | Offene Posten beim Buchen anlegen, bei Storno als bezahlt markieren |
| `ProjektpreisService` | Auftragspreis und Projekt-Bezahlt-Status aus Dokumenten und Offenen Posten |
| `DateiSpeicherService` | Offene Posten lesen |
| `service/kundenzahlung/KundenzahlungService` | Einziger Schreibweg für Kundenzahlungen (Büro und Kasse) |
| `service/kundenzahlung/Gutschriftverrechnung` | Offenen Betrag und Abzug nach Gutschrift oder deren Storno neu rechnen |
| `service/skonto/SkontoVorgaben` | Welches Skonto für Kunde und Dokument gilt und wer es ändern darf |
| `service/skonto/SkontoZusage` | Was dem Kunden im Vorgang schon zugesagt ist |
| `service/skonto/SkontoTexte` | Skontosatz und Platzhalter für PDF, Mail und Freigabe |
| `AutoMahnVersandService` | Tägliches automatisches Mahnverfahren: Lauf und E-Mail-Versand |
| `service/mahnwesen/Mahnfolge` | Welche Mahnstufe wann folgt |
| `service/mahnwesen/MahnEinstellungService` | Automatisch mahnen und Fristen lesen, speichern |
| `service/mahnwesen/MahnungPdfBau` | Mahn-PDF für Lauf und Druck |
| `service/mahnwesen/MahnungDruckService` | Mahnung per Post drucken, Frist ab dem Druck setzen |
