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
| **Rechnung zuordnen** | Eine Rechnung oder Gutschrift gehört noch zu keinem Projekt und keiner Kostenstelle, ist nicht fürs Lager und nicht abgelegt. |
| **Vergangene** (rechts, ohne Zahl) | Alles, woran nichts mehr zu tun ist: Jede Rechnung und jede Gutschrift ist zugeordnet, fürs Lager oder abgelegt, oder die ganze Bestellung ist abgelegt. Filter: Zeitraum, Lieferant und Abschluss. |

Die ersten drei Reiter zeigen nur, was noch zu tun ist. Bei „Vergangene“ steht an jeder Bestellung, warum sie dort ist:

| Abschluss | Bedeutung |
|---|---|
| **Bezahlt** (`BEZAHLT`) | Es gibt mindestens eine Rechnung, und alle Rechnungen sind als bezahlt markiert. Gutschriften spielen hier keine Rolle. |
| **Zugeordnet** (`ZUGEORDNET`) | Es gibt mindestens eine Rechnung oder Gutschrift, und jede gehört zu einem Projekt oder einer Kostenstelle oder ist eine Lagerbestellung. |
| **Abgelegt** (`ABGELEGT`) | Keins von beiden: Jemand hat sie von Hand abgelegt. |

„Bezahlt“ und „zugeordnet“ können zusammen gelten. „Bezahlt“ allein macht eine Bestellung nicht vergangen: Eine bezahlte Rechnung ohne Projekt oder Kostenstelle bleibt unter „Rechnung zuordnen“, bis sie zugeordnet oder abgelegt ist. Kommt zu einer vergangenen Bestellung eine Gutschrift, steht die Bestellung wieder unter „Rechnung zuordnen“. Einen Stichtag gibt es nicht: Auch ältere Gutschriften ohne Zuordnung stehen dort. Eine Gutschrift ohne Rechnung und ohne Bestellung steht für sich; ist sie erledigt, ist sie vergangen. Die Regel steht zweimal gleichlautend, in `KettenBereich` (Java) und `VergangeneKettenSql` (Datenbank); `VergangeneKettenTestfaelle` prüft beide gegeneinander. Der Zeitraum gilt für das neueste Datum der Bestellung (Belegdatum, sonst Eingang), beide Tage eingeschlossen.

Das Suchfeld über den Reitern durchsucht alle Bestellungen nach Lieferant, Nummer, Betrag oder Datum. Die Treffer stehen in zwei Abschnitten, „Laufend“ und „Vergangene“.

### 7.2 Was man an einer Bestellung sieht und tun kann

Rechts über den Bestellungen steht der Schalter **„Karten | Liste“**. Beide Ansichten zeigen dieselben Bestellungen mit denselben Knöpfen, in allen Reitern und in der Suche. Die Wahl merkt sich der Browser, Standard sind Karten. Zugeklappt stehen da: Lieferant, Betrag, letzte Bewegung, Lieferung, die Belegnummern je Schritt (Angebot, Bestellt, Geliefert, Rechnung) und der Knopf für den nächsten Schritt. Alles Seltene steckt hinter den drei Punkten.

- **Lieferung** (Reiter „Bestellt“ und Suche nach Laufendem): „Kommt voraussichtlich Do, 15.10.2026, in 5 Tagen“, „Sollte da sein seit Di, 06.10.2026, 5 Tage überfällig“, „Geliefert am 30.09.2026“, „Termin war Di, 01.09.2026“ (Termin vorbei, Rechnung da, aber kein Lieferschein: vermutlich geliefert, nur nicht sicher) oder „Kein Termin bekannt“. Eine Auftragsbestätigung steht aus, solange kein Lieferschein mit ihr verbunden ist, direkt oder über eine Rechnung, an der nur diese eine Auftragsbestätigung hängt. Hängt die Lieferung nur an einer alten Version und ist die neue danach geschrieben, mit späterem Termin, steht sie weiter aus. Was noch kommt, steht vorne, dazu „weiterer Termin 22.10.2026“ und „ein Teil kam am 30.09.2026“. „Überfällig“ steht nur da, wenn jeder Lieferschein und jede Rechnung klar zu einer anderen Auftragsbestätigung gehört. Kommt zugleich noch etwas, steht das Kommende vorne und daneben „1 Lieferung fehlt seit 05.10.2026“. Kalenderwochen sind als Montag gespeichert: Fällt der Termin auf einen Montag, heißt es bis Freitag „Erwartet seit“, überfällig ist er erst ab Samstag, dann ohne Zahl der Tage. Bei mehreren Lieferscheinen heißt es „Zuletzt geliefert am“ mit der Anzahl.
- **Welche Belege zählen:** Angebote und Auftragsbestätigungen mit gleicher Nummer sind geänderte Fassungen: Die neueste gilt, die anderen heißen „Alte Version“ und zählen nicht mit. Verschiedene Nummern zählen beide, bis jemand bestätigt, dass eine die andere ersetzt (Abschnitt 7.3). Einzeln abgelegte Angebote und Auftragsbestätigungen zählen nicht mit, abgelegte Rechnungen, Gutschriften und Lieferscheine schon.
- **Betrag:** alle Rechnungen zusammen minus Gutschriften, sonst die Auftragsbestätigungen, sonst das neueste Angebot („laut älterem Angebot“, wenn auf dem neuesten kein Betrag steht), sonst die Lieferscheine. Nennt kein Beleg einen Betrag, steht dort „Betrag unbekannt“. Darunter steht die Herkunft („laut 2 Rechnungen, 1 Gutschrift“) und „1 Betrag fehlt“, wenn die Summe unvollständig ist. Eine Gutschrift ohne Rechnung wird nicht abgezogen.
- **Belegnummern:** Ein Klick öffnet den Beleg. Zwei Belege einer Art stehen beide da, ab drei der neueste und „+2“ für die übrigen; der Knopf klappt die Bestellung auf. Gutschriften stehen beim Schritt „Rechnung“, zählen aber nicht als Rechnung.
- **Aufklappen** („2 Belege, 4 Artikel“, ohne bekannte Artikelzahl „Mehr anzeigen“): alle Belege nach Art, neuester oben, mit Datum, Betrag, Liefertermin und „abgelegt“, dazu die ausgelesenen Artikel (`positionenAnzahl`) je Beleg. Gezählt werden die Artikel nur einer Belegart, weil Auftragsbestätigung, Lieferschein und Rechnung dieselben nennen. Mehrere Bestellungen können gleichzeitig offen sein.
- **Gefundene Rechnung** (Reiter „Bestellt“): Das Programm schlägt die wahrscheinlichste Rechnung vor. „passt sicher“ steht dort nur, wenn sie gut passt, keine andere genauso gut passt und sie noch zu keiner anderen Bestellung gehört, sonst „bitte prüfen“. Was übereinstimmt, steht im aufgeklappten Teil. Ein Klick auf die Nummer öffnet das PDF, **„Zuordnen“** hängt sie an die Bestellung.
- **„Rechnung suchen“ / „Rechnung hochladen“:** Fehlt die Rechnung, lässt sie sich selbst aussuchen (Fenster „Rechnung suchen“) oder hochladen (PDF, Foto als JPG oder PNG, E-Rechnung als XML, bis 25 MB). Vor dem Speichern prüft man in einem Fenster die Angaben; ohne KI trägt man sie von Hand ein. Gespeichert wird beim Lieferanten der Bestellung, und die Rechnung hängt sofort an der Bestellung. Danach liest das Programm die Rechnung im Hintergrund aus und ergänzt Artikel, Einkaufspreise und weitere passende Lieferscheine. Die geprüften Angaben ändert es dabei nicht, auch später nicht. Ohne KI bleibt die Rechnung so, wie sie gespeichert wurde. Gibt es die Rechnungsnummer bei diesem Lieferanten schon, wird nichts doppelt angelegt. „Rechnung suchen“ ist der Hauptknopf, solange es keinen Vorschlag gibt, sonst steht es wie das Hochladen hinter den drei Punkten.
- **„Dokument hinzufügen“** (drei Punkte, nicht bei Angeboten): ein fehlendes Dokument, z. B. ein Werkstoffzeugnis oder einen Lieferschein, nachträglich in die Kette hängen (Fenster „Dokument zur Kette hinzufügen“).
- **„Beleg abhängen“** (drei Punkte): einen Beleg, der nicht dazugehört, von der Bestellung lösen.
- **„Projekten zuordnen“** (Reiter „Rechnung zuordnen“): die Rechnung prozentual, mit festen Beträgen oder Position für Position auf Projekte und Kostenstellen verteilen. Bei Kostenstellen lassen sich Kosten über mehrere Jahre verteilen („Kosten verteilen über …“). Gutschriften: Abschnitt 7.4.
- **„Ablegen“ / „Zurückholen“:** „Ablegen“ (drei Punkte, für alte Angebote und Bestellungen auch gesammelt mit „Alle ablegen“) nimmt eine Bestellung von Hand aus der Arbeitsliste, z. B. ein Angebot, aus dem nichts wurde. Sie steht danach unter „Vergangene“; gelöscht wird nichts, und Zuordnungen und Zahlungen bleiben, wie sie sind. Automatisch legt das Programm nichts ab. „Zurückholen“ hebt das auf; wo die Bestellung dann steht, ergibt sich neu aus ihren Belegen (Rechnung offen → „Rechnung zuordnen“, Rechnung fehlt → „Bestellt“, nur Angebot → „Angebote“). Den Knopf gibt es nur, wenn etwas abgelegt ist und noch nicht alle Rechnungen und Gutschriften zugeordnet sind; zugeordnete Bestellungen bleiben unter „Vergangene“. Kommt zu einer abgelegten Bestellung eine neue Rechnung oder Gutschrift dazu, erscheint sie von selbst unter „Rechnung zuordnen“. Beides gilt nur für Belege, die man selbst sehen darf.

Die Markierung einer Rechnung als **Lagerbestellung** (kein Projekt nötig) gibt es nur über die API (`POST /lagerbestellung/{dokId}`), nicht als Knopf in der Oberfläche.

### 7.3 Geänderte Auftragsbestätigungen

Nach einer Nachverhandlung oder einem Anruf schickt der Lieferant die Auftragsbestätigung (AB) oft noch einmal. Welche gilt, entscheidet allein der Server (`service/fassung/Fassungen`); die Oberfläche liest nur `ersetztDurchId`.

**Gleiche Nummer.** Kommt eine AB oder ein Angebot mit schon bekannter Nummer, vergleicht das Programm Datum, Beträge, Liefertermin und Artikel. Unterscheidet sich etwas, wird der Beleg als neue Fassung angelegt und mit der alten verknüpft. Ein Wert, der auf einer Seite fehlt, ist kein Unterschied, und eine leicht anders ausgelesene Kopie bleibt ein Doppel. Es gilt ohne Rückfrage die Fassung mit dem spätesten Belegdatum, bei gleichem oder fehlendem Datum die zuletzt eingegangene. Liegen die beiden mehr als 180 Tage auseinander, sind es vermutlich zwei Bestellungen (manche Lieferanten fangen jedes Jahr wieder bei 1 an): Dann verknüpft das Programm sie nicht von selbst. Bei Rechnungen und Gutschriften bleibt eine gleiche Nummer ein Doppel.

**Andere Nummer.** Hier fragt das Programm nur. Die Frage steht an der Bestellung der neuen AB, höchstens drei je Bestellung, in den Reitern „Bestellt“ und „Rechnung zuordnen“. Verglichen werden ABs desselben Lieferanten, deren Bestellung noch nicht vergangen ist. Gefragt wird, wenn die alte AB älter ist und eines davon zutrifft:

- Die neue nennt die Nummer der alten (die KI liest „ersetzt“, „geänderte Auftragsbestätigung“ und „Änderung zu“ in das eigene Feld `ersetztNummer`).
- Die neue Nummer baut auf der alten auf, etwa „4711“ und „4711-2“.
- Angebot, eigene Bestellnummer oder Kommission sind gleich, und dazu passen Artikel, Betrag oder Datum. Eine Bestellnummer auf vielen ABs zählt nicht, das ist meist die Kundennummer.
- Mindestens zwei Artikel und mehr als die Hälfte der alten sind gleich, der Betrag ist anders, beide liegen höchstens 30 Tage auseinander, und Bestellnummer, Kommission oder Angebot sprechen nicht dagegen.

Zwei ABs mit gleichen Artikeln zum gleichen Preis gelten als zwei echte Bestellungen, danach wird nicht gefragt. Hängt an der alten AB schon ein Lieferschein oder eine Rechnung, fragt das Programm nur, wenn die neue sie ausdrücklich nennt.

**Antworten.** „Ja, neue Version“ verknüpft beide und speichert die Antwort in `lieferant_dokument_ersetzung` (wer, wann). „Nein, beide gelten“ wird ebenfalls gespeichert, dann kommt die Frage zu diesem Paar nicht mehr. „Rückgängig“ löscht die Antwort und löst die Verknüpfung nur, wenn erst das „Ja“ sie angelegt hat; danach kann die Frage wieder erscheinen. „Beleg abhängen“ nimmt auch die Ersetzung zurück. Ketten wie 1184, 1201, 1215 funktionieren, ein Kreis wird abgelehnt. Von Hand geht dasselbe über „Neue Version festlegen“: Zu einer neuen AB stehen die älteren desselben Lieferanten zur Wahl, die sie ersetzen kann. Es fehlen schon überholte ABs und solche, die selbst eine neuere Version der gewählten sind. Die Unterschiede sagen, was sich von der älteren zur neuen geändert hat. Wird aus einer der beiden später ein Beleg anderer Art, zählt die Antwort nicht mehr.

**Zwei Stellen, eine Regel.** Übersicht und Wareneingang rechnen in Java (`Fassungen`), Artikelpreise, Lieferanten-Auswertung und die Suche von Hand in SQL (`repository/UeberholteBelege`). `UeberholteBelegeTestfaelle` prüft beide mit denselben Fällen. Eine Grenze bleibt: SQL findet Fassungen, die direkt oder über einen Beleg dazwischen verbunden sind, Java in der ganzen Kette. Wer die mittlere von drei Fassungen löscht, deren Nachbarn nur noch über mehrere andere Belege zusammenhängen, sieht die alte in der Übersicht als „Alte Version“, in der Auswertung zählt sie noch.

**Was dann noch zählt.** Eine überholte AB bleibt als „Alte Version“ stehen, zählt aber nirgends mehr mit:

| Stelle | Verhalten |
|---|---|
| Karte, Liste, Liefertermin | nur die geltende AB |
| Rechnungsvorschlag | Betrag und Artikel der geltenden AB. Nennt die Rechnung noch die alte Nummer, zählt das für die geltende |
| Nummer im PDF-Text einer E-Rechnung | mehrere verknüpfte Fassungen machen die Nummer nicht mehrdeutig, die neueste wird verknüpft |
| Wareneingang | erwartet die Artikel der geltenden AB, auch wenn der Lieferschein an der alten hängt. Frühere Teillieferungen zählen mit |
| Artikelpreise | der Nachlauf und „Neue Artikelnummern“ lassen überholte Angebote und ABs aus. Schon übernommene Preise bleiben, bis ein neuerer Beleg sie ablöst |
| Lieferanten-Auswertung | Anzahl der Bestellungen und durchschnittliche Lieferzeit rechnen nur mit der geltenden AB |

### 7.4 Gutschriften

Beträge von Gutschriften sind mit Minus gespeichert, ältere manchmal ohne. Das Programm behandelt beide als Minderung und schreibt den Bestand nicht um. Eingegeben wird immer ohne Minus.

**Passende Rechnung.** Ist die Gutschrift schon mit Rechnungen verknüpft, stehen nur diese zur Wahl. Sonst kommen Rechnungen desselben Lieferanten in Frage, die mindestens so hoch sind wie die Gutschrift und alle, die schon an ihr hängen, zusammen, und höchstens 14 Tage nach ihr und höchstens ein Jahr vor ihr geschrieben wurden. Bewertet werden sie wie überall nach genannter Nummer, Artikeln und Datum, die besten fünf stehen zur Auswahl. Gibt es keinen Hinweis außer der Zeit, wird nur eine einzige Rechnung aus den letzten 45 Tagen angeboten. „Gehört nicht dazu“ merkt sich das Programm.

**Sicher** ist ein Vorschlag, wenn genau eine Rechnung schon verknüpft ist oder eindeutig genannt wird und die Aufteilung feststeht. Sind alle verknüpften Gutschriften zusammen höher als die Rechnung, bleibt sie zur Wahl, ist aber nicht sicher („Höher als der Rest der Rechnung“). Bestätigen geht nur, wenn Gutschrift und Rechnung vom selben Lieferanten sind. Auch bei einem sicheren Vorschlag ordnet das Programm nichts von selbst zu, auch nicht auf die Standard-Kostenstelle des Lieferanten.

**Wohin der Betrag geht** (`service/gutschrift/GutschriftAufteilung`):

| Rechnung | Aufteilung der Gutschrift |
|---|---|
| ein Ziel | ganz dorthin |
| mehrere Ziele, jeder Artikel der Gutschrift passt zu einer Position mit eigenem Ziel | dorthin (`POSITION`) |
| mehrere Ziele, auf der Gutschrift steht nur ein Nachlass | im Verhältnis der Rechnung (`GESAMT`) |
| alles andere | kein Vorschlag, mit Grund (`UNKLAR`) |
| noch nicht zugeordnet | kein Vorschlag: „Ordne zuerst die Rechnung … zu.“ |
| Lagerbestellung | kein Vorschlag, mit dem Hinweis, die Gutschrift genauso zu markieren |

Projekte rechnen brutto, Kostenstellen netto, der Rundungsrest geht an das größte Ziel. Verteilt die Rechnung ihre Kosten auf mehrere Jahre, mindert die Gutschrift dieselben Jahre. Ist die Rechnung in Prozent aufgeteilt, wird auch die Gutschrift in Prozent gespeichert, damit beide in der Nachkalkulation gleich zählen. Hat sich die Zuordnung der Rechnung seit dem Anzeigen geändert, lehnt der Server das Bestätigen mit 409 ab.

Gespeicherte Anteile einer Gutschrift mindern Projektkosten, Nachkalkulation, Gemeinkosten und die Kostenstellen-Auswertung. Stellt jemand ein zugeordnetes Dokument von Rechnung auf Gutschrift um oder zurück, wechseln Beträge und Anteile ihr Vorzeichen mit.

### 7.5 Gescannte Belege

Eine gescannte Rechnung läuft wie ein Dokument aus einer E-Mail, sobald sie geprüft ist:

| Beleg | Wo er steht |
|---|---|
| Kassenbon (Tankquittung, Parkschein) und jeder Beleg ohne Lieferant | im Reiter **„Kosten zuordnen“** unter „Belege ohne Bestellung“, bis er ein Projekt oder eine Kostenstelle hat |
| Rechnung oder Gutschrift mit Lieferant, noch nicht geprüft | ebenfalls dort, sonst nur unter Belege, „Noch zu prüfen“ |
| Rechnung oder Gutschrift mit Lieferant, geprüft | in den Reitern oben. Ohne erkannte Art gilt er als Rechnung |
| Angebot, Auftragsbestätigung, Lieferschein, Werkstoffzeugnis mit Lieferant | sofort nach dem Auslesen in den Reitern oben, auch ungeprüft |
| geprüfte Rechnung oder Gutschrift mit Lieferant, noch nicht bezahlt | zusätzlich in Offene Posten › Eingangsrechnungen |

- **Geprüft oder Lieferant nachgetragen:** Der Beleg wandert in die Kette. Projekte und Kostenstellen, die er schon hatte (auch in der Kasse gewählte), ziehen mit Prozent, Betrag, Verteilung über Jahre und Beschreibung an das Lieferanten-Dokument um. Die Kosten zählen immer genau einmal.
- **Aus der Rechnung wird ein Kassenbon:** Das Dokument verschwindet aus der Kette, seine Zuordnung zieht an den Beleg zurück. Ist die Rechnung genehmigt, geht das nicht (409).
- **Lieferant entfernt:** Das Dokument verschwindet aus der Kette, der Beleg steht wieder unter „Belege ohne Bestellung“. Ist es schon zugeordnet, genehmigt oder reklamiert, geht das nicht (409).
- **Lieferant oder Art gewechselt:** Das Dokument geht immer mit, auch wenn die Rechnung schon bezahlt ist, und sucht sich seine Kette neu. Dieselben Sperren wie beim Entfernen gelten auch hier.
- **Dasselbe Papier gibt es bei dem Lieferanten schon** (die Mail war schneller): Es entsteht kein zweites Dokument, und der Beleg erscheint auch nicht unter „Kosten zuordnen“. Dasselbe Papier heißt: gleiche Nummer, gleiche Art und gleicher Bruttobetrag (gehört nur ein Teil des Bons der Firma, genügt der Firmenanteil oder der volle Betrag); steht auf einem der beiden kein Betrag, zählt das gleiche Datum. Zwei Rechnungen „0815“ über 50 € und 100 € sind also zwei Dokumente.
- **Kosten bei einem Doppel:** Ist das vorhandene Dokument noch nicht zugeordnet, bekommt es Projekte und Kostenstellen des Belegs. Sonst fallen sie am Beleg weg. Beides steht im Verlauf des Belegs. Ist das vorhandene Dokument ein Lieferschein, bleiben sie am Beleg, denn an ihm zählen keine Kosten.
- **Bezahlt bei einem Doppel:** Ist der geprüfte Beleg bezahlt und stimmt der volle Betrag, gilt auch das vorhandene Dokument als bezahlt, selbst wenn es genehmigt ist. Beim Mischbon oder bei anderem Betrag bleibt es offen.
- **Beleg storniert:** Das Dokument verschwindet samt Zuordnung; beim Kassenbon fällt die Zuordnung am Beleg weg. Kam es auch per E-Mail, bleibt es stehen. Ist die Rechnung genehmigt, geht das Stornieren erst, wenn die Genehmigung zurückgenommen ist (409).
- **Gutschriften** stehen mit Minus in der Kette und mindern die Kosten, auch wenn auf dem Papier kein Minus steht.
- **Beträge** sind der Buchungsbetrag, beim Mischbeleg also nur der Firmenanteil.
- **Vorschlag für die Kostenstelle:** erst der von der KI, dann die beim Lieferanten hinterlegte, dann die in den letzten zwei Jahren bei ihm häufigste. Gespeichert wird nur, was jemand auswählt.
- **„Kosten zuordnen“ vor dem Prüfen:** Nur Kassenbons. Gescannte Rechnungen und Gutschriften erscheinen erst nach dem Prüfen, Bareinnahmen nie.
- **Nicht in der Kette:** Kassenbons, ungeprüfte Rechnungen, Privates, Umbuchungen, Kasseneinnahmen, Verworfenes und Stornos.

Code: `service/beleg/BelegKette` (anlegen, nachziehen, entfernen), `BelegkostenZuordnung` (Belege ohne Dokument), `KostenstellenVorschlag`. Einzelheiten zu Korrekturen und Altbestand: [LIEFERANTEN_DOKUMENTEN.md](LIEFERANTEN_DOKUMENTEN.md), Abschnitt 3.6.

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
| `GET` | `/rechnung-vorgabe` | Lieferant und Nummern der Bestellung fürs Fenster „Rechnung hochladen“ (`BestellRechnungController`) |
| `POST` | `/rechnung-hochladen` | Rechnung mit geprüften Angaben zu einer Bestellung speichern, danach Positionen, Preise und weitere Lieferscheine im Hintergrund ergänzen (`BestellRechnungController`) |
| `POST` | `/ausblenden`, `/einblenden` | Kette ablegen bzw. zurückholen (setzt `ausgeblendet` an ihren Dokumenten) |
| `POST` | `/fassung` | „Ja, neue Version“ oder „Nein, beide gelten“ (`FassungController`) |
| `DELETE` | `/fassung/{altDokumentId}` | „Rückgängig“ |
| `GET` | `/fassung-kandidaten/{dokumentId}` | ältere ABs, die `dokumentId` als neue Version ersetzen könnte, seitenweise |
| `POST` | `/gutschrift-bestaetigen`, `/gutschrift-ablehnen` | Vorschlag zu einer Gutschrift übernehmen oder verwerfen (`GutschriftController`) |
| `GET` | `/geschaeftsdaten/{dokId}` | Geschäftsdaten eines Dokuments lesen, mit `dokumentTyp`; bei einem Scan mit `vorschlagKostenstelle` |
| `POST` | `/zuordnen` | Rechnung oder Gutschrift anteilig Projekten und Kostenstellen zuordnen, Beträge immer ohne Minus |
| `POST` | `/lagerbestellung/{dokId}` | Rechnung als Lagerbestellung markieren |
| `DELETE` | `/zuordnung/{dokId}` | Zuordnung einer Rechnung aufheben |
| `GET` | `/zuordnungen/{dokId}` | Bestehende Zuordnungen eines Dokuments |
| `GET` | `/kostenstellen` | Aktive Kostenstellen |
| `GET` | `/kostenstellen/auswertung` | Jahresauswertung aller Kostenstellen mit Vorjahresvergleich (liegt im `KostenstellenAuswertungController`; Buchungen einer Kostenstelle: `/api/kostenstellen-auswertung/{id}/…`, siehe `API_REFERENZ.md`) |
| `GET` | `/belege-offen` | Belege für „Kosten zuordnen“, seitenweise (`seite`, `groesse`, `suche`; siehe `API_REFERENZ.md`) |
| `GET` | `/belegdaten/{belegId}`, `/beleg-zuordnungen/{belegId}` | Eckdaten mit Vorschlag bzw. Projekte und Kostenstellen eines Belegs |
| `POST` | `/beleg-zuordnen` | Beleg-Kosten auf Projekte und Kostenstellen verteilen |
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
| `BelegKette`, `BelegkostenZuordnung`, `KostenstellenVorschlag` (`service/beleg/`) | Gescannte Belege in der Kette bzw. unter „Kosten zuordnen“ |
