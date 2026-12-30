# Wareneingang im Büro

Issue #647, Teil 1. Baut auf der Kontrolle am Handy auf (`WARENEINGANG.md`, Issue #628): Lieferungen ansehen, Mängel klären, Kontrollen berichtigen, Rechnungen zurückstellen und den Wareneingang am Bildschirm nachweisen (z. B. EN 1090).

**Beispiel:** 10 Rohre bestellt, 8 gekommen. Die Werkstatt meldet „Menge falsch“. Im Tab „Wareneingang“ steht die Lieferung auf „Reklamation offen“, die Rechnung über 10 Rohre in Offene Posten auf „Zurückgestellt“. Sind die 2 Rohre da, wählt das Büro „Nachgeliefert“. Danach ist die Rechnung wieder frei.

## Begriffe

**Stand einer Lieferung** (`LieferungStand`), der erste zutreffende gilt:

| Wert | Anzeige | Wann |
|---|---|---|
| `REKLAMATION_OFFEN` | Reklamation offen | Kontrolle mit Mangel, die Reklamation ist `OFFEN` oder `IN_BEARBEITUNG` |
| `NICHT_KONTROLLIERT` | Noch nicht kontrolliert | keine Kontrolle; nur bei eingeschalteter erweiterter Kontrolle |
| `GEKLAERT` | Geklärt | Kontrolle mit Mangel, die Reklamation ist abgeschlossen oder storniert |
| `TEILLIEFERUNG` | Teillieferung | ohne Mangel, mindestens eine Position ist `NOCH_OFFEN` oder `FEHLT_AUF_LIEFERSCHEIN` |
| `IN_ORDNUNG` | In Ordnung | alles andere |

Ob eine Reklamation offen ist, sagt allein ihr Status, auch wenn die Kontrolle nach einer Berichtigung `PASST`. Es gibt keinen zweiten Merker, sonst laufen Lieferantenseite und Wareneingang auseinander.

## Regeln

- **Sehen** darf eine Lieferung am PC, wer Lieferscheine sehen darf (`LieferantDokumentZugriffService.sichtbareTypen`). Verknüpfte Dokumente nur in sichtbaren Arten. **Klären und berichtigen** darf derselbe Personenkreis, aber nur mit zugeordnetem Mitarbeiter (`AngemeldeterMitarbeiterService.bearbeiter`), damit ein Name im Verlauf steht. Die Handy-App erreicht diese Pfade nicht.
- **Keine Preise** in den Antworten des Wareneingangs.
- **Die erste Fassung geht nie verloren.** Berichtigen ändert die Position und schreibt je geänderter Position einen Eintrag mit altem und neuem Wert jedes geänderten Felds und dem Grund in den Verlauf. Einträge im Verlauf werden nie geändert oder gelöscht.
- **Klären** schließt die Reklamation (`ABGESCHLOSSEN`) und schreibt in den Verlauf. Jeder Statuswechsel auf der Lieferantenseite steht ebenfalls dort und zählt die `version` der Kontrolle hoch. Wird die Reklamation wieder geöffnet, verschwindet die Klärung aus der Kontrolle, im Verlauf bleibt sie stehen. Jeder dieser Einträge nennt die „Reklamation Nr. X“, denn eine Kontrolle kann nacheinander mehrere haben.
- **Berichtigen und Reklamation:**

| Berichtigung | Folge |
|---|---|
| Neuer Mangel, oder ein geklärter bekommt eine andere Menge oder Mangelart; keine Reklamation offen | neue Reklamation, nur mit diesen Mängeln. Die geschlossene bleibt unverändert |
| Dasselbe, solange eine Reklamation offen ist | kommt in die offene, ihre Beschreibung wird neu geschrieben |
| Der letzte offene Mangel fällt weg | offene Reklamation wird `STORNIERT`. Ist gar kein Mangel mehr übrig, wird das Ergebnis `PASST` |
| Nur die Bemerkung geändert | nur der Eintrag im Verlauf; bei einem offenen Mangel steht sie auch in der Reklamation. Es entsteht keine und keine wird storniert |

  Eine angelegte oder stornierte Reklamation bekommt einen eigenen Eintrag im Verlauf.
- **Berichtigte Menge und Teillieferung:** Mit der neuen Menge wird der `hinweis` dieses Artikels neu gerechnet (alle Zeilen und früher Geliefertes zusammen gegen die bestellte Menge). Ist alles da, ist die Lieferung `IN_ORDNUNG` statt `TEILLIEFERUNG`, umgekehrt genauso. Unsichere Zeilen und andere Einheiten bleiben, wie sie sind.
- **Eine Reklamation aus einer Kontrolle gehört zum Nachweis**, auch wenn eine neuere sie abgelöst hat. Löschen: 409 „Diese Reklamation gehört zu einer Wareneingangskontrolle. Schließ sie ab, statt sie zu löschen.“ Ihre Fotos: 409 „Dieses Foto gehört zu einer Wareneingangskontrolle und bleibt als Nachweis erhalten.“ Eine abgelöste wieder öffnen: 409 mit der Nummer der neueren. Den Beleg des Lieferscheins stornieren: 409, wenn der Lieferschein damit verschwände; kam er auch per E-Mail, bleibt er samt Nachweis stehen und nur der Beleg wird storniert. Von Hand angelegte Reklamationen und ihre Fotos bleiben löschbar.

## Rechnung „Zurückgestellt“

Rein gerechnet, nichts wird gespeichert. Geprüft werden nur unbezahlte Dokumente vom Typ `RECHNUNG` und nur bei eingeschalteter erweiterter Kontrolle.

**Welche Lieferungen gehören zur Rechnung?** Die unmittelbar verknüpften Lieferscheine. Hat sie keine, die Lieferscheine der geltenden Bestellung, wenn genau eine an der Rechnung hängt. Ausgeblendete zählen nur, wenn sie kontrolliert sind, sonst gäbe Ausblenden die Rechnung still frei. Exemplare mit gleicher Nummer (Mail und Papier) zählen einmal: zuerst das mit offener Reklamation, dann das kontrollierte, auch wenn die Rechnung am anderen hängt und dieses nur an der Bestellung. Ohne Lieferschein oder ohne eine einzige Kontrolle: kein Hinweis. Miete, Strom und Dienstleistung fallen damit heraus.

**Gründe**, der erste zutreffende gilt:

1. `REKLAMATION_OFFEN`: Eine dieser Lieferungen hat eine offene Reklamation. Der Text nennt nur offene Mängel, keine schon geklärten. Gehört die Lieferung nur über die Bestellung zur Rechnung und passt keine Warenposition der Rechnung sicher oder unsicher zu einer beanstandeten Position, zählt sie nicht.
2. `WARE_FEHLT`: Eine Warenposition der Rechnung lässt sich sicher zuordnen, hat dieselbe Einheit, und es ist weniger angekommen als berechnet. Angekommen ist bei kontrollierten Lieferungen `angekommen`, sonst die Menge laut Lieferschein. Positionen mit geklärtem Mangel zählen nicht. Unsichere Zuordnung, andere Einheit oder unlesbare Menge: kein Grund, das Programm rät nicht. Eine Rechnung ohne ausgelesene Positionen ist deshalb nur wegen einer Reklamation an einem unmittelbar verknüpften Lieferschein zurückgestellt.

**Welche Ware zählt für `WARE_FEHLT`?** Nachlieferungen verknüpft niemand von Hand mit der alten Rechnung. Deshalb zählen die unmittelbar verknüpften Lieferscheine und dazu alle der geltenden Bestellung, die an keiner anderen Rechnung unmittelbar hängen. Die Bestellung ergibt sich aus der Rechnung, oder, wenn sie nur am Lieferschein hängt, über diesen. Ist sie nicht eindeutig, bleibt es bei den unmittelbar verknüpften.

**Artikel, der auf keinem Lieferschein steht:** Lag die Bestellung bei der Kontrolle schon vor, steht er dort als „fehlt auf dem Lieferschein“ mit angekommen 0, und die Rechnung darüber ist zurückgestellt. Kam die Bestellung erst nach der Kontrolle dazu, oder lässt sich der Artikel weder über den Lieferschein noch über die Bestellung sicher zuordnen, gibt es bewusst keinen Hinweis.

**Jedes Stück zählt einmal.** Die älteste Rechnung greift zuerst zu, erst auf ihre eigenen Lieferscheine, dann auf die freien der Bestellung. Der neueren geht also nur ab, was die ältere nicht aus ihrem eigenen Lieferschein bekommt. Exemplare derselben Nummer (Mail und Papier) sind ein Lieferschein bzw. eine Rechnung. Hat die ältere Rechnung in ihren Lieferungen eine unklare oder geklärte Position, nimmt sie von diesem Artikel nichts weg.

**Gutschrift, Anzahlung, Korrekturrechnung:** Hat die Rechnung selbst eine verknüpfte Gutschrift, auch an einem anderen Exemplar, gibt es kein `WARE_FEHLT`: Die fehlende Ware kann damit erledigt sein. Eine offene Reklamation hält sie weiter auf. Eine andere Rechnung mit verknüpfter Gutschrift zählt nicht mit: Sie nimmt keine Ware und hält keinen Lieferschein fest. Berechnen die älteren Rechnungen und diese zusammen mehr von einem Artikel als bestellt, ist unklar, welche Rechnung für die Ware gilt: kein `WARE_FEHLT` für diesen Artikel. Dasselbe gilt, wenn eine ältere ihn berechnet und die bestellte Menge fehlt oder nicht lesbar ist. Ohne eindeutige Auftragsbestätigung entfällt dieser Vergleich.

| Bestellt | Rechnungen | Geliefert | Ergebnis |
|---|---|---|---|
| 10 | RE-1 über 10 an LS-1 | LS-1: 8, später LS-2: 2 | erst zurückgestellt, mit LS-2 frei |
| 12 | RE-A über 10 an LS-1, RE-B über 2 an LS-2 | LS-1: 8, LS-2: 2 | A zurückgestellt, B frei |
| 20 | zwei über je 10, beide nur an der AB | 10 | ältere frei, neuere zurückgestellt |
| 10 | RE-1 über 10 mit Gutschrift, neu RE-2 über 10 | 10 | RE-2 frei |
| 10 | Anzahlung über 10, Schlussrechnung über 10 | 10 | zusammen mehr als bestellt, kein Hinweis |

**Wirkung:** Zurückgestellte Rechnungen kommen nicht in die Sammelüberweisung (Sperrgrund, auch beim gesammelten „Bezahlt“). Genehmigen geht weiter. Einzeln bezahlen geht nach einer Rückfrage, damit kein Skonto verfällt. Für ganze Listen wird mit einer festen Zahl Abfragen gerechnet, nie je Rechnung.

## Endpunkte (nur PC)

Fehler immer `{ "message": "…" }`. 401 ohne Anmeldung, 403 ohne Recht, 404 wenn es die Lieferung nicht gibt.

### `GET /api/bestellungen-uebersicht/wareneingang`

`?stand=&suche=&projektId=&seite=0&groesse=25` (höchstens 100) → `Seite<Zeile>`

- Reihenfolge: `REKLAMATION_OFFEN`, `NICHT_KONTROLLIERT`, danach alle anderen; darin neueste zuerst.
- `stand` ist einer der Werte oben, unbekannt: 400. `suche`: Lieferant, Lieferschein-Nummer, Bezeichnung, Werkstoff oder Charge, höchstens 200 Zeichen, länger: 400. Ein einzelnes Zeichen gilt wie bei den übrigen Reitern als ohne Suche.
- Nicht kontrollierte Lieferungen ohne Suche und ohne `projektId` nur aus den letzten 60 Tagen, wie am Handy. Ausgeblendete Lieferscheine nur, wenn sie kontrolliert sind.
- `projektId`: nur Lieferungen, deren Rechnung dem Projekt zugeordnet ist (Zuordnung Rechnung → Lieferung wie oben, ohne ausgeblendete Rechnungen). Unbekanntes Projekt: leere Seite.

```
Zeile { id: number, lieferantId: number, lieferantName: string, nummer: string|null,
        datum: "yyyy-MM-dd"|null, eingegangenAm: "yyyy-MM-ddTHH:mm:ss", stand: LieferungStand,
        kontrolliertAm: string|null, kontrolliertVon: string|null,
        projekte: { id: number, name: string }[], anzahlFotos: number }
```

### `GET /api/bestellungen-uebersicht/wareneingang/zahl` → `{ "zuTun": number, "erweitert": boolean }`

`zuTun` = offene Reklamationen + nicht kontrollierte Lieferungen der letzten 60 Tage, letztere nur bei `erweitert`.

### `GET /api/bestellungen-uebersicht/wareneingang/{id}?projektId=` → `Nachweis`

Auch ohne Kontrolle; dann kommen die Positionen live aus dem Vergleich und `kontrolle` ist `null`. Ist zugleich die erweiterte Kontrolle aus, ist `lieferung.stand` hier `null` (in der Liste kommen solche Lieferungen nicht vor).

```
Nachweis { lieferung: Zeile, bestellung: { nummer: string|null, datum: string|null }|null,
           kontrolle: Kontrolle|null, positionen: Position[], fotos: Foto[],
           dokumente: Dokument[], verlauf: Eintrag[], verlaufGesamt: number, darfBearbeiten: boolean, nurTeil: boolean }
Kontrolle { id: number, version: number, am: string, von: string, ergebnis: "PASST"|"MANGEL",
            reklamation: { id: number, status: string, beschreibung: string|null }|null,
            klaerung: { ergebnis: KlaerungErgebnis, am: string, von: string, bemerkung: string|null }|null }
Position { id: number|null, bezeichnung: string, artikelnummer: string|null, werkstoff: string|null,
           abmessung: string|null, charge: string|null, bestellt: number|null, bestelltEinheit: string|null,
           lautLieferschein: number|null, schonGeliefert: number|null, angekommen: number|null, einheit: string|null,
           hinweis: string|null, mangel: "MENGE_FALSCH"|"FALSCHE_WARE"|"BESCHAEDIGT"|null, mangelOffen: boolean,
           bemerkung: string|null }
Foto { id: number, positionId: number|null, url: string, vorschauUrl: string }
Dokument { id: number, typ: string, nummer: string|null, datum: string|null, pdfUrl: string|null,
           zurueckgestellt: boolean|null,
           zurueckgestelltGrund: { grund: "REKLAMATION_OFFEN"|"WARE_FEHLT", text: string, lieferungId: number }|null,
           freiNachKlaerung: boolean|null }
Eintrag { id: number, am: string, von: string, art: "KONTROLLIERT"|"BERICHTIGT"|"GEKLAERT"|"REKLAMATION"|"FOTO"|"UMGEZOGEN",
          text: string }
KlaerungErgebnis = "NACHGELIEFERT" | "GUTSCHRIFT" | "SO_BEHALTEN"
```

- `positionen` und `dokumente` ohne Seiten: durch einen Beleg bzw. seine unmittelbaren Verknüpfungen begrenzt. `dokumente`: Lieferschein, geltende AB (keine, wenn mehrere verschiedene Bestellungen daran hängen), Werkstoffzeugnisse an Lieferschein oder AB, Rechnungen.
- `zurueckgestellt` und `freiNachKlaerung` nur bei Rechnungen, sonst `null`. `zurueckgestelltGrund` ist dasselbe wie `EingangsrechnungDto.zurueckgestellt`, `null` wenn nicht zurückgestellt. `zurueckgestellt` rechnet dieselbe Klasse wie in Offene Posten; bezahlt oder Kontrolle ausgeschaltet: `false`. `freiNachKlaerung` ist nur `true`, wenn die Rechnung jetzt zurückgestellt ist und es nicht mehr wäre, sobald die Reklamation dieser Lieferung geschlossen ist. Hält eine andere Lieferung oder fehlende Ware sie weiter fest: `false`.
- `schonGeliefert`: Summe der anderen Lieferscheine zum Zeitpunkt der Kontrolle (`wareneingang_position.schon_geliefert`), ohne Kontrolle die von heute. Bei Kontrollen von vor V490 `null`, nachgerechnet wird nichts.
- `mangelOffen`: `true`, solange die offene Reklamation diesen Mangel meldet. `false` ohne Mangel, bei einem geklärten oder stornierten und ohne Kontrolle.
- `klaerung` ist nur gesetzt, solange die Reklamation geschlossen ist.
- `bestellung` ist auch `null`, wenn der Angemeldete keine Auftragsbestätigungen sehen darf.
- `verlauf`: neueste zuerst, die erste Seite mit höchstens 100. `verlaufGesamt` zählt alle Einträge, der Rest kommt über `/{id}/verlauf`. Der Eintrag „KONTROLLIERT“ wird aus der Kontrolle gebildet, hat die `id` 0 und ist immer der allerletzte; bei über 100 Einträgen steht er also nicht im Nachweis, sondern auf der letzten Seite. `text` ist ein fertiger Satz, z. B. „Rohr 60,3: angekommen 8 → 10 Stk“.
- `FOTO`: ein Eintrag je hochgeladenem Foto; die `version` bleibt gleich. `UMGEZOGEN`: Doppelte Lieferscheine wurden zusammengeführt, der Text nennt beide mit Dokument-ID. `von` ist der Angemeldete, ohne Anmeldung „Automatisch“.
- `projektId`: Ist die Rechnung nach Positionen aufgeteilt, kommen nur die Positionen dieses Projekts, `nurTeil = true`. Lassen sie sich nicht sicher zuordnen oder ist nach Prozent oder Betrag aufgeteilt, kommt die ganze Lieferung.

### `GET /api/bestellungen-uebersicht/wareneingang/{id}/verlauf?seite=0&groesse=100` → `Seite<Eintrag>`

Sortierung und Rechte wie beim Nachweis, höchstens 100 je Seite, `gesamt` = `verlaufGesamt`. „KONTROLLIERT“ kommt über alle Seiten genau einmal vor. Ohne Kontrolle: leere Seite. Kommt beim Blättern ein Eintrag dazu, verschieben sich die Seiten um einen; doppelte erkennt man an der `id`.

### `POST /api/bestellungen-uebersicht/wareneingang/{id}/klaerung`

`{ version: number, ergebnis: KlaerungErgebnis, bemerkung: string|null }` → `Nachweis`. 409, wenn keine Reklamation offen ist oder `version` nicht mehr stimmt. 400: `version` oder `ergebnis` fehlt oder ist unbekannt, `bemerkung` über 500 Zeichen.

### `PUT /api/bestellungen-uebersicht/wareneingang/{id}/kontrolle`

`{ version: number, grund: string, positionen: { id: number, angekommen: number|null, mangel: string|null, bemerkung: string|null }[] }` → `Nachweis`

Nur geänderte Positionen, jede mit allen drei Feldern. 400: `grund` leer oder über 500 Zeichen, keine Position, fremde `id`, Menge negativ oder über 1.000.000, `MENGE_FALSCH` ohne `angekommen`, nichts geändert. 404 ohne Kontrolle, 409 bei veralteter `version`.

### Ergänzungen an bestehenden Antworten

- `DokumentRef.lieferungStand: LieferungStand|null` (Bestellübersicht): nur bei Lieferscheinen; `null`, wenn nicht kontrolliert und die erweiterte Kontrolle aus ist.
- `LieferantReklamationDto.ausWareneingang: boolean` (`/api/reklamationen`): `true`, wenn sie aus einer Kontrolle stammt und sich deshalb nicht löschen lässt, auch wenn eine neuere sie abgelöst hat.
- `EingangsrechnungDto.zurueckgestellt: { grund: "REKLAMATION_OFFEN"|"WARE_FEHLT", text: string, lieferungId: number }|null` in Offene Posten. `text` ist ein fertiger Satz, z. B. „2 Stk Rohr 60,3 fehlen (Lieferschein 4711).“
- `ueberweisungSperrgrund` und `sperrgrund` der Sammelüberweisung: neuer fester Text „Zurückgestellt – Ware noch klären“.
- Links: `/bestellungen?tab=wareneingang&lieferung={id}` öffnet den Tab mit dieser Lieferung. Die Glocke führt bei einer Reklamation aus einer Kontrolle dorthin, sonst wie bisher zum Lieferanten.

## Speicherung

Migration V490: `wareneingang_position` bekommt `schon_geliefert` und `reklamation_id` (welche Reklamation den Mangel meldet), `lieferant_reklamation` bekommt `wareneingang_kontrolle_id` (aus welcher Kontrolle sie stammt, bleibt auch nach einer Ablösung; für vorhandene Kontrollen nachgetragen), `wareneingang_kontrolle` bekommt `version`, `klaerung_ergebnis`, `klaerung_am`, `klaerung_von_id`, `klaerung_bemerkung`. Neue Tabelle `wareneingang_verlauf` (`kontrolle_id`, `am`, `mitarbeiter_id`, `von_name`, `art`, `text`). Eine Kontrolle mit Verlauf lässt die Datenbank nicht löschen.

## Klassen

Pfade über `WareneingangBueroController`, Ein- und Ausgaben in `dto/WareneingangBueroDto`. Alles Folgende in `service/wareneingang/`:

| Klasse | Aufgabe |
|---|---|
| `WareneingangListe`, `LieferungZeilen` | Liste und Zahl am Tab. Den Stand bestimmt nur `LieferungStandRepository.RANG` |
| `NachweisAbfrage`, `NachweisBelege`, `ProjektAusschnitt` | Nachweis mit Belegen und Ware eines Projekts |
| `MangelKlaerung`, `KontrolleBerichtigung`, `KontrolleSperre` | Klären und berichtigen; Sperre und `version` gegen gleichzeitige Änderungen |
| `HinweisNachBerichtigung` | ob nach einer neuen Menge noch etwas offen ist (Teillieferung) |
| `ReklamationAenderung` | Status ändern und löschen auf der Lieferantenseite: schreibt in den Verlauf mit, sperrt das Löschen |
| `MangelReklamation` | legt die Reklamation zu neuen Mängeln an und schreibt ihre Beschreibung neu |
| `WareneingangVerlaufBuch` | einziger Weg in den Verlauf, nur anhängen |
| `RechnungsRueckstellung`, `Zurueckstellung` | welche Rechnungen einer Liste zurückgestellt sind: Laden und reine Regeln getrennt |
| `Rechnungsreihe`, `Warenverteilung`, `Artikelmengen` | `WARE_FEHLT`: wer auf welche Lieferung zugreift, die Mengen, älteste Rechnung zuerst, und was ein Beleg je Artikel sicher nennt |
| `Belegnetz`, `BelegnetzLader` | welche Lieferungen zu welcher Rechnung gehören, für viele Belege auf einmal |
| `LieferungsstandKennzeichen` | trägt `DokumentRef.lieferungStand` ein |

**Vorführdaten:** `scripts/demo/demo-wareneingang.sql` legt je Stand eine Lieferung an, `DemoWareneingangPostgresTest` prüft sie über diese Klassen. Ändert sich eine Regel, müssen beide mit.

## Oberfläche

Nutzervorgabe 30.12.2026: Die Oberfläche erklärt sich selbst und folgt bewährten Mustern. Jede Regel hier wird vor der Abnahme am Screenshot geprüft.

| Prinzip | Was das hier heißt |
|---|---|
| **Gewohntes nutzen (Jakobs Law)** | Der Tab sitzt in der vorhandenen Leiste und sieht aus wie die anderen. Liste mit Suche und Filter oben, Zeile anklicken öffnet die Lieferung. Fenster, Knöpfe, Schilder und „Mehr laden“ sind die vorhandenen Bausteine, nichts Neues erfunden |
| **Weniger Auswahl (Hick)** | Je Lieferung ein Hauptknopf: bei offener Reklamation „Mangel klären“, sonst keiner. „Berichtigen“ ist ein Nebenknopf |
| **Große, nahe Ziele (Fitts)** | Die ganze Zeile ist anklickbar, dazu ein echter Knopf für die Tastatur. Der Hauptknopf steht dort, wo der Mangel steht |
| **Erst das Wichtige (Progressive Disclosure)** | Oben steht das Ergebnis in einem Satz: „2 von 10 Rohren fehlen. Reklamation offen.“ Abweichungen stehen vor passenden Positionen, die sind zusammengefasst („8 weitere Positionen passen“). Der Verlauf ist zugeklappt |
| **Zusammengehöriges beieinander (Gestalt)** | Bestellt, laut Lieferschein und angekommen stehen in einer Zeile. Fotos, Bemerkung und Mangel stehen bei ihrer Position, nicht am Seitenende |
| **Wiedererkennen statt merken** | Stand immer als Text mit Symbol, nie nur als Farbe. In Offene Posten steht der Grund im Klartext in der Zeile, mit Link zur Lieferung |
| **Fehler verhindern** | „Mangel klären“ zeigt vor dem Speichern, was passiert: „Die Rechnung RE-4711 wird wieder freigegeben.“ Eingaben bleiben bei einem Fehler stehen |
| **Rückmeldung** | Nach dem Klären ändern sich Stand, Zahl am Tab und Hauptknopf sofort, dazu ein Toast |

- **Klären** ist eine Auswahl aus drei beschrifteten Möglichkeiten mit je einem Satz Erklärung, keine Auswahlliste.
- **Leer-Zustände** sagen, was zu tun ist. Ist die Kontrolle ausgeschaltet, steht dort, was sie bringt, mit Link zur Einstellung.
- **Zurückgestellt, trotzdem bezahlen:** Die Rückfrage nennt den Grund und bietet zuerst „Lieferung ansehen“, daneben „Trotzdem bezahlen“.
- **Verständnisprobe:** Wer die Seite zum ersten Mal sieht, beantwortet in fünf Sekunden: Was fehlt? Was muss ich tun? Was passiert mit der Rechnung?
