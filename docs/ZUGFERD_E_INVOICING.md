# ZUGFeRD & E-Invoicing – Elektronische Rechnungsstellung

> Stand: 28.12.2026 – Eingang: Der Nachlauf berichtigt alte `urn:`-Dokumentnummern, beim Zusammenführen doppelter Belege bleibt der Verweis auf die Original-XML erhalten und das PDF des Lieferanten ersetzt die Lesefassung. Stand 24.12.2026 – E-Rechnung nur für Rechnungen, Gutschriften und Stornos, nie aus einem Entwurf; die alten Upload-Endpunkte sind weg. Stand 23.12.2026 – Leistungsdatum als Tag (BT-72) oder Zeitraum (BG-14) aus dem Dokument. Bauleistung nach § 13b UStG: Kategorie AE, 0 % und Pflichtsatz. Kleinunternehmer (§ 19 UStG): Kategorie E, 0 % und Befreiungsgrund. Stand 17.12.2026 – Käufer-USt-IdNr. (BT-48) und Leitweg-ID (BT-10) aus dem Kunden. Stand 12.10.2026 – Export mit echten Positionen, Steuersatz je Position, Zahlungsziel und Käuferanschrift; mit dem Mustang-Validator geprüft (PDF/A-3 und EN 16931 gültig).

## Übersicht

Dieses Dokument beschreibt die Implementierung der elektronischen Rechnungsstellung (E-Invoicing) im Kalkulationsprogramm nach dem ZUGFeRD-Standard. Das System unterstützt sowohl das **Erstellen** von ZUGFeRD-Hybrid-PDFs (PDF mit eingebettetem XML) als auch das **Lesen** von ZUGFeRD-PDFs und XML-E-Rechnungen (XRechnung, ZUGFeRD-XML).

**Kurz für die Praxis:**
- E-Rechnung verschicken: bei einer Rechnung, Gutschrift oder einem Storno im Dokument-Editor auf **„E-Mail“** oder **„PDF“** klicken und **„ZUGFeRD PDF“** wählen („PDF mit maschinenlesbaren Rechnungsdaten (EN 16931)“).
- Angebot, Nachtragsangebot, Auftragsbestätigung und jeder Entwurf mit Wasserzeichen gibt es nur als normales PDF. Ist dabei auch sonst nichts zu fragen (kein Datum, kein Leistungsdatum), entfällt das Formatfenster.
- Vorher müssen die Firmendaten vollständig sein (Vorlagen & Stammdaten → Administration → **Firma** → Reiter „Firmendaten“): Firmenname, Straße, Postleitzahl, Ort und Umsatzsteuer-ID oder Steuernummer. Fehlt etwas, meldet das Programm z. B. „Für die E-Rechnung fehlen Angaben zu Ihrem Betrieb: Postleitzahl. Bitte unter „Firma“ ergänzen.“ – und die Rechnung wird **nicht** gebucht.
- Die E-Rechnung enthält dieselben Positionen und Beträge wie das gedruckte PDF, die Kundenanschrift aus dem Adressfeld und das Zahlungsziel des Dokuments.
- E-Rechnungen von Lieferanten (ZUGFeRD-PDF oder XML) werden beim Eingang automatisch ausgelesen – ganz ohne KI.

---

## 1. Ausgehende Rechnungen (`ZugferdErstellService`)

### 1.1 Zweck

Erstellt ZUGFeRD-konforme Hybrid-PDFs, die sowohl menschenlesbares PDF als auch maschinenlesbares XML enthalten.

### 1.2 Technologie

- **Mustang-Bibliothek** (`org.mustangproject:library` 2.27.0), Klasse `ZUGFeRDExporterFromA3`
- Profil: Das Profil wird im Code nicht ausdrücklich gesetzt; es gilt die Vorgabe der Mustang-Bibliothek: **EN 16931 (COMFORT)**, Kennung `urn:cen.eu:en16931:2017`, ZUGFeRD 2 / Factur-X, Syntax CII
- Ergebnis: PDF/A-3 mit eingebettetem XML
- Version: `org.mustangproject:library` und `org.mustangproject:validator` stehen beide auf **2.27.0** (`pom.xml`).

### 1.3 Ablauf

```
Dokument-Editor: "E-Mail" oder "PDF" → Format "ZUGFeRD PDF"
(nur Rechnungstypen, Gutschrift und Storno, nicht als Entwurf)
    │
    ▼
GET /api/dokument-generator/zugferd-pruefung
    │  → Firmendaten vollständig? (204 = ok, 422 = Meldung mit fehlenden Angaben)
    │
    ▼
Rechnung buchen & sperren (nur Rechnungstypen)
    │
    ▼
POST /api/dokument-generator/zugferd-pdf
    │  0. ERechnungErlaubnis.pruefe(): Dokumentart erlaubt, kein Entwurf? Sonst 400, es entsteht nichts
    │  1. DokumentGeneratorController.baueRechnungDto(): ein RechnungDto
    │     (Kopfdaten, Blöcke mit Zeilenbeträgen, Rabatt, Abrechnungsverlauf)
    │  2. RechnungPdfService.generatePdfBytes(rechnungDto) → sichtbares PDF (OpenPDF)
    │  3. ZugferdRechnungMapper.ausRechnung(rechnungDto) → ZugferdDaten
    │  4. ZugferdErstellService.erzeuge(pdfPfad, zugferdDaten)
    │     → bettet ZUGFeRD-XML ein, erzeugt temporäre Datei
    │
    ▼
ZUGFeRD-Hybrid-PDF (PDF/A-3 + eingebettetes XML) als Download bzw. E-Mail-Anhang
```

**Wann es eine E-Rechnung gibt** (`service/zugferd/ERechnungErlaubnis`, geprüft vor jeder Arbeit):

| Fall | Antwort |
|---|---|
| Rechnung, Teil-, Abschlags-, Schlussrechnung, Gutschrift, Storno | E-Rechnung |
| Angebot, Nachtragsangebot, Auftragsbestätigung, Mahnungen, unbekannte oder fehlende Dokumentart | `400` „Eine E-Rechnung gibt es nur für Rechnungen, Gutschriften und Stornos. Nimm bitte das normale PDF.“ |
| Entwurf oder Vorschau (`layoutBlocks` enthält einen Block mit `type` oder `id` gleich `watermark`; dieselbe Regel wie beim Drucken, `service/rechnungpdf/Wasserzeichen`) | `400` „Aus einem Entwurf lässt sich keine E-Rechnung erstellen. Nimm bitte das normale PDF.“ |

Trifft beides zu, gewinnt die Meldung zur Dokumentart. Welche Arten erlaubt sind, steht nur in `AusgangsGeschaeftsDokumentTyp.erlaubtERechnung()`. Der Grund: Der Datensatz sagt immer „Rechnung“ (380) oder „Gutschrift“ (381), auch wenn auf dem PDF „Angebot“ oder „ENTWURF“ steht; die Buchhaltung des Kunden könnte ihn buchen. `/pdf` und `/preview` drucken alle Dokumentarten und Entwürfe wie bisher.

PDF und XML entstehen aus **demselben** `RechnungDto`. Der Mapper rechnet die Beträge genau wie der Summenblock im PDF (`RechnungPdfService#addSummenBlock` bzw. mit Basisdokument `RechnungAbrechnungsstandPdf`/`AbrechnungsstandRechnung`) – XML und Papier stimmen auf den Cent überein.

### 1.4 Methoden

```java
// ZugferdErstellService
Path erzeuge(String originalPdfPath, ZugferdDaten daten)   // Pfad zur temporären Hybrid-PDF
void pruefeVerkaeuferdaten()                               // wirft FirmenstammdatenUnvollstaendigException

// ZugferdRechnungMapper (@Component, in den Controller injiziert)
ZugferdDaten ausRechnung(RechnungDto rechnung)
```

`pruefeVerkaeuferdaten()` prüft vorab nur die Firmendaten, ohne etwas zu erzeugen.

### 1.5 Inhalt des eingebetteten XML

| Bereich | Quelle | Umsetzung |
|---|---|---|
| Rechnungsnummer, -datum | Dokumentnummer und -datum | fehlt das Datum: heute |
| Dokumentart (BT-3) | Dokumenttyp im Editor | Gutschrift und Stornorechnung → 381 (Gutschrift), Rechnung, Teil-, Abschlags- und Schlussrechnung → 380 (Rechnung). Andere Arten kommen nicht bis hierher (Abschnitt 1.3) |
| Positionen (BG-25) | jede berechnete `SERVICE`-Position bis zum Abschluss-Block (`CLOSURE`) | eine Zeile je Position: Titel (BT-153), Langtext ohne HTML mit Absätzen als Zeilen (BT-154), Menge, Einzelpreis, Zeilenbetrag aus dem PDF. Alternativ-/Bedarfspositionen (`optional`) und alles hinter dem Abschluss-Block zählen wie im PDF nicht mit. |
| Einheit (BT-130) | Freitext der Position | `EinheitenCode`: Stk → H87, m/lfm → MTR, m² → MTK, m³ → MTQ, h/Std → HUR, kg → KGM, psch → LS … Unbekanntes → C62 („Einheit“). |
| Steuersatz | je Position (`ZugferdArtikelPosition.mwstSatz`) | Mustang bildet die Steueraufschlüsselung je Satz (BG-23). Satz und Kategorie kommen aus `DokumentSteuer` (Steuerart und gespeicherter Satz des Dokuments), wie im PDF: `REGEL` = S mit dem gespeicherten Satz (19 %, Altbestand z. B. 16 %), `KLEINUNTERNEHMER` = E mit 0 % und Befreiungsgrund (BT-120) „Steuerfrei als Kleinunternehmer nach § 19 UStG.“ an jeder Position **und** jedem Abzug, `BAULEISTUNG_13B` = AE mit 0 % und „Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).“, ebenso an Positionen und Abzügen. AE verlangt die USt-IdNr. des Käufers (BR-AE-02); ohne sie lehnt `ZugferdErstellService` jede § 13b-E-Rechnung mit `400` ab (Abschnitt 1.5). Der Browser bestimmt sie nie: Gespeicherter Stand (`standId`) vor gespeichertem Dokument (über die Nummer) vor `steuerart` im Request vor Firmeneinstellung. |
| Positionsrabatt | `rabattProzent` / Zeilenbetrag | Abzug auf Zeilenebene (BG-27) mit Grund „Rabatt 10 %“. Bemessen als `round2(Menge × Preis) − Zeilenbetrag`, damit genau der gedruckte Betrag entsteht. |
| Negativer Einzelpreis | z. B. „Material vom Kunden gestellt, −50 €“ | BR-27 verbietet negative Preise → positiver Preis, negative Menge; der Betrag bleibt gleich. |
| Pauschalrabatt | `globalRabattProzent` | Abzug auf Belegebene (BG-20), Betrag über `RabattRechner` wie die Rabattzeile im PDF. |
| Abschlagsrechnung | fester `betragNetto` | **eine** Zeile über den Abschlag („zu Auftragsbestätigung Nr. … vom …“); die Auftragspositionen im PDF zeigen nur den Auftrag. |
| Schlussrechnung | Abrechnungsverlauf mit Basisdokument | jede bereits gestellte Rechnung wird ein Abzug auf Belegebene („Bereits berechnet: Abschlagsrechnung Nr. …“) und ein Verweis auf die Vorrechnung (BG-3, Nummer und Datum) – wie im PDF nur mit Basisdokument. |
| Käufer (BG-7/BG-8) | Kundenname, Kundennummer, Rechnungsanschrift | Die Anschrift ist im Editor Freitext; der Mapper zerlegt sie: letzte Zeile mit PLZ + Ort, darüber die Straße, alle übrigen Zeilen werden Adresszusatz. Land aus Kennzeichen (`A-1010 Wien`, `E-28001 Madrid`) oder einer Länderzeile direkt unter dem Ort (`Schweiz`), sonst **DE** (BR-11). Eine erste Zeile gleich dem Kundennamen wird übersprungen; fehlt der Name: „Kunde“. |
| Fälligkeit (BT-9) | `zahlungszielTage` | Rechnungsdatum + Zahlungsziel; ohne Angabe **8 Tage** wie der Editor (`DEFAULT_ZAHLUNGSZIEL_TAGE`). Zahlungsbedingung (BT-20) auf Deutsch: „Zahlbar bis 11.11.2026.“ Nur für Rechnung, Teil-, Abschlags- und Schlussrechnung und nur, wenn etwas zu zahlen ist. Gutschrift und Storno mit positivem Betrag bekommen stattdessen „Keine Zahlung fällig.“ (BR-CO-25 verlangt eine der beiden Angaben). |
| Skonto (in BT-20) | `skontoProzent`, `skontoTage` | Eigene Zeile nach „Zahlbar bis …“ in der Form der XRechnung (BR-DE-18): `#SKONTO#TAGE=10#PROZENT=2.00#`, mit Zeilenumbruch am Ende. `ApplicableTradePaymentDiscountTerms` gibt es nur im Profil EXTENDED, EN 16931 erlaubt es nicht. Zahlbetrag (BT-115) bleibt der volle Betrag. Nur auf Rechnungen mit Zahlbetrag. |
| Leistungsdatum, ein Tag (BT-72) | `leistungsDatum` | `ActualDeliverySupplyChainEvent`, kein `BillingSpecifiedPeriod`. Nichts eingetragen: Rechnungsdatum (Rückfall nur in `ZugferdRechnungMapper`). |
| Leistungszeitraum (BG-14, BT-73/BT-74) | `leistungsDatum`, `leistungsDatumBis` | `BillingSpecifiedPeriod` mit `StartDateTime` und `EndDateTime` auf Belegebene, kein `ActualDeliverySupplyChainEvent`. |
| Käuferreferenz (BT-10) | Leitweg-ID des Kunden (nur öffentlicher Auftraggeber) | `BuyerReference` über `Invoice.setReferenceNumber`. Ohne sie lehnen Behördenportale die Rechnung ab. Fehlt sie, fehlt das Element; die E-Rechnung entsteht trotzdem. |
| USt-IdNr. des Käufers (BT-48) | USt-IdNr. des Kunden (Firma, öffentlicher Auftraggeber) | `SpecifiedTaxRegistration` mit `schemeID="VA"` über `TradeParty.setVATID`; fehlt sie, fehlt das Element. |
| Verkäufer (BG-4) | Firmendaten | Name, Straße, PLZ, Ort, Land `DE`, USt-IdNr. und/oder Steuernummer (ohne USt-IdNr. dient die Steuernummer zugleich als Kennung, BR-CO-26), Kontakt (Geschäftsführer bzw. Firmenname, Telefon, E-Mail), Bankverbindung (IBAN, BIC), falls hinterlegt |

Netto, Steuer und Brutto (BT-106 … BT-115) rechnet Mustang aus den Zeilen und Abzügen.

**Käufer-Steuerangaben kommen vom Server, nicht vom Browser:** `service/zugferd/ZugferdKaeuferErmittlung` sucht das Ausgangsdokument über die Rechnungsnummer (`dokument_nummer` ist eindeutig) und nimmt dessen Kunden (Rechnungsadresse), ohne ihn den Kunden des Projekts, sonst den der Anfrage. `ZugferdKaeufer.aus(kunde)` liefert nach Kundenart: Privat → nichts, Firma → USt-IdNr., öffentlich → USt-IdNr. und Leitweg-ID; nur Werte, die die Prüfung in `util/kunde/KundenSteuerAngaben` bestehen. Name und Anschrift bleiben wie bisher aus dem Editor, damit sie zum PDF passen.

Hat die Rechnung keine berechnete Position (etwa nur Bedarfspositionen), schreibt `ZugferdErstellService` eine Zeile mit der Dokumentart als Namen und 0,00 €, denn das XML braucht mindestens eine Zeile (BR-16).

**Prüfung der Firmendaten (`baueVerkaeufer`)** – fehlt etwas, wird mit `FirmenstammdatenUnvollstaendigException` (HTTP 422) abgebrochen:
- Firmenname, Straße, Postleitzahl, Ort
- Umsatzsteuer-ID **oder** Steuernummer
- Eine angegebene USt-IdNr. muss mit dem Ländercode beginnen (Format `DE123456789`, bei DE genau neun Ziffern) – dieselbe Prüfung wie beim Kunden (`KundenSteuerAngaben`)
- **§ 13b UStG:** Fehlt die gültige USt-IdNr. des Kunden, entsteht keine E-Rechnung, sondern `400` „Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.“ Das gilt auch für Storno und Gutschrift. Sonst ginge ein beim Vorbereiten der E-Mail erzeugtes PDF ohne BT-48 noch raus, nachdem die Nummer nachgetragen wurde. Buchen bzw. Stornieren bleibt für Storno und Gutschrift frei, und das normale PDF geht immer. E-Rechnungen entstehen nur auf Knopfdruck über `/zugferd-pdf`, nie in einem automatischen Ablauf.

### 1.6 Prüfung

- **Validator:** `DokumentGeneratorControllerZugferdExportTest` erzeugt Rechnung (auch ohne berechnete Position), Schlussrechnung, Abschlagsrechnung, Storno und Gutschrift über den echten Controller-Weg, prüft sie mit dem Mustang-Validator (PDF/A-3 und Schematron EN 16931 / ZUGFeRD 2.3.3) und gleicht den Zahlbetrag im XML mit dem Text des gedruckten PDFs ab; dieselben Prüfungen laufen für Kleinunternehmer (Rechnung, Rabatt, Schlussrechnung mit Vorrechnungen) und für alte Sätze (16 %, 13,53 %). `DokumentGeneratorControllerBauleistungTest` prüft dasselbe für § 13b (Rechnung, Rabatt, Abschlag, Schlussrechnung mit Abzug, Storno) und die `400` ohne USt-IdNr. des Kunden. `ZugferdErstellServiceTest` prüft gemischte Sätze (7 % und 19 %), Positionsrabatt, negative Preise, Abzüge und Zuschläge sowie Vorrechnungs-Verweise.
- `ERechnungErlaubnisTest` und `DokumentGeneratorControllerERechnungErlaubnisTest` prüfen jede erlaubte und verbotene Dokumentart, Entwürfe und dass bei einer Ablehnung nichts erzeugt wird.
- `ZugferdKaeuferXmlTest` prüft BT-10 und BT-48 im XML (und dass ohne Angaben keine leeren Elemente entstehen) samt Validator, `ZugferdKaeuferErmittlungTest` den Weg Dokument → Kunde.
- **Übrige Hinweise des Validators** stammen aus den XRechnung-/PEPPOL-Regeln (XRechnung-Kennung BT-24, elektronische Adresse des Käufers). Die Leitweg-ID (BT-10) schreibt das ERP seit V470 für öffentliche Auftraggeber mit hinterlegter Leitweg-ID.
- Bekannte Grenzen: siehe Abschnitt 5.4.

---

## 2. Eingehende Rechnungen (`ZugferdExtractorService`)

### 2.1 Zweck

Extrahiert strukturierte Rechnungsdaten aus ZUGFeRD-PDFs (eingebettetes XML).

### 2.2 Methode

```java
ZugferdDaten extract(String pdfPath, String originalFilename)
```

Ist das PDF keine ZUGFeRD-Datei, wird ein fast leeres `ZugferdDaten` zurückgegeben (nur der aus dem Dateinamen geratene Dokumenttyp) – es gibt keine Exception.

### 2.2a Reine XML-E-Rechnung: Lesefassung (`service/erechnung/`)

Schickt ein Lieferant nur die XML (XRechnung als CII oder UBL), erzeugt `ERechnungLesefassung` daraus ein lesbares PDF – die **Lesefassung**. Auf jeder Seite steht: „Lesefassung, erzeugt aus der E-Rechnung. Maßgeblich ist die XML-Datei.“

- Die XML bleibt das Original: gespeichert, unverändert, herunterladbar (`GET /api/lieferanten/{lieferantId}/dokumente/{dokumentId}/original-xml`).
- Die Geschäftsdaten kommen aus der XML. Die Lesefassung wird nie ausgelesen.
- Vor der Umwandlung: höchstens 10 MB, kein `DOCTYPE`/keine Entitäten (`SicheresXml`), Wurzelelement muss eine Rechnung nach EN 16931 sein (CII `CrossIndustryInvoice`, UBL `Invoice`/`CreditNote`). Das alte ZUGFeRD-1-Format (`CrossIndustryDocument`) wird nicht umgewandelt – der Beleg entsteht dann mit der XML als Datei.
- **Eigenes Layout, nicht der Mustang-Visualizer:** Die Lesefassung soll sich für den Ordner des Steuerberaters drucken lassen und so wenig Papier wie möglich brauchen. Der Visualizer der Mustang-Bibliothek (XSLT + FOP) funktionierte im Probelauf, brauchte aber schon für zwei Positionen zwei Seiten in einer technischen Feld-für-Feld-Darstellung. Deshalb liest `ERechnungLeser` (`ERechnungLeserCii`, `ERechnungLeserUbl`) die Angaben in `ERechnungInhalt`, und `ERechnungLesefassungLayout` zeichnet daraus mit OpenPDF ein A4-Blatt, das wie eine gewöhnliche Rechnung aussieht:
  - oben Lieferant (Anschrift, Kontakt, USt-IdNr./Steuernummer) und Rechnungsdaten (Art, Nummer, Datum, Fälligkeit, Lieferdatum/Leistungszeitraum); darunter Empfänger und Bezüge (Kundennummer, Bestellung, Lieferschein, Lieferort …)
  - Positionstabelle (Pos., Bezeichnung, Menge, Einheit, Einzelpreis, USt, Gesamt); Artikelnummern, Eigenschaften, Rabatte und Bemerkungen klein unter der Bezeichnung; der Tabellenkopf wiederholt sich auf Folgeseiten
  - Zahlung (Fälligkeit, Zahlungsart, Empfänger, IBAN, BIC, Verwendungszweck, Bedingungen) links neben den Summen (Netto, Steuer je Satz, Gesamtbetrag; bei Anzahlung zusätzlich Brutto, „Bereits gezahlt“, „Zu zahlen“); zuletzt die Hinweise des Lieferanten
  - 25 mm Heftrand links zum Lochen; Fußzeile im druckbaren Bereich: links der Vermerk, rechts „Rechnung <Nr.> · Seite x von y“
- Lesbar statt roh (`ERechnungTexte`): Einheiten-Codes werden Kürzel (`H87` → Stk, `HUR` → Std), Themen-Kürzel vor Bemerkungen (`#ZZZ#`, `#AAI#`) fallen weg, `#SKONTO#TAGE=7#PROZENT=2.00#` wird „2 % Skonto bei Zahlung innerhalb von 7 Tagen“, die IBAN steht in Viererblöcken, Beträge und Daten in deutscher Schreibweise. Leere Angaben nehmen keinen Platz weg. Gerechnet oder ergänzt wird nichts – es steht nur da, was in der XML steht.
- **Skonto** (`ERechnungSkonto`): erkannt aus der `#SKONTO#`-Zeile der Zahlungsbedingungen (UBL und CII) und aus der strukturierten CII-Angabe `ApplicableTradePaymentDiscountTerms`. Für die Geschäftsdaten (`ERechnungDatenLeser` beim Speichern und in der Import-Vorschau, `ZugferdExtractorService` für ZUGFeRD-PDFs) liest `ERechnungZahlungsbedingungen` Rechnungsdatum, Fälligkeit, Netto-Tage und Skonto; dabei zählt zusätzlich Freitext wie „8 Tage 2 % Skonto, 30 Tage netto“ (`ZahlungsbedingungText`). 0 Tage oder 0 Prozent gilt nicht als Skonto – die Zeile steht nicht auf dem Blatt, die Felder bleiben leer. Mehrere Stufen: übernommen wird die mit der kürzesten Frist; auf der Lesefassung stehen alle.
- **Obergrenze:** Die Lesefassung zeigt höchstens 2.000 Positionen; darunter steht „… weitere Positionen stehen nur in der XML-Datei“. Summen, Zahlung und Hinweise stehen trotzdem da. So blockiert eine 10-MB-XML den Mail-Lauf nicht.
- **Alte Dokumentnummern (Altbestand):** Früher wurde bei CII-XML die Profilkennung (`urn:…`) als Dokumentnummer gespeichert. Der Nachlauf `POST /api/emails/admin/backfill-xml-to-pdf` liest bei diesen Belegen die Rechnungsnummer aus der Original-XML und ersetzt nur die Nummer, auch bei bezahlten und genehmigten Rechnungen: Die Profilkennung war nie eine Rechnungsnummer. Auch die Suche nach der passenden PDF in derselben Mail nimmt bei solchen Belegen die Nummer aus der XML. Beträge, Freigabe und Zahlstatus bleiben. Fehlt die XML-Datei, ist sie unlesbar oder nennt sie keine brauchbare Nummer, bleibt der Beleg unverändert.
- Nicht auf der Lesefassung: rein technische Angaben (Profil-/Prozesskennung, elektronische Adressen `EndpointID`, Code-Listen-Kennungen) und eingebettete Anlagen (`AdditionalDocumentReference`). Zeichen, die die eingebetteten Schriften (Open Sans) nicht kennen, fehlen im PDF; in der XML stehen sie weiter.
- Scheitert die Umwandlung, entsteht der Beleg trotzdem – mit der XML als Datei. Im Log steht nur die Fehlerart.
- Kommen XML und PDF in derselben Mail, ist das ein Beleg: Daten aus der XML, Anzeige ist das PDF des Lieferanten (`AnhangPaarung`). Kommt das PDF erst später, ersetzt es die Lesefassung – auch, wenn es schon an einem Doppel hängt und die Belege zusammengeführt werden.

Einzelheiten zu Feldern, Paarung und Nachlauf: [LIEFERANTEN_DOKUMENTEN.md](LIEFERANTEN_DOKUMENTEN.md), Abschnitt 1.1a.

### 2.3 Extrahierte Felder

| Feld | ZUGFeRD-Quelle | Beschreibung |
|---|---|---|
| `rechnungsnummer` | Invoice ID | Rechnungsnummer |
| `rechnungsdatum` | Issue Date | Rechnungsdatum (aus der eingebetteten XML; Mustang nur als Rückfall) |
| `faelligkeitsdatum` | Due Date | Fälligkeitsdatum (späteste der XML); fehlt es oder liegt es vor Rechnungsdatum + Netto-Tage aus dem Text: Rechnungsdatum + Netto-Tage. Fehlen Datum oder Fälligkeit in der XML, ergänzt Mustang je Feld |
| `betrag` | Grand Total Amount | Bruttobetrag |
| `betragNetto` | Tax Basis Total Amount (BT-109) | Nettobetrag – aus der Rechnung gelesen; nur ohne BT-109 aus Brutto und Satz zurückgerechnet |
| `mwstSatz` | Rate Applicable Percent | Satz als **Anteil** (0.19), nur wenn die Rechnung genau einen Satz ausweist; bei gemischten Sätzen `null` |
| `bereitsGezahlt` | Total Prepaid Amount | `true`, wenn der bereits gezahlte Betrag den Bruttobetrag deckt (z. B. Vorauskasse) |
| `kundenName` | Buyer Name | Name des Rechnungsempfängers (Umlaute werden repariert) |
| `kundennummer` | Buyer ID | Kundennummer |
| `bestellnummer` | Buyer Order Reference / Buyer Reference | Unsere Bestellnummer beim Lieferanten |
| `referenzNummer` | Seller Order Reference, Contract Reference, Seller Reference, Project Reference | Referenz des Lieferanten (AB-Nummer, Vertrag, Projekt) |
| `skontoProzent` | Payment Discount Terms, `#SKONTO#`-Zeile oder Freitext | Skonto-Prozentsatz (kürzeste Frist) |
| `skontoTage` | Payment Discount Terms, `#SKONTO#`-Zeile oder Freitext | Skontotage |
| `typeCode` | TypeCode (UNTDID 1001) | Roher Dokumenttyp-Code |
| `geschaeftsdokumentart` | aus TypeCode, sonst Dateiname | z. B. Rechnung, Gutschrift, Auftragsbestätigung, Lieferschein, Angebot |
| `artikelPositionen` | Line Items (CII und UBL) | Einzelne Rechnungspositionen |
| `nettoTage` | Zahlungsbedingungen-Text, sonst **berechnet** | „30 Tage netto“ → 30, „sofort netto Kasse“ → 0; ohne Text Tage zwischen Rechnungs- und Fälligkeitsdatum (nur > 0) |

### 2.4 Artikelpositionen (`ZugferdArtikelPosition`)

Jede Rechnungsposition enthält:

| Feld | Beschreibung |
|---|---|
| `externeArtikelnummer` | Artikelnummer des Lieferanten (bzw. des Käufers) |
| `bezeichnung` | Artikelbezeichnung |
| `menge` | Menge (auch negativ, z. B. Rücknahme) |
| `mengeneinheit` | Einheit (Stück, kg, m etc.) |
| `einzelpreis` | Preis pro Einheit |
| `preiseinheit` | Preiseinheit (z. B. t, 100 kg) |
| `gesamtpreisNetto` | Positionsbetrag netto |

Nur beim Erstellen genutzt: `beschreibung` (Langtext), `mwstSatz` (Satz der Position), `rabattProzent` (Text des Positionsrabatts).

Die Positionen fließen in die Preisübernahme für den Artikelstamm – aber nur, wenn der TypeCode der Datei das Dokument ausdrücklich als Rechnung (bzw. Angebot/Auftragsbestätigung) ausweist (`ausgewiesenerTyp`). Ein aus dem Dateinamen geratener Typ reicht nicht. Beim Einlesen per E-Mail läuft die Übernahme erst, nachdem der Beleg gespeichert ist (`PreisUebernahmeNachBelegSpeichern`, nach dem Commit); welche Belegart welche Preisquelle ergibt, steht an einer Stelle (`PreisQuellen`).

---

## 3. Auslese-Kette bei Eingangsrechnungen

### 3.1 Priorisierte Extraktionsmethoden (`DokumentAnalyseService`, Vorschau: `DokumentVorschau`)

```
[1] PDF mit eingebettetem ZUGFeRD-XML?
     │
     ├── JA → ZugferdExtractorService.extract()
     │         datenquelle = "ZUGFERD"
     │         verifiziert = true, aiConfidence = 1.0
     │         (Höchste Zuverlässigkeit)
     │
     └── NEIN ↓

[2] XML-Datei (XRechnung oder ZUGFeRD-XML)?
     │
     ├── JA → XML-Parsing
     │         datenquelle = "XML"
     │         verifiziert = true, aiConfidence = 1.0
     │
     └── NEIN ↓

[3] KI-Analyse (Google Gemini) – für PDF, JPG, PNG
     │
     └── verifiziert = false
         aiConfidence = 0.0–1.0 (von der KI geliefert)
         manuellePruefungErforderlich = true, wenn Pflichtfelder fehlen
         (vorher zweiter Versuch mit dem Pro-Modell, falls ein eigenes konfiguriert ist)
```

Hat ein Beleg eine Original-XML (`originalXmlDateiname`), liest „neu auslesen“ immer diese XML (Stufe 2) – auch wenn die Anzeige-Datei ein PDF ist. Eine Lesefassung geht nie in Stufe 1 oder 3; fehlt die XML, wird nichts ausgelesen.

Der Dateiname wird nur genutzt, um den Dokumenttyp zu erraten – er ist keine eigene Auslese-Stufe. Die KI braucht einen hinterlegten Gemini-Schlüssel (Einstellungen → Reiter „KI-Funktionen“).

`verifiziert` heißt „strukturiert gelesen, nicht geschätzt“ (siehe `LieferantGeschaeftsdokument`). Gelesen wird das Feld derzeit nirgends.

### 3.2 Vergleich der Methoden

| Methode | Zuverlässigkeit | Auto-Verifiziert | Geschwindigkeit |
|---|---|---|---|
| ZUGFeRD | ★★★★★ | ✅ Ja | ⚡ Schnell |
| XML | ★★★★☆ | ✅ Ja | ⚡ Schnell |
| KI (Gemini) | ★★★☆☆ | ❌ Nein | 🐢 Langsam (API-Call) |

### 3.3 Wo E-Rechnungen ankommen

- **E-Mail-Anhänge** von Lieferanten (PDF oder XML) werden automatisch als Lieferanten-Dokument abgelegt und ausgelesen. XML + PDF derselben Mail werden ein Beleg; eine XML allein bekommt eine Lesefassung.
- **Lieferanten** → Dokumente hochladen (auch `.xml`; die XML bleibt Original, angezeigt wird die Lesefassung)

---

## 4. Feldmapping

### 4.1 Ausgehend (Editor → ZUGFeRD)

| Editor / `RechnungDto` | ZUGFeRD-Feld |
|---|---|
| Dokumentnummer | Invoice Number (BT-1) |
| Dokumenttyp | Invoice Type Code (BT-3): 380, Gutschrift/Storno 381 |
| Rechnungsdatum | Issue Date (BT-2) |
| Leistungsdatum | Actual Delivery Date (BT-72) oder Invoicing Period (BG-14) |
| Rechnungsdatum + Zahlungsziel | Due Date (BT-9), Payment Terms (BT-20) |
| Skonto | `#SKONTO#`-Zeile in den Payment Terms (BT-20) |
| Kundenname, Kundennummer | Buyer Name (BT-44), Buyer ID (BT-46) |
| Leitweg-ID des Kunden (gespeichert) | Buyer Reference (BT-10) |
| USt-IdNr. des Kunden (gespeichert) | Buyer VAT identifier (BT-48) |
| Rechnungsanschrift | Buyer Address (BT-50 … BT-55) |
| Position: Titel, Langtext, Menge, Einheit, Einzelpreis | Item Name (BT-153), Description (BT-154), Quantity (BT-129), Unit (BT-130), Net Price (BT-146) |
| Position: Rabatt | Line Allowance (BG-27) |
| Pauschalrabatt, bereits gestellte Rechnungen | Document Allowance (BG-20) |
| bereits gestellte Rechnungen | Preceding Invoice Reference (BG-3) |
| Firmendaten | Seller (BG-4), Payment Instructions (BG-16) |

### 4.2 Eingehend (ZUGFeRD → `LieferantGeschaeftsdokument`)

| ZUGFeRD-Feld | Internes Feld |
|---|---|
| Invoice Number | `dokumentNummer` |
| Issue Date | `dokumentDatum` |
| Due Date | `zahlungsziel` |
| Grand Total Amount | `betragBrutto` |
| Tax Basis Total Amount | `betragNetto` |
| Tax Percent (nur bei einem Satz) | `mwstSatz` |
| Buyer Order Reference | `bestellnummer` |
| Seller Order / Contract / Seller Reference | `referenzNummer` |
| Cash Discount Percent | `skontoProzent` |
| Cash Discount Days | `skontoTage` |
| (Fälligkeit − Rechnungsdatum) | `nettoTage` |
| Total Prepaid Amount ≥ Brutto | `bereitsGezahlt = true`, `bezahlt = true`, `bezahltAm` = Rechnungsdatum, falls noch leer |
| TypeCode | erkannter Dokumenttyp |
| Line Items | ausgelesene Positionen |

---

## 5. Gesetzliche Anforderungen

### 5.1 E-Rechnungspflicht

| Zeitraum | Pflicht | Bereich |
|---|---|---|
| Seit 27.11.2020 | E-Rechnung an Bundesbehörden (Länder mit eigenen Fristen) | **B2G** (Business-to-Government) |
| Ab 01.01.2025 | Empfangspflicht | **B2B** (alle Unternehmen müssen E-Rechnungen empfangen können) |
| Ab 01.01.2027 | Versandpflicht | **B2B** (Unternehmen mit mehr als 800.000 € Vorjahresumsatz) |
| Ab 01.01.2028 | Versandpflicht | **B2B** (alle Unternehmen) |

Rechnungen an Privatkunden (B2C) sind nicht betroffen. Fristen und Ausnahmen (z. B. Kleinbetragsrechnungen) im Zweifel mit dem Steuerberater klären.

### 5.2 Unterstützte Formate

| Format | Beschreibung | Status |
|---|---|---|
| **ZUGFeRD 2 (Profil EN 16931)** | Hybrid-PDF (PDF/A-3 + XML) | ✅ Erstellen und Lesen |
| **Factur-X** | Französisch-deutsches Pendant zu ZUGFeRD | ✅ Lesen (gleiche Basis) |
| **XRechnung** | Reines XML-Format (kein PDF) | ⚠️ Nur Lesen (CII und UBL), mit erzeugter Lesefassung als PDF; Erstellen nicht möglich |

### 5.3 Anforderungen an E-Rechnungen

- **Strukturierte Daten**: Maschinenlesbares XML mit Pflichtfeldern
- **Integrität**: PDF/A-3 Standard für Langzeitarchivierung
- **Vollständigkeit**: Rechnungsnummer, Datum, Leistungsdatum, Positionen, Beträge, MwSt, Empfänger mit Anschrift
- **Normenkonformität**: EN 16931 (europäische Norm für elektronische Rechnungen)

### 5.4 Bekannte Einschränkungen der erzeugten E-Rechnung

- **Nur 19 %, Kleinunternehmer oder § 13b:** Mehr Arten kennt `Steuerart` nicht. 7 % braucht einen neuen Wert dort (Satz, Hinweis, XML-Kategorie) und seine Fachregeln; gemischte Sätze zusätzlich eine Aufschlüsselung im PDF.
- **0 % ohne Grund (weder Kleinunternehmer noch § 13b):** Kategorie S verlangt einen Satz über 0. Solche Dokumente (Altbestand) lehnt `ZugferdErstellService` mit `400` und verständlicher Meldung ab; das normale PDF geht.
- **Abzüge mit anderem Satz:** Der Abrechnungsstand rechnet alle Zeilen mit dem Satz des gedruckten Dokuments, auch Vorrechnungen mit 16 %.
- **Abzüge zusammengefasst:** Mustang fasst Abzüge mit gleichem Steuersatz im XML zu einem zusammen und reiht die Gründe aneinander. Die Beträge stimmen.
- **Schlussrechnung als Nachlass:** Die Vorrechnungen stehen als Abzug auf Belegebene (BG-20) plus Verweis (BG-3) im XML. Das ist gültig und betragsgleich mit dem PDF; manche Empfängersysteme buchen einen BG-20-Abzug aber als Preisnachlass. Steuerart und Satz der Abzüge folgen immer dem Dokument (`ZugferdRechnungMapper`, `ZugferdErstellService`), nicht der einzelnen Vorrechnung: Regelbesteuerung mit dem Satz der Schlussrechnung, Kleinunternehmer Kategorie E und § 13b Kategorie AE, beide mit 0 %.
  **Offene Frage für den Steuerberater:** Wie sollen bereits gestellte Abschlagsrechnungen in der Schlussrechnung stehen – als Abzug je Vorrechnung mit Verweis (BG-20 und BG-3, so ist es heute), als negative Positionen je Vorrechnung oder als „bereits gezahlt“ (BT-113)? Bis zur Antwort bleibt es beim Abzug.
  Der PDF-Hinweis auf die in den Vorrechnungen enthaltene Umsatzsteuer (§14 Abs. 5 UStG) steht nicht im XML.
- **Mehrere Vorrechnungs-Verweise (BG-3):** Der Mustang-Validator (ZUGFeRD 2.3.3) akzeptiert sie. Ältere CII-Fassungen (ZUGFeRD 2.1/2.2) erlauben nur einen – mit dem KoSIT-Validator noch nicht gegengeprüft.
- **Dokumentart:** Abschlags- und Schlussrechnung laufen als 380; die Bau-Codes 875/877 wären genauer.
- **Leistungsdatum nicht eingetragen:** Das XML nennt dann das Rechnungsdatum (BT-72). Ein PDF mit Briefvorlage zeigt an `{{LEISTUNGSDATUM}}` dagegen nichts; der Server lehnt das Buchen deshalb nicht ab.
- **XRechnung (reines XML für Behörden)** wird nicht erzeugt.

---

## 6. Datenmodell (`ZugferdDaten`)

### 6.1 Hauptfelder

| Feld | Typ | Beschreibung |
|---|---|---|
| `geschaeftsdokumentart` | `String` | Dokumenttyp (Rechnung, Gutschrift, Auftragsbestätigung etc.) |
| `typeCode` | `String` | Roher UNTDID-1001-Code aus der XML (nur beim Lesen) |
| `rechnungsnummer` | `String` | Rechnungsnummer |
| `rechnungsdatum` | `LocalDate` | Rechnungsdatum |
| `leistungsdatum` | `LocalDate` | Tag der Leistung (BT-72) oder Beginn des Zeitraums (BT-73); nur beim Erstellen |
| `leistungsdatumBis` | `LocalDate` | Ende des Zeitraums (BT-74); `null` = einzelner Tag; nur beim Erstellen |
| `faelligkeitsdatum` | `LocalDate` | Fälligkeitsdatum |
| `zahlungsbedingung` | `String` | Zahlungsbedingung ohne Fälligkeit, etwa „Keine Zahlung fällig.“ (nur beim Erstellen) |
| `betrag` | `BigDecimal` | Bruttobetrag (nur beim Lesen) |
| `betragNetto` | `BigDecimal` | Nettobetrag (nur beim Lesen) |
| `mwstSatz` | `BigDecimal` | MwSt-Satz: beim Lesen als Anteil (0.19), beim Erstellen in Prozent (19) |
| `kundenName` | `String` | Kundenname |
| `kundennummer` | `String` | Kundennummer |
| `kundenStrasse`, `kundenAdresszusatz`, `kundenPlz`, `kundenOrt`, `kundenLand` | `String` | Käuferanschrift; `kundenLand` als ISO-Code, leer = DE |
| `email`, `anrede` | `String` | Kontaktangaben |
| `bestellnummer` | `String` | Eigene Bestellnummer |
| `referenzNummer` | `String` | Referenz des Lieferanten |
| `bereitsGezahlt` | `Boolean` | Laut XML bereits bezahlt |
| `skontoProzent` | `BigDecimal` | Skonto-Prozentsatz, beim Erstellen `null` = kein Skonto |
| `skontoTage` | `Integer` | Skontotage |
| `nettoTage` | `Integer` | Netto-Zahlungsziel |
| `referenzDokumentId`, `mahnstufe` | `Long`, `String` | Für Mahnungen (`service/mahnwesen/MahnungAblage`) |
| `artikelPositionen` | `List<ZugferdArtikelPosition>` | Einzelpositionen |
| `abzuege` | `List<ZugferdAbzug>` | Abzüge auf die ganze Rechnung (nur beim Erstellen) |
| `vorrechnungen` | `List<ZugferdBelegverweis>` | Verweise auf vorausgegangene Rechnungen, BG-3 (nur beim Erstellen) |

### 6.2 Hilfstypen

`record ZugferdAbzug(String grund, BigDecimal betragNetto, BigDecimal mwstSatz)` – Abzug auf Belegebene (BG-20), bei negativem Betrag Zuschlag (BG-21). Ohne Grund steht „Nachlass“ bzw. „Zuschlag“, ohne Satz gilt der Satz der Rechnung.

`record ZugferdBelegverweis(String nummer, LocalDate datum)` – Verweis auf eine vorausgegangene Rechnung (BG-3: BT-25, BT-26).

---

## 7. API-Referenz

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/dokument-generator/zugferd-pruefung` | Firmendaten für E-Rechnung prüfen (204 oder 422) |
| `POST` | `/api/dokument-generator/zugferd-pdf` | ZUGFeRD-PDF aus dem Dokument-Editor erzeugen; `400` bei anderer Dokumentart oder Entwurf (Abschnitt 1.3) |
| `GET` | `/api/lieferanten/{lieferantId}/dokumente/{dokumentId}/original-xml` | Original-XML einer eingegangenen E-Rechnung herunterladen (immer als Download) |
| `POST` | `/api/lieferanten/{id}/dokumente/lesefassung` | Vorschau: XML hochladen, Lesefassung als PDF zurück; speichert nichts |
| `POST` | `/api/emails/admin/backfill-xml-to-pdf` | Nachlauf für den Altbestand (nur Admin) |

---

## 8. Services-Übersicht

| Klasse | Verantwortung |
|---|---|
| `ZugferdErstellService` | ZUGFeRD-Hybrid-PDF erstellen (Mustang-Bibliothek), Firmendaten prüfen |
| `ERechnungErlaubnis` | Für welche Dokumentarten es eine E-Rechnung gibt, nie aus einem Entwurf |
| `ZugferdRechnungMapper` | Editor-Daten (`RechnungDto`) → `ZugferdDaten`, Beträge wie im PDF |
| `EinheitenCode` | Einheit aus dem Editor → UN/ECE-Code |
| `RabattRechner` | Rabattbetrag und Rabatt-Text („Rabatt 2,5 %“) für PDF und E-Rechnung |
| `ZugferdExtractorService` | ZUGFeRD-Daten aus eingehenden PDFs extrahieren |
| `DokumentAnalyseService` | Auslese-Kette ZUGFeRD → XML → KI für Lieferanten-Dokumente |
| `service/dokumentanalyse/ERechnungDatenLeser` | Geschäftsdaten aus ZUGFeRD-PDF oder XML, für den Beleg und für die Import-Vorschau |
| `ERechnungLesefassung` | XML-E-Rechnung → lesbares PDF mit Vermerk auf jeder Seite |
| `AnhangPaarung` | Welche PDF einer Mail gehört zur XML (Dateiname, PDF-Text, genau ein Paar) |
| `ERechnungBelegDateien` | Anzeige-Datei, Original-XML und Lesefassung am Beleg setzen; Lesefassung durch späteres PDF ersetzen; Dateien eines Doppels übernehmen |
| `ERechnungNachlauf` | Altbestand blockweise umstellen, alte `urn:`-Nummern berichtigen |
| `ERechnungLinks` | Download-Link und Dateiname der Original-XML |
| `PdfAiExtractorService` | Liest hochgeladene Scans am Projekt per KI aus, um sie zu benennen (KI-Anbieter aus den Einstellungen, Ausweichlösung Ollama) |
| `RechnungPdfService` | Erzeugt das sichtbare PDF, in das das XML eingebettet wird |
