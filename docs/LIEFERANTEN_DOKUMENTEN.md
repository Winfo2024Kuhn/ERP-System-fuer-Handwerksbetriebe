# Lieferanten-Dokumente – Eingangsrechnungen, Erkennung, Genehmigung

> **Stand:** Oktober 2026

## Übersicht

Dieses Dokument beschreibt, wie Unterlagen von Lieferanten ins Programm kommen – vom E-Mail-Anhang oder Upload über das automatische Auslesen (ZUGFeRD, XRechnung, KI) bis zur Genehmigung, Bezahlung und Verteilung der Kosten auf Projekte.

### Wo finde ich was?

| Ort im Programm | Was man dort tut |
|---|---|
| **Vorlagen & Stammdaten › Kontakte › Lieferanten** → Lieferant öffnen → Reiter **„Dokumente“** | Alle Dokumente eines Lieferanten ansehen, suchen („Intelligente Suche“), bearbeiten, Knopf **„Dokument hochladen“** |
| **Projektmanagement › Einkauf › Bestellungen** | Dokumente als Kette (Angebot → AB → Lieferschein → Rechnung), Rechnung Projekten zuordnen – siehe [BESTELLWESEN.md](BESTELLWESEN.md) |
| **Finanzen & Controlling › Buchhaltung › Offene Posten** → Reiter **„Eingangsrechnungen“** | Rechnungen genehmigen (Spalte „Genehmigt“) und als bezahlt abhaken |
| **Projektmanagement › Dokumente** → Reiter „Eingang“ und **Finanzen & Controlling › Buchhaltung › Rechnungen** | Übersichten über alle Dokumente bzw. Rechnungen |
| **Vorlagen & Stammdaten › Administration › Einstellungen** → Reiter **„Abteilungen & Rechte“** (nur Admin) | Je Abteilung festlegen, welche Dokumentarten sie sehen und scannen darf und wer Rechnungen genehmigt |

### So geht's (Kurzfassung)

1. **Dokumente kommen meist von selbst:** Schickt ein Lieferant eine E-Mail mit PDF- oder XML-Anhang, legt das Programm daraus ein Dokument beim Lieferanten an und liest es aus. Voraussetzung: Die E-Mail ist dem Lieferanten zugeordnet (siehe [email-system-refactoring.md](email-system-refactoring.md)).
2. **Papier oder Datei von Hand:** Lieferant öffnen → Reiter „Dokumente“ → **„Dokument hochladen“** → Datei wählen → Angaben neben der Datei prüfen und speichern. Dasselbe Fenster öffnet sich bei **Bestellungen** („Rechnung hochladen“) und **Belege** („Beleg hochladen“). E-Rechnungen werden automatisch gelesen; bei anderen Dokumenten liest die KI (wenn eingerichtet) oder man trägt die Angaben selbst ein.
3. **Prüfen:** Steht bei einem Dokument **„Manuelle Prüfung erforderlich“**, fehlen Angaben – Dokument öffnen und ergänzen.
4. **Genehmigen und bezahlen:** Unter Offene Posten › Eingangsrechnungen setzt jemand mit dem Recht „Rechnungen genehmigen“ den Haken bei „Genehmigt“. Ist die Rechnung bezahlt, Haken bei „Bezahlt“ setzen.
5. **Kosten zuordnen:** Unter Einkauf › Bestellungen › „Rechnung zuordnen“ mit „Projekten zuordnen“ auf Projekte oder Kostenstellen verteilen.

---

## 1. Datei-Handling

### 1.1 Kernprinzip: Keine Datei-Duplikation

Lieferanten-Dokumente können aus drei Quellen stammen:

| Quelle | Handling |
|---|---|
| **E-Mail-Anhang** | Das Dokument zeigt auf die bereits gespeicherte Anhangsdatei (`gespeicherterDateiname` = Dateiname des `EmailAttachment`). Die Datei wird **nicht** kopiert. Der Anhang verweist umgekehrt über `EmailAttachment.lieferantDokument` auf das Dokument. |
| **Upload am PC** | Datei wird unter `uploads/lieferanten/{lieferantId}/{UUID}_{Originalname}` gespeichert. |
| **Beleg-Scan** | Alles, was am Handy über „Dokumente scannen“ oder am PC unter „Belege“ hereinkommt, ist zuerst ein `Beleg`. Mit Lieferant bekommt er ein Lieferanten-Dokument (Rechnung und Gutschrift erst nach dem Prüfen, ein Kassenbon nie), das über `LieferantDokument.beleg` auf ihn verweist. Die Datei bleibt am Beleg (`gespeicherterDateiname` = `belege/<Datei>`), Liste und Download finden sie dort. Siehe Abschnitt 3.6 und [DOKUMENTE_SCANNEN.md](DOKUMENTE_SCANNEN.md). |

### 1.1a E-Rechnung: Original-XML und Lesefassung

Eine XML-E-Rechnung (XRechnung, CII oder UBL) ist immer das maßgebliche Original. Sie wird nie verändert und nie automatisch gelöscht – nur zusammen mit dem Beleg, wenn ein Admin ihn löscht (Rechnungen und Gutschriften lassen sich nicht löschen).

| Fall | Anzeige-Datei (`gespeicherterDateiname`) | `originalXmlDateiname` | `lesefassung` |
|---|---|---|---|
| Nur XML (Mail oder Upload) | Lesefassung: aus der XML erzeugtes PDF unter `uploads/lieferanten/{lieferantId}/` | Dateiname der XML | `true` |
| XML + PDF in einer Mail | PDF des Lieferanten | Dateiname der XML | `false` |
| Umwandlung gescheitert | die XML selbst | Dateiname der XML | `false` |
| Kein XML | Datei wie bisher | `null` | `false` |

- Jede Seite der Lesefassung trägt in der Fußzeile den Vermerk „Lesefassung, erzeugt aus der E-Rechnung. Maßgeblich ist die XML-Datei.“ und „Seite x von y“. Sie ist zum Drucken und Abheften gedacht (A4, Heftrand links).
- **XML + PDF = ein Beleg.** Welche PDF zur XML gehört, entscheidet `AnhangPaarung`: Rechnungsnummer im PDF-Dateinamen, sonst Rechnungsnummer im Text der ersten drei PDF-Seiten (nur wenn genau eine PDF passt), sonst genau eine PDF und eine XML in der Mail.
- **PDF kommt später** (weitere Mail oder Upload im Import-Fenster) zu einem Beleg desselben Lieferanten mit derselben Dokumentnummer und `lesefassung = true`: Das PDF wird die Anzeige-Datei, `lesefassung` wird `false`, die erzeugte Lesefassungs-Datei wird gelöscht. XML und Geschäftsdaten bleiben.
- **XML kommt später** (weitere Mail oder Upload im Import-Fenster) zu einem Beleg desselben Lieferanten mit derselben Dokumentnummer, der noch keine Original-XML hat: Die XML wird am vorhandenen Beleg als Original vermerkt (`originalXmlDateiname`) und ist herunterladbar. Das angezeigte PDF bleibt, `lesefassung` bleibt `false`, die Geschäftsdaten werden **nicht** überschrieben (sie können schon bearbeitet sein), es entsteht kein zweiter Beleg. Im Import-Fenster gilt das nur am PC und nur, wenn die XML wirklich die E-Rechnung mit dieser Nummer ist; ein Mobil-Scan bekommt bei vorhandener Nummer derselben Art immer 409. Hat der Beleg schon eine XML, bleibt es ein Doppel.
- **Doppelte Belege zusammenführen:** Welcher Beleg bleibt und was er übernimmt, entscheidet für beide Wege nur `service/lieferantduplikat/DoppelZusammenfuehrung` (Regeln in [ADMIN_ENDPUNKTE.md](ADMIN_ENDPUNKTE.md), Abschnitt 4). Ist genau ein Beleg von Hand gepflegt, bleibt dieser; sind es mehrere, bleibt die Gruppe unangetastet. Verknüpfungen, von Hand gelöste Paare, Mail-Anhänge und eine Wareneingangskontrolle vom Handy gehen über; sind mehrere Lieferscheine der Gruppe kontrolliert, bleibt sie ebenfalls stehen. Für die Dateien ruft sie direkt vor dem Löschen `ERechnungBelegDateien` auf: bei gleicher Nummer (`DELETE /api/lieferant-dokumente/duplicates`, `NummernDoppelBereinigung`) `uebernimmVomDoppel`, im Aufräumlauf `LieferantDokumentDuplikatService` `uebernimmVonInhaltsgleichem`, weil er gleiche Datei oder gleichen Inhalt schon nachgewiesen hat. Nur der Aufräumlauf übernimmt auch den Mail-Anhang als Anzeige (`attachment`), wenn der bleibende Beleg keinen hat. Bei gleicher Nummer sind es verschiedene Dateien, und der fremde Anhang würde die eigene Datei verdrängen.
  - Nur bei `uebernimmVomDoppel`: Haben die Belege verschiedene Arten **und** verschiedene Dateien, sind es zwei Papiere. Dann geht nichts über und keine Datei wird gelöscht.
  - Zeigt der bleibende Beleg eine rohe XML ohne Vermerk, wird sie zuerst als seine Original-XML vermerkt. Hat er danach noch keine Original-XML, übernimmt er die des Doppels; hat er eine, bleibt seine.
  - Zeigen beide dieselbe Datei, bleibt sie liegen; `lesefassung` gilt, wenn es bei einem der beiden gesetzt war.
  - Zeigt der bleibende Beleg nur eine Lesefassung oder die rohe XML und das Doppel derselben Art ein PDF des Lieferanten, wird dieses PDF seine Anzeige-Datei und `lesefassung` wird `false`; XML und Geschäftsdaten bleiben. Das gilt nur, wenn `LieferantDokumentDateiService` das PDF danach am bleibenden Beleg findet. Liegt es in einem alten Ordner `<emailId>/`, übernimmt der Beleg dafür den Mail-Anhang (`attachment`) des Doppels. Ist das PDF nicht auffindbar oder hängt der bleibende Beleg schon an einem anderen Mail-Anhang, bleibt seine Anzeige-Datei. Eine ersetzte Lesefassung wird nach dem Commit gelöscht, wenn kein anderer Beleg des Lieferanten sie zeigt; eine ersetzte rohe XML ist das Original und bleibt immer.
  - Zeigen sie verschiedene Dateien und das Doppel eine Lesefassung: Der bleibende Beleg übernimmt sie nur, wenn er noch die rohe XML zeigt und die Original-XML beider Belege Byte für Byte gleich ist – sonst zeigte er etwas anderes als sein Original. Andernfalls wird sie nach dem Commit gelöscht, wenn kein anderer Beleg des Lieferanten sie zeigt; dem Beleg mit der rohen XML gibt der Nachlauf seine eigene Lesefassung.
  - Gelöscht wird nur eine erzeugte Lesefassung, nie eine Original-XML (GoBD) und nie ein PDF des Lieferanten. Rollt die Transaktion zurück, bleiben alle Dateien.
- **Suchorte der Original-XML** (`LieferantDokumentDateiService.findeOriginalXml`): dieselben Ordner wie bei der Anzeige-Datei. Liegt sie dort nicht, sucht der Dienst in den alten Ordnern `<emailId>/` der Mails, deren Anhang mit diesem Dateinamen über `EmailAttachment.lieferantDokument` am Beleg hängt. Die zusätzliche Abfrage läuft nur in diesem Fall.
- **Skonto** steht in der XML als `#SKONTO#TAGE=7#PROZENT=2.00#` in den Zahlungsbedingungen (UBL `PaymentTerms/Note`, CII `SpecifiedTradePaymentTerms/Description`) oder in CII strukturiert (`ApplicableTradePaymentDiscountTerms`). `ERechnungSkonto` erkennt es – für die Lesefassung und für `skontoTage`/`skontoProzent` der Geschäftsdaten. 0 Tage oder 0 Prozent ist kein Skonto: nichts wird gedruckt, die Felder bleiben leer. Bei mehreren Stufen zählt die mit der kürzesten Frist. Für die Geschäftsdaten zählt zusätzlich Freitext wie „8 Tage 2 % Skonto, 30 Tage netto“ (CII auch aus `SpecifiedTradeSettlementPaymentMeans/Information`, UBL aus `PaymentMeans/InstructionNote`); die Lesefassung druckt den Freitext so, wie er dasteht.
- **Rechnungsdatum, Zahlungsziel, Netto-Tage, Skonto** liest `ERechnungZahlungsbedingungen` – für reine XML und für die XML in ZUGFeRD-PDFs (CII `IssueDateTime/DateTimeString`, `DueDateDateTime/DateTimeString`; UBL `IssueDate`, `DueDate` bzw. `PaymentMeans/PaymentDueDate`). Netto-Tage kommen aus dem Text („30 Tage netto“, „zahlbar innerhalb 30 Tagen“, „sofort netto Kasse“ = 0), sonst aus Fälligkeit − Rechnungsdatum. Plausibilität: Nennen mehrere Zahlungsbedingungen eine Fälligkeit, zählt die späteste. Nennt der Text Netto-Tage und fehlt die Fälligkeit oder liegt sie vor Rechnungsdatum + Netto-Tage, gilt Rechnungsdatum + Netto-Tage; sonst die Fälligkeit aus der XML.
- **Keine verwaisten Dateien:** Rollt die Transaktion zurück oder wird der Beleg nach dem Erzeugen der Lesefassung doch nicht gespeichert, löscht `ERechnungBelegDateien` die erzeugte Datei wieder (`TransactionSynchronization`).
- Die Geschäftsdaten kommen immer aus der XML (`datenquelle = "XML"`). Im Import-Fenster gilt eine hochgeladene `.xml` nur dann als E-Rechnung (`datenquelle = "XML"`, `verifiziert = true`), wenn aus ihr eine Lesefassung entstanden ist – eine beliebige andere XML-Datei nicht. Enthält eine importierte PDF ZUGFeRD-Daten, stellt der Server das selbst fest (`datenquelle = "ZUGFERD"`, `verifiziert = true`); gespeichert werden die im Fenster geprüften Werte. Die Lesefassung wird nie ausgelesen – weder beim Import noch bei „neu auslesen“.
- Die Original-XML gibt es über `GET /api/lieferanten/{lieferantId}/dokumente/{dokumentId}/original-xml` (immer als Download). `LieferantDokumentDto.Response` und die Eingangsrechnungs-Zeilen nennen den Link in `originalXmlUrl` (`null` ohne XML) und das Kennzeichen `lesefassung`.
- Altbestand: `POST /api/emails/admin/backfill-xml-to-pdf` (siehe [ADMIN_ENDPUNKTE.md](ADMIN_ENDPUNKTE.md)). Bei alten PDF+XML-Paaren erscheint `originalXmlUrl` erst nach diesem Lauf. Er berichtigt auch alte Dokumentnummern: Steht bei einem Beleg mit vermerkter Original-XML die Profilkennung (`urn:…`) statt der Rechnungsnummer, wird sie durch die Nummer aus der XML ersetzt, auch bei bezahlten und genehmigten Rechnungen. Alles andere am Beleg bleibt. Gibt es die richtige Nummer beim Lieferanten schon (z. B. weil das PDF später als eigener Beleg kam), stehen danach zwei Belege mit derselben Nummer da; `GET /api/lieferant-dokumente/duplicates` zeigt sie an.

Klassen: `service/erechnung/` – `ERechnungLesefassung` (XML → PDF; liest mit `ERechnungLeser` und zeichnet mit `ERechnungLesefassungLayout` ein kompaktes, druckbares A4-Blatt, siehe [ZUGFERD_E_INVOICING.md](ZUGFERD_E_INVOICING.md) Abschnitt 2.2a), `AnhangPaarung` (welche PDF gehört zur XML), `ERechnungBelegDateien` (Dateien am Beleg setzen und ersetzen, später eintreffende XML vermerken, Dateien eines Doppels übernehmen), `ERechnungSkonto` (Skonto aus der XML), `ERechnungZahlungsbedingungen` (Datum, Zahlungsziel, Netto-Tage, Skonto für die Geschäftsdaten), `ZahlungsbedingungText` (Freitext der Zahlungsbedingungen), `ERechnungNachlauf` (Altbestand, alte Nummern), `ERechnungLinks` (Download-Link und -Name).

### 1.2 Effektiver Dateiname

`getEffektiverDateiname()` liefert:
1. den Originalnamen des verknüpften Anhangs (`attachment.getOriginalFilename()`), falls `attachment` gesetzt ist,
2. sonst `originalDateiname`.

Für den Speicherort gibt es analog `getEffektiverGespeicherterDateiname()`. Das Feld `attachment` (`attachment_id`) wird beim heutigen E-Mail-Import nicht mehr gesetzt; es stammt aus älteren Datenbeständen.

### 1.3 Entity `LieferantDokument`

| Feld | Typ | Beschreibung |
|---|---|---|
| `id` | `Long` | Primärschlüssel |
| `version` | `Long` | Optimistisches Sperren gegen gleichzeitiges Speichern |
| `lieferant` | `Lieferanten` (FK) | Zugehöriger Lieferant |
| `attachment` | `EmailAttachment` (FK) | Alt-Verweis auf einen E-Mail-Anhang (siehe 1.2) |
| `typ` | `LieferantDokumentTyp` (Enum) | Art des Dokuments |
| `originalDateiname` | `String` | Originaler Dateiname |
| `gespeicherterDateiname` | `String` | Dateiname im Speicher (bei Uploads mit UUID-Präfix); bei einer E-Rechnung das PDF (Lieferanten-PDF oder Lesefassung) |
| `originalXmlDateiname` | `String` | Gespeicherter Dateiname der Original-XML einer E-Rechnung, sonst `null` (V460) |
| `lesefassung` | `boolean` | `true`: die Anzeige-Datei ist die aus der XML erzeugte Lesefassung (V460) |
| `uploadDatum` | `LocalDateTime` | Zeitpunkt des Imports |
| `ausgeblendet` | `boolean` | In der Bestellübersicht von Hand abgelegt („Ablegen“, siehe [BESTELLWESEN.md](BESTELLWESEN.md) 7.2) |
| `uploadedBy` | `Mitarbeiter` (FK) | Hochladender Mitarbeiter |
| `beleg` | `Beleg` (FK) | Gescannter Beleg, aus dem das Dokument entstanden ist (optional) |
| `geschaeftsdaten` | `LieferantGeschaeftsdokument` (1:1) | Ausgelesene Geschäftsdaten |
| `projektAnteile` | `Set<LieferantDokumentProjektAnteil>` (1:N) | Aufteilung auf Projekte/Kostenstellen |
| `verknuepfteDokumente` / `verknuepftVon` | `Set<LieferantDokument>` (M:N) | Verknüpfte Dokumente der Kette |

---

## 2. Lieferant-Dokumenttypen (`LieferantDokumentTyp`)

| Typ | Anzeige im Programm | Beschreibung |
|---|---|---|
| `ANGEBOT` | Angebot | Angebot vom Lieferanten |
| `AUFTRAGSBESTAETIGUNG` | AB / Auftragsbestätigung | Auftragsbestätigung des Lieferanten |
| `LIEFERSCHEIN` | Lieferschein | Lieferschein zur Warenlieferung |
| `WERKSTOFFZEUGNIS` | Werkstoffzeugnis | Abnahmeprüfzeugnis 3.1/3.2 oder Werkszeugnis 2.2 zum Lieferschein, mit Werkstoff und Charge. Mehrere in einer PDF werden aufgeteilt ([WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md)) |
| `RECHNUNG` | Rechnung | Eingangsrechnung des Lieferanten |
| `GUTSCHRIFT` | Gutschrift | Gutschrift vom Lieferanten. Beträge werden negativ gespeichert; ältere ohne Minus zählen trotzdem als Minderung |
| `SONSTIG` | Sonstiges | Kein Geschäftsdokument (Katalog, Infoblatt …) |
| `BELEG` | Belege (Kasse, Bank) | Kein Dokumenttyp im engeren Sinn: steuert in den Berechtigungen den Zugriff auf „Kasse“ und „Belege“. An einem Beleg heißt die Art „Kassenbon“ |

Der alte Wert `EINGANGSRECHNUNG` wird beim Lesen auf `RECHNUNG` abgebildet (`LieferantDokumentTypConverter`).

---

## 3. Auslesen der Daten

### 3.1 Reihenfolge

Jedes Dokument wird in dieser Reihenfolge gelesen – beim E-Mail-Import (`DokumentAnalyseService.analyzeAndReturnData`), beim Import am PC (`DokumentVorschau.analyzeFileForMultipleInvoices`, eine einzelne Datei `analyzeFile`) und bei einer Neuanalyse (`DokumentAnalyseService.analysiereDokument`). Die einzelnen Schritte liegen in `service/dokumentanalyse/`:

```
Datei
  │
  ├─[1] PDF mit eingebetteter ZUGFeRD-/Factur-X-XML? ──► ZugferdExtractorService
  │                                                      datenquelle = "ZUGFERD", verifiziert = true
  │
  ├─[2] XML-Datei (XRechnung UBL oder CII)? ───────────► XML-Auswertung
  │                                                      datenquelle = "XML", aiConfidence = 1.0
  │
  └─[3] Sonst: KI (Gemini), sofern eingerichtet ───────► Ergebnis mit aiConfidence (0.0–1.0)
                                                         datenquelle = null bei Erfolg
                                                         bzw. "AI_FAILED" / "AI_PARSE_FAILED" / "AI_ERROR"
```

Ergänzend erkennt das Programm den Dokumenttyp aus dem Nummern-Präfix (z. B. RE, AB, LS, AN, GS), wenn die Auswertung keinen Typ liefert. Kommen PDF und XML derselben Rechnung zusammen in einer E-Mail, werden sie als Paar behandelt: Die Daten kommen aus der XML, angezeigt wird das PDF.

### 3.2 Datenquelle

| `datenquelle` | Bedeutung |
|---|---|
| `ZUGFERD` | Strukturierte Daten aus dem PDF |
| `XML` | XRechnung als XML-Datei |
| `null` | Erfolgreich per KI ausgelesen oder ohne E-Rechnungsdaten von Hand importiert (früher auch jedes importierte ZUGFeRD-PDF) |
| `AI_FAILED` | Keine KI-Antwort – z. B. weil kein KI-Schlüssel eingerichtet ist |
| `AI_PARSE_FAILED` | KI-Antwort war nicht lesbar |
| `AI_ERROR` | Fehler beim KI-Aufruf |
| `ERROR_NO_RESULT` | Beim E-Mail-Import kam gar kein Ergebnis zurück |

### 3.3 Ohne KI

Die KI ist optional. Ohne eingerichteten KI-Schlüssel werden E-Rechnungen (ZUGFeRD, XRechnung) weiterhin vollständig gelesen; alle anderen Dokumente bekommen `datenquelle = "AI_FAILED"` und den Hinweis „Manuelle Prüfung erforderlich“. Das Fenster „Dokument hochladen“ öffnet sich trotzdem mit der Datei neben den Angaben. Ein Hinweis sagt, dass die KI aus ist und die Angaben von Hand einzutragen sind. Im Fenster „Projekten zuordnen“ ist der Knopf „Positionen auslesen“ gesperrt.

### 3.4 Was die KI ausliest

Dokumenttyp, Dokumentnummer, Datum, Beträge (netto/brutto), MwSt-Satz, Bestellnummer, Referenznummer, bei einer geänderten Auftragsbestätigung die Nummer der ersetzten (`ersetztNummer`, steht nur in `aiRawJson`), Liefertermin, Zahlungsbedingungen (Nettotage, Skontotage, Skontoprozent), Zahlungsart und – auf Wunsch – die einzelnen Positionen (bei Werkstoffzeugnissen mit Werkstoff, Charge und Abmessung). Das Roh-JSON der KI-Antwort steht in `aiRawJson`.

### 3.5 E-Mail-Import im Detail (`EmailAttachmentProcessingService`)

- Verarbeitet werden nur **eingehende** E-Mails, die einem Lieferanten zugeordnet sind, und nur PDF- und XML-Anhänge.
- Hat ein Anhang denselben Inhalt wie ein schon bekannter Anhang desselben Lieferanten (z. B. AGB, die jeder Mail beiliegen), wird er nicht noch einmal ausgelesen.
- XML-E-Rechnung und PDF aus derselben Mail werden ein Beleg; eine XML ohne PDF bekommt eine Lesefassung (Abschnitt 1.1a). XML-Anhänge werden vor den übrigen PDFs verarbeitet.
- Gibt es beim Lieferanten schon ein Dokument mit derselben Dokumentnummer und derselben Art, wird kein zweites angelegt (`DoppelSuche.nummerVergeben`, auch im Import-Fenster). Die Auftragsbestätigung „123“ sperrt also nicht die Rechnung „123“. Bei Angeboten und Auftragsbestätigungen wird zusätzlich der Inhalt verglichen (`service/fassung/FassungsVergleich`): Unterscheiden sich Datum, Betrag, Liefertermin oder Artikel, ist es eine geänderte Fassung und wird angelegt ([BESTELLWESEN.md](BESTELLWESEN.md), Abschnitt 7.3). Stammt das vorhandene aus einem Scan und steht dort ein anderer Betrag, ist es ebenfalls ein anderes Papier; beim Mischbon genügt der Firmenanteil oder der volle Betrag. Fehlt der Betrag oder ist die Art nicht erkannt, gilt es im Zweifel als dasselbe. Ausnahmen: Zeigt das vorhandene Dokument nur eine Lesefassung und kommt jetzt ein PDF, ersetzt das PDF die Lesefassung. Hat das vorhandene Dokument noch keine Original-XML und kommt jetzt die XML, wird sie dort vermerkt (Abschnitt 1.1a). Auch ein geprüfter Kassenbon mit gleicher Nummer und gleichem Betrag sperrt die Rechnung: Er hat kein Lieferanten-Dokument, seine Kosten sind aber schon gebucht (`DoppelSuche.istAlsKassenbonGebucht`).
- Nach dem Speichern sucht `BelegZuordnungService` die passende Kette (Abschnitt 8). Ist beim Lieferanten eine Standard-Kostenstelle hinterlegt, wird eine Rechnung automatisch zu 100 % dorthin gebucht. Ist der Lieferant auf **„Zahlung im Voraus“** gestellt, gilt die Rechnung sofort als bezahlt (Haken „Bereits bezahlt“ gesetzt, `bezahlt` + `bezahltAm` = Rechnungsdatum, zusätzlich `bereitsGezahlt` als Hinweis, Zahlungsart „VORAUSKASSE“) und steht nicht unter Offene Posten. Wer den Haken herausnimmt, holt sie zurück in die Offenen Posten. Schaltet man „Zahlung im Voraus“ am Lieferanten wieder ab, ändert das bereits eingegangene Rechnungen nicht.

### 3.6 Gescannte Belege (`service/beleg/BelegKette`)

Was vorher am Handy passiert (Art erkennen, Rechte prüfen, nicht angenommene Scans): [DOKUMENTE_SCANNEN.md](DOKUMENTE_SCANNEN.md).

Ein gescannter Beleg mit Lieferant bekommt ein `LieferantDokument` (`beleg_id`), je nach Art:

| Art | Wann |
|---|---|
| Rechnung, Gutschrift, ohne erkannte Art (`null`/`SONSTIG`) | erst, wenn der Beleg geprüft ist (`VALIDIERT`) |
| Lieferschein, Angebot, Auftragsbestätigung, Werkstoffzeugnis | beim Auslesen oder sobald jemand den Lieferanten einträgt (daran hängt der Wareneingang) |
| Kassenbon (`BELEG`) | nie, seine Kosten hängen am Beleg |

Dokumente, die vor V491 zu Kassenbons oder ungeprüften Belegen entstanden sind, bleiben und laufen bei Änderungen weiter mit. Nur wer die Art beim Speichern ausdrücklich auf Kassenbon stellt, nimmt das Dokument heraus; die Zuordnung zieht dann an den Beleg um, auch wenn er im selben Schritt den Lieferanten entfernt.
Anlegen, Nachziehen und Entfernen laufen in derselben Transaktion wie das Speichern des Belegs, nur das Suchen der passenden Kette läuft danach.

- **Wer dazugehört** (`KettenStand`): Belege mit Kosten und Lieferant, nicht verworfen, keine Kasseneinnahme, kein Storno. Fehlt die Art oder ist sie `SONSTIG`, wird es eine Rechnung.
- **Doppel** (`DokumentMerkmale`): gleicher Lieferant, gleiche Nummer, gleiche Art und gleicher Bruttobetrag ohne Vorzeichen (beim Mischbon Firmenanteil oder voller Betrag, denn per E-Mail kommt die ganze Rechnung); fehlt auf einer Seite der Betrag, zählt das gleiche Datum. Dann entsteht kein eigenes Dokument, und Projekte und Kostenstellen des Belegs gehen an das vorhandene, falls dort noch nichts zugeordnet ist. Kommt die Mail zwischen Scan und Prüfung, fällt das beim Prüfen auf (`SCHON_VORHANDEN`), ebenso, wenn eine Korrektur den Beleg erst zum Doppel macht. „Kosten zuordnen“ nutzt dieselbe Regel als Abfrage (`BelegRepository.DOPPEL`). Wird ein Beleg geprüft oder geändert und zeigt dadurch neu, dass bezahlt ist, übernimmt das vorhandene Dokument das (`DoppelZahlung`, Bedingungen in [KASSE_BUCHHALTUNG.md](KASSE_BUCHHALTUNG.md), Abschnitt 8).
- **Gutschriften** stehen wie beim E-Mail-Weg immer mit Minus am Dokument, der Beleg selbst bleibt, wie er gescannt wurde. Wechselt die Art, wechselt das Vorzeichen mit. Schon gespeicherte Dokumente werden nicht umgeschrieben.
- **Wechsel zwischen Rechnung und Gutschrift:** Am Dokument dreht sich nur das Vorzeichen; ein dort von Hand korrigierter Betrag bleibt.
- **Storno des Belegs:** Das Dokument geht samt Zuordnung heraus, siehe [KASSE_BUCHHALTUNG.md](KASSE_BUCHHALTUNG.md), Abschnitt „Storno“.
- **Gleichzeitiges Speichern:** Jeder Weg, der ein Dokument anlegt oder herausnimmt, sperrt zuerst den Beleg (`BelegRepository.findByIdZumAendern`).
- **Bezahlt oder offen:** siehe [KASSE_BUCHHALTUNG.md](KASSE_BUCHHALTUNG.md), Abschnitt 8. Angebot, Auftragsbestätigung, Lieferschein und Zeugnis sind nie bezahlt und nie offen.
- **Korrekturen am Beleg** (Beträge, Datum, Nummer, MwSt, Zahlungsart, Art, Lieferant) laufen ans Dokument weiter, aber nur, was sich beim Speichern geändert hat.
  - **Lieferant und Art** gehen immer mit, auch bei bezahlten Rechnungen, samt neuer Suche nach der Kette und Doppel-Prüfung beim neuen Lieferanten. Geht es nicht, wird das ganze Speichern abgelehnt (409, `ScanDokumentSperren`): Rechnung genehmigt, Kosten schon zugeordnet, Lieferschein reklamiert oder (nur bei der Art) am Handy kontrolliert, siehe [WARENEINGANG.md](WARENEINGANG.md). Ausnahme: Ein zugeordnetes Angebot oder Lieferschein darf zur Rechnung werden.
  - **Betrag, Datum, Nummer, MwSt und Zahlungsart** bleiben bei genehmigten Rechnungen stehen, ebenso bei bezahlten, wenn der Beleg vorher schon geprüft war (`UNVERAENDERT`).
  - Wird der Betrag kleiner als die fest in Euro verteilten Kosten, wird das Speichern abgelehnt (409). Anteile in Prozent rechnen einfach mit.
  - Wird aus einer bezahlten Rechnung ein Angebot, eine Auftragsbestätigung oder ein Lieferschein, entfällt „bezahlt“. Umgekehrt gelten die Regeln wie beim Anlegen.
- **Kein automatisches Buchen auf die Standard-Kostenstelle:** Beim Scan ist sie nur ein Vorschlag.
- **Altbestand:** `BelegKettenNachlauf` holt nach dem ersten Start einmalig alte Belege mit Lieferant, aber ohne Zuordnung und ohne Dokument in die Kette, nach denselben Regeln wie oben (Rechnungen nur geprüft, Kassenbons nie). Sie gelten als bezahlt, außer bei Zahlungsart „Rechnung“. Der Stand steht in den System-Einstellungen unter `beleg.kette.nachlauf` (erst die höchste Beleg-ID, dann `fertig`), abschaltbar mit `beleg.kette.nachlauf-on-start=false`. Die Belege selbst ändern sich nicht.

---

## 4. Entity `LieferantGeschaeftsdokument`

Die Geschäftsdaten teilen sich den Primärschlüssel mit dem Dokument (`@MapsId`, `id` = `LieferantDokument.id`).

### 4.1 Felder

| Feld | Typ | Beschreibung |
|---|---|---|
| `id` / `dokument` | `Long` / `LieferantDokument` (1:1) | Zugehöriges Dokument |
| `dokumentNummer` | `String` | Rechnungs-/Dokumentnummer |
| `dokumentDatum` | `LocalDate` | Datum des Dokuments |
| `betragNetto` / `betragBrutto` | `BigDecimal` | Beträge (bei Gutschriften negativ) |
| `mwstSatz` | `BigDecimal` | MwSt-Satz als Anteil (`0.19`) |
| `liefertermin` | `LocalDate` | Liefertermin |
| `bestellnummer` | `String` | Eigene Bestellnummer (Referenz) |
| `referenzNummer` | `String` | Externe Referenznummer; beim Werkstoffzeugnis die Lieferschein-Nummer |
| `zahlungsart` | `String` | z. B. `UEBERWEISUNG`, `SEPA_LASTSCHRIFT`, `KREDITKARTE`, `VORAUSKASSE` |

**KI- und Prüf-Felder:**

| Feld | Typ | Beschreibung |
|---|---|---|
| `aiRawJson` | `String` (TEXT) | Roh-JSON der KI-Analyse |
| `aiConfidence` | `Double` | Sicherheit der Erkennung (0.0–1.0) |
| `analysiertAm` | `LocalDateTime` | Zeitpunkt der Analyse |
| `datenquelle` | `String` | siehe 3.2 |
| `manuellePruefungErforderlich` | `boolean` | Pflichtangaben fehlen oder das Auslesen ist gescheitert → Hinweis „Manuelle Prüfung erforderlich“ |
| `verifiziert` | `Boolean` | Wird nur bei E-Rechnungen (ZUGFeRD, beim Import auch XML) automatisch auf `true` gesetzt; es gibt keinen Knopf, um es von Hand zu setzen |

**Status-Flags:**

| Feld | Typ | Beschreibung |
|---|---|---|
| `genehmigt` | `Boolean` | Freigabe durch jemanden mit dem Recht „Rechnungen genehmigen“ |
| `lagerbestellung` | `Boolean` | Lagerbestellung (kein Projekt nötig) |

**Zahlungsfelder:**

| Feld | Typ | Beschreibung |
|---|---|---|
| `bezahlt` | `Boolean` | Vollständig bezahlt – die einzige Wahrheit für den Zahlstatus; `false` = steht unter Offene Posten |
| `bezahltAm` | `LocalDate` | Datum der Zahlung |
| `tatsaechlichGezahlt` | `BigDecimal` | Gezahlter Betrag (nach Skonto) |
| `mitSkonto` | `Boolean` | Skonto genutzt |
| `bereitsGezahlt` | `Boolean` | Nur Hinweis: automatisch als bezahlt erkannt (z. B. Vorkasse, Kreditkarte, Lieferant mit „Zahlung im Voraus“). Ist es `true`, ist auch `bezahlt` `true` (`LieferantGeschaeftsdokument.markiereAutomatischBezahlt`, wirkt nur beim erstmaligen Anlegen der Geschäftsdaten – eine Neu-Analyse oder ein zweiter Vorauskasse-Lauf ändert den Zahlstatus nicht); Haken „bezahlt“ von Hand raus setzt beide auf `false` (`setzeBezahltVonHand`). Entscheidet allein nichts. |
| `zahlungsziel` | `LocalDate` | Fälligkeitsdatum |
| `skontoTage` | `Integer` | Tage für Skonto-Abzug |
| `skontoProzent` | `BigDecimal` | Skonto-Prozentsatz |
| `nettoTage` | `Integer` | Zahlungsziel in Tagen |

### 4.2 Positionen

Ausgelesene Positionen stehen in `LieferantDokumentPosition` (Positionsnummer, Artikelnummer, Bezeichnung, Werkstoff, Charge, Abmessung, Menge, Einheit, Einzelpreis, Gesamtpreis netto und optional Projekt oder Kostenstelle; geht eine Position auf mehrere, steht je Ziel eine Teilmenge in `LieferantDokumentPositionZiel`). Sie werden für die Suche („Nummer, Material, Charge, Kommission …“) und für die Kostenverteilung „nach Positionen“ genutzt. Erneutes Auslesen legt sie neu an; eindeutig wiedererkannte behalten ihre Projekte und Teilmengen, sonst meldet das Programm „neu aufteilen“ ([WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md), Abschnitt „Erneutes Auslesen einer aufgeteilten Rechnung“). Bei gescannten Lieferscheinen entstehen sie nur, wenn die Wareneingangskontrolle eingeschaltet ist ([WARENEINGANG.md](WARENEINGANG.md)).

---

## 5. Prüfen

Es gibt **keinen** eigenen Schritt „Verifizieren“. Entscheidend ist der Hinweis **„Manuelle Prüfung erforderlich“** (`manuellePruefungErforderlich`). Er erscheint, wenn

- je Dokumenttyp nötige Angaben fehlen (z. B. beim Werkstoffzeugnis „Nummer oder Lieferschein-Nr.“), oder
- das Auslesen per KI gescheitert ist (auch: keine KI eingerichtet).

Dann im Reiter „Dokumente“ des Lieferanten das Dokument öffnen, die Angaben ergänzen und speichern. Das Fenster „Dokument bearbeiten“ enthält auch „Bereits bezahlt“, „Bezahlt am“, „Tatsächlich gezahlt“ und „Mit Skonto bezahlt“.

---

## 6. Genehmigung

### 6.1 Ablauf

```
Rechnung kommt per E-Mail oder Import
   │
   ▼
Automatisch auslesen (ZUGFeRD / XML / KI)
   │
   ├─ „Manuelle Prüfung erforderlich“? → Angaben ergänzen
   │
   ▼
Offene Posten › Eingangsrechnungen: Haken „Genehmigt“
   (nur mit dem Recht „Rechnungen genehmigen“)
   │
   ▼
genehmigt = true
   → sichtbar für Abteilungen mit „Genehmigte Rechnungen sehen“
   → Haken „Bezahlt“ setzen, sobald überwiesen
```

Die Genehmigung setzt keine vorherige Prüfung voraus. Wird eine Rechnung innerhalb der Skontofrist als bezahlt markiert, berechnet das Programm den tatsächlich gezahlten Betrag mit Skonto.

### 6.2 Rechte pro Abteilung

Die Rechte hängen nicht an festen Abteilungsnummern, sondern an Haken je Abteilung unter **Einstellungen › Reiter „Abteilungen & Rechte“** (Gruppe „Eingangsrechnungen“):

| Recht | Wirkung |
|---|---|
| **„Rechnungen genehmigen“** | „Sieht alle Eingangsrechnungen, kann sie genehmigen und überweisen.“ |
| **„Genehmigte Rechnungen sehen“** | „Sieht nur schon genehmigte Eingangsrechnungen und kann sie überweisen und als bezahlt markieren (Buchhaltung).“ |
| keins von beiden | sieht unter Offene Posten keine Eingangsrechnungen |

Zusätzlich legt die Tabelle „Dokumente & Belege“ je Abteilung und Dokumentart fest, was jemand **„Sehen“** und **„Scannen“** darf. Administratoren sehen alle Dokumentarten, brauchen zum Genehmigen aber ebenfalls das Abteilungsrecht. Ohne Recht zeigt die Spalte „Genehmigt“ den Hinweis „Nur mit dem Abteilungsrecht „Rechnungen genehmigen““. Lehnt der Server das Genehmigen trotzdem ab (Recht inzwischen entzogen), erklärt eine Meldung, dass das Recht je Abteilung unter Einstellungen → Abteilungen & Rechte vergeben wird.

### 6.3 Nach der Freigabe gesperrt

Die Rechnungsdaten einer genehmigten Rechnung oder Gutschrift ändert nur, wer „Rechnungen genehmigen“ darf. Alle anderen bekommen beim Speichern 403 „Diese Rechnung ist schon freigegeben. Ändern dürfen sie nur Mitarbeiter, die Rechnungen genehmigen dürfen.“ und es wird nichts gespeichert. Sonst ließe sich nach der Prüfung der Betrag ändern, den die Buchhaltung überweist.

| Gesperrt | Weiter für alle frei |
|---|---|
| Nummer, Datum, Netto, Brutto, MwSt-Satz, Zahlungsziel (auch in Tagen), Skonto, Belegtyp, Lieferant, Bankverbindung der Rechnung; Zahlungsart, solange die Rechnung offen ist | „Bezahlt“, Bezahlt am, gezahlter Betrag, Liefertermin, Bestell- und Referenznummer, Projekt- und Kostenstellen-Zuordnung; Zahlungsart, wenn die Rechnung als bezahlt gespeichert wird |

- Abgelehnt wird nur eine echte Änderung (100 = 100,00, leer = nicht gesetzt); der Dialog schickt immer alle Felder mit. Den MwSt-Satz leitet der Dialog aus Netto und Brutto ab: Sind beide da und unverändert, zählt er nicht.
- **Neu auslesen** einer freigegebenen Rechnung: ohne Recht 403. Der Admin-Lauf „alle Dokumente neu auslesen“ überspringt sie ohne Recht (`uebersprungen`). „Doppel löschen“ löscht sie nie: Der freigegebene Beleg bleibt immer. Sind mehrere Belege einer Gruppe von Hand gepflegt, bleibt die ganze Gruppe stehen.
- **Andere Datei mit derselben Nummer** (z. B. nachgereichte E-Rechnung): Beim Einlesen bekommt ein vorhandener Beleg sonst die genaueren Werte aus der E-Rechnung. Eine freigegebene Rechnung bleibt dabei immer unverändert.
- **Höchstbetrag:** Ohne „Rechnungen genehmigen“ lässt sich in der Sammelüberweisung höchstens der Rechnungsbetrag überweisen und als bezahlt markieren (400 „Der Betrag darf nicht höher sein als der Rechnungsbetrag.“).
- **Bekannte Grenze:** Speichert jemand ohne „Rechnungen genehmigen“ die Rechnung als bezahlt, ändert dabei die Zahlungsart und nimmt „Bezahlt“ danach zurück, ist aus einer Lastschrift eine Überweisung geworden. Betrag und bestätigtes Konto bleiben geschützt.

Die Regel steht nur in `FreigegebeneRechnungSperre` (Höchstbetrag: `GezahltBetrag.pruefeHoechstensRechnung`).

---

## 7. Projekt-Aufteilung

### 7.1 Entity `LieferantDokumentProjektAnteil`

Jede Rechnung und jede Gutschrift kann **mehreren Projekten oder Kostenstellen** zugeordnet werden (Einkauf › Bestellungen › „Projekten zuordnen“).

| Feld | Typ | Beschreibung |
|---|---|---|
| `id` | `Long` | Primärschlüssel |
| `dokument` | `LieferantDokument` (FK) | Zugehöriges Dokument |
| `projekt` | `Projekt` (FK, optional) | Zugeordnetes Projekt |
| `kostenstelle` | `Kostenstelle` (FK, optional) | Zugeordnete Kostenstelle |
| `prozent` | `Integer` | Prozentsatz (0–100) |
| `absoluterBetrag` | `BigDecimal` | Optionaler fester Betrag statt Prozent |
| `berechneterBetrag` | `BigDecimal` | Berechneter Anteil, bei Gutschriften negativ |
| `beschreibung` | `String` | Beschreibung der Zuordnung |
| `zugeordnetAm` | `LocalDateTime` | Zeitpunkt der Zuordnung |
| `zugeordnetVon` | `FrontendUserProfile` (FK) | Wer zugeordnet hat |
| `streckungJahre` | `Integer` | Verteilung über mehrere Jahre (Standard 1, nur Kostenstellen) |
| `streckungStartJahr` | `Integer` | Startjahr der Kostenstreckung |

Die Summe der Prozentanteile darf 100 % nicht überschreiten. Wird ein Projekt zugeordnet, legt das Programm das PDF der Rechnung zusätzlich im Projekt ab.

### 7.2 Berechnungslogik

`berechneAnteil(netto, brutto)`:
- Ist `absoluterBetrag` gesetzt → direkt verwenden.
- Sonst **Projekte:** `brutto × prozent / 100`.
- Sonst **Kostenstellen:** `netto × prozent / 100` (die Vorsteuer geht ans Finanzamt, nicht in die Gemeinkosten); fehlt der Nettobetrag, wird brutto genommen.
- Bei einer **Gutschrift** ist das Ergebnis immer eine Minderung, egal ob ihre Beträge mit oder ohne Minus gespeichert sind. Wer Anteile summiert, nimmt `getWirksamerBetrag()` bzw. `Lieferantenanteile.betrag(…)`, nie `berechneterBetrag` direkt: Ältere Anteile können ohne Minus gespeichert sein.

Wechselt die Art zwischen Rechnung und Gutschrift („Dokument bearbeiten“ oder Korrektur am Scan), dreht `DokumentBetragsvorzeichen.nachArtwechsel` Beträge und Anteile mit.

### 7.3 Kostenstreckung

Für wiederkehrende Kosten (z. B. eine Zertifizierung alle 4 Jahre) lassen sich Kostenstellen-Anteile über mehrere Jahre verteilen (Fenster „Projekten zuordnen“: „Kosten verteilen über … Jahre“, höchstens 20 Jahre). Projekt-Anteile werden nicht gestreckt.

```
Zertifizierung: 4.000 € netto alle 4 Jahre
  streckungJahre = 4
  streckungStartJahr = 2026

  getJahresanteil()                    → 1.000 € pro Jahr
  isStreckungAktivFuerJahr(2027)       → true
  isStreckungAktivFuerJahr(2030)       → false
```

### 7.4 Beispiel

```
Lieferantenrechnung (Brutto: 11.900 €, Netto: 10.000 €)
   ├── Projekt A: 60 %             → 7.140 € (brutto)
   ├── Projekt B: 30 %             → 3.570 € (brutto)
   └── Kostenstelle „Lager“: 10 %  → 1.000 € (netto)
```

---

## 8. Dokumentenkette und Verknüpfung

### 8.1 M:N-Verknüpfung

Lieferanten-Dokumente sind über die Tabelle `lieferant_dokument_verknuepfung` (`dokument_id`, `verknuepft_id`) miteinander verbunden:

```java
@ManyToMany verknuepfteDokumente    // → Verknüpfte Dokumente
@ManyToMany verknuepftVon           // ← Dokumente, die dieses verknüpft haben
```

Paare, die jemand von Hand getrennt hat („Gehört nicht dazu“), stehen in `lieferant_dokument_verknuepfung_gesperrt` und werden nie wieder automatisch verknüpft.

### 8.2 Typische Kette

```
Angebot ──► Auftragsbestätigung ──► Lieferschein ──► Rechnung
                                        │
                                        └── Werkstoffzeugnis (hängt seitlich am Lieferschein)
Gutschrift ──► Rechnung
```

Erlaubte Vorgänger: Rechnung → AB oder Lieferschein; Lieferschein → AB; Werkstoffzeugnis → Lieferschein oder AB; AB → Angebot oder ältere Fassung derselben AB; Angebot → Angebot (überarbeitete Fassung); Gutschrift → Rechnung.

**Teillieferungen und Teilrechnungen** sind möglich: eine Rechnung an mehreren Lieferscheinen, mehrere Rechnungen an einer AB.

### 8.3 Automatischer Abgleich (`LieferantDokumentAbgleich`)

Neue Dokumente werden per Punktwertung in ihre Kette eingeordnet (`BelegZuordnungService.ordneEin`):

- **Sicher** (wird automatisch verknüpft): Ein Dokument nennt die Nummer des anderen, beide tragen dieselbe Bestellnummer, oder – bei Rechnung zu AB/Lieferschein – eine gemeinsame mindestens fünfstellige Nummer, die nicht wie eine Kundennummer aussieht, bei passendem Datum. Beim Werkstoffzeugnis zählt die gleiche Charge.
- **Hinweis** (Kommission, Betrag, Positionen, gleicher Nummernstamm): reicht nicht für eine automatische Verknüpfung. Rechnungen werden nie nur auf Hinweise hin verknüpft – sie erscheinen in der Bestellübersicht als Vorschlag („Wahrscheinlich: Rechnung …“).

Positionen kommen aus der gespeicherten KI-Antwort. Hat ein Beleg keine (E-Rechnung), zählen seine gespeicherten Positionen (`GespeichertePositionen`, gesammelt geladen).

Beim Start läuft der Abgleich einmal je Programmversion über den Bestand (`LieferantDokumentAbgleichBackfillRunner`).

**Geänderte Fassungen.** Zwei ABs mit gleicher Nummer verknüpft das Einordnen von selbst, neu auf alt, auch ohne Angebot und unabhängig davon, welche zuerst ankam. Ob eine AB mit anderer Nummer eine ältere ersetzt, bestätigt ein Mensch. Nummern und Beträge überholter Fassungen machen den Abgleich nicht mehr mehrdeutig. Regeln: [BESTELLWESEN.md](BESTELLWESEN.md), Abschnitt 7.3.

**Nummer nur im PDF-Text (`service/textbezug/`).** Manche ZUGFeRD-Rechnungen nennen den Auftrag nur im sichtbaren PDF („Ursprünglicher Auftrag AU-2026-1234“), nicht in den eingebetteten Daten. Nach dem Einordnen sucht das Programm deshalb im Hintergrund auch dort, ohne KI:

- **Welche Rechnungen:** Typ Rechnung, Daten aus ZUGFeRD oder XML, mit PDF des Lieferanten. Eine Lesefassung zählt nicht; kommt das echte PDF später, wird erneut gesucht. Gelesen werden höchstens 50 Seiten und 30 MB. Ein Scan ohne Text ergibt nichts.
- **Wonach:** nach den eigenen Nummern der Auftragsbestätigungen und Lieferscheine desselben Lieferanten. Nennt der Text mehrere, werden alle verknüpft. Kommt die AB oder ein Lieferschein erst nach der Rechnung, werden die passenden Rechnungen dann geprüft.
- **Was als Treffer zählt:** nur die ganze Nummer in einer Zeile, mit mindestens fünf Ziffern; Groß-/Kleinschreibung und Trennzeichen dürfen abweichen. Teile längerer Nummern, Beträge, Datumsangaben, die eigene Rechnungsnummer und Zahlen hinter „Kunden-Nr.“, „USt-IdNr.“, „IBAN“, „Telefon“, „Durchwahl“, „Artikel-Nr.“ und Ähnlichem zählen nicht – auch wenn die Beschriftung in der Zeile darüber steht.
- **Kurze reine Zahlen** (bis sieben Ziffern, „70001“) könnten auch Postleitzahl, Menge oder Artikel sein. Sie zählen nur mit „Auftrag“, „AB“, „Lieferschein“, „LS“, „Bestellung“, „Kommission“ oder Ähnlichem davor (`AuftragsBeschriftung`), auch in einer Aufzählung: „Lieferscheine 70001, 70002 und 70003“, „70001,70002“ oder „70001/70002“ (gleich lange Zahlen). Steht die Beschriftung in der Zeile darüber, dann nur, wenn dort genau diese eine steht. Nummern mit Buchstaben („AU-2026-1234“) brauchen keine Beschriftung.
- **Jahreszahl am Anfang:** „2026-15“ oder „2026-1234“ zählt nur mit sichtbarem Trennzeichen. „Zeitraum 2026 15 Tage“ ist kein Treffer.
- **Was außerdem gilt:** Rechnungsdatum 10 Tage vor bis 150 Tage nach dem Beleg, Nummer nicht über mehr als 120 Tage verstreut (sonst Kundennummer), Nummer je Belegart eindeutig (mehrere verknüpfte Fassungen einer AB zählen als eine, verknüpft wird die neueste), von Hand gelöste Paare bleiben gelöst.
- **Wann gesucht wird:** nach jedem Einordnen, nach dem Zusammenführen von Doppeln, wenn der Beleg dabei ein neues PDF bekommt, und nach dem Neu-Verknüpfen von Hand (`/relink-all`, `/lieferant/{id}/relink`) für alle E-Rechnungen des Lieferanten. Alles läuft nacheinander in einem eigenen Hintergrund-Thread (`textbezugExecutor`); das Ergebnis steht deshalb erst etwas später da und ist in der gemeldeten Zahl `neuVerknuepft` nicht enthalten. Wird das Programm vorher beendet, verfällt der Rest – dann noch einmal von Hand neu verknüpfen.
- **Altbestand:** `TextbezugNachlaufRunner` holt die Suche einmal beim Start für alle E-Rechnungen ohne Bestell- und Referenznummer nach (Merker `lieferant.textbezug.nachlauf.fertig`). Im Log stehen nur Zahlen (zugeordnet, offen, ohne Datei, nicht lesbar, Fehler) und IDs. Nach einem technischen Fehler oder wenn kein einziges gesuchtes PDF da war (Upload-Ordner fehlt), läuft er beim nächsten Start noch einmal; einzelne fehlende oder defekte PDFs lösen das nicht aus.
- **Grenzen:**
  - ZUGFeRD-PDFs, die vor dieser Änderung über „Dokument importieren“ (heute „Dokument hochladen“) kamen, haben keine `datenquelle` und werden nicht durchsucht. „Neu auslesen“ trägt sie nach, ersetzt dabei aber die gespeicherten Rechnungsdaten durch die aus der Datei, solange sie niemand von Hand geprüft hat.
  - Eine Nummer wie „26-07-1234“ gilt als Datum mit Rest und wird nicht gesucht.
  - Tabellen, in denen mehrere Beschriftungen über mehreren Zahlen stehen („Kunden-Nr.  Auftrags-Nr.“), sind für kurze reine Zahlen nicht eindeutig: kein Treffer.
  - In einer Aufzählung mit Schrägstrich zählen nur gleich lange Zahlen ab fünf Ziffern; „70001/02“ ist eine einzige Nummer.
  - Reine Zahlen ab acht Ziffern zählen auch ohne Beschriftung davor; ein Zufallstreffer ist dort sehr unwahrscheinlich.
  - Der einmalige Nachlauf prüft nur E-Rechnungen ohne Bestell- und Referenznummer. Alle E-Rechnungen eines Lieferanten durchsucht „Neu verknüpfen“; das automatische Neu-Verknüpfen beim Start durchsucht keine PDFs.

---

## 9. Zahlungsbedingungen

| Feld | Beschreibung | Beispiel |
|---|---|---|
| `nettoTage` | Zahlungsziel in Tagen | 30 Tage |
| `skontoTage` | Tage für Skonto-Abzug | 10 Tage |
| `skontoProzent` | Skonto-Prozentsatz | 2,00 % |
| `liefertermin` | Erwarteter Liefertermin | 2026-04-15 |
| `zahlungsziel` | Fälligkeitsdatum | 2026-04-30 |

In Offene Posten › Eingangsrechnungen zeigen die Spalten „Fällig“, „Skonto“ und „Status“ („Offen“, „Bezahlt“, „Überfällig“) den Stand.

---

## 10. API-Referenz

### 10.1 `/api/lieferant-dokumente`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{dokumentId}` | Ein Dokument laden |
| `PUT` | `/{dokumentId}` | Typ und Geschäftsdaten ändern (inkl. bezahlt/Skonto; nicht Genehmigung). Braucht die Bearbeitungssperre, sonst 409; bei freigegebenen Rechnungen siehe 6.3. Ein am Handy kontrollierter Lieferschein behält seinen Typ (409 mit `message`). `null` = unverändert; mit `geschaeftsdaten.zahlungsangabenVollstaendig: true` (Dialog „Dokument bearbeiten“) löschen `null`/leerer Text die Zahlungsangaben (Zahlungsziel, Netto-/Skonto-Tage, Skonto-Prozent, Zahlungsart, Bezahlt am, tatsächlich gezahlt, mit Skonto, MwSt-Satz). |
| `DELETE` | `/{dokumentId}` | Dokument löschen (nur Admin). Rechnungen und Gutschriften sind aus GoBD-Gründen gesperrt (422) – vorher den Typ auf „Sonstiges“ ändern. Am Handy kontrollierte Lieferscheine ebenso (422), sie lassen sich nur ausblenden. |
| `GET` | `/{dokumentId}/download` | Dokument herunterladen |
| `POST` | `/{dokumentId}/reanalyze` | Ein Dokument neu auslesen (freigegebene Rechnung: siehe 6.3; von Hand geprüft: nur die Positionen) |
| `POST` | `/lieferant/{lieferantId}/reanalyze` | Alle Dokumente eines Lieferanten neu auslesen (Admin); von Hand geprüfte behalten ihre Angaben |
| `POST` | `/relink-all` | Dokumentenketten aller Lieferanten neu abgleichen (Admin) |
| `POST` | `/lieferant/{lieferantId}/relink` | Dokumentenketten eines Lieferanten neu abgleichen (Admin) |
| `POST` | `/process-assigned-emails` | Anhänge aller Lieferanten-E-Mails verarbeiten (Admin) |
| `POST` | `/process-email/{emailId}` | Anhänge einer E-Mail verarbeiten (Admin) |
| `POST` | `/lieferant/{lieferantId}/process-emails` | Anhänge der E-Mails eines Lieferanten verarbeiten (Admin) |
| `GET` / `DELETE` | `/duplicates` | Doppelte Dokumente ansehen / löschen: gleicher Lieferant, gleiche Dokumentart, gleiche Nummer. Geänderte Fassungen von Angeboten und Auftragsbestätigungen bleiben. Ein von Hand gepflegtes Dokument bleibt, bei mehreren gepflegten bleibt die Gruppe stehen und wird gemeldet (Admin, `LieferantDoppelController`) |

### Von Hand geprüfte Angaben

Speichert jemand die Angaben eines Dokuments von Hand, merkt sich das Programm den Zeitpunkt (`lieferant_geschaeftsdokument.von_hand_geprueft_am`, V496). Das gilt für „Dokument bearbeiten“, das Hochladen am Lieferanten, „Rechnung hochladen“ an einer Bestellung und für Dokumente aus einem geprüften Beleg (`BelegKette`). Danach lässt jedes Auslesen (KI, ZUGFeRD, XML, einzeln, Sammellauf, PDF/XML-Partner) Nummer, Datum, Beträge, Art und Zahlungsangaben stehen, auch absichtlich leere. Ergänzt werden nur noch Positionen, Artikelpreise und Verknüpfungen zu passenden Dokumenten; liest die KI, bekommen die Preise Datum und Nummer aus den geprüften Angaben, bei ZUGFeRD und XML aus der Datei. Ein schon verknüpftes Bankkonto bleibt; fehlt es, darf das Auslesen ein gelesenes als unbestätigt ergänzen. Beispiel: Die KI liest 119 €, jemand korrigiert auf 191 € und speichert; auch nach „Neu auslesen“ stehen 191 € da. Dokumente von vor V496 sind erst geschützt, wenn sie wieder jemand speichert.

Das gilt auch, wenn jemand speichert, während das Dokument gerade ausgelesen wird: Das Auslesen sperrt das Dokument erst nach dem Lesen, lädt es neu und prüft dann, ob es inzwischen von Hand geprüft ist (`AngabenSperre`). Schreibt das Auslesen gerade, wartet „Dokument bearbeiten“ beim Speichern kurz, danach gilt die Eingabe von Hand. Dauert es länger als 5 Sekunden, kommt 409 „Das Dokument wird gerade ausgelesen. Bitte versuch es gleich noch einmal.“

Nach „Rechnung hochladen“ an einer Bestellung startet das Auslesen von selbst im Hintergrund, nach dem Hochladen am Lieferanten nicht.

### 10.2 Weitere Endpunkte

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/lieferanten/{id}/dokumente` | Dokumente eines Lieferanten |
| `GET` | `/api/lieferanten/{id}/dokumente/positionssuche` | „Intelligente Suche“ in Nummern, Material, Charge, Kommission |
| `POST` | `/api/lieferanten/{id}/dokumente/analyze` | Datei vorab auslesen (Import-Fenster, erkennt auch mehrere Rechnungen in einer Datei). PDF, XML, JPG, PNG. Ohne KI oder ohne Ergebnis kommt ein leerer Eintrag zum Ausfüllen von Hand |
| `POST` | `/api/lieferanten/{id}/dokumente/import` | Geprüftes Dokument speichern, gilt danach als von Hand geprüft (XML-E-Rechnung: mit Lesefassung, `datenquelle = "XML"`; PDF mit ZUGFeRD-Daten: `datenquelle = "ZUGFERD"`, geprüft am Server) |
| `POST` | `/api/lieferanten/{id}/dokumente/lesefassung` | Vorschau der Lesefassung zu einer XML, ohne zu speichern |
| `GET` | `/api/lieferanten/{lid}/dokumente/{did}/original-xml` | Original-XML einer E-Rechnung herunterladen |
| `POST` | `/api/lieferanten/{lid}/dokumente/{did}/verknuepfen` | Dokumente von Hand verknüpfen |
| `GET` | `/api/lieferanten/berechtigungen` | Rechte des Angemeldeten je Dokumentart |
| `GET` | `/api/offene-posten/eingang`, `/api/offene-posten/eingang/alle` | Offene bzw. alle Eingangsrechnungen (nach Rechten gefiltert); `fehlendeAngaben` siehe [ZAHLUNGSVERKEHR.md](ZAHLUNGSVERKEHR.md) |
| `PATCH` | `/api/offene-posten/eingang/{id}/genehmigen` | Genehmigung setzen/entfernen (403 ohne Recht) |
| `PUT` | `/api/offene-posten/eingang/{id}/bezahlt` | Als bezahlt/offen markieren |

Die Endpunkte der Bestellübersicht (`/api/bestellungen-uebersicht/...`) stehen in [BESTELLWESEN.md](BESTELLWESEN.md).

---

## 11. Entitäten- und Service-Übersicht

| Entity | Zweck |
|---|---|
| `LieferantDokument` | Dateicontainer für Lieferanten-Dokumente |
| `LieferantGeschaeftsdokument` | Ausgelesene Geschäftsdaten (1:1 mit LieferantDokument) |
| `LieferantDokumentPosition`, `LieferantDokumentPositionZiel` | Ausgelesene Positionen und ihre Teilmengen je Projekt oder Kostenstelle |
| `ZeugnisAufteilung`, `ZeugnisTeil`, `ZeugnisZeile` | Einzelne Werkstoffzeugnisse in einer PDF ([WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md)) |
| `LieferantDokumentProjektAnteil` | Aufteilung auf Projekte und Kostenstellen |
| `LieferantDokumentErsetzung` | Antwort, ob eine Auftragsbestätigung eine ältere mit anderer Nummer ersetzt |
| `LieferantDokumentTyp` (Enum) | Angebot, AB, Lieferschein, Werkstoffzeugnis, Rechnung, Gutschrift, Sonstiges, Beleg |

| Service | Verantwortung |
|---|---|
| `DokumentAnalyseService` | Ablauf des Auslesens: ZUGFeRD → XML → KI, dann speichern |
| `service/dokumentanalyse/DokumentVorschau` | Auslesen ohne Speichern für den Import am PC, den Belegscanner und Belege in den offenen Posten, auch mehrere Rechnungen je PDF |
| `service/dokumentanalyse/PositionenNachlese` | Nur die Positionen eines schon gelesenen Belegs nachlesen |
| `service/dokumentanalyse/BelegVerknuepfung` | Belege eines Lieferanten automatisch verknüpfen, auch nachträglich für alle |
| `service/dokumentanalyse/BelegPartnerAbgleich` | Zwei Dateien zum selben Beleg (PDF und XML): wer übernimmt was vom anderen |
| `ZugferdExtractorService` | ZUGFeRD-Daten aus PDFs |
| `EmailAttachmentProcessingService` | E-Mail-Anhänge zu Lieferanten-Dokumenten machen |
| `service/erechnung/*` | E-Rechnung im Eingang: Lesefassung, Paarung XML ↔ PDF, Dateien am Beleg, Nachlauf (Abschnitt 1.1a) |
| `LieferantDokumentService` | Upload, Rechte je Abteilung, Löschen (GoBD) |
| `LieferantDokumentZugriffService` | Welche Dokumentarten jemand sehen darf |
| `BelegZuordnungService`, `LieferantDokumentAbgleich` | Neues Dokument in die Kette einordnen |
| `service/textbezug/*` | Auftrags- und Lieferscheinnummern im PDF-Text von E-Rechnungen finden und verknüpfen (Abschnitt 8.3) |
| `service/pdf/PdfText` | Sichtbaren Text einer PDF lesen, ohne KI |
| `service/zeugnis/*` | Werkstoffzeugnisse aufteilen, Positionen und Projekten zuordnen ([WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md)) |
| `service/wareneingang/*` | Wareneingangskontrolle am Handy ([WARENEINGANG.md](WARENEINGANG.md)) und im Büro samt „Zurückgestellt“ ([WARENEINGANG_BUERO.md](WARENEINGANG_BUERO.md)) |
| `service/beleg/BelegKette` | Gescannte Belege mit Lieferant als Dokument führen (Abschnitt 3.6) |
| `RechnungsVorschlagService`, `KettenVorschlagService` | Vorschläge in der Bestellübersicht |
| `service/fassung/*` | Geänderte Angebote und Auftragsbestätigungen erkennen, nachfragen, bestätigen |
| `service/gutschrift/*` | Passende Rechnung zur Gutschrift und Aufteilung vorschlagen, bestätigen, ablehnen |
| `LieferantDokumentZuordnungService` | Kosten auf Projekte/Kostenstellen verteilen |
| `LieferantDokumentPositionService` | Positionen auslesen und zuordnen |
| `LieferantStandardKostenstelleAutoAssigner` | Rechnung automatisch der Standard-Kostenstelle des Lieferanten zuordnen |
| `LieferantVorauskasseAutoAssigner` | Rechnungen von Lieferanten mit „Zahlung im Voraus“ als bezahlt markieren |
| `LieferantDokumentDuplikatService` | Aufräumlauf beim Start: Dokumente mit gleicher Datei oder gleichem Inhalt |
| `service/lieferantduplikat/NummernDoppelBereinigung` | Dokumente mit gleicher Nummer ansehen und löschen (`/duplicates`) |
| `service/lieferantduplikat/DoppelZusammenfuehrung` | Für beide: welches Dokument bleibt und was es übernimmt |
