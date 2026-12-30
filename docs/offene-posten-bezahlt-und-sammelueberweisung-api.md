# Offene Posten: gezahlter Betrag, Lieferanten-Bankverbindungen, Sammelüberweisung (Issues #545, #546)

API-Vertrag zwischen Backend und Frontend. Gilt nur für **Eingangsrechnungen** (Geld geht an Lieferanten).
Beträge in Euro als JSON-Zahl mit höchstens 2 Nachkommastellen. Datum als `yyyy-MM-dd`.
Fehler: `400 {message}` in Handwerker-Sprache, `401`, `403 {message}`, `404`.

**Recht „Rechnungen genehmigen“** = dieselbe Prüfung wie heute bei `PATCH /api/offene-posten/eingang/{id}/genehmigen`
(`darfGenehmigen` im `EingangsrechnungDto`). Es gilt für: Rechnung genehmigen, Bankverbindung bestätigen, Bankverbindung
als bestätigt anlegen, Standard-Bankverbindung festlegen, Glocke `BANKVERBINDUNG_NEU`. Ohne Recht →
`403 {message: "Das dürfen nur Mitarbeiter, die Rechnungen genehmigen dürfen."}` (Standard festlegen: eigener Satz, siehe B).

**Sammelüberweisung (Vorschau, Datei, Sammel-Bezahlt): „Genehmigte Rechnungen sehen“ oder „Rechnungen genehmigen“.**
Ablauf im Betrieb: Der Werkstattmeister prüft und genehmigt die Rechnung, die Buchhaltung lädt danach die Datei für die
Bank herunter, ohne selbst genehmigen zu dürfen. Ohne beide Rechte →
`403 {message: "Das dürfen nur Mitarbeiter, die Eingangsrechnungen sehen oder genehmigen dürfen."}`.
- Mit „genehmigen“: alle Rechnungen; nicht genehmigte erscheinen in der Vorschau mit Sperrgrund „Noch nicht genehmigt“.
- Mit nur „sehen“: nicht genehmigte Rechnungen gibt es für den Aufrufer nicht, auch nicht über eine direkte ID (Vorschau
  und Datei lassen sie weg wie unbekannte, Sammel-Bezahlt zählt sie als übersprungen).
- **Drei Haken je Abteilung** braucht die Buchhaltung dafür (Einstellungen → Abteilungen & Rechte):
  1. Eingangsrechnungen → „Genehmigte Rechnungen sehen“ (oder „Rechnungen genehmigen“);
  2. „Finanzen & Controlling“ (`darfFinanzenSehen`), sonst 403 für alles unter `/api/offene-posten/**`;
  3. Dokumente & Belege → Rechnung „Sehen“ (Dokumenttyp-Recht), sonst gibt es die Rechnungen für den Aufrufer nicht:
     Vorschau leer, Datei 400 „Keine der ausgewählten Rechnungen kann überwiesen werden.“, Sammel-Bezahlt überspringt sie.
- Nicht genehmigte Rechnungen und unbestätigte Bankverbindungen kommen nie in die Datei.
- **Höchstbetrag ohne „Rechnungen genehmigen“:** In `POST …/sammelueberweisung` und `POST …/bezahlt-sammel` darf der Betrag
  je Rechnung höchstens `betragBrutto` sein, sonst `400 {message: "Der Betrag darf nicht höher sein als der Rechnungsbetrag."}`.
  Es entsteht keine Datei bzw. keine Rechnung wird als bezahlt markiert. Geprüft werden nur Rechnungen, die der Aufrufer
  sieht und die überweisbar sind; alle anderen fallen wie bisher still weg. Mit „genehmigen“ ist auch mehr erlaubt.
- **Nach der Freigabe gesperrt:** Rechnungsdaten einer genehmigten Rechnung ändert über `PUT /api/lieferant-dokumente/{id}`
  nur, wer genehmigen darf, sonst `403 {message: "Diese Rechnung ist schon freigegeben. Ändern dürfen sie nur Mitarbeiter,
  die Rechnungen genehmigen dürfen."}`. Felder und Ausnahmen: `docs/LIEFERANTEN_DOKUMENTEN.md`, Abschnitt 6.3.

---

## A. Gezahlter Betrag (#545)

### `PUT /api/offene-posten/eingang/{id}/bezahlt` (erweitert)
Body: `{ "bezahlt": boolean, "gezahltBrutto"?: number }`
- `bezahlt=true` mit `gezahltBrutto`: muss > 0 und ≤ 99.999.999,99 sein, höchstens 2 Nachkommastellen, sonst
  400 „Bitte gib einen Betrag über 0 € ein.“ Gespeichert in `tatsaechlichGezahlt`; `mitSkonto = gezahltBrutto < betragBrutto`
  (false, wenn `betragBrutto` fehlt); `bezahltAm = heute`.
- `bezahlt=true` ohne `gezahltBrutto`: bisheriger Vorschlag als Rückfall (Skonto-Betrag, wenn Frist läuft, sonst brutto).
- `bezahlt=false`: setzt wie bisher zurück (`tatsaechlichGezahlt`, `mitSkonto`, `bezahltAm` leer).
- **Gutschriften** (Typ GUTSCHRIFT oder negativer Bruttobetrag): kein Betrag. Mit `gezahltBrutto` → 400
  „Bei Gutschriften wird kein Betrag erfasst.“; ohne Betrag nur der Haken (`tatsaechlichGezahlt` bleibt leer).
- **Sichtbarkeit wie `GET /eingang`:** mit „Rechnungen genehmigen“ alle, mit nur „Rechnungen sehen“ die genehmigten,
  ohne beides keine; dazu die Dokumenttyp-Rechte. Sonst 404 „Rechnung nicht gefunden.“
- Antwort 200: das aktualisierte `EingangsrechnungDto`.

### `PATCH /api/offene-posten/eingang/{id}/gezahlt` (neu)
Body: `{ "gezahltBrutto": number }` – Betrag einer schon bezahlten Rechnung ändern. Gleiche Prüfung wie oben.
Nicht bezahlt → 400 „Die Rechnung ist noch nicht als bezahlt markiert.“ Gutschrift → 400 „Bei Gutschriften wird kein
Betrag erfasst.“ Sichtbarkeit wie `PUT …/bezahlt` (sonst 404). Antwort 200: `EingangsrechnungDto`.

### Automatisch bezahlte Rechnungen
Vorauskasse/Lastschrift/„beim Eingang bezahlt“ (`markiereAutomatischBezahlt`):
- **ohne Skonto** (`skontoProzent` leer oder 0): ohne Dialog `tatsaechlichGezahlt = betragBrutto`.
- **mit Skonto** (Nutzervorgabe: bei Skonto immer der Dialog): `tatsaechlichGezahlt` = Vorschlag (Skonto-Betrag, wenn die
  Frist am Rechnungseingang lief, sonst brutto) **und** neue Spalte `lieferant_geschaeftsdokument.gezahlt_bestaetigen`
  (bool, Standard false, V472) = `true`. Das DTO liefert sie als `gezahltBestaetigen`; das Frontend zeigt in der Zeile
  „Betrag bestätigen“, der Klick öffnet den Dialog „Wie viel hast du bezahlt?“. Jedes Speichern über `PUT …/bezahlt`
  oder `PATCH …/gezahlt` setzt `gezahltBestaetigen = false`. Haken herausnehmen ebenso.
- **Gutschriften:** nur der Haken, kein Betrag, kein `gezahltBestaetigen` (auch wenn der Typ erst nach dem
  automatischen Bezahlt-Setzen feststeht).

### Dialog im Frontend (Nutzervorgabe)
Beim Setzen des Hakens kommt **immer** der Dialog „Wie viel hast du bezahlt?“, vorbelegt mit `vorschlagGezahltBrutto`.
Läuft Skonto, steht darunter „Rechnungsbetrag 1.190,00 € · mit 2 % Skonto 1.166,20 €“ mit zwei Schnellwahl-Knöpfen
(„Mit Skonto“ / „Voller Betrag“).

### Erfolgsanalyse
`ErfolgsanalyseMonate` nutzt **immer** `tatsaechlichGezahlt`, wenn gesetzt (nicht nur bei `mitSkonto`), zurückgerechnet auf
netto: `gezahlt × betragNetto / betragBrutto`, wenn beide da; sonst `gezahlt / (1 + mwstSatz)` (Satz als Anteil, siehe unten), sonst 19 %. Ist der Betrieb Kleinunternehmer, zählt der gezahlte Betrag voll (siehe `RECHNUNGSWESEN.md` 5.4).
Gutschriften zählen immer mit ihrem (negativen) `betragNetto`.

---

## B. Bankverbindungen am Lieferanten (#546)

Tabelle `lieferant_bankverbindung` (1:n, Migration V472): `id`, `lieferant_id` (FK, ON DELETE CASCADE), `iban`
(VARCHAR(34), ohne Leerzeichen, groß), `bic` (VARCHAR(11), null), `kontoinhaber` (VARCHAR(140), null), `bank_name`
(VARCHAR(140), null), `bestaetigt` (bool), `bestaetigt_am`, `bestaetigt_von` (VARCHAR(200)), `zuletzt_gesehen_am` (date),
`quelle` (VARCHAR(20): `HAND`, `KI`, `ZUGFERD`, `XRECHNUNG`), `aktiv` (bool), `standard` (bool), `erstellt_am`.
Eindeutig `(lieferant_id, iban)`. Dazu `lieferant_geschaeftsdokument.bankverbindung_id` (FK, null, ON DELETE SET NULL).
Keine IBAN auf der Rechnung selbst.

`LieferantBankverbindungDto`:
```json
{ "id": 1, "iban": "DE02120300000000202051", "bic": "BYLADEM1001", "kontoinhaber": "Muster GmbH",
  "bankName": "Musterbank", "bestaetigt": true, "bestaetigtAm": "2026-12-20T10:15:00", "bestaetigtVon": "Max Mustermann",
  "zuletztGesehenAm": "2026-12-18", "quelle": "HAND", "aktiv": true, "standard": true, "erstelltAm": "2026-12-01T08:00:00" }
```
`iban` kommt ohne Leerzeichen; das Frontend formatiert in Vierergruppen.

### `GET /api/lieferanten/{lieferantId}/bankverbindungen`
Antwort 200: `{ "eintraege": LieferantBankverbindungDto[], "darfBestaetigen": boolean }`.
Ohne Seiten (fachlich begrenzt: höchstens 50 je Lieferant). Sortierung: `standard` zuerst, dann aktive, dann `id`.
404, wenn es den Lieferanten nicht gibt.

### `POST /api/lieferanten/{lieferantId}/bankverbindungen` → 201 `LieferantBankverbindungDto`
Body: `{ "iban": string, "bic"?: string, "kontoinhaber"?: string, "bankName"?: string, "standard"?: boolean }`
- IBAN: Leerzeichen raus, groß, Format `^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$`, Länge je Land (DE = 22), Prüfziffer Mod 97 = 1.
  Sonst 400 „Die IBAN ist ungültig. Bitte prüfe die Eingabe.“
- BIC (optional): 8 oder 11 Zeichen, sonst 400 „Der BIC ist ungültig (8 oder 11 Zeichen).“
- Schon vorhanden → 400 „Diese IBAN ist bei dem Lieferanten schon eingetragen.“; mehr als 50 → 400 „Mehr als 50 Bankverbindungen je Lieferant sind nicht möglich.“
- Von Hand angelegt: `quelle = HAND`; `bestaetigt = true` nur, wenn der Aufrufer das Recht „Rechnungen genehmigen“ hat, sonst `false`.
- `standard = true` nimmt den Standard bei allen anderen Verbindungen des Lieferanten weg (immer höchstens eine).
- `standard = true` nur mit Recht, sonst 403 „Die Standard-Bankverbindung dürfen nur Mitarbeiter festlegen, die
  Rechnungen genehmigen dürfen.“

### `PUT /api/lieferanten/{lieferantId}/bankverbindungen/{id}` → 200 `LieferantBankverbindungDto`
Body wie POST. Ändert sich die IBAN, gilt für `bestaetigt` dieselbe Regel wie beim Anlegen. Ändern sich `kontoinhaber`
oder `bic` einer bestätigten Verbindung: mit Recht bleibt sie bestätigt, ohne Recht wird sie unbestätigt
(`bestaetigtAm`/`bestaetigtVon` leer). `standard` ändern (an oder aus) nur mit Recht, sonst 403 (Satz wie POST);
derselbe Wert wie bisher ist ohne Recht erlaubt.

### `POST /api/lieferanten/{lieferantId}/bankverbindungen/{id}/bestaetigen` → 200 `LieferantBankverbindungDto`
Nur mit Recht (sonst 403). Setzt `bestaetigt`, `bestaetigtAm`, `bestaetigtVon` (aus der Anmeldung, `FrontendUserPrincipal.anzeigenameAus`).

### `PATCH /api/lieferanten/{lieferantId}/bankverbindungen/{id}/aktiv` → 200 `LieferantBankverbindungDto`
Body `{ "aktiv": boolean }`. Kein DELETE (Nachvollziehbarkeit). Deaktivieren darf jeder. Wieder aktivieren: mit Recht
bleibt eine bestätigte Verbindung bestätigt, ohne Recht wird sie unbestätigt.

`LieferantDetailDto` bekommt `bankverbindungAnzahl` (aktive) für den Zähler am Reiter.

### Abgleich beim Einlesen jeder Eingangsrechnung
ZUGFeRD, XRechnung (CII und UBL) und KI liefern IBAN (+ BIC, Kontoinhaber, wenn vorhanden). Nach der Zuordnung des Lieferanten:
- ungültige IBAN (Prüfziffer) oder die eigene IBAN aus `Firmeninformation` → ignorieren;
- **bekannt** (gleiche IBAN beim Lieferanten, auch deaktiviert) → `zuletztGesehenAm = heute`, Rechnung verweist auf diese
  Verbindung. Ist sie deaktiviert: Hinweis „Rechnung nennt eine deaktivierte Bankverbindung – bitte beim Lieferanten prüfen“
  und Sperrgrund „Rechnung nennt eine deaktivierte Bankverbindung“ – kein stilles Ausweichen auf den Standard;
- **neu** → neue Verbindung mit `bestaetigt = false`, `quelle` = KI/ZUGFERD/XRECHNUNG, Rechnung verweist darauf;
- **keine IBAN** → Rechnung verweist auf nichts; beim Überweisen gilt die bestätigte Standard-Verbindung (sonst die einzige bestätigte aktive).
- Gutschriften: kein Abgleich.
IBANs nie ins Log (nur Fehlerart und Dokument-ID).

„Bitte prüfen“ (`EingangsrechnungPruefhinweise`): neuer Hinweis
„Neue Bankverbindung – bitte beim Lieferanten telefonisch prüfen“, wenn die Rechnung auf eine unbestätigte Verbindung zeigt
und noch nicht bezahlt ist. Glocke: eigene Quelle für unbestätigte, aktive Bankverbindungen
(„Neue Bankverbindung bei <Lieferant>“, Link auf den Lieferanten, Reiter `bankverbindungen`).

---

## C. Sammelüberweisung (#546)

Recht für alle drei Endpunkte: „Genehmigte Rechnungen sehen“ oder „Rechnungen genehmigen“ (siehe oben).

`EingangsrechnungDto` bekommt:
- `vorschlagGezahltBrutto` (number|null): Skonto-Betrag, wenn die Skontofrist heute noch läuft, sonst `betragBrutto`;
  bei Gutschriften `null`.
- `betragMitSkonto` (number|null): Bruttobetrag minus Skonto, unabhängig von der Frist; ohne Skonto und bei Gutschriften `null`.
- `ueberweisungSperrgrund` (string|null): `null` = kann in die Sammelüberweisung, sonst einer der festen Sätze unten (Stand heute).
- `zurueckgestellt` (`{grund, text, lieferungId}`|null): Ware fehlt oder ist reklamiert, siehe [WARENEINGANG_BUERO.md](WARENEINGANG_BUERO.md). Steht auch da, wenn `ueberweisungSperrgrund` einen früheren Grund nennt.

Feste Sperrgründe (in dieser Reihenfolge geprüft):
1. „Schon bezahlt“
2. „Gutschrift – wird nicht überwiesen“
3. „Nur Rechnungen können überwiesen werden“ (anderer Belegtyp als RECHNUNG)
4. „Noch nicht genehmigt“
5. „Wird per Lastschrift, Vorauskasse oder Karte bezahlt“ (`zahlungsart` gesetzt und nicht `UEBERWEISUNG`)
6. „Betrag fehlt“
7. „Zurückgestellt – Ware noch klären“ (gilt auch für „bezahlt-sammel“; einzeln als bezahlt markieren geht weiter)
8. „Mehrere Bankverbindungen – bitte eine als Standard festlegen“ (mehrere bestätigte, keine Standard-Verbindung, keine an der Rechnung)
9. „Keine Bankverbindung beim Lieferanten“
10. „Rechnung nennt eine deaktivierte Bankverbindung“
11. „Bankverbindung noch nicht bestätigt“

### `POST /api/offene-posten/eingang/sammelueberweisung/vorschau` → 200
Body: `{ "ids": number[] (1–200), "ausfuehrungsdatum": "yyyy-MM-dd" }` (heute bis heute + 90 Tage, sonst 400
„Das Ausführungsdatum muss zwischen heute und in 90 Tagen liegen.“; leere/zu viele ids → 400 „Bitte wähle 1 bis 200 Rechnungen aus.“).
```json
{ "posten": [ { "id": 7, "lieferantName": "Muster GmbH", "dokumentNummer": "RE-123", "betrag": 1166.20,
                "mitSkonto": true, "iban": "DE02120300000000202051", "kontoinhaber": "Muster GmbH",
                "verwendungszweck": "RE-123 Kd-Nr 4711", "sperrgrund": null } ],
  "anzahl": 1, "summe": 1166.20,
  "auftraggeberName": "Mustermann Metallbau", "auftraggeberIban": "DE…",
  "auftraggeberFehler": null }
```
- `betrag`: Brutto minus Skonto, wenn `ausfuehrungsdatum` ≤ Skontofrist, sonst brutto.
- `anzahl`/`summe` nur über Posten ohne `sperrgrund`.
- `auftraggeberFehler`: „In den Firmendaten fehlt die eigene IBAN.“ bzw. „… ist ungültig.“ oder `null`.
- Unbekannte/nicht sichtbare ids werden weggelassen (gleiche Sichtbarkeit wie `GET /eingang`: mit nur „sehen“ auch nicht
  genehmigte).

Die Vorschau liefert zusätzlich je Posten `betragBrutto` (voller Betrag) und `skontoBetrag` (number|null, Betrag mit Skonto,
wenn die Rechnung Skonto hat – unabhängig von der Frist) sowie `skontoProzent` und `skontoFrist`, damit das Frontend die
Schnellwahl „Mit Skonto / Voller Betrag“ anbieten kann.

**Nutzervorgabe:** Vor dem Export zeigt die Übersicht den Betrag je Rechnung als Eingabefeld; läuft Skonto, ist der
Skonto-Betrag vorbelegt und änderbar. Die Datei wird mit den (ggf. geänderten) Beträgen erzeugt.

### `POST /api/offene-posten/eingang/sammelueberweisung` → 200 Datei
Body: `{ "ausfuehrungsdatum": "yyyy-MM-dd", "posten": [ { "id": number, "betrag"?: number } ] }` (1–200 Posten).
`betrag` fehlt → berechneter Betrag wie in der Vorschau; gesetzt → > 0 und ≤ 99.999.999,99, 2 Nachkommastellen, sonst 400
„Bitte gib für jede Rechnung einen Betrag über 0 € ein.“ Posten mit Sperrgrund und nicht sichtbare (wie in der Vorschau) werden weggelassen. Antwort `application/xml`, `Content-Disposition: attachment; filename="Sammelueberweisung_<ausfuehrungsdatum>.xml"`.
SEPA pain.001.001.09 (Namespace `urn:iso:std:iso:20022:tech:xsd:pain.001.001.09`), eine `PmtInf`, ein `CdtTrfTxInf` je Posten
ohne Sperrgrund. Auftraggeber aus `Firmeninformation` (Name, IBAN, BIC falls vorhanden). Empfänger = `kontoinhaber`, sonst Lieferantenname
(max. 70 Zeichen); Verwendungszweck = Rechnungsnummer + „ Kd-Nr <eigeneKundennummer>“ (max. 140). Texte auf den SEPA-Zeichensatz
umgeschrieben (ä→ae …). `MsgId`/`PmtInfId` eindeutig (≤ 35 Zeichen). Vor der Ausgabe gegen die XSD geprüft.
Kein Posten überweisbar → 400 „Keine der ausgewählten Rechnungen kann überwiesen werden.“; Auftraggeber-Fehler → 400 mit dessen Text.
Es wird nichts gespeichert und nichts an eine Bank gesendet.

### `POST /api/offene-posten/eingang/bezahlt-sammel` → 200 `{ "anzahl": number, "uebersprungen": number }`
Body: `{ "bezahltAm": "yyyy-MM-dd", "posten": [ { "id": number, "gezahltBrutto": number } ] }` (1–200 Posten).
Markiert alle als bezahlt mit dem Betrag (Regeln wie A), in einer Transaktion. Jeder Posten wird vorher noch einmal mit
denselben Sperrgründen wie die Vorschau geprüft: schon bezahlte, unbekannte, nicht sichtbare und inzwischen gesperrte
(z. B. Bankverbindung deaktiviert, Genehmigung zurückgenommen) werden übersprungen und in `uebersprungen` gezählt.

---

## Umsetzung im Backend: Präzisierungen zum Vertrag

- **MwSt-Satz:** `mwstSatz` steht in der Datenbank als Anteil (`0.19`), nicht als Prozent. Die Erfolgsanalyse rechnet
  deshalb `gezahlt / (1 + mwstSatz)`; Werte ab 1 gelten als Prozent (`19` → `0.19`). Fehlt der Satz, 19 %.
- **Mehrere bestätigte Bankverbindungen ohne Standard** (und keine an der Rechnung): eigener Sperrgrund
  „Mehrere Bankverbindungen – bitte eine als Standard festlegen“ – das Programm rät nicht, welches Konto gemeint ist.
- **Nur unbestätigte aktive Verbindungen:** Sperrgrund „Bankverbindung noch nicht bestätigt“.
- **`PATCH …/genehmigen` ohne Recht:** 403 jetzt mit `{message}` (gleicher Satz wie oben).
- **`bezahltAm` bei `bezahlt-sammel`:** Pflicht, zwischen heute − 1 Jahr und heute + 90 Tagen, sonst 400
  „Bitte gib ein gültiges Bezahldatum an.“ Erst wird alles geprüft, dann geschrieben.
- **Deaktivieren** nimmt den Standard weg; eine Standard-Verbindung ist immer aktiv.
- **Obergrenze 50 Verbindungen je Lieferant:** auch beim automatischen Abgleich – eine 51. IBAN aus einer Rechnung wird
  nicht angelegt (Log-Warnung ohne IBAN), die Rechnung verweist dann auf nichts.
- **Lieferant gewechselt:** Zeigt eine Rechnung auf eine Bankverbindung eines anderen Lieferanten (oder hat keinen), fällt
  der Verweis weg – zentral in `LieferantDokument.setLieferant` und vor jedem Abgleich
  (`LieferantGeschaeftsdokument.entferneFremdeBankverbindung()`). Heute ändert kein Schreibweg den Lieferanten eines
  bestehenden Dokuments; die Regel sichert künftige Wege ab.
- **PDF+XML-Paar:** Liest die E-Rechnung eine IBAN, zeigt auch der KI-Partner mit derselben Rechnungsnummer auf diese
  Verbindung.
- **Auftraggeber-Fehler:** „In den Firmendaten fehlt die eigene IBAN.“, „Die eigene IBAN in den Firmendaten ist ungültig.“,
  zusätzlich „In den Firmendaten fehlt der Firmenname.“
- **SEPA-Datei:** `EndToEndId` = Rechnungsnummer (SEPA-Zeichensatz, ≤ 35, sonst `NOTPROVIDED`); ohne eigenen BIC
  `DbtrAgt/FinInstnId/Othr/Id = NOTPROVIDED`; Empfänger-BIC nur, wenn bekannt. `BtchBookg = true` (eine Sammelbuchung
  auf dem Kontoauszug), Entgelt `SLEV`. Passt die Datei wider Erwarten nicht zur XSD → 500
  „Die Überweisungsdatei konnte nicht erzeugt werden.“
- **Doppelte IDs** in der Auswahl zählen einmal; die Reihenfolge der Vorschau folgt der Auswahl.
- **Glocke:** Typ `BANKVERBINDUNG_NEU`, Titel „Neue Bankverbindung bei <Lieferant>“, Untertitel „IBAN endet auf 2051 –
  bitte beim Lieferanten telefonisch prüfen“, nur für Mitarbeiter mit dem Recht „Rechnungen genehmigen“.
- **Alle Wege gleichen ab:** Analyse und Neu-Auslesen, E-Mail-Anhang (`EmailAttachmentProcessingService`), „Dokument
  hochladen“ (`LieferantDokumentImportService`) und Scanner-Beleg (`service/beleg/ScanDokumentAnlage`). Beim Hochladen
  wandert das Konto über den Browser (`bankkonto` in Analyse-Antwort und Import): nur ein Vorschlag, unbekannte Quelle
  oder „HAND“ zählt als KI, neue IBANs bleiben unbestätigt.
- **Ältere Rechnungen** ohne Verweis bekommen ihn nur durch erneutes Auslesen.

Die XSD `src/main/resources/sepa/pain.001.001.09.xsd` stammt unverändert von iso20022.org (siehe `THIRD-PARTY-LICENSES.md`).
