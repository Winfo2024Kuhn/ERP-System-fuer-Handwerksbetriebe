# Wareneingangskontrolle am Handy

Issue #628, Teil 1: Einstellung am Rechner und Kontrolle am Handy. Was das Büro damit macht (Tab „Wareneingang“, Mängel klären, Rechnungen zurückstellen, Nachweis) steht in [WARENEINGANG_BUERO.md](WARENEINGANG_BUERO.md). Werkstoffzeugnisse gehören über den Lieferschein zur Position und zum Projekt ([WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md)). Es fehlen noch: Zeugnis und Prüfprotokoll bei der Kontrolle, Kontrolle ohne Lieferschein (nur gegen die Auftragsbestätigung), gesicherte Lager-Kostenstelle.

## Einstellung

Ein Schalter für den ganzen Betrieb, `system_setting` `wareneingang.erweiterte-kontrolle`, Voreinstellung `false`.

| Wert | Ablauf am Handy |
|---|---|
| `false` | Lieferschein scannen, fertig. Beim Scan werden keine Positionen gespeichert, es gibt keine Kontrolle. |
| `true` | Nach dem Scan oder aus der Liste „Ware angekommen“ die Positionen kontrollieren. |

Frühere Kontrollen bleiben nach dem Umschalten erhalten.

## Regeln

- **Der Mitarbeiter wird nie nach Projekt, Kostenstelle oder Bestellung gefragt.** Keine Preise und keine Beträge in irgendeiner Antwort.
- **Rechte (Server):** kontrollieren und Liste sehen darf, wer Lieferscheine scannen darf (`ScanRechte.darf(LIEFERSCHEIN)`). Ohne dieses Recht immer 403, auch bei einem fehlenden Dokument. Mit Recht 404, wenn es das Dokument nicht gibt, es kein Lieferschein ist, das Büro es ausgeblendet hat oder die Kontrolle einem anderen gehört (Fotos).
- **Eine Lieferung = ein Lieferanten-Dokument vom Typ `LIEFERSCHEIN`**, egal ob aus Scan oder E-Mail. Wurde der gescannte Lieferschein als Doppel erkannt, ist es das vorhandene Dokument.
- **Genau eine Kontrolle je Lieferung.** Die Datenbank sichert das ab. Eine zweite ergibt 409.
- **Die Kontrolle speichert eine Kopie der Positionen** (Bezeichnung, Artikelnummer, Werkstoff, Abmessung, Charge, Mengen, Einheit). `LieferantDokumentPosition` wird beim erneuten Auslesen gelöscht und neu angelegt, darauf darf nichts dauerhaft verweisen.
- **Nur Ware wird kontrolliert** (`PositionsArt.WARE`), keine Fracht und keine Zuschläge.
- **Vergleich mit der Bestellung:** Nur wenn genau eine Bestellung unmittelbar mit dem Lieferschein verknüpft ist. Mehrere Fassungen derselben Auftragsbestätigung sind eine Bestellung; verglichen wird mit der geltenden, und Lieferscheine an alten Fassungen zählen als frühere Lieferungen (`GeltendeBestellung`). Sonst `bestellung = null` und nur der Lieferschein zählt.
- **Teillieferungen:** Mengen der anderen Lieferscheine zur selben Auftragsbestätigung werden zusammengezählt. Weniger als bestellt ist kein Fehler, sondern „noch offen“. Lieferscheine mit gleicher Nummer zählen dabei nur einmal, ausgeblendete gar nicht.
- **Einheiten:** Verschiedene Einheiten werden nie verrechnet, Hinweis `EINHEIT_PRUEFEN`, auch wenn nur eine Seite eine Einheit nennt. Unsichere Paare werden als `UNSICHER` gezeigt, nicht geraten.
- **Mängel ergeben genau eine Reklamation** zum Lieferschein, in derselben Transaktion, Status `OFFEN`, mit lesbarer Beschreibung je Position. Ohne Mangel entsteht keine. Verschickt wird nichts.

## Endpunkte

### Einstellung (PC)

`GET /api/einstellungen/wareneingang` und `PUT /api/einstellungen/wareneingang`, Körper und Antwort `{ "erweitert": boolean }`. Schreiben nur Admin (403). Fehlt `erweitert`: 400.

### Handy

Mitarbeiter immer aus `HandyAnmeldung`. Fehler immer `{ "message": "…" }`, bei 409 zusätzlich `code` (siehe [Absicherung](#absicherung-gegen-neu-gelesene-belege-und-verlorene-antworten)).

**`GET /api/wareneingang/stand`** → `{ "erweitert": boolean, "darfKontrollieren": boolean, "offen": number }`
`offen` = Zahl der nicht kontrollierten Lieferungen der letzten 60 Tage. 0, wenn eines der beiden Felder `false` ist.

**`GET /api/wareneingang/lieferungen?suche=&page=0&size=25`** (size höchstens 50) → `Seite<Lieferung>` (dieselbe Form wie die übrigen `Seite`-Antworten)
Nicht kontrollierte, nicht ausgeblendete Lieferscheine, neueste zuerst. Ohne Suche nur die letzten 60 Tage (Hochlade- bzw. Eingangsdatum), mit Suche (Lieferant, Lieferschein-Nummer) alle. Filter, Sortierung und Schnitt in der Datenbank.

```
Lieferung { id: number, lieferantName: string, nummer: string|null, datum: "yyyy-MM-dd"|null,
            eingegangenAm: "yyyy-MM-ddTHH:mm:ss", ausEmail: boolean }
```

**`GET /api/wareneingang/lieferungen/{id}`** → `LieferungDetail`

```
LieferungDetail { lieferung: Lieferung,
                  bestellung: { nummer: string|null, datum: string|null } | null,
                  positionen: Position[],          // Abweichungen zuerst, sonst Belegreihenfolge
                  kontrolle: Kontrolle|null,       // gesetzt, wenn schon kontrolliert
                  stand: string,                   // Prüfwert über die Positionen, unverändert als Eingabe.stand zurück
                  positionenWerdenGelesen: boolean }
Position { schluessel: string,                     // stabil innerhalb dieser Antwort: "L<id>" oder "B<id>"
           bezeichnung: string, artikelnummer: string|null, werkstoff: string|null,
           abmessung: string|null, charge: string|null, einheit: string|null,
           bestellt: number|null, bestelltEinheit: string|null,
           lautLieferschein: number|null,          // null bei FEHLT_AUF_LIEFERSCHEIN oder unlesbarer Menge (UNSICHER)
           schonGeliefert: number|null,            // Summe der anderen Lieferscheine
           hinweis: null | "FEHLT_AUF_LIEFERSCHEIN" | "MEHR_ALS_BESTELLT" | "NICHT_BESTELLT"
                  | "EINHEIT_PRUEFEN" | "UNSICHER" | "NOCH_OFFEN" }
Kontrolle { id: number, am: string, von: string, ergebnis: "PASST"|"MANGEL", reklamationId: number|null }
```

Positionen, die durch frühere Teillieferungen schon vollständig da sind, fehlen in der Liste. `NOCH_OFFEN` = Teilmenge geliefert, Rest kommt noch (kein Fehler). Hat der Lieferschein keine gespeicherten Positionen, werden sie aus der vorhandenen KI-Antwort übernommen, ohne neue KI-Abfrage. Gibt es keine: `positionen = []`.

**`POST /api/wareneingang/lieferungen/{id}/kontrolle`** → 201 `KontrolleErgebnis`

```
Eingabe { vorgangId: string (UUID, Pflicht),
          stand: string (Pflicht),                  // aus LieferungDetail
          positionen: { schluessel: string|null,     // null = vom Mitarbeiter ergänzt
                        bezeichnung: string|null,    // Pflicht bei ergänzten, sonst Korrektur
                        einheit: string|null,
                        lautLieferschein: number|null, // Korrektur einer falsch gelesenen Menge
                        angekommen: number|null,
                        mangel: null|"MENGE_FALSCH"|"FALSCHE_WARE"|"BESCHAEDIGT",
                        bemerkung: string|null }[] }   // nur abweichende, korrigierte oder ergänzte Positionen
KontrolleErgebnis { kontrolle: Kontrolle, positionen: { eingabeIndex: number, id: number }[] }
```

- Nicht genannte Positionen gelten als passend, angekommen = laut Lieferschein. Positionen mit `FEHLT_AUF_LIEFERSCHEIN` gelten als nicht geliefert und zählen nur als Mangel, wenn der Mitarbeiter einen angibt.
- `positionen: []` heißt „Alles passt“.
- Eine genannte Position ohne `mangel` ist gültig, auch ganz unverändert oder nur mit Bemerkung. Sie kommt mit `eingabeIndex` und `id` zurück (für ein Foto), ist kein Mangel und ergibt keine Reklamation, auch wenn `angekommen` von `lautLieferschein` abweicht.
- Derselbe `vorgangId` vom selben Mitarbeiter noch einmal: dieselbe Antwort, keine zweite Kontrolle (Netz weg nach dem Speichern), auch wenn die Einstellung inzwischen aus ist. Bei geändertem Inhalt gilt die erste Fassung, und `eingabeIndex` bezieht sich auf deren Eingabe. Das Handy schickt deshalb nur Unverändertes unter derselben `vorgangId`, eine geänderte Fassung unter einer neuen. War die erste doch angekommen, folgt 409 `SCHON_KONTROLLIERT`, und es fragt die früheren `vorgangId` ab. Gehört der `vorgangId` zu einer anderen Lieferung: 409 „Diese Angaben gehören zu einer anderen Lieferung. Bitte öffne die Lieferung neu.“
- 409: „Diese Lieferung wurde schon kontrolliert.“ oder, wenn `stand` oder ein `schluessel` nicht mehr passt: „Der Lieferschein wurde inzwischen neu gelesen. Bitte noch einmal prüfen.“
- 409, wenn die Einstellung aus ist (auch bei Liste und Detail, nicht bei `/stand`, `/kontrollen/vorgang/…` und Fotos): „Die Wareneingangskontrolle ist ausgeschaltet.“
- 400: `vorgangId`, `stand` oder `positionen` fehlt, Menge negativ oder über 1.000.000, `MENGE_FALSCH` ohne `angekommen`, ergänzte Position ohne Bezeichnung, Bezeichnung oder Bemerkung über 500 Zeichen, Einheit über 20, derselbe `schluessel` doppelt, mehr als 300 Positionen. Mengen werden auf drei Nachkommastellen gerundet.

**`POST /api/wareneingang/kontrollen/{id}/fotos`** (multipart) `datei`, `fotoId` (UUID, Pflicht), `positionId` (optional, aus `KontrolleErgebnis`) → 201 `{ "id": number }`
Nur eigene Kontrollen, höchstens 20 Fotos. Nur Bilder (Prüfung wie bei Reklamationsfotos). Gehört die Position zu einem Mangel, hängt das Foto auch an der Reklamation; ein Foto der ganzen Lieferung oder einer passenden Position nicht. Fremde `positionId` oder mehr als 20 Fotos: 400. Dieselbe `fotoId` noch einmal: dieselbe Antwort, kein zweites Foto.

### Ergänzung an `GET /api/scans…`

`Scan.lieferungId: number|null` = Lieferschein-Dokument, das zu diesem Scan gehört (auch ein Doppel). Nur gesetzt, wenn die erweiterte Kontrolle an ist, der Scan ein Lieferschein ist und die Lieferung noch nicht kontrolliert wurde.

## Was mit dem Lieferschein passieren darf

Eine Kontrolle geht nie still verloren (`WareneingangSchutz`). Löschen, Umwandeln und Zusammenführen sperren den Lieferschein, bevor sie nach einer Kontrolle fragen: Speichert am Handy gerade jemand, warten sie höchstens fünf Sekunden, danach 409 „Der Lieferschein wird gerade gespeichert. Bitte versuche es gleich noch einmal.“ Umgekehrt findet die Kontrolle nach einem Artwechsel keine Lieferung mehr (404).

| Vorgang | Ergebnis |
|---|---|
| Doppel zusammenführen (Aufräumlauf, „Doppel löschen“) | Die Kontrolle zieht zum bleibenden Lieferschein um, das steht im Verlauf. Sind mehrere kontrolliert, bleibt die Gruppe stehen und muss von Hand geprüft werden |
| Korrektur am Beleg macht den Scan zum Doppel | Die Kontrolle zieht zum vorhandenen Lieferschein um; sind beide kontrolliert, 409 |
| Art ändern (Beleg oder „Dokument bearbeiten“) | 409, muss ein Lieferschein bleiben |
| Lieferant am Beleg entfernen, Beleg verwerfen oder stornieren | 409, außer das Dokument kam auch per E-Mail: dann bleibt es samt Kontrolle stehen |
| Lieferschein löschen (Admin) | 422, stattdessen ausblenden |
| Lieferant am Beleg ändern | erlaubt, solange es keine Reklamation gibt. Schon gemachte Fotos bleiben beim alten Lieferanten |
| Reklamation aus einer Kontrolle oder ihr Foto löschen | 409, beides gehört zum Nachweis ([WARENEINGANG_BUERO.md](WARENEINGANG_BUERO.md)). Reklamation abschließen oder stornieren geht |

## Woher die Positionen kommen

- **Scan bei eingeschalteter Kontrolle:** Beim Anlegen des Dokuments werden die Positionen aus der KI-Antwort des Scans gespeichert. Enthält sie keine, liest die KI sie einmal im Hintergrund nach (nach dem Commit), nur bei Belegen der letzten 60 Tage. Scheitert das, zeigt das Handy die Lieferung ohne Positionen. Solange es läuft, ist `positionenWerdenGelesen` `true`, höchstens zehn Minuten; gemerkt wird das nur im Speicher (`LaufendesNachlesen`).
- **Scan bei ausgeschalteter Kontrolle:** keine Positionen, kein zusätzlicher KI-Aufruf.
- **E-Mail und Altbestand:** beim ersten Öffnen aus der gespeicherten KI-Antwort, ohne KI.

## Text der Reklamation

„Mängel bei der Wareneingangskontrolle am TT.MM.JJJJ, Lieferschein X:“, darunter je Mangel eine Zeile „- Bezeichnung (Artikelnummer N): beschädigt. Laut Lieferschein 4 Stk, angekommen 4 Stk. Bemerkung“.

## Klassen

Alles in `service/wareneingang/`: `LieferungAbfrage` (Liste, Detail, Stand), `LieferungsPositionen` und `LieferungsVergleich` (Lieferschein gegen Bestellung), `KontrolleErfassung` mit `KontrollPositionen`, `PositionenStand` (Prüfwert) und `MangelReklamation`, `WareneingangKonflikt` (409 mit `code`), `KontrolleFotos`, `LieferscheinPositionen`, `LieferscheinNachlesen` und `LaufendesNachlesen` (nach dem Scan), `LieferungZuScan` (`Scan.lieferungId`), `WareneingangSchutz`, `WareneingangZugriff`, `WareneingangEinstellung`. Reklamationen legt für PC und Handy `service/reklamation/ReklamationErfassung` an. Tabellen: `wareneingang_kontrolle`, `_position`, `_foto` (V487), `_verlauf` (V490). Die Klassen fürs Büro nennt [WARENEINGANG_BUERO.md](WARENEINGANG_BUERO.md).

### Absicherung gegen neu gelesene Belege und verlorene Antworten

- **`LieferungDetail.stand: string`** ist ein undurchsichtiger Prüfwert über die gezeigten Positionen (auch bei leerer Liste gesetzt). Das Handy schickt ihn unverändert als **`Eingabe.stand`** (Pflicht, sonst 400) zurück. Passt er nicht mehr zu den aktuellen Positionen: 409 `NEU_GELESEN`, auch bei `positionen: []`. Eine Wiederholung mit bekannter `vorgangId` wird vorher beantwortet.
  In den Prüfwert gehen je Position ein: Schlüssel, Bezeichnung, Artikelnummer, Werkstoff, Abmessung, Charge, Einheit, bestellte Menge und Menge laut Lieferschein. `schonGeliefert` und `hinweis` nicht: Ein weiterer Lieferschein zur selben Bestellung stört die Kontrolle deshalb nicht, außer eine bisher fehlende Position ist damit vollständig da und fällt aus der Liste.
- **`LieferungDetail.positionenWerdenGelesen: boolean`** ist `true`, solange die KI die Positionen im Hintergrund nachliest. Scheitert das Lesen oder startet der Server neu, wird es wieder `false`.
- **`GET /api/wareneingang/kontrollen/vorgang/{vorgangId}`** → 200 `KontrolleErgebnis` oder 404, immer mit `message`. Nur eigene Kontrollen, speichert nie etwas. Antwortet auch bei ausgeschalteter Einstellung und nach dem Zusammenführen von Doppeln. Damit klärt das Handy eine verlorene Antwort.
- **Jede 409 unter `/api/wareneingang`** trägt neben `message` einen `code`: `SCHON_KONTROLLIERT`, `NEU_GELESEN`, `AUSGESCHALTET`, `ANDERE_LIEFERUNG` oder `WIRD_GESPEICHERT` (gerade gesperrt, gleich noch einmal versuchen). Lehnt die Datenbank die Daten aus einem anderen Grund ab, ist das 500 mit `message`, nie „schon kontrolliert“.
