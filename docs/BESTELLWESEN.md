# Bestellwesen – Bedarf, Bestellungen, Bestell-PDF

> **Stand:** Oktober 2026

## Übersicht

Dieses Dokument beschreibt den Einkauf im Programm – vom Material, das ein Projekt braucht, über die Bestellung beim Lieferanten bis zur Lieferantenrechnung, die die Kosten ins Projekt bringt.

Unter **Projektmanagement › Einkauf** gibt es zwei Seiten. Im Menü steht derzeit nur **Bestellungen**, die Seite **Bedarf** ist noch nicht freigegeben (siehe „Noch nicht freigegeben“ unten):

| Menüpunkt | Seite (Überschrift) | Wofür |
|---|---|---|
| **Bedarf** (`/bestellungen/bedarf`, ausgeblendet) | „Bestellungen“ – „Offene Bestellungen nach Lieferanten verwalten und versenden.“ | Material, das für Projekte noch bestellt werden muss. Von hier kommt das Bestell-PDF für den Lieferanten. |
| **Bestellungen** (`/bestellungen`) | „BESTELLUNGEN“ – „Angefragt, bestellt, geliefert – und was noch abgerechnet werden muss. Alles an einem Ort.“ | Die Unterlagen der Lieferanten (Angebot, Auftragsbestätigung, Lieferschein, Werkstoffzeugnis, Rechnung) als Kette. Hier werden Rechnungen Projekten oder Kostenstellen zugeordnet (Abschnitt 7). |

### Noch nicht freigegeben

Das Bestellen aus dem Programm ist fachlich noch nicht fertig. Die Schalter dafür liegen zentral in `react-pc-frontend/src/lib/freigaben.ts`:

| Schalter | Wirkung bei `false` (Stand heute) |
|---|---|
| `BESTELLBEDARF_AKTIV` | Kein Menüpunkt „Bedarf“. Die Adresse `/bestellungen/bedarf` leitet auf `/bestellungen` um, und die KI-Hilfe verlinkt die Seite nicht. Die Seite selbst (`BestellungEditor`) bleibt im Code. Positionen mit „Bestellen“ entstehen im Projekt weiterhin, sie sind nur nicht als Liste je Lieferant zu sehen. |
| `BESTELLANFRAGE_PER_EMAIL_AKTIV` | Kein Knopf „E-Mail“ je Lieferant auf der Seite „Bedarf“ (Abschnitt 4.2). |

Bei der Freigabe von „Bedarf“ außerdem den KI-Hilfe-Prompt wieder ergänzen (`src/main/resources/kihilfe/hinweistext.md`: Menüpunkt unter „Einkauf“ und Zeile in der Linkliste).

**Vor der Freigabe zu klären:** Bringt ein Lieferanten-Angebot einen neuen Preis, legt `OfferPriceService` einen neuen Preisstand an und schreibt den Preis je Einheit in `preisProStueck` der offenen Positionen. Die Positionen zeigen aber weiter auf den alten Preisstand (`lieferantenArtikelPreis`), und der hat in Anzeige, Nachkalkulation und beim Abhaken Vorrang (Abschnitt 3.2). Deshalb wirkt der Angebotspreis heute nur bei offenen Positionen ohne Preisstand. Ob offene Positionen auf den Angebotspreis umgehängt werden sollen oder bis zum Abhaken beim Kalkulationspreis bleiben, ist noch nicht entschieden.

### So geht's (Kurzfassung)

1. **Material ins Projekt eintragen:** Projekt öffnen → Knopf **„Artikel aus Lager“** → im Fenster „Artikel aus Lager hinzufügen“ Artikel suchen, Menge eintragen und je Artikel wählen: **„Lager“** (kommt aus dem eigenen Lager) oder **„Bestellen“** (muss noch bestellt werden).
2. **Bestellen** (noch nicht freigegeben, siehe oben): Alles mit „Bestellen“ steht danach unter **Einkauf › Bedarf**, sortiert nach Lieferant. Je Lieferant gibt es den Knopf **„PDF“** (Bestell-PDF ansehen). Den Versand an den Lieferanten erledigt man vorerst selbst, die Bestellanfrage per E-Mail aus dem Programm ist noch nicht freigegeben (Abschnitt 4.2).
3. **Abhaken:** Ist die Ware bestellt, das Häkchen in der Spalte **„Bestellt“** setzen. Die Position verschwindet aus dem Bedarf, ihr Preis wird festgeschrieben.
4. **Rechnung zuordnen:** Auftragsbestätigung, Lieferschein und Rechnung des Lieferanten kommen meist per E-Mail und erscheinen unter **Einkauf › Bestellungen**. Liegt die Rechnung vor, steht die Bestellung im Reiter „Rechnung zuordnen“ – mit **„Projekten zuordnen“** landen die Kosten im Projekt.

---

## 1. Bedarf (offene Bestellungen)

### 1.1 Prinzip

Material kommt über das Projekt in den Bedarf: Der Projekt-Dialog „Artikel aus Lager hinzufügen“ legt je gewähltem Artikel eine Position `ArtikelInProjekt` an (`ProjektManagementService.fuegeArtikelMaterialkosten`, `POST /api/projekte/{projektID}/materialkosten/artikel`). Lieferant und Preis stammen vom günstigsten Anbieter mit aktuellem Preisstand – genau dem, der in der Trefferliste danebensteht.

| Auswahl im Dialog | `ausLager` | `bestellt` | Folge |
|---|---|---|---|
| „Lager“ (Vorgabe) | `true` | `true` | Erscheint **nicht** im Bedarf, zählt sofort als Materialkosten des Projekts |
| „Bestellen“ | `false` | `false` | Erscheint im Bedarf, bis jemand „Bestellt“ abhakt |

Die Bedarfsliste zeigt alle Positionen mit `bestellt = false` (`ArtikelInProjektRepository.findByBestelltFalseOrderByLieferant_LieferantennameAscProjekt_BauvorhabenAsc`).

### 1.2 Entity `ArtikelInProjekt`

| Feld | Typ | Beschreibung |
|---|---|---|
| `id` | `Long` | Primärschlüssel |
| `projekt` | `Projekt` (FK, Pflicht) | Zugehöriges Projekt |
| `artikel` | `Artikel` (FK, Pflicht) | Zugehöriger Artikel |
| `lieferant` | `Lieferanten` (FK) | Lieferant für die Bestellung |
| `lieferantenArtikelPreis` | `LieferantenArtikelPreise` (FK) | Preisstand aus der Preishistorie, mit dem kalkuliert wurde; wird beim Abhaken gelöst |
| `stueckzahl` | `Integer` | Anzahl Stück |
| `meter` | `BigDecimal` | Gesamtlänge in Metern (bei Profilen Stückzahl × Länge je Stück) |
| `kilogramm` | `BigDecimal` | Gesamtgewicht in Kilogramm |
| `preisProStueck` | `BigDecimal` (4 Nachkommastellen) | Zwei Bedeutungen: Preis **je Einheit** (offene Position, Lagerware) oder eingefrorener **Gesamtpreis** (abgehakte Bestellung), siehe `ArtikelGesamtpreis.fuer` (`service/nachkalkulation/`) |
| `hinzugefuegtAm` | `LocalDate` | Tag, an dem die Position ins Projekt kam |
| `bestellt` | `boolean` | `false` = steht im Bedarf; `true` = bestellt oder aus dem Lager |
| `ausLager` | `boolean` | Ware kam aus dem eigenen Lager |
| `bestelltAm` | `LocalDate` | Datum des Abhakens (bei Lagerware leer) |
| `schnittForm`, `anschnittWinkelLinks`, `anschnittWinkelRechts` | `String` | Zuschnitt (Schnittbild, Winkel) – nur bei Artikeln aus den dafür freigegebenen Hauptkategorien |
| `kommentar` | `String` | Optionaler Kommentar |

---

## 2. Gruppierung

### 2.1 Nach Lieferant

Die Seite **Bedarf** zeigt je Lieferant eine Karte. Im Kopf stehen der Name, die Zahl der Projekte, die Zahl der Positionen und – wenn vorhanden – das Gesamtgewicht in kg. Die Tabelle hat die Spalten „Bestellt“, „Projektnummer“, „Projekt“, „Kunde“, „Artikelnummer“, „Produkt“, „Produkttext“, „Kommentar“, „Werkstoff“, „Kategorie“ und „Menge“. Die Positionen sind innerhalb eines Lieferanten nach Bauvorhaben sortiert; im Bestell-PDF werden sie nach Bauvorhaben gruppiert.

Zwei Sondergruppen:

- **„Werkstoffe“:** Artikel, deren Hauptkategorie die Werkstoff-Kategorie ist (fest Kategorie-ID 1), landen unabhängig vom Lieferanten in einer gemeinsamen Gruppe „Werkstoffe“. Die Menge steht dort in Metern.
- **„Ohne Lieferant“:** Positionen ohne Lieferant.

Für beide Sondergruppen ist der Knopf „PDF“ ausgegraut, weil kein einzelner Lieferant dahintersteht.

### 2.2 Beispiel

```
Lieferant: Schrauben Schmidt (1 Projekt · 2 Positionen)
   └── Projekt A: Dachsanierung
        ├── Sechskantschrauben M12 – 200 Stück
        └── Unterlegscheiben M12 – 200 Stück

Werkstoffe (2 Projekte · 3 Positionen · 245,00 kg)
   ├── Projekt A: Dachsanierung
   │    ├── Flachstahl 40×5mm – 12 m
   │    └── Rundrohr 48,3×3,2mm – 50 m
   └── Projekt B: Carport
        └── Winkelstahl 50×50×5mm – 8 m
```

---

## 3. Preisberechnung nach Verrechnungseinheit

### 3.1 Verrechnungseinheiten (`Verrechnungseinheit`-Enum)

| Enum-Wert | Anzeigename | Berechnung beim Abhaken |
|---|---|---|
| `KILOGRAMM` | Kilogramm | `Preis × kilogramm` |
| `LAUFENDE_METER` | Laufende Meter | `Preis × meter` |
| `QUADRATMETER` | Quadratmeter | `Preis × meter` (das Feld `meter` trägt hier die Fläche) |
| `STUECK` | Stück | `Preis × stueckzahl` |

### 3.2 Endpreis-Berechnung

Beim Setzen von „Bestellt“ rechnet `BestellungService.setBestellt` den Gesamtpreis aus:

```
Gesamtpreis = Preis des hinterlegten Preisstands × Menge (in der Verrechnungseinheit des Artikels)
```

Der Gesamtpreis wird in `preisProStueck` gespeichert und damit eingefroren; der Bezug auf den Preisstand (`lieferantenArtikelPreis`) wird gelöst. Spätere Preisänderungen des Lieferanten ändern die abgehakte Position nicht mehr. Fehlt die Menge in der passenden Einheit, wird der Einzelpreis ohne Multiplikation übernommen. Hängt an der Position kein Preisstand, ändert das Abhaken am Preis nichts.

**Beispiele:**

| Artikel | VE | Einzelpreis | Menge | Gesamtpreis |
|---|---|---|---|---|
| Flachstahl 40×5mm | kg | 1,80 €/kg | 120 kg | 216,00 € |
| Rundrohr 48,3mm | lfd. m | 12,50 €/m | 50 m | 625,00 € |
| Trapezblech | m² | 18,00 €/m² | 45 m² | 810,00 € |
| Schrauben M12 | Stück | 0,35 €/Stk | 200 Stk | 70,00 € |

---

## 4. Bestellvorgang

### 4.1 Ablauf

```
Projekt: „Artikel aus Lager“ → Auswahl „Bestellen“
    │
    ▼
Bedarf (bestellt = false)
    │
    ├── „PDF“    → Bestell-PDF für diesen Lieferanten
    │   („E-Mail“ → „Bestellung an <Lieferant> senden“: noch ausgeblendet, siehe 4.2)
    │
    ▼
Häkchen „Bestellt“ (PATCH /api/bestellungen/{id}?bestellt=true)
    │
    ├── Gesamtpreis berechnen und einfrieren
    ├── bestellt = true, bestelltAm = heute
    │
    ▼
Position verschwindet aus dem Bedarf
```

In der Oberfläche verschwindet die Position nach dem Abhaken sofort aus der Liste. Zurücknehmen geht nur über die API (`bestellt=false`): Die Position steht dann wieder im Bedarf, `bestelltAm` wird geleert und der Preis auf den Preis je Einheit zurückgerechnet (siehe unten).

Beim Abhaken wird der Endpreis in `preisProStueck` **eingefroren** (Einzelpreis × Menge) und der Preisbezug (`lieferantenArtikelPreis`) gelöst. Grundlage ist der hängende Preisstand, sonst der festgehaltene Einzelpreis.

**„Bestellt“ zurücknehmen:** Der eingefrorene Endpreis wird wieder auf den Preis je Einheit zurückgerechnet (Endpreis ÷ Menge, 4 Nachkommastellen). Sonst würde die Projektansicht die Summe ein zweites Mal mit der Menge multiplizieren. Bei Menge 0 bleibt der Wert stehen. Lässt sich die Summe nicht glatt teilen (z. B. 100 € ÷ 3), entsteht beim erneuten Abhaken ein Rundungsrest im Cent-Bruchteil (33,3333 × 3 = 99,9999).

**Sonderfälle:**
- Wiederholtes Abhaken bzw. Zurücknehmen (Doppelklick) ändert nichts mehr.
- Lagerware (`ausLager`) trägt immer den Preis je Einheit und wird nie umgerechnet.
- Der Preis-Import aus Lieferanten-Angeboten (`OfferPriceService`) schreibt bei offenen Positionen ebenfalls den Preis je Einheit, nicht die Summe.

### 4.2 Bestellung per E-Mail (noch nicht freigegeben)

Die Bestellanfrage per E-Mail ist fachlich noch nicht fertig. Der Knopf **„E-Mail“** je Lieferant ist deshalb ausgeblendet (`BESTELLANFRAGE_PER_EMAIL_AKTIV = false` in `react-pc-frontend/src/lib/freigaben.ts`). Das vorbereitete Fenster „Bestellung an <Lieferant> senden“ (`BestellungEmailModal` in `react-pc-frontend/src/features/bestellungen/bedarf/`) sieht so aus:

- **Empfänger:** die beim Lieferanten hinterlegten E-Mail-Adressen; über „Andere E-Mail eingeben...“ auch eine neue Adresse. Nach dem Senden an eine neue Adresse fragt das Programm „E-Mail-Adresse speichern?“ und legt sie auf Wunsch beim Lieferanten ab.
- **CC**, **Von** (Absender-Adresse), **Betreff** (Vorschlag „Bestellanfrage: <Lieferant>“) und **Nachricht** mit Signatur. Der vorbelegte Text bittet um ein Angebot für die angehängten Positionen – vor dem Senden anpassen, wenn direkt bestellt werden soll.
- **„Automatisch angehängt: Bestellungs-PDF“** – das PDF aus Abschnitt 5; weitere Dateien lassen sich zusätzlich anhängen.
- Gesendet wird über den normalen E-Mail-Versand (`POST /api/emails/send`), die Mail ist danach im E-Mail-Center beim Lieferanten zu finden.

Das Senden setzt **nicht** automatisch „Bestellt“ – das Häkchen setzt man selbst, wenn die Bestellung wirklich raus ist.

### 4.3 Service-Methoden

| Methode | Beschreibung |
|---|---|
| `BestellungService.findeOffeneBestellungen()` | Alle Positionen mit `bestellt = false`, sortiert nach Lieferant und Bauvorhaben, als `BestellungResponseDto` |
| `BestellungService.setBestellt(id, bestellt)` | Position als bestellt/unbestellt markieren, beim Abhaken Gesamtpreis einfrieren |
| `BestellungPdfService.generatePdfForLieferant(lieferantId)` | Bestell-PDF für einen Lieferanten |
| `BestellungPdfService.generatePdfForProjekt(projektId)` | Bestell-PDF der Werkstoffe eines Projekts |

---

## 5. Bestell-PDF (`BestellungPdfService`)

### 5.1 Aufbau (je Lieferant)

Das PDF ist A4 quer und enthält:

- **Kopf:** Firmenlogo (aus Vorlagen & Stammdaten → Firma; ohne Logo bleibt der Kopf leer).
- **Farben:** Überschrift „Bauvorhaben: …“ und Tabellenkopf in der Firmenfarbe, ohne hinterlegte Farbe im bisherigen Rot (#dc2626); die Wechselzeilen bleiben grau.
- **Hinweistext:** je Auftrag eine eigene Rechnung, Lieferungen möglichst zusammenfassen, Zuschnitte auf die Lagerlängen optimieren.
- **Je Bauvorhaben eine Tabelle** („Bauvorhaben: <Name>“) mit den Spalten Projektnummer, Kunde, Artikelnummer, Produkt, Produkttext, Form (Schnittbild-Symbol), Winkel L, Winkel R, Kommentar, Werkstoff, Kategorie, Menge.

Bei Werkstoffen steht die Menge als „<Stück> Stk à <Länge> mm (Gesamt: <Meter> m)“.

Lieferantenadresse, Bestelldatum oder ein Fußbereich mit Lieferbedingungen sind **nicht** Teil des PDFs.

### 5.2 Variante je Projekt

`generatePdfForProjekt` erzeugt ein PDF nur mit den offenen **Werkstoffen** eines Projekts, gruppiert nach Kategorie (Spalten Artikelnummer, Produkt, Produkttext, Form, Winkel L, Winkel R, Werkstoff, Kommentar, Menge). Der Endpunkt besteht, die Oberfläche bietet ihn derzeit nicht an.

---

## 6. Materialkosten im Projekt

### 6.1 Was zählt

In der Projektansicht setzen sich die Materialkosten so zusammen:

```
Materialkosten = manuell erfasste Materialkosten
               + Artikel aus dem Lager (ausLager = true)
               + zugeordnete Lieferantenrechnungen (Projektanteile)
```

Bestellte Positionen zählen **nicht** in die Materialkosten. Sie stehen in der Liste „Artikel aus Lager“ mit blassem Preis und dem Vermerk **„kommt per Rechnung“**: Ihre Kosten kommen später über die Lieferantenrechnung ins Projekt (Abschnitt 7). Beides zu zählen hieße doppelt zählen.

### 6.2 Kilogramm-Berechnung

Das Gewicht wird beim Hinzufügen ins Projekt berechnet: bei Werkstoffen mit hinterlegter Masse je Meter als `Masse × Gesamtlänge`, bei Artikeln mit Verrechnungseinheit Kilogramm aus der eingegebenen Menge. Die Bedarfsseite summiert die kg je Lieferant. Das Feld `gesamtKilogramm` der API-Antwort enthält die Summe aller offenen Positionen (über alle Lieferanten) oder `null`, wenn keine Position ein Gewicht hat.

---

## 7. Bestellübersicht (Einkauf › Bestellungen)

Die Bestellübersicht baut aus den Lieferanten-Dokumenten Ketten wie `Angebot → Auftragsbestätigung → Lieferschein (+ Werkstoffzeugnis) → Rechnung`. Wie Dokumente erkannt und verknüpft werden, steht in [LIEFERANTEN_DOKUMENTEN.md](LIEFERANTEN_DOKUMENTEN.md).

### 7.1 Reiter

| Reiter | Was steht drin |
|---|---|
| **Angebote** | „Angebote von Lieferanten, zu denen noch keine Bestellung kam.“ Ältere stehen zugeklappt unter „Ältere Angebote ohne Bestellung“. |
| **Bestellt** | „Bestellt oder geliefert, die Rechnung fehlt noch.“ Oben steht, was „Seit über 2 Monaten keine Rechnung“ hat, darunter das Aktuelle. |
| **Rechnung zuordnen** | „Die Rechnung ist da. Ordne die Kosten einem Projekt oder einer Kostenstelle zu.“ |
| **Vergangene** (rechts, ohne Zahl) | Alles, woran nichts mehr zu tun ist: jede Rechnung ist zugeordnet, fürs Lager oder abgelegt – oder die ganze Bestellung ist abgelegt. Filter: Zeitraum, Lieferant und Abschluss. |

Die ersten drei Reiter zeigen nur, was noch zu tun ist. Bei „Vergangene“ steht an jeder Bestellung, warum sie dort ist:

| Abschluss | Bedeutung |
|---|---|
| **Bezahlt** (`BEZAHLT`) | Es gibt mindestens eine Rechnung, und alle Rechnungen sind als bezahlt markiert. |
| **Zugeordnet** (`ZUGEORDNET`) | Es gibt mindestens eine Rechnung, und jede gehört zu einem Projekt oder einer Kostenstelle oder ist eine Lagerbestellung. |
| **Abgelegt** (`ABGELEGT`) | Keins von beiden: Jemand hat sie von Hand abgelegt. |

„Bezahlt“ und „zugeordnet“ können zusammen gelten. „Bezahlt“ allein macht eine Bestellung nicht vergangen: Eine bezahlte Rechnung ohne Projekt oder Kostenstelle bleibt unter „Rechnung zuordnen“, bis sie zugeordnet oder abgelegt ist. Der Zeitraum gilt für das neueste Datum der Bestellung (Belegdatum, sonst Eingang), beide Tage eingeschlossen.

Das Suchfeld über den Reitern durchsucht alle Bestellungen nach Lieferant, Nummer, Betrag oder Datum. Die Treffer stehen in zwei Abschnitten, „Laufend“ und „Vergangene“.

### 7.2 Was man an einer Bestellung sieht und tun kann

Rechts über den Bestellungen steht der Schalter **„Karten | Liste“**. Beide Ansichten zeigen dieselben Bestellungen mit denselben Knöpfen, in allen Reitern und in der Suche. Die Wahl merkt sich der Browser, Standard sind Karten. Zugeklappt stehen da: Lieferant, Betrag, letzte Bewegung, Lieferung, die Belegnummern je Schritt (Angebot, Bestellt, Geliefert, Rechnung) und der Knopf für den nächsten Schritt. Alles Seltene steckt hinter den drei Punkten.

- **Lieferung** (Reiter „Bestellt“ und Suche nach Laufendem): „Kommt voraussichtlich Do, 15.10.2026, in 5 Tagen“, „Sollte da sein seit Di, 06.10.2026, 5 Tage überfällig“, „Geliefert am 30.09.2026“, „Termin war Di, 01.09.2026“ (Termin vorbei, Rechnung da, aber kein Lieferschein: vermutlich geliefert, nur nicht sicher) oder „Kein Termin bekannt“. Eine Auftragsbestätigung steht aus, solange kein Lieferschein mit ihr verbunden ist, direkt oder über eine Rechnung, an der nur diese eine Auftragsbestätigung hängt. Hängt die Lieferung nur an einer alten Version und ist die neue danach geschrieben, mit späterem Termin, steht sie weiter aus. Was noch kommt, steht vorne, dazu „weiterer Termin 22.10.2026“ und „ein Teil kam am 30.09.2026“. „Überfällig“ steht nur da, wenn jeder Lieferschein und jede Rechnung klar zu einer anderen Auftragsbestätigung gehört. Kommt zugleich noch etwas, steht das Kommende vorne und daneben „1 Lieferung fehlt seit 05.10.2026“. Kalenderwochen sind als Montag gespeichert: Fällt der Termin auf einen Montag, heißt es bis Freitag „Erwartet seit“, überfällig ist er erst ab Samstag, dann ohne Zahl der Tage. Bei mehreren Lieferscheinen heißt es „Zuletzt geliefert am“ mit der Anzahl.
- **Welche Belege zählen:** Angebote und Auftragsbestätigungen mit gleicher Nummer sind geänderte Fassungen: Die neueste gilt, die anderen heißen „Alte Version“ und zählen nicht mit. Verschiedene Nummern zählen beide. Schickt der Lieferant eine geänderte Fassung mit gleicher Nummer per E-Mail oder kommt sie über den Import, wird sie bisher als Doppel übersprungen: Es bleibt vorerst die erste stehen, auch mit dem alten Betrag; den Liefertermin ändert man von Hand (Lieferant, Reiter „Dokumente“, Stift am Beleg, Feld „Liefertermin“). Einzeln abgelegte Angebote und Auftragsbestätigungen zählen nicht mit, abgelegte Rechnungen, Gutschriften und Lieferscheine schon.
- **Betrag:** alle Rechnungen zusammen minus Gutschriften, sonst die Auftragsbestätigungen, sonst das neueste Angebot („laut älterem Angebot“, wenn auf dem neuesten kein Betrag steht), sonst die Lieferscheine. Nennt kein Beleg einen Betrag, steht dort „Betrag unbekannt“. Darunter steht die Herkunft („laut 2 Rechnungen, 1 Gutschrift“) und „1 Betrag fehlt“, wenn die Summe unvollständig ist. Eine Gutschrift ohne Rechnung wird nicht abgezogen.
- **Belegnummern:** Ein Klick öffnet den Beleg. Zwei Belege einer Art stehen beide da, ab drei der neueste und „+2“ für die übrigen; der Knopf klappt die Bestellung auf. Gutschriften stehen beim Schritt „Rechnung“, zählen aber nicht als Rechnung.
- **Aufklappen** („2 Belege, 4 Artikel“, ohne bekannte Artikelzahl „Mehr anzeigen“): alle Belege nach Art, neuester oben, mit Datum, Betrag, Liefertermin und „abgelegt“, dazu die ausgelesenen Artikel (`positionenAnzahl`) je Beleg. Gezählt werden die Artikel nur einer Belegart, weil Auftragsbestätigung, Lieferschein und Rechnung dieselben nennen. Mehrere Bestellungen können gleichzeitig offen sein.
- **Gefundene Rechnung** (Reiter „Bestellt“): Das Programm schlägt die wahrscheinlichste Rechnung vor. „passt sicher“ steht dort nur, wenn sie gut passt, keine andere genauso gut passt und sie noch zu keiner anderen Bestellung gehört, sonst „bitte prüfen“. Was übereinstimmt, steht im aufgeklappten Teil. Ein Klick auf die Nummer öffnet das PDF, **„Zuordnen“** hängt sie an die Bestellung.
- **„Rechnung suchen“ / „Rechnung hochladen“:** Fehlt die Rechnung, lässt sie sich selbst aussuchen (Fenster „Rechnung suchen“) oder als Papierrechnung (PDF, JPG, PNG bis 25 MB) hochladen; sie wird beim Lieferanten angelegt und im Hintergrund ausgelesen. „Rechnung suchen“ ist der Hauptknopf, solange es keinen Vorschlag gibt, sonst steht es wie das Hochladen hinter den drei Punkten.
- **„Dokument hinzufügen“** (drei Punkte, nicht bei Angeboten): ein fehlendes Dokument, z. B. ein Werkstoffzeugnis oder einen Lieferschein, nachträglich in die Kette hängen (Fenster „Dokument zur Kette hinzufügen“).
- **„Beleg abhängen“** (drei Punkte): einen Beleg, der nicht dazugehört, von der Bestellung lösen.
- **„Projekten zuordnen“** (Reiter „Rechnung zuordnen“): die Rechnung prozentual, mit festen Beträgen oder Position für Position auf Projekte und Kostenstellen verteilen. Bei Kostenstellen lassen sich Kosten über mehrere Jahre verteilen („Kosten verteilen über …“).
- **„Ablegen“ / „Zurückholen“:** „Ablegen“ (drei Punkte, für alte Angebote und Bestellungen auch gesammelt mit „Alle ablegen“) nimmt eine Bestellung von Hand aus der Arbeitsliste, z. B. ein Angebot, aus dem nichts wurde. Sie steht danach unter „Vergangene“; gelöscht wird nichts, und Zuordnungen und Zahlungen bleiben, wie sie sind. Automatisch legt das Programm nichts ab. „Zurückholen“ hebt das auf; wo die Bestellung dann steht, ergibt sich neu aus ihren Belegen (Rechnung offen → „Rechnung zuordnen“, Rechnung fehlt → „Bestellt“, nur Angebot → „Angebote“). Den Knopf gibt es nur, wenn etwas abgelegt ist und noch nicht alle Rechnungen zugeordnet sind; zugeordnete Bestellungen bleiben unter „Vergangene“. Kommt zu einer abgelegten Bestellung eine neue Rechnung dazu, erscheint sie von selbst unter „Rechnung zuordnen“. Beides gilt nur für Belege, die man selbst sehen darf.

Die Markierung einer Rechnung als **Lagerbestellung** (kein Projekt nötig) gibt es nur über die API (`POST /lagerbestellung/{dokId}`), nicht als Knopf in der Oberfläche.

### 7.3 Gescannte Belege

Ein Beleg aus „Belege & Kasse“ läuft wie ein Dokument aus einer E-Mail, sobald ein Lieferant daran steht:

| Beleg | Wo er steht |
|---|---|
| ohne Lieferant (Tankquittung, Parkschein) | hinter dem Knopf **„Belegkosten zuordnen (n)“** im Seitenkopf; dort bekommt er seine Kostenstelle (Projekte gehen hier nicht) |
| mit Lieferant | in den Reitern oben, je nach Art als Angebot, Auftragsbestätigung, Lieferschein, Rechnung oder Gutschrift. Ohne erkannte Art gilt er als Rechnung |
| Rechnung oder Gutschrift mit Lieferant, noch nicht bezahlt | zusätzlich in Offene Posten › Eingangsrechnungen |

- **Lieferant nachgetragen:** Der Beleg wandert in die Kette. Kostenstellen, die er schon hatte, ziehen mit Prozent, Betrag, Verteilung über Jahre und Beschreibung an das Lieferanten-Dokument um. Die Kosten zählen immer genau einmal.
- **Lieferant entfernt:** Das Dokument verschwindet aus der Kette, der Beleg steht wieder unter „Belegkosten zuordnen“. Ist es schon zugeordnet, genehmigt oder reklamiert, geht das nicht (409).
- **Lieferant oder Art gewechselt:** Das Dokument geht immer mit, auch wenn die Rechnung schon bezahlt ist, und sucht sich seine Kette neu. Dieselben Sperren wie beim Entfernen gelten auch hier.
- **Dasselbe Papier gibt es bei dem Lieferanten schon** (die Mail war schneller): Es entsteht kein zweites Dokument, und der Beleg erscheint auch nicht unter „Belegkosten zuordnen“. Dasselbe Papier heißt: gleiche Nummer, gleiche Art und gleicher Bruttobetrag (gehört nur ein Teil des Bons der Firma, genügt der Firmenanteil oder der volle Betrag); steht auf einem der beiden kein Betrag, zählt das gleiche Datum. Zwei Kassenbons „0815“ über 50 € und 100 € sind also zwei Dokumente.
- **Kosten bei einem Doppel:** Ist das vorhandene Dokument noch nicht zugeordnet, bekommt es die Kostenstellen des Belegs. Sonst fallen sie am Beleg weg. Beides steht im Verlauf des Belegs.
- **Beleg storniert:** Das Dokument verschwindet samt Zuordnung. Kam es auch per E-Mail, bleibt es stehen. Ist die Rechnung genehmigt, geht das Stornieren erst, wenn die Genehmigung zurückgenommen ist (409).
- **Gutschriften** stehen mit Minus in der Kette und mindern die Kosten, auch wenn auf dem Papier kein Minus steht.
- **Beträge** sind der Buchungsbetrag, beim Mischbeleg also nur der Firmenanteil.
- **Vorschlag für die Kostenstelle:** erst der von der KI, dann die beim Lieferanten hinterlegte, dann die in den letzten zwei Jahren bei ihm häufigste. Gespeichert wird nur, was jemand auswählt.
- **Nicht in der Kette:** Privates, Umbuchungen, Kasseneinnahmen, Verworfenes und Stornos.

Code: `service/beleg/BelegKette` (anlegen, nachziehen, entfernen), `BelegkostenZuordnung` (Belege ohne Lieferant), `KostenstellenVorschlag`. Einzelheiten zu Korrekturen und Altbestand: [LIEFERANTEN_DOKUMENTEN.md](LIEFERANTEN_DOKUMENTEN.md), Abschnitt 3.6.

Welche Dokumentarten jemand in der Übersicht sieht, richtet sich nach den Rechten seiner Abteilung (Einstellungen › Reiter „Abteilungen & Rechte“, Spalte „Sehen“); Administratoren sehen alle.

---

## 8. API-Referenz

### 8.1 Bedarf (`/api/bestellungen`)

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/bestellungen/offen` | Alle offenen (unbestellten) Positionen |
| `PATCH` | `/api/bestellungen/{id}?bestellt=true\|false` | Position als bestellt/unbestellt markieren |
| `GET` | `/api/bestellungen/lieferant/{lieferantId}/pdf` | Bestell-PDF für einen Lieferanten (wird von „PDF“ genutzt, später auch vom noch ausgeblendeten E-Mail-Fenster) |
| `GET` | `/api/bestellungen/projekt/{projektId}/pdf` | Bestell-PDF der offenen Werkstoffe eines Projekts |

### 8.2 Bestellübersicht (`/api/bestellungen-uebersicht`)

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Offene Bestellungen (Angebote, Bestellt, Rechnung zuordnen), je Gruppe die neuesten |
| `GET` | `/vergangene` | Vergangene Bestellungen seitenweise, mit Suche, Zeitraum, Lieferant und Abschluss (siehe `API_REFERENZ.md`) |
| `POST` | `/rechnung-verknuepfen` | Rechnung an ein Bestelldokument hängen (auch Teillieferungen und Teilrechnungen) |
| `GET` | `/ketten-vorschlaege` | Passende Dokumente für „Dokument zur Kette hinzufügen“ |
| `POST` | `/ketten-verknuepfen` | Dokument an ein Kettenglied hängen |
| `POST` | `/abhaengen` | „Gehört nicht dazu“: Verknüpfungen eines Dokuments lösen |
| `POST` | `/rechnung-hochladen` | Papierrechnung zu einer Bestellung hochladen |
| `POST` | `/ausblenden`, `/einblenden` | Kette ablegen bzw. zurückholen (setzt `ausgeblendet` an ihren Dokumenten) |
| `GET` | `/geschaeftsdaten/{dokId}` | Geschäftsdaten eines Dokuments lesen; bei einem Scan mit `vorschlagKostenstelle` |
| `POST` | `/zuordnen` | Rechnung anteilig Projekten und Kostenstellen zuordnen |
| `POST` | `/lagerbestellung/{dokId}` | Rechnung als Lagerbestellung markieren |
| `DELETE` | `/zuordnung/{dokId}` | Zuordnung einer Rechnung aufheben |
| `GET` | `/zuordnungen/{dokId}` | Bestehende Zuordnungen eines Dokuments |
| `GET` | `/kostenstellen` | Aktive Kostenstellen |
| `GET` | `/kostenstellen/auswertung` | Jahresauswertung aller Kostenstellen mit Vorjahresvergleich (liegt im `KostenstellenAuswertungController`; Buchungen einer Kostenstelle: `/api/kostenstellen-auswertung/{id}/…`, siehe `API_REFERENZ.md`) |
| `GET` | `/belege-offen` | Belege für „Belegkosten zuordnen“, seitenweise (`seite`, `groesse`, `suche`; siehe `API_REFERENZ.md`) |
| `GET` | `/belegdaten/{belegId}`, `/beleg-zuordnungen/{belegId}` | Eckdaten mit Vorschlag bzw. Kostenstellen eines Belegs |
| `POST` | `/beleg-zuordnen` | Beleg-Kosten auf Kostenstellen verteilen |
| `GET` | `/positionen/{geschaeftsdokumentId}` | Ausgelesene Positionen eines Dokuments |
| `POST` | `/positionen/{id}/auslesen`, `/positionen/{id}/vorschau`, `/positionen/{id}/zuordnen` | Positionen auslesen, Aufteilung berechnen, Positionen zuordnen |

### 8.3 Response-DTO (`BestellungResponseDto`)

| Feld | Beschreibung |
|---|---|
| `id` | ID der Position (`ArtikelInProjekt`) |
| `artikelId` | Artikel-ID |
| `externeArtikelnummer` | Artikelnummer des Lieferanten |
| `produktname` | Artikelname |
| `produkttext` | Artikelbeschreibung |
| `kommentar` | Kommentar der Position |
| `werkstoffName` | Werkstoff-Bezeichnung |
| `kategorieName` | Produktkategorie |
| `rootKategorieId` / `rootKategorieName` | Hauptkategorie (ID 1 = Werkstoffe) |
| `stueckzahl` | Stückzahl (0, wenn leer) |
| `menge` / `einheit` | Angezeigte Menge: bei Werkstoffen mit Länge in „m“, sonst die Stückzahl in „Stück“ |
| `projektId`, `projektName`, `projektNummer`, `kundenName` | Projekt (Bauvorhaben, Auftragsnummer) und Kunde |
| `lieferantId`, `lieferantName` | Lieferant; bei Werkstoffen `null` bzw. „Werkstoffe“ |
| `bestellt`, `bestelltAm` | Bestellstatus |
| `kilogramm` | Gewicht der Position |
| `gesamtKilogramm` | Summe der kg aller offenen Positionen |
| `schnittForm`, `anschnittWinkelLinks`, `anschnittWinkelRechts` | Zuschnitt |

---

## 9. Entitäten-Übersicht

| Entity / Enum | Zweck |
|---|---|
| `ArtikelInProjekt` | Material im Projekt mit Bestell- bzw. Lagerstatus |
| `Verrechnungseinheit` (Enum) | Einheiten: Laufende Meter, Quadratmeter, Kilogramm, Stück |
| `LieferantenArtikelPreise` | Preisstand eines Artikels bei einem Lieferanten (mit Preishistorie) |
| `LieferantDokument` / `LieferantGeschaeftsdokument` | Unterlagen der Lieferanten, Grundlage der Bestellübersicht |

| Service | Verantwortung |
|---|---|
| `BestellungService` | Offene Positionen laden, Bestellstatus setzen, Gesamtpreis einfrieren |
| `BestellungPdfService` | Bestell-PDF je Lieferant bzw. je Projekt |
| `ProjektManagementService` | Material ins Projekt aufnehmen (`fuegeArtikelMaterialkosten`) |
| `BestellungsUebersichtService` | Offene Bestellungen nach Status gruppieren, mit Rechnungsvorschlägen |
| `VergangeneBestellungenService`, `KettenBau`, `KettenBereich` (`service/bestelluebersicht/`) | Vergangene Bestellungen seitenweise; Ketten bilden; Regel, wo eine Kette steht (für „vergangen“ zusätzlich als SQL in `VergangeneKettenSql`) |
| `RechnungsVorschlagService`, `KettenVorschlagService` | Rechnungs- und Dokumentvorschläge für die Ketten |
| `LieferantDokumentZuordnungService` | Kosten einer Rechnung auf Projekte und Kostenstellen verteilen |
| `BelegKette`, `BelegkostenZuordnung`, `KostenstellenVorschlag` (`service/beleg/`) | Gescannte Belege in der Kette bzw. unter „Belegkosten zuordnen“ |
