# Stundensatz-Rechner und BWA – API

Stand: 28.11.2026. Ersetzt den alten Dialog „Was muss meine Stunde kosten?“ durch die Seite
`/stundensatz-rechner` (5 Schritte) und macht die BWA vom Steuerberater zur Hauptquelle der
laufenden Kosten (Gemeinkosten) – datenschutzfreundlich: ohne KI als Standard.

**Alle Endpunkte hier sind nur für Admins** (`SecurityConfig`: `/api/verrechnungslohn/**` und
`/api/bwa/**` → `hasRole("ADMIN")`). Grund: Die Rechnung zeigt Lohnkosten je Mitarbeiter, die
BWA die Firmenzahlen. Fehler kommen als `ApiError` (`{status, message, fields}`), `message` ist
ein deutscher Satz in Handwerker-Sprache. 401 = nicht angemeldet, 403 = kein Admin, 404 = Eintrag
fehlt, 400 = Eingabe ungültig.

## Fachregeln

1. **Woher kommen die laufenden Kosten eines Jahres?**
   - Gibt es für das Jahr mindestens eine BWA vom Typ `SUMMEN_SALDEN` mit Zeilen → **alle**
     laufenden Kosten kommen aus der BWA (`gemeinkostenQuelle = "BWA"`). Die BWA enthält jede
     Buchung (auch Lastschriften ohne Rechnung im ERP). Belege im System werden dann nur noch als
     Vergleichszahl gezeigt (`belegeVergleichSumme`), nie addiert → keine Doppelzählung.
   - Sonst → wie bisher aus Belegen/Lieferantenrechnungen auf Gemeinkosten-Kostenstellen
     (`gemeinkostenQuelle = "BELEGE"`).
2. **Jahreswert aus der BWA:** maßgeblich ist die neueste zählende BWA des Jahres (höchster Monat
   `m`). Je Zeile `betragKumuliert` (Jahr bis Monat m). Fehlt `betragKumuliert` bei allen Zeilen
   dieser BWA, wird `betragMonat` über alle zählenden BWAs des Jahres summiert (m = Anzahl Monate).
   Laufendes/künftiges Jahr: Wert × 12 / m (`hochgerechnet = true`). Vergangenes Jahr mit m = 12:
   Wert unverändert. Vergangenes Jahr mit m < 12: ebenfalls × 12 / m, `hochgerechnet = true`.
   Kurz: `hochgerechnet = (m < 12)`, `faktor = 12 / m`. Eine BWA ohne Monat (Jahreswerte) zählt als
   m = 12. Bei gleichem Monat gilt die zuletzt angelegte BWA. Eine Zeile nur mit `betragMonat`
   (z. B. von Hand ergänzt) in einer BWA mit kumulierten Zeilen zählt als `betragMonat × m`.
   Im Summen-Fall zählt je Monat nur die zuletzt angelegte BWA. Eine Kostengruppe fällt nie unter 0
   (Gutschriften und Privatanteil mindern höchstens bis 0). Umsetzung: `BwaGemeinkostenQuelle`.
2a. **Privatanteil (Verwendung von Gegenständen):** Die private Nutzung von Firmenwagen und Telefon
   bucht der Steuerberater als Erlös im Haben. Diese Konten werden als einzige Erlöskonten gespeichert
   und mindern ihre Kostengruppe (Haben-Saldo = negativer Betrag, gelesen als Soll − Haben):
   Kfz SKR03 8921 (19 % USt) und 8924 (ohne USt), SKR04 4645 und 4639 → `FAHRZEUG`;
   Telefon SKR03 8922 (19 % USt) und 8918 (ohne USt), SKR04 4646 und 4638 → `BUERO_TELEFON`.
   Alle übrigen „Verwendung von Gegenständen“-Konten (z. B. SKR03 8920, SKR04 4640) bleiben draußen.
2b. **Abschreibungen unterm Jahr:** Die regelmäßige AfA bucht der Steuerberater meist erst zum
   Jahresabschluss. Ist im Jahr X der automatische Wert von `BWA:ABSCHREIBUNG` 0 und deckt die
   maßgebliche zählende BWA von X−1 das ganze Jahr ab (Stand Dezember, Jahreswerte ohne Monat oder
   Typ `JAEHRLICH` mit Stand Dezember – also nicht hochgerechnet) mit Abschreibungen über 0, dann ist
   `betragAutomatisch` deren Jahreswert (nicht hochgerechnet) und `quelle = "BWA_VORJAHR"`. Die
   Zeile `BWA:ABSCHREIBUNG` steht im BWA-Modus immer da (auch mit 0), damit man dort den eigenen
   Betrag eintragen kann. `abschreibungFehlt = true`, wenn die Quelle BWA ist und die Zeile weder
   automatisch (inkl. Vorjahr) noch als eigenen Betrag mehr als 0 € hat (ein eigener Betrag 0 lässt
   den Hinweis stehen).
2d. **Feste Kosten (`FESTE_KOSTEN`):** Hat eine Kostengruppe im Jahr weder BWA-Wert (auch nicht aus dem
   Vorjahr, Regel 2b) noch eigenen Betrag, gilt die Jahressumme der festen Kosten dieser Gruppe
   (Summe der Monatsbeträge der 12 Monate des Jahres, gleichmäßig verteilt; siehe
   `docs/erfolgsanalyse-finanzen-api.md`) mit `quelle = "FESTE_KOSTEN"`. Reihenfolge: eigener Betrag >
   BWA > feste Kosten. Ohne zählende BWA (`gemeinkostenQuelle = "BELEGE"`) kommt jede Kostengruppe mit
   festen Kosten über 0 als zusätzliche Zeile `BWA:<GRUPPE>` zu den Belegzeilen (feste Kosten haben keine
   Eingangsrechnung, stecken also nicht schon in den Belegen). Umsetzung: `GemeinkostenZusammenstellung`
   mit `FesteKostenJeMonat`.
2c. **Lohnkosten im laufenden Jahr (`HOCHRECHNUNG`):** Gibt es für die Person im Jahr mindestens eine
   Lohnabrechnung (Brutto-Summe über 0), ist das Brutto = Summe Brutto × 12 / Anzahl verschiedener
   Monate mit Abrechnung (`quelle = "LOHNABRECHNUNG_HOCHGERECHNET"`, `lohnabrechnungenMonate`,
   `bruttoIstDefault = false`). AG-Anteil SV und BG wie bei `LOHNABRECHNUNG`; der Anwesenheitsfaktor
   (Krankengeld-Tage) wird nicht angewendet, der Ausfall steckt schon in den Abrechnungen. Die
   Abrechnungen gehen vor festem Monatslohn und Minijob-Grenze. Unverändert: Unternehmerlohn
   (kalkulatorisch), Personen ohne Abrechnungen (Lohnart bzw. Stundenlohn × Sollstunden) und der
   Modus `RUECKWIRKEND`. Geladen wird mit einer Abfrage für alle Personen (Summe und Monate je Person).
3. **Was aus der BWA gespeichert wird (Datensparsamkeit):** nur Aufwandskonten, die zu laufenden
   Kosten gehören. **Nie gespeichert** werden Lohn-/Gehaltskonten und gesetzliche/freiwillige
   Sozialabgaben (verraten in kleinen Betrieben, was einzelne Personen verdienen),
   Privatkonten (Entnahmen/Einlagen), Erlöse (außer dem Privatanteil, Regel 2a), Wareneinsatz/Material, Fremdleistungen,
   Bestands-/Bilanzkonten und Steuern vom Einkommen. Lohnkosten kommen in Schritt 1 aus den
   Lohnabrechnungen, Material und Subunternehmer werden dem Auftrag direkt berechnet.
4. **Kontenrahmen:** SKR03 und SKR04. Die Zuordnung Konto → Kostengruppe ist eine reine Klasse
   mit festen Kontenbereichen (keine KI): `service/bwa/KontenrahmenZuordnung` (Bereiche siehe
   Tabelle unten). Nur vierstellige Sachkonten; fünf- und mehrstellige Nummern sind in der
   Saldenliste Personenkonten und werden nie gespeichert. Kostengruppen (Enum `BwaKostengruppe`, Anzeigename):
   `RAUM` „Miete, Strom & Werkstatt“, `VERSICHERUNG_BEITRAG` „Versicherungen & Beiträge“,
   `FAHRZEUG` „Fahrzeuge“, `WERBUNG` „Werbung“, `REISE` „Reisekosten“,
   `INSTANDHALTUNG_WERKZEUG` „Reparaturen & Werkzeug“, `BUERO_TELEFON` „Büro, Telefon & Software“,
   `BERATUNG` „Steuerberater & Buchhaltung“, `ABSCHREIBUNG` „Abschreibungen (große Anschaffungen)“,
   `ZINSEN_BANK` „Zinsen & Bankgebühren“, `SONSTIGES` „Sonstige Kosten“.
5. **Dokumentart:** `SUMMEN_SALDEN` (zählt für den Stundensatz), `AUSWERTUNG` (BWA-Kurzbericht,
   Vorjahresvergleich – wird als PDF aufbewahrt, zählt nicht), `UNBEKANNT` (zählt nicht).
   Erkannt am Text („Summen- und Saldenliste“, „Summen und Salden“ bzw. „Vorjahresvergleich“,
   „Betriebswirtschaftliche Auswertung“), sonst am Dateinamen. Von Hand änderbar; eine von Hand
   gesetzte Art (alles außer `UNBEKANNT`) bleibt beim „Neu lesen“ stehen. Eine `AUSWERTUNG` wird
   nicht zeilenweise gelesen und geht nie an die KI; wurde sie am Text erkannt, steht sie auf
   `leseStatus = GELESEN`, `leseQuelle = LOKAL`, ohne Zeilen.
6. **Lesen (Reihenfolge):**
   1. `LOKAL`: PDF-Text mit PDFBox auf dem eigenen Server lesen, Zeilen der Form
      „Kontonummer Bezeichnung Beträge…“ erkennen. Nichts verlässt den Server.
   2. `KI`: nur wenn lokal keine verwertbaren Zeilen gefunden wurden **und** die KI-Funktion
      `BWA_AUSLESEN` vom Admin ausdrücklich eingeschaltet ist (Standard: aus). Dann geht die ganze
      PDF an den gewählten Anbieter.
   3. Sonst bleibt die BWA ohne Zeilen mit `leseStatus = "NICHT_GELESEN"`; der Nutzer trägt
      Zeilen von Hand ein (`HAND`).
   Erneutes Lesen ersetzt nur Zeilen mit `quelle` `LOKAL`/`KI`, die nicht `manuellGeaendert`
   sind. Von Hand angelegte oder geänderte Zeilen bleiben immer stehen; ein Konto, das als solche
   Zeile schon dasteht, wird nicht noch einmal angelegt (keine Doppelzählung).
   Lokal gelesen werden DATEV-Saldenlisten mit Spaltenkopf („EB-Wert … Saldo“ / „Soll Haben Soll
   Haben“): Monat = Soll − Haben des Monats, kumuliert = Soll − Haben seit Jahresbeginn (oder der
   Saldo, H negativ). Ohne Spaltenkopf: ein Betrag = kumuliert, zwei = Monat und kumuliert, mehr
   = der letzte als kumuliert.
7. **Freigabe entfällt.** Gelesene Zeilen wirken sofort; Quelle und „von Hand geändert“ sind sichtbar.
8. **Eigene Werte im Rechner** (je Jahr gespeichert): Betrag einer Kostenzeile überschreiben
   (`betragEigen`, `null` = wieder automatisch) und freie Zusatzkosten (z. B. „Versicherung, die
   privat bezahlt wird“). Zusatzkosten werden immer addiert.
9. **Formel:** `selbstkostenProStunde = (lohnsummeGesamt + gemeinkostenGesamt + zusatzkostenGesamt)
   / verkaeuflicheStundenGesamt` (0, wenn keine Stunden). `wagnisEuroProStunde = selbstkosten ×
   wagnisProzent / 100`, `gewinnEuroProStunde = selbstkosten × gewinnProzent / 100`,
   `verkaufspreisProStunde = selbstkosten + wagnis + gewinn`. Beträge kaufmännisch auf 2 Stellen.
   Standardwerte, solange nichts gespeichert ist: interne Stunden 5 %, Gewinn 20 %, Wagnis 0 %.
   Die interne Quote wirkt nur im Modus `HOCHRECHNUNG`; rückwirkend kommen die internen Stunden
   aus den Zeitbuchungen.
10. **Logs:** keine Beträge, keine Kontenzeilen, keine Namen in Logs. Nur IDs und Zähler.
12. **Interner Anteil aus den Zeitbuchungen** (Modus `HOCHRECHNUNG`). Hat ein Mitarbeiter im
    Jahr bis heute mindestens 20 Stunden Arbeit gebucht (produktive + interne Projektarten wie in
    `VerrechnungslohnStundenBlock`, nur `BuchungsTyp.ARBEIT`), gilt sein eigener Anteil:
    `anteilIntern = interne Stunden / (produktive + interne Stunden)`. Dann
    `interneStunden = (Soll − Urlaub − Krankheit) × anteilIntern` (nicht unter 0),
    `verkaeuflicheStunden = Soll − Urlaub − Krankheit − interneStunden`. Unter 20 Stunden gilt
    wie bisher die eingestellte interne Quote auf das Soll. Ausnahmen: Geschäftsführer mit
    Wochenangabe (Regel 11, intern = 0) und „nur Büro“ (0 verkaufbar) bleiben unverändert.
    Neue Felder je `stundenzeilen[]`-Eintrag: `interneQuelle` (`ZEITBUCHUNGEN` | `STANDARD` |
    `KEINE`; `KEINE` bei GF mit Wochenangabe und bei „nur Büro“) und `interneAnteilProzent`
    (0–100, eine Nachkommastelle; bei `STANDARD` die eingestellte Quote, bei `KEINE` 0).
    `interneIstDefault` ist nur bei `STANDARD` true. Im Modus `RUECKWIRKEND` ändert sich nichts
    (dort kommen intern und verkaufbar ohnehin aus den Buchungen); `interneQuelle` ist dort
    `ZEITBUCHUNGEN`. Umsetzung: `service/verrechnungslohn/InternerAnteil`.
13. **Stundensatz-Vorschläge.** Das Ergebnis vergleicht für jeden aktiven Arbeitsgang den Satz,
    der für `jahr` gilt, mit dem Vorschlag. „Gilt“ heißt hier (`GeltenderSatz`): Satz des Jahres
    (jüngste ID), sonst der Satz des jüngsten früheren Jahres, sonst der des frühesten späteren
    Jahres. Das weicht vom Buchen von Zeiten ab (`ZeitbuchungBearbeitung`: Satz des
    Buchungsjahres, sonst der nächste spätere, sonst der neueste überhaupt); ein fachlicher Grund dafür ist nicht festgehalten. Das Jahr, aus dem der Satz stammt,
    steht in `satzAusJahr` (null, wenn es gar keinen gibt); `nurErhoehen` vergleicht mit demselben
    geltenden Satz und schreibt bei Bedarf einen Satz für `jahr`. Verglichen wird mit dem Vorschlag (`verkaufspreisProStunde` + Aufschlag seiner Abteilung, auf
    Cent gerundet) und markiert zu niedrige (`zuNiedrig`: kein Satz oder Satz < Vorschlag).
    Sortierung: zu niedrige zuerst, darin größte Differenz zuerst, dann Bezeichnung. Kein
    Vergleich, solange `verkaufspreisProStunde` 0 ist (Liste leer). Nur Anzeige; geschrieben wird
    erst über „Übernehmen“ (auf Wunsch nur Erhöhungen, `nurErhoehen`). Bei mehreren Einträgen
    eines Arbeitsgangs im Jahr gilt der jüngste. Umsetzung: `service/verrechnungslohn/ArbeitsgangSaetze`
    mit `GeltenderSatz` (alle Sätze in einer Abfrage, beim Vergleich und beim Übernehmen).
11. **Produktive Stunden des Geschäftsführers.** Der Geschäftsführer (`istGeschaeftsfuehrer`)
    bekommt einen kalkulatorischen Unternehmerlohn und hat meist kein Zeitkonto. Er gibt deshalb
    **im Mitarbeiter-Editor** (nicht im Rechner, nicht in der Zeiterfassung) an, wie viele Stunden
    pro Woche er produktiv arbeitet (Baustelle/Werkstatt, also Stunden, die Kunden bezahlen) – Feld
    `mitarbeiter.produktive_stunden_woche` (`produktiveStundenProWoche`, 0–80, `null` = nicht
    angegeben). Nur bei Geschäftsführern; ein alter Wert bei anderen Personen zählt nicht.
    Umsetzung: `VerrechnungslohnStundenBlock` mit `KalkulatorischesTagessoll`.
    - **Angabe vorhanden** (Modus `HOCHRECHNUNG`): Tagessoll Mo–Fr = Wochenstunden / 5, Sa/So 0,
      Feiertage raus; das Zeitkonto des GF wird dafür nicht gelesen. Urlaub und Krankheit werden
      wie bisher abgezogen (gebuchte Stunden, sonst Standardwerte × Wochenstunden / 5). **Keine
      interne Quote** (`interneStunden = 0`, `interneIstDefault = false`), weil „produktiv“ die
      Bürozeit schon ausschließt. Kein Hinweis `ARBEITSZEITEN_FEHLEN`, `sollIstDefault = false`.
      `stundenAusWochenangabe = true`.
    - **Angabe vorhanden, Modus `RUECKWIRKEND`:** Zeitbuchungen gehen vor (`stundenAusWochenangabe =
      false`; Soll, Urlaub und Krankheit zeigen trotzdem die Werte aus der Wochenangabe). Nur wenn
      der GF im Jahr keine einzige Zeitbuchung hat, wird wie bei `HOCHRECHNUNG` aus der Wochenangabe
      gerechnet (statt 0 Stunden und Hinweis `ZEITBUCHUNGEN_FEHLEN`).
    - **Keine Angabe:** Rechnung wie bisher (Zeitkonto, sonst 8 h je Werktag). Statt
      `ARBEITSZEITEN_FEHLEN` kommt der Hinweis `art = "PRODUKTIVE_STUNDEN_FEHLEN"`, Text: „Bitte
      beim Mitarbeiter angeben, wie viele Stunden pro Woche {Name} selbst produktiv arbeitet
      (Baustelle, Werkstatt). Bis dahin rechnet das Programm mit 8 h pro Werktag.“ (nur, wenn kein
      volles Zeitkonto vorliegt; bei vollem Zeitkonto kein Hinweis).
    - Mit „keine verkaufbaren Stunden“ (nur Büro) bleibt es bei 0 und ohne Hinweis
      (`stundenAusWochenangabe = false`).

## Stundensatz-Rechner

### `GET /api/verrechnungslohn?jahr=2026`

`jahr` Pflicht, 2000–2100. Antwort `VerrechnungslohnErgebnisDto`:

```jsonc
{
  "jahr": 2026,
  "modus": "HOCHRECHNUNG",            // RUECKWIRKEND | HOCHRECHNUNG (wie bisher)
  "bgSatz": { "prozent": 2.1402, "quelle": "BESCHEID", "bescheidJahr": 2025, "gewerkName": null },
      // BG-Satz, mit dem bgBeitrag gerechnet wurde. quelle: BESCHEID | EIGENER_SATZ | GEWERK | KEINER.
      // Regel (BgSatzRegel): Bescheid des Jahres, sonst neuester früherer, sonst ältester späterer
      // Bescheid (Beitrag ÷ Lohnsumme × 100, 4 Stellen), sonst eigener Satz, sonst Gewerk, sonst 0.
      // bescheidJahr nur bei BESCHEID, gewerkName nur bei GEWERK.
  "lohnzeilen": [ {
      "mitarbeiterId": 2, "name": "Max Mustermann", "istGeschaeftsfuehrer": false,
      "beschaeftigungsart": "REGULAER",
      "bruttoJahr": 36000.00, "agAnteilSv": 7200.00, "bgBeitrag": 540.00,
      "geldwerterVorteilJahr": 0.00, "gesamtkosten": 43740.00,
      "quelle": "LOHNABRECHNUNG_HOCHGERECHNET",
          // LOHNABRECHNUNG | LOHNABRECHNUNG_HOCHGERECHNET | KALKULATORISCH | STUNDENLOHN_HOCHRECHNUNG
          // | STAMMSTUNDENLOHN | FESTER_MONATSLOHN | MINIJOB_GRENZE
      "lohnabrechnungenMonate": 9,     // nur bei LOHNABRECHNUNG_HOCHGERECHNET > 0, sonst 0
      "bruttoIstDefault": false,
      "ausgeklammerteTage": 0, "anwesenheitsFaktor": 1.0
  } ],
  "stundenzeilen": [ /* MitarbeiterStundenZeile wie bisher, zusätzlich:
      "produktiveStundenProWoche": 30.00,  // nur bei Geschäftsführern, sonst null
      "stundenAusWochenangabe": true       // true = verkaufbare Stunden aus der Wochenangabe (Regel 11) */ ],
  "datenLuecken": [ { "mitarbeiterId": 3, "mitarbeiterName": "Max Mustermann",
                      "problem": "…", "art": "ARBEITSZEITEN_FEHLEN" } ],
      // art: ARBEITSZEITEN_FEHLEN | LOHNABRECHNUNGEN_FEHLEN | LOHNABRECHNUNGEN_UNVOLLSTAENDIG
      //      | ZEITBUCHUNGEN_FEHLEN | PRODUKTIVE_STUNDEN_FEHLEN
      //      (Frontend baut daraus den „Beheben“-Link; bei PRODUKTIVE_STUNDEN_FEHLEN führt er zum
      //       Mitarbeiter-Editor der Person)
  "gemeinkostenQuelle": "BWA",         // BWA | BELEGE
  "bwaStand": {                        // null, wenn gemeinkostenQuelle = BELEGE
    "bwaId": 7, "jahr": 2026, "monat": 9, "anzahlMonate": 9,
    "hochgerechnet": true, "faktor": 1.3333,
    "leseQuelle": "LOKAL"              // LOKAL | KI | HAND (überwiegende Quelle der Zeilen)
  },
  // Bei Quelle BWA immer alle 11 Kostengruppen (auch mit 0 → fehltVermutlich), bei BELEGE je
  // aktive Gemeinkosten-Kostenstelle (istFixkosten) eine Zeile, auch ohne Buchung im Jahr.
  "gemeinkostenZeilen": [
    {
      "schluessel": "BWA:VERSICHERUNG_BEITRAG", // bei Belegen "KS:<kostenstelleId>"
      "bezeichnung": "Versicherungen & Beiträge",
      "betragAutomatisch": 4200.00,      // aus BWA (schon hochgerechnet) bzw. Belegen
      "betragEigen": null,               // vom Nutzer überschrieben, sonst null
      "betrag": 4200.00,                 // betragEigen ?? betragAutomatisch
      "quelle": "BWA",                   // BWA | BWA_VORJAHR | BELEGE | EIGEN | FESTE_KOSTEN
      "gestreckt": false,                // nur bei Belegen: Betrag über mehrere Jahre verteilt
      "fehltVermutlich": false           // true, wenn betragAutomatisch = 0 und kein betragEigen
    }
  ],
  "abschreibungFehlt": false,           // nur bei Quelle BWA: BWA:ABSCHREIBUNG ohne Betrag > 0 (Regel 2b)
  "belegeVergleichSumme": 36151.93,     // Summe aus Belegen, nur zur Info (auch bei Quelle BWA)
  "zusatzkosten": [ { "id": 1, "bezeichnung": "Rundfunkbeitrag", "betragJahr": 220.32 } ],
  "lohnsummeGesamt": 164550.66,
  "verkaeuflicheStundenGesamt": 3120.00,
  "gemeinkostenGesamt": 41000.00,      // Summe gemeinkostenZeilen[].betrag
  "zusatzkostenGesamt": 220.32,
  "selbstkostenProStunde": 65.94,
  "einstellungen": {
    "interneQuoteProzent": 5,           // 0–100
    "gewinnProzent": 20.00,             // 0–100
    "wagnisProzent": 0.00,              // 0–50
    "gespeichert": false                // false = Standardwerte, noch nie gespeichert
  },
  "abteilungen": [ { "abteilungId": 2, "name": "Montage", "aufschlagEuro": 0.00 } ],
  "wagnisEuroProStunde": 0.00,
  "gewinnEuroProStunde": 13.19,
  "verkaufspreisProStunde": 79.13,
  // Regel 13: aktuelle Sätze der Arbeitsgänge für `jahr` gegen den Vorschlag
  "satzVergleich": [ {
      "arbeitsgangId": 4, "bezeichnung": "Montage", "abteilungId": 2, "abteilungName": "Montage",
      "aktuellerSatz": 72.00,        // für `jahr` geltender Satz (Regel 13), null = gar keiner
      "satzAusJahr": 2025,           // Jahr, aus dem aktuellerSatz stammt, null = gar keiner
      "vorschlag": 83.63,            // verkaufspreisProStunde + Aufschlag der Abteilung
      "differenzEuro": 11.63,        // vorschlag − aktuellerSatz (null, wenn aktuellerSatz null)
      "differenzProzent": 16.2,      // bezogen auf aktuellerSatz, 1 Nachkommastelle
      "zuNiedrig": true              // aktuellerSatz null oder < vorschlag
  } ],
  "anzahlZuNiedrig": 1
}
```

Das alte Feld `kostenstellen` und der Parameter `internProzent` entfallen.

### `PUT /api/verrechnungslohn/{jahr}/einstellungen`

Body: `{ "interneQuoteProzent": 5, "gewinnProzent": 20, "wagnisProzent": 3,
"abteilungAufschlaege": [ { "abteilungId": 2, "aufschlagEuro": 4.50 } ] }` – alle Felder Pflicht
(Liste darf leer sein; fehlt sie, gilt sie als leer). Die Liste ersetzt alle Aufschläge des Jahres.
Ein fehlender Prozentwert bekommt dieselbe Meldung wie ein Wert außerhalb des Bereichs. Antwort 200: neu gerechnetes `VerrechnungslohnErgebnisDto`.
400: „Interne Stunden müssen zwischen 0 und 100 % liegen.“, „Der Gewinn-Aufschlag muss zwischen 0
und 100 % liegen.“, „Das Wagnis muss zwischen 0 und 50 % liegen.“, „Diese Abteilung gibt es nicht
mehr.“ (unbekannte `abteilungId`), „Der Aufschlag muss zwischen -1.000 und 1.000 € liegen.“

### `PUT /api/verrechnungslohn/{jahr}/gemeinkosten/{schluessel}`

Body: `{ "betragJahr": 5100.00 }` oder `{ "betragJahr": null }` (zurück auf automatisch).
0 ≤ betragJahr ≤ 10.000.000, sonst 400 „Der Betrag muss zwischen 0 und 10.000.000 € liegen.“.
Schlüssel max. 60 Zeichen, nur `BWA:<KOSTENGRUPPE>` oder `KS:<id einer vorhandenen
Kostenstelle>`, sonst 400 „Diese Kostenzeile gibt es nicht.“. Antwort 200: `VerrechnungslohnErgebnisDto`.

### Produktive Stunden pro Woche (Mitarbeiter-Editor)

Es gibt **keinen** eigenen Endpunkt im Rechner. Das Feld `produktiveStundenProWoche` steht in
`MitarbeiterDto`/`MitarbeiterErstellenDto` und wird über `POST /api/mitarbeiter` bzw.
`PUT /api/mitarbeiter/{id}` gepflegt (neben dem kalkulatorischen Lohn). 0 ≤ Wert ≤ 80, auf 2
Nachkommastellen gerundet, `null` = nicht angegeben; sonst 400 „Die Stunden pro Woche müssen
zwischen 0 und 80 liegen.“. Bei Personen ohne Geschäftsführer-Kennzeichen wird es beim Speichern
auf `null` gesetzt (ohne Prüfung). Migration `V453` (Spalte `produktive_stunden_woche
NUMERIC(5,2)`, nullable, `ADD COLUMN IF NOT EXISTS`).

### Zusatzkosten

- `POST /api/verrechnungslohn/{jahr}/zusatzkosten` Body `{ "bezeichnung": "…", "betragJahr": 220.32 }`
- `PUT /api/verrechnungslohn/{jahr}/zusatzkosten/{id}` gleicher Body
- `DELETE /api/verrechnungslohn/{jahr}/zusatzkosten/{id}`

Bezeichnung Pflicht, 1–120 Zeichen, wird als Text gespeichert und nur als Text angezeigt.
0 < betragJahr ≤ 10.000.000. Fremdes Jahr/unbekannte ID → 404 „Diese Zusatzkosten gibt es
nicht.“. Antwort jeweils 200: `VerrechnungslohnErgebnisDto`. 400: „Bitte eine Bezeichnung
eintragen.“, „Die Bezeichnung darf höchstens 120 Zeichen lang sein.“, „Der Betrag muss größer als
0 € sein.“, „Der Betrag darf höchstens 10.000.000 € sein.“, „Höchstens 100 Zusatzkosten je Jahr.“

### `POST /api/verrechnungslohn/uebernehmen`

Body optional mit `"nurErhoehen": true` (Regel 13): Dann werden nur Arbeitsgänge geschrieben,
deren Satz für das Jahr fehlt oder unter dem Vorschlag liegt; höhere Sätze bleiben stehen.
Ohne das Feld (oder `false`) wie bisher alle Arbeitsgänge.

Body: `{ "jahr": 2026 }`. Der Server rechnet mit den **gespeicherten** Einstellungen und schreibt
`verkaufspreisProStunde + Aufschlag der Abteilung` auf alle Arbeitsgänge für das Jahr.
Antwort 200: `{ "aktualisierteArbeitsgaenge": 14, "jahr": 2026, "satz": 79.13 }`.
400: „Es gibt noch keine verkaufbaren Stunden für 2026. Bitte zuerst Arbeitszeiten hinterlegen.“
(Satz 0), „Der Abschlag für die Abteilung "…" ist zu groß und würde einen Stundensatz von … €
ergeben. Bitte den Abschlag verringern.“ (dann wird nichts geschrieben) und „Bitte ein Jahr
zwischen 2000 und 2100 angeben.“.

Was beim Übernehmen passiert (für Info-Texte): Je Arbeitsgang wird der Satz des Jahres angelegt
oder überschrieben. Bereits gespeicherte Angebote und Rechnungen behalten ihre Preise – der Satz
steht dort fest in den Positionen. Zeitbuchungen desselben Jahres zeigen dagegen auf den Satz des
Arbeitsgangs: Projekt-Auswertungen (Arbeitskosten, Nachkalkulation) rechnen sie danach mit dem
neuen Satz.

## BWA

`BwaUploadDto`:

```jsonc
{
  "id": 7, "jahr": 2026, "monat": 9, "typ": "MONATLICH",
  "dokumentArt": "SUMMEN_SALDEN",       // SUMMEN_SALDEN | AUSWERTUNG | UNBEKANNT
  "zaehltFuerStundensatz": true,         // = dokumentArt == SUMMEN_SALDEN
  "leseStatus": "GELESEN",               // GELESEN | NICHT_GELESEN
  "leseQuelle": "LOKAL",                 // LOKAL | KI | HAND | null
  "kontenrahmen": "SKR03",               // SKR03 | SKR04 | UNBEKANNT
  "originalDateiname": "…pdf",
  "pdfUrl": "/api/bwa/7/pdf",            // null bei rein von Hand angelegter BWA
  "uploadDatum": "2026-10-12T08:14:00",
  "herkunft": "EMAIL",                   // EMAIL | HOCHGELADEN | HAND
  "steuerberaterName": "…",              // null möglich
  "summeKosten": 31234.56,               // Summe betragKumuliert ?? betragMonat der Zeilen
  "anzahlZeilen": 23,
  "positionen": []                       // nur bei GET /{id} befüllt, sonst leer
}
```

`BwaPositionDto`: `{ "id", "kontonummer" (String, max 10, darf leer sein), "bezeichnung" (1–200),
"betragMonat" (null möglich), "betragKumuliert" (null möglich), "kostengruppe" (Enum oben),
"kostengruppeName", "quelle" (LOKAL | KI | HAND), "manuellGeaendert" (bool) }`

- `GET /api/bwa/jahre` – wie bisher.
- `GET /api/bwa/jahr/{jahr}` – Liste `BwaUploadDto` ohne Positionen, sortiert Monat absteigend
  (NULLS LAST), dann `dokumentArt` (`SUMMEN_SALDEN` zuerst), dann id absteigend. Höchstens eine
  Handvoll je Jahr, keine Paginierung nötig (max. 2 Dateien × 12 Monate + Jahresabschluss).
- `GET /api/bwa/{id}` – mit `positionen`, sortiert nach Kostengruppe, dann Kontonummer.
- `GET /api/bwa/{id}/pdf` – im Browser (`inline`), mit `?download=true` als Download
  (`attachment`); auch für hochgeladene Dateien. 404, wenn es keine Datei gibt (Hand-BWA, Datei
  fehlt). Fehlende BWA: 404 „Diese BWA gibt es nicht.“.
- `POST /api/bwa/hochladen` – multipart: `datei` (Pflicht, nur PDF – geprüft an Endung **und**
  `%PDF`-Kopf, max. 20 MB), optional `jahr`, `monat`. Liest sofort (Regel 6). Antwort 201
  `BwaUploadDto` mit Positionen. 400: „Bitte eine PDF-Datei hochladen.“, „Die Datei ist größer als
  20 MB.“, „Bitte ein Jahr zwischen 2000 und 2100 angeben.“, „Der
  Monat muss zwischen 1 und 12 liegen.“. Reihenfolge für Jahr und Monat: Parameter, dann Text der
  PDF, dann Dateiname (kein geratener Vormonat). Liefert keine Quelle beides: **422** „Monat und Jahr
  ließen sich nicht erkennen. Bitte von Hand angeben.“; der Client fragt dann nach und sendet erneut
  mit `jahr`/`monat` (er erkennt den Fall am Status, nicht am Text). Die Datei liegt unter einer UUID in
  `uploads/bwa/`; als `originalDateiname` bleibt nur der reine Dateiname.
- `POST /api/bwa/hand` – Body `{ "jahr", "monat" (1–12 oder null = Jahreswerte) }` legt eine leere
  BWA `herkunft = HAND`, `dokumentArt = SUMMEN_SALDEN` zum Eintippen an. 201 `BwaUploadDto`.
  400, wenn es für Jahr/Monat schon eine zählende BWA gibt: „Für 9/2026 gibt es schon eine BWA.
  Bitte die Zeilen dort ergänzen.“
- `PUT /api/bwa/{id}` – Body `{ "jahr", "monat", "dokumentArt" }` → 200 `BwaUploadDto`
  (mit Positionen). 400: „Bitte eine gültige Art wählen.“ und die Jahr-/Monat-Meldungen oben.
- `POST /api/bwa/{id}/neu-lesen` – liest erneut nach Regel 6 → 200 `BwaUploadDto` mit Positionen.
  400 bei `herkunft = HAND`: „Diese BWA wurde von Hand angelegt und hat keine Datei.“, 400 „Die
  Datei dieser BWA ist nicht mehr da.“, wenn die Datei fehlt.
- `POST /api/bwa/{id}/positionen` – Body `{ kontonummer, bezeichnung, betragMonat, betragKumuliert,
  kostengruppe }` → 201 `BwaPositionDto` (`quelle = HAND`, `manuellGeaendert = true`).
  Mindestens einer der Beträge Pflicht: „Bitte einen Betrag eintragen.“
  Beträge −10.000.000 bis 10.000.000 (Gutschriften dürfen negativ sein): „Der Betrag muss zwischen
  -10.000.000 und 10.000.000 € liegen.“ Weitere 400: „Bitte eine Bezeichnung eintragen.“, „Die
  Bezeichnung darf höchstens 200 Zeichen lang sein.“, „Die Kontonummer besteht aus höchstens 10
  Ziffern.“ (nur Ziffern), „Bitte eine Kostengruppe wählen.“. Zeile einer anderen BWA → 404
  „Diese Zeile gibt es nicht.“.
- `PUT /api/bwa/{id}/positionen/{positionId}` – gleicher Body → 200, setzt `manuellGeaendert = true`.
- `DELETE /api/bwa/{id}/positionen/{positionId}` → 204. Eine gelöschte gelesene Zeile kommt beim
  nächsten „Neu lesen“ wieder (im Info-Text sagen).
- `DELETE /api/bwa/{id}` – wie bisher, löscht Zeilen mit.

Entfällt: Freigabe (`freigegeben*`), `kostenAusRechnungen`, `kostenAusBwa`, `gesamtGemeinkosten`,
`aiConfidence`, `inRechnungenGefunden`, `rechnungssumme`, `differenz` (Felder und Spalten, sofern
niemand sie mehr liest).

**Altbestand:** Beim Start liest ein idempotenter Nachlauf (`BwaAltbestandNachlesen`, 90 s nach
dem Start, danach alle 6 h) jede BWA mit `leseQuelle IS NULL` und noch ohne Leseversuch
(`analyseDatum IS NULL`, die Migration V451 leert es einmal) einmal **lokal** neu (nie per KI), in
Blöcken zu 10, jede BWA in eigener Transaktion. Fehlt die Datei, entscheidet der Dateiname über die
Art. Jede angefasste BWA bekommt ein `analyseDatum` und wird nie wieder ausgewählt. Fehler je BWA
nur geloggt (ID, kein Inhalt). Abschalten: `bwa.nachlesen.aktiv=false`.

## KI-Funktion „Steuerberater-Auswertungen (BWA) auslesen“

Neuer Wert `KiFunktion.BWA_AUSLESEN` (Fähigkeit PDF, Stufe STANDARD) mit dem Merkmal
**„braucht Zustimmung“**: Die Funktion ist **aus**, bis ein Admin sie ausdrücklich einschaltet –
auch wenn ein Anbieter mit Schlüssel da ist. Gespeichert in `system_setting`
(`ai.funktion.bwa_auslesen.zugestimmt` – klein geschrieben wie alle Einstellungen je Funktion;
Wert ist der Anbieter, dem zugestimmt wurde, z. B. `MISTRAL`, Standard `false`). Die Zustimmung gilt
genau diesem Anbieter: Wechselt danach der Standard-Anbieter oder die eigene Wahl der Funktion, ist
sie wieder aus (`zugestimmt = false`, der Hinweis nennt beide Anbieter), bis ein Admin für den neuen
Anbieter erneut einschaltet. Auch mit Zustimmung springt für diese Funktion **kein Ersatz-Anbieter** ein:
Kann der gewählte Anbieter es nicht oder fehlt sein Schlüssel, bleibt sie aus (Hinweis nennt den
Grund). Die Prod-Kopie setzt die Zustimmung beim Abschotten auf `false`.

- `GET /api/settings/ki` – `Funktion` bekommt zwei Felder: `brauchtZustimmung` (bool),
  `zugestimmt` (bool). Ohne Zustimmung: `status = "AUS"`, `hinweis` = „Ausgeschaltet. Die BWA
  enthält Firmenzahlen. Sie geht nur an eine KI, wenn Sie das hier einschalten.“
- `PUT /api/settings/ki/funktionen/{funktion}/zustimmung` Body `{ "zugestimmt": true }` → 200 wie
  `GET /api/settings/ki`. Zugestimmt wird dem Anbieter, der in dem Moment für die Funktion gilt. 400 bei einer Funktion ohne `brauchtZustimmung`.
- Die BWA nutzt nicht mehr `DOKUMENT_ANALYSE`, sondern nur `BWA_AUSLESEN`. Die KI bekommt die
  ganze PDF und liefert alle Konten; Lohn-, Privat-, Erlös- und Materialzeilen verwirft der Server
  vor dem Speichern. Die rohe KI-Antwort wird weder gespeichert noch geloggt.
- Ausnahme: Steuerberater-PDFs, deren Name **nicht** nach BWA aussieht (kein „bwa“, „summen“,
  „salden“, „vorjahresvergleich“, „betriebswirtschaftlich“), schickt der Mail-Import wie bisher zur
  Einordnung über `DOKUMENT_ANALYSE` an die KI (Lohnabrechnungen werden so erkannt und geteilt).

## Kontenbereiche je Kostengruppe

| Kostengruppe | SKR03 | SKR04 |
| --- | --- | --- |
| `RAUM` | 4200–4299, 2375 (Grundsteuer) | 6305–6359, 7680 (Grundsteuer) |
| `VERSICHERUNG_BEITRAG` | 4360–4399 | 6400–6449 |
| `FAHRZEUG` | 4500–4599, 8921/8924 (Privatanteil, mindert) | 6500–6599, 7685 (Kfz-Steuer), 4645/4639 (Privatanteil, mindert) |
| `WERBUNG` | 4600–4659 | 6600–6649 |
| `REISE` | 4660–4699 | 6650–6699 |
| `INSTANDHALTUNG_WERKZEUG` | 4800–4819, 4960–4969, 4980–4989 | 6450–6499, 6835–6854 |
| `BUERO_TELEFON` | 4910–4944, 8922/8918 (Privatanteil, mindert) | 6800–6820, 4646/4638 (Privatanteil, mindert) |
| `BERATUNG` | 4950–4959 | 6825–6834 |
| `ABSCHREIBUNG` | 4820–4899 | 6200–6299 |
| `ZINSEN_BANK` | 2100–2149, 4970–4979 | 7300–7399, 6855–6859 |
| `SONSTIGES` | 4300–4319, 4330–4359, 4400–4499, 4700–4779, 4790–4799, 4900–4908, 4945 | 6300–6302, 6304, 6360–6389, 6700–6779, 6790–6799, 6821, 6860–6879, 7650–7699 |

Nie gespeichert (u. a.): SKR03 4000–4199 (Material, Löhne, Sozialabgaben inkl. BG), 4320–4329
(Gewerbesteuer), 4780–4789 und 4909 (Fremdleistungen), 4946–4949 (freiwillige Sozialleistungen,
Vergütungen an Mitunternehmer), 4990–4999 (kalkulatorische Kosten), 1800–1899 (Privat), Klassen 0,
1, 3, 8 (außer Privatanteil 8918/8921/8922/8924), 9 und das übrige 2er-Konto (neutral, Ertragsteuern, Forderungsverluste); SKR04 5000–6199
(Material, Fremdleistungen, Personal), 6303, 6390–6399, 6780–6789, 6822–6824, 6880–6999 (Abgänge,
Forderungsverluste, kalkulatorisch), 7000–7649 (Erträge, Ertragsteuern), 2100–2199 (Privat),
4000–4999 (Erlöse) – außer den Privatanteil-Konten oben.
