# Werkstoffzeugnisse: aufteilen, Positionen zuordnen, ans Projekt hängen

Issue #634. Ein Sammel-PDF wird in einzelne Zeugnisse geteilt, jedes gehört zu Positionen auf Lieferschein und Rechnung, und darüber zum Projekt.

**Beispiel:** Eine Rechnung enthält Flachstahl, Rundstahl und Edelstahl, alle Zeugnisse stecken in einer PDF. Flachstahl und Rundstahl gehen auf Projekt A, Edelstahl auf Projekt B. Projekt A zeigt danach die beiden Zeugnisse für Flachstahl und Rundstahl, Projekt B nur das für den Edelstahl.

## Begriffe

- **Zeugnis-Dokument:** `LieferantDokument` vom Typ `WERKSTOFFZEUGNIS`, die Original-PDF. Sie wird nie verändert.
- **Teil:** ein einzelnes Zeugnis darin, mit seinen Seiten. Gespeichert werden nur die Seiten, keine zweite Datei. Die Teil-PDF wird beim Abruf geschnitten. Ein nicht aufgeteiltes Dokument hat genau einen Teil über alle Seiten.
- **Zeile:** ein Erzeugnis je Charge in einem Teil. Eigene Kopie der gelesenen Werte, denn `LieferantDokumentPosition` wird beim Auslesen gelöscht und neu angelegt; darauf darf nichts dauerhaft verweisen.
- **Position:** Warenposition auf Lieferschein oder Rechnung.

## Regeln

### Aufteilen

- Nur **neue** Dokumente werden aufgeteilt (Nutzerentscheid 31.12.2026). Die Migration setzt `lieferant_dokument.zeugnis_aufteilen` für alle vorhandenen Dokumente auf `false`, neue haben `true`. Alte Zeugnisse bleiben ein Teil über alle Seiten und lassen sich auch von Hand nicht aufteilen: `aufteilbar` ist `false` und `nichtAufteilbarGrund` `null`, denn Ganzbleiben ist hier normal. Zuordnung zu Positionen und Projekt gilt für sie trotzdem, ohne KI.
- Die KI läuft nach dem Commit im Hintergrund (Funktion `DOKUMENT_ANALYSE`), nur bei PDFs mit mehr als einer Seite, höchstens 60 Seiten. Der Lauf startet auch ohne KI: Er sieht sich die Datei an und hält fest, ob etwas von Hand zu tun ist. Sie trennt nach Erzeugnis, Werkstoff und Charge. Mehrseitige Zeugnisse bleiben zusammen. Ein Zeugnis für mehrere Chargen oder Abmessungen bleibt ein Teil mit mehreren Zeilen.
- Der Lauf hängt am Auslesen des Dokuments, auch wenn dabei keine Positionen gelesen wurden. Wird die Dokumentart erst später von Hand auf Werkstoffzeugnis gestellt, startet er dann. Scheitert das Auslesen ganz (Ausnahme, Datei fehlt), startet er trotzdem (`ZeugnisAuslesenGescheitert`), auch wenn die Transaktion des Auslesens zurückrollt.
- Eine Seite darf zu mehreren Teilen gehören. Seiten ohne Teil stehen in `offeneSeiten`; sie werden immer angezeigt.
- `PRUEFEN`, wenn Seiten offen sind, eine Seite mehrfach vorkommt, die KI sich unsicher ist oder Zeilen aus der ersten Auslesung in keinem Teil stehen. Ein unbrauchbares oder fehlgeschlagenes Ergebnis lässt das Dokument ganz (`NICHT_GELESEN`), es geht nichts verloren.
- **Nichts bleibt still.** Ein neues Zeugnis ist `NICHT_GELESEN`, wenn das Aufteilen einer mehrseitigen PDF nicht geklappt hat (auch: KI aus, Datei zu groß) oder wenn gar kein Material gelesen wurde. Letzteres gilt auch für eine einzelne Seite, ein Foto, eine kaputte PDF und eine mit mehr als 60 Seiten. Dann meldet sich die Glocke, siehe unten.
- Erneutes Auslesen ersetzt eine automatische Aufteilung ohne Doppel. Eine von Hand gespeicherte Aufteilung bleibt unverändert.
- Scheitert das Aufteilen, während schon eine automatische Aufteilung da ist, bleibt diese stehen und wird `PRUEFEN`. Dateien über 14 MB nimmt die KI nicht an, sie bleiben ganz (`NICHT_GELESEN`).
- Bricht ein begonnener Lauf ab (Neustart), gilt er 30 Minuten nach seinem Beginn als gescheitert (`ZeugnisAufteilung.LAUF_HOECHSTENS`). Das Zeugnis lässt sich dann von Hand aufteilen. Es läuft immer nur einer; ein **wartender** Lauf (`lauf_seit` leer) gilt nie als gescheitert.
- Zeilen und Lauf kommen erst nach dem Commit des Auslesens, in einer eigenen Transaktion. Bearbeitet gerade jemand das Zeugnis und die Sperre kommt nicht, bleibt das Ausgelesene trotzdem gespeichert.
- `ZeugnisListener.holeNach` läuft eine Minute nach dem Start und dann alle fünf Minuten. Es reiht wartende Läufe nach einem Neustart wieder ein und holt nach, was ausgeblieben ist: Positionen, die neuer sind als `zeugnis_aufteilung.positionen_bis`, und neue Zeugnisse, die 30 Minuten nach dem Hochladen noch keinen Lauf hatten.
- Ein Teil ohne Material bekommt einen Platzhalter (`zeugnis_zeile.platzhalter`), eine Zeile, die nur die Bezeichnung trägt. Sie passt nie automatisch, lässt sich aber von Hand zuordnen. Sie heißt wie ihr Teil. Der Materialname im Projektordner nennt nie einen Platzhalter neben echtem Material.

### Material von Hand

- Material lässt sich in jedem Teil von Hand eintragen, auch bei alten Dokumenten, höchstens 300 Zeilen je Dokument. Ändern und löschen lässt sich nur, was von Hand eingetragen ist (`vonHand`); Gelesenes bleibt, wie es im Zeugnis steht.
- Jede dieser Änderungen zählt wie eine Aufteilung von Hand: Name und Zeitpunkt, `version` steigt, das Auslesen überschreibt danach nichts mehr. Der Stand wird `GANZ` bzw. `AUFGETEILT`, bei offenen Seiten `PRUEFEN`, nie `NICHT_GELESEN`. Das bleibt so, wenn die letzte Zeile wieder gelöscht wird.
- Der erste Eintrag ersetzt den Platzhalter des Teils, außer der wurde schon von Hand zugeordnet. Verschwindet die letzte Zeile, kommt ein Platzhalter zurück. Ein nicht aufgeteiltes Zeugnis heißt wie sein einziges Material, solange ihm niemand einen eigenen Namen gegeben hat.
- Danach gilt die normale automatische Zuordnung.

### Glocke

Kategorie `WERKSTOFFZEUGNISSE_PRUEFEN` („Werkstoffzeugnisse prüfen“, Icon `FileBadge`), nur mit dem Recht auf `WERKSTOFFZEUGNIS`. Je Dokument ein Eintrag:

| Feld | Inhalt |
|---|---|
| `id` | `WERKSTOFFZEUGNIS_PRUEFEN:{dokumentId}-{version}` |
| `type` | `WERKSTOFFZEUGNIS_PRUEFEN` |
| `title` | „{Lieferant} – {Dokumentnummer, sonst Dateiname}“ |
| `subtitle` | `NICHT_GELESEN` mit Material: „Das Zeugnis konnte nicht gelesen werden. Teile es von Hand auf.“ Ohne Material: „Das Zeugnis konnte nicht gelesen werden. Trag das Material von Hand ein.“ Abgebrochener Lauf, Material ist da und zum Aufteilen gibt es nichts (eine Seite, Foto, zu viele Seiten): „Das Lesen wurde unterbrochen. Bitte prüf das Zeugnis.“ `PRUEFEN`: „Bitte prüf die Aufteilung.“ |
| `timestamp` | Beginn des letzten Laufs, sonst Hochladen |
| `link` | `/lieferanten?lieferantId={id}&tab=dokumente&dokument={dokumentId}` |

Nur neue, nicht ausgeblendete Dokumente, die niemand von Hand bearbeitet hat. Ein nach 30 Minuten abgebrochener Lauf zählt mit. Der Eintrag verschwindet von selbst, sobald jemand von Hand speichert oder erneutes Auslesen klappt. Weggeklickt erinnert er nach 7 Tagen erneut; ein neuer Fehlschlag hat eine neue `version` und meldet sich sofort. Geladen werden höchstens 100, der Zähler nennt alle.

### Zuordnen

- **Automatisches wird bei jedem Abruf aus den aktuellen Belegen gerechnet und nicht gespeichert.** Gespeichert werden nur Entscheidungen von Hand, mit Name und Zeitpunkt und einer Kopie der Merkmale der gewählten Position. Wird ein Beleg neu ausgelesen, findet das Programm die Position über diese Kopie wieder; ist sie nicht mehr eindeutig, wird die Entscheidung zum Vorschlag, sie geht nie still verloren und nie auf eine andere Position über. Stehen mehrere gleiche Zeilen auf dem Beleg, merkt es sich dazu, die wievielte von wie vielen gewählt ist (`gleiche_rang`, `gleiche_anzahl`); sind es nach dem Auslesen mehr oder weniger, bleibt nur ein Vorschlag.
- **Sicheres gilt immer.** Bei `VORSCHLAG` enthält `positionen` die sicheren bzw. weiter gültigen Positionen und `vorschlaege` nur die offenen. Die sicheren zählen überall weiter: Projektordner, Kette, PDF, „Kein Zeugnis“.
- Findet sich zu einer Wahl von Hand gar nichts Ähnliches mehr, ist die Zeile bei allen Projekten der verknüpften Rechnungen offen.
- Wer Lieferscheine oder Rechnungen nicht sehen darf, ändert daran nichts: Dort Gewähltes bleibt beim Speichern erhalten, auch wenn er keine Position schickt.
- Reihenfolge: Position auf dem verknüpften Lieferschein, von dort auf die Rechnung (`ArtikelZuordnung`). Ohne Lieferschein, oder wenn auf dem Lieferschein keine Position ausgelesen ist, direkt auf die Rechnung.
- Merkmale: Charge, Artikelnummer, Werkstoff, Abmessung, Erzeugnisform, Menge. Die gedruckte Positionsnummer zählt nicht, die Auslesung speichert sie nicht. Widersprechen sich zwei vorhandene Werte (Abmessung, Werkstoff, Charge, Artikelnummer, Form), passt die Position nicht. Ausnahmen bei gleicher Charge: Eine andere Artikelnummer stört nicht, im Zeugnis steht oft die des Herstellers. Weicht die Abmessung ab, ist es ein Vorschlag. `S235JR` und `S235JR+AR` widersprechen sich nicht. Eine Werkstoffnummer (`1.4301`) gegen einen Namen (`S235JR`) lässt sich nicht vergleichen und gilt als unbekannt.
- Abmessungen (`Massvergleich`): Bei Winkel, T-Profil, Quadratrohr und Vierkant ist `60x60x5` dasselbe wie `60x5`, bei Flachstahl und Blech nicht; `60x40x5` ist immer etwas anderes. Eine fehlende Länge stört nicht, zwei verschiedene Längen reichen ohne gleiche Charge nur für einen Vorschlag. `6.000` neben Zahlen ohne diesen Punkt sind 6000; `50.000x5.000` sind 50 und 5.
- Die Form zählt nur als Wort: „grundiert“ ist nicht rund, „heat treated“ kein HEA, eine Flachkopfschraube kein Flachstahl (`Erzeugnis.Form`).
- **Automatisch nur, wenn genau eine Position passt** und Charge, Artikelnummer oder (Werkstoff und Abmessung und Erzeugnisform) übereinstimmen. Mehrere Positionen mit derselben Charge dürfen alle automatisch zugeordnet werden, wenn die Charge auf dem Lieferschein steht. Alles andere ist ein Vorschlag. Zwei gleich passende Positionen ergeben immer einen Vorschlag.
- Mehrere Zeugnisse je Position und mehrere Positionen je Zeile sind möglich.
- Das Zeugnis wird nicht am Artikelstamm und das Projekt nicht am Zeugnis gespeichert.

### Projekt

- **Rechnung nach Positionen aufgeteilt:** Das Projekt zeigt nur Teile, deren Zeilen zu seinen Positionen gehören. Ist eine Zeile nur Vorschlag, erscheint das Zeugnis nicht in der Liste, sondern zählt in `offeneVorschlaege`. Hat sie daneben sichere Positionen in diesem Projekt, erscheint es und zählt, wenn auch das Offene dieses Projekt betreffen könnte, zusätzlich dort.
- **Kein Zeugnis verschwindet still.** Hat eine Zeile keine Position auf der Rechnung (`OFFEN`, auch ein Platzhalter, oder nur eine Lieferscheinposition), weiß niemand, zu welchem Projekt sie gehört. Sie zählt dann bei allen Projekten der verknüpften, nach Positionen aufgeteilten Rechnungen in `offeneVorschlaege` und steht in `/offen`, mit ihrem wahren Stand. `KEINE` ist entschieden und zählt nicht. Zähler und Liste kommen aus derselben Rechnung. Dasselbe gilt, wenn ihre Rechnungsposition (sicher oder als Vorschlag) in einer nach Positionen aufgeteilten Rechnung noch kein Ziel hat, etwa nach erneutem Auslesen.
- **Nach Prozent oder Betrag aufgeteilt oder ganz zugeordnet:** alle Zeugnisse der Lieferungen dieser Rechnung. Das Programm rät nicht. Offene Vorschläge zählen auch hier in `offeneVorschlaege`, weil ihre Positionen noch als „ohne Zeugnis“ gelten.
- **Lagerware und Reststücke** (Nutzerentscheid 31.12.2026): Zeugnis über Charge, Werkstoff, Abmessung oder Lieferant suchen und von Hand zum Projekt hinzufügen. Nur diese Verknüpfung wird am Projekt gespeichert.
- Wird das Zeugnis danach neu aufgeteilt, behält der Teil, aus dem die Zeilen kommen, seine Projekte; neue Teile aus ihm bekommen sie dazu.
- Es ist immer eine Verknüpfung, nie eine Kopie in `projekt_dokument`. Hochgeladene Dateien in `DOKUMENTATION_1090` bleiben unberührt. Der Ordner heißt in der Anzeige „Zertifizierungsunterlagen“, der Wert bleibt.
- Ausgeblendete Zeugnis-Dokumente erscheinen nicht.

### Eine Position für mehrere Projekte

- Hat eine Position mehrere Ziele, stehen sie mit Menge in `lieferant_dokument_position_ziel`, und `projekt_id`/`kostenstelle_id` an der Position sind leer. Bei einem Ziel bleibt alles wie bisher. Jeder Leser der Ziele nutzt die gemeinsame Methode dafür, nie nur die beiden Felder.
- Die Teilmengen sind größer als 0, höchstens drei Nachkommastellen, zusammen genau die Menge der Position. Dasselbe Ziel darf nur einmal vorkommen. Positionen ohne Menge lassen sich nicht teilen.
- Wird ein Projekt oder eine Kostenstelle gelöscht, verschwindet nur dessen Teilmenge. `aufteilung` enthält dann auch ein einzelnes übriges Ziel.
- Erneutes Auslesen der Rechnung legt ihre Positionen neu an. Was dabei mit Zielen und Teilmengen geschieht, steht im nächsten Abschnitt.
- Der Preis der Position teilt sich nach Menge, ungerundet; gerundet wird wie bisher erst am Ende (`PositionsAufteilung.verteile`), die Summe ergibt immer den Belegbetrag.

### Erneutes Auslesen einer aufgeteilten Rechnung

Issue #660. Gilt nur, wenn vorher mindestens eine Position ein Ziel hatte. Geraten wird nie: lieber nachfragen als ein Zeugnis beim falschen Projekt zeigen.

- **Gleiche Zeile:** Stimmen alle Angaben (Text, Artikelnummer, Werkstoff, Charge, Abmessung, Menge, Einheit, Preise), behält die Position Projekt, Kostenstelle und Teilmengen. Groß- und Kleinschreibung, Leerraum und Endnullen zählen nicht, die Reihenfolge auf dem Beleg auch nicht. Gibt es mehrere gleiche Zeilen und danach wieder genauso viele, zählt ihr Rang; sind es mehr oder weniger, wird keine davon übernommen.
- **Nur der Text anders gelesen:** Übernommen wird, wenn die Merkmale wie beim Zuordnen für „automatisch“ reichen, auf beiden Seiten keine andere Zeile auch nur ähnlich ist und Menge, Einheit und Gesamtpreis gleich sind.
- **Teilmengen** kommen unverändert mit. War nach dem Löschen eines Projekts nur noch eine übrig (4 von 10), bleibt sie eine Teilmenge.
- **„Gilt für“** von Nebenkosten und Rabatten bleibt, wie es von Hand eingestellt war, wenn die Zeile und alle ihre Positionen wiedererkannt sind. Sonst gilt, was auf dem Beleg steht.
- **Die gespeicherten Beträge je Projekt ändert das Auslesen nie.** Werden nur die Kopfdaten neu gelesen und die Positionen bleiben stehen (nichts ausgelesen, oder die E-Rechnung zum selben Beleg verbessert die Beträge), wird trotzdem geprüft, ob die Beträge je Projekt noch passen.
- **Rundungscent:** Ihn trägt das größte Ziel. Sind mehrere gleich groß, darf er bei jedem davon liegen; jeder andere Cent Unterschied ist eine Abweichung.
- **Hinweis „neu aufteilen“** (`lieferant_geschaeftsdokument.aufteilung_pruefen_seit`): wenn danach eine Warenposition kein Ziel hat, keine Positionen mehr da sind, Teilmengen nicht aufgehen oder die Beträge je Projekt nicht mehr zum Beleg passen (auf den Cent). Er bleibt, bis jemand die Aufteilung von Hand speichert oder aufhebt; weiteres Auslesen löscht ihn nicht. Der Zeitpunkt ändert sich nur bei einem neuen Verlust.
- Zu sehen ist er in der Glocke, im Zuordnen-Dialog (`neuAufteilenHinweis`) und am Projekt (`rechnungenNeuAufteilen`).
- Eine Gutschrift übernimmt kein Ziel, solange ihre Ware auch zu einer Rechnungsposition ohne Ziel passt („Bitte prüfen“). Der Liefernachweis eines Projekts zeigt dann die ganze Lieferung.

Glocke: Kategorie `RECHNUNGEN_NEU_AUFTEILEN` („Rechnungen neu aufteilen“, Icon `Split`), nur mit dem Recht auf `RECHNUNG` bzw. `GUTSCHRIFT` und nur Belege der sichtbaren Art, nicht ausgeblendet. Eintrag `RECHNUNG_NEU_AUFTEILEN`, `id` `RECHNUNG_NEU_AUFTEILEN:{dokumentId}-{Zeitpunkt in ms}`: Weggeklickt erinnert der Eintrag nach 7 Tagen erneut, ein neuer Verlust meldet sich sofort. `title` „{Lieferant} – {Dokumentnummer, sonst Dateiname}“, `subtitle` „Neu ausgelesen. Bitte teile die Positionen neu auf.“, `link` `/lieferanten?lieferantId={id}&tab=dokumente&dokument={dokumentId}`. Neueste zuerst, höchstens 100 geladen, der Zähler nennt alle.

### Rechte

Alles verlangt das Recht, `WERKSTOFFZEUGNIS` zu sehen (`LieferantDokumentZugriffService.sichtbareTypen`): 401 ohne Anmeldung, 403 ohne Recht. Lieferschein- und Rechnungsangaben (Nummer, Positionen) sind `null` bzw. fehlen, wenn der Angemeldete diese Art nicht sehen darf. Schreiben braucht einen zugeordneten Mitarbeiter (`AngemeldeterMitarbeiterService.bearbeiter`). **Keine Antwort enthält Preise.** Nur PC, die Handy-App erreicht die Pfade nicht. Fehler immer `{ "message": "…" }`.

## Endpunkte (`/api/werkstoffzeugnisse`)

### `GET /{dokumentId}` → `Zeugnis` · 404, wenn es kein Werkstoffzeugnis ist

```
Zeugnis { dokumentId: number, version: number, seitenGesamt: number|null,   // null = keine PDF (Foto)
          stand: "WIRD_GELESEN"|"GANZ"|"AUFGETEILT"|"PRUEFEN"|"NICHT_GELESEN",
          vonHand: boolean, bearbeitetVon: string|null, bearbeitetAm: "yyyy-MM-ddTHH:mm:ss"|null,
          aufteilbar: boolean, nichtAufteilbarGrund: string|null,           // fertiger Satz; null auch bei alten Dokumenten
          offeneSeiten: number[], originalUrl: string,
          darfBearbeiten: boolean, teile: Teil[] }
Teil    { id: number, nr: number, seiten: string|null,                      // "1-2,4", null = alle
          bezeichnung: string, art: string|null,                            // z. B. "3.1"
          unsicher: boolean, pdfUrl: string, zeilen: Zeile[] }
Zeile   { id: number, bezeichnung: string, werkstoff: string|null, charge: string|null,
          abmessung: string|null, artikelnummer: string|null, menge: number|null, einheit: string|null,
          vonHand: boolean,                                                 // von Hand eingetragen, änderbar
          platzhalter: boolean,                                             // kein Material, nur der Name des Teils
          zuordnung: Zuordnung }
Zuordnung { stand: "ZUGEORDNET"|"VORSCHLAG"|"OFFEN"|"KEINE",                 // KEINE = von Hand gelöst
            herkunft: "AUTOMATISCH"|"HAND"|null, von: string|null, am: string|null,
            positionen: PositionRef[],                                      // gelten sicher, auch bei VORSCHLAG
            vorschlaege: PositionRef[] }                                    // nur bei VORSCHLAG: noch offen, höchstens 10
PositionRef { positionId: number, dokumentId: number, dokumentTyp: "LIEFERSCHEIN"|"RECHNUNG",
              dokumentNummer: string|null, positionNr: number, bezeichnung: string, artikelnummer: string|null,
              werkstoff: string|null, abmessung: string|null, charge: string|null,
              menge: number|null, einheit: string|null }
```

Teile und Zeilen ohne Seiten: durch ein Dokument begrenzt (höchstens 60 Seiten, 300 Zeilen).

### `PUT /{dokumentId}/aufteilung` → `Zeugnis`

`{ version: number, teile: { id: number|null, seiten: string, bezeichnung: string, art: string|null, zeilenIds: number[] }[] }`

Vollständige neue Liste. `id: null` = neuer Teil. Jede vorhandene Zeile steht in genau einem Teil; Entscheidungen an den Zeilen bleiben erhalten. Platzhalter müssen nicht in `zeilenIds` stehen: Bleibt der Teil ohne Material, behält er seinen Platzhalter samt Zuordnung. Bekommt er Material, fällt der Platzhalter weg, außer er ist von Hand zugeordnet. Mit dem Teil verschwindet auch sein Platzhalter. Offene Seiten sind erlaubt und werden weiter angezeigt.
400: kein Teil, mehr als 60, `seiten` leer oder ungültig (`PdfSeitenAuswahl.lies`), `bezeichnung` leer oder über 500 Zeichen, `art` über 20, fremde `id`, Zeile fehlt oder doppelt. `seiten` darf bis zu 200 Zeichen lang sein (`ZeugnisTeil.MAX_SEITENTEXT`), das reicht für 60 einzeln genannte Seiten.

409, jeder Fall mit eigenem Satz in `message`, geprüft in dieser Reihenfolge:

| Fall | `message` |
|---|---|
| nicht aufteilbar | derselbe Satz wie `nichtAufteilbarGrund`, z. B. „Die PDF hat nur eine Seite.“ Bei alten Dokumenten, wo das Feld `null` ist: „Dieses Zeugnis war schon vor der Aufteilung da und bleibt deshalb ganz.“ |
| wird gerade gelesen | „Das Zeugnis wird gerade gelesen. Bitte warte einen Moment.“ (steht dann auch in `nichtAufteilbarGrund`) |
| `version` veraltet | „Die Aufteilung wurde inzwischen geändert. Bitte lade sie neu.“ |

Speichert im selben Moment jemand anders, kommt ebenfalls 409: „Das Zeugnis wird gerade bearbeitet. Bitte versuche es gleich noch einmal.“

### `POST /teile/{teilId}/zeilen` → 201 `Zeile` · `PUT /zeilen/{zeileId}` → `Zeile` · `DELETE /zeilen/{zeileId}` → 204

`{ bezeichnung: string, werkstoff, charge, abmessung, artikelnummer, einheit: string|null, menge: number|null }`

400: `bezeichnung` leer oder über 500 Zeichen, Werkstoff, Charge oder Abmessung über 100, Artikelnummer über 64, Einheit über 20, Menge nicht größer als 0 oder mit mehr als drei Nachkommastellen, mehr als 300 Zeilen im Dokument.
409: „Diese Angaben stammen aus dem Zeugnis und lassen sich nicht ändern.“ bei gelesenen Zeilen (`PUT`, `DELETE`); „Das Zeugnis wird gerade gelesen. Bitte warte einen Moment.“
Die `version` des Zeugnisses steigt. Wer danach die Aufteilung speichert, braucht das neu geladene Zeugnis.

### `GET /zeilen/{zeileId}/positionen?suche=&seite=0&groesse=25` → `Seite<PositionRef>`

Warenpositionen der verknüpften Lieferscheine und Rechnungen, passende zuerst.

### `PUT /zeilen/{zeileId}/zuordnung` → `Zeile` · `{ positionIds: number[] }`

Speichert die Entscheidung von Hand (auch zum Bestätigen eines Vorschlags). Leer = gehört zu keiner Position. 400: Position gehört nicht zu den verknüpften Belegen, mehr als 50.

### `DELETE /zeilen/{zeileId}/zuordnung` → `Zeile`

Nimmt die Entscheidung von Hand zurück, danach gilt wieder die automatische.

### `GET /teile/{teilId}/pdf` · `GET /{dokumentId}/pdf?projektId=`

404: Datei fehlt („Die Datei zu diesem Zeugnis wurde nicht gefunden.“) oder kein Teil gehört zum Projekt („Dieses Zeugnis gehört nicht zum Projekt.“).

PDF inline. Die zweite Adresse liefert nur die Seiten der Teile dieses Projekts (jede Seite einmal). Bei einem Foto kommt das Bild.

### `GET /projekt/{projektId}?seite=0&groesse=50` → `ProjektZeugnisse` (höchstens 100)

```
ProjektZeugnisse { zeugnisse: Seite<ProjektZeugnis>, offeneVorschlaege: number,
                   positionenOhneZeugnis: number|null,                          // null ohne Recht auf Rechnungen
                   rechnungenNeuAufteilen: number,                              // Rechnungen mit Hinweis „neu aufteilen“
                   darfBearbeiten: boolean }
ProjektZeugnis { teilId: number, dokumentId: number, material: string, werkstoff: string|null,
                 charge: string|null, abmessung: string|null, art: string|null,
                 lieferantId: number, lieferantName: string, lieferschein: BelegRef|null, rechnung: BelegRef|null,
                 datum: "yyyy-MM-dd"|null, vonHandHinzugefuegt: boolean,
                 hinzugefuegtVon: string|null, hinzugefuegtAm: string|null, pdfUrl: string }
BelegRef { id: number, nummer: string|null }
```

Mehrere Zeilen eines Teils: verschiedene Werte mit Komma verbunden, nur die Zeilen dieses Projekts. Sortiert nach Datum absteigend, dann `teilId`.

### `GET /projekt/{projektId}/offen?seite=0&groesse=25` → `Seite<OffenerVorschlag>`

Vorschläge und Zeilen ohne Position auf der Rechnung oder mit einer Rechnungsposition ohne Ziel (`zuordnung.stand` ist dann `OFFEN` oder `ZUGEORDNET`).

`OffenerVorschlag { dokumentId: number, lieferantId: number, lieferantName: string, zeile: Zeile }`

### `GET /projekt/{projektId}/ohne-zeugnis?seite=0&groesse=25` → `Seite<PositionOhneZeugnis>`

`PositionOhneZeugnis { position: PositionRef, lieferantName: string }`. Warenpositionen der Rechnungen dieses Projekts ohne zugeordnetes Zeugnis. Bei einer geteilten Position ist `menge` der Anteil des Projekts. 403 ohne das Recht auf Rechnungen: „Du darfst keine Rechnungen sehen.“

### `GET /projekt/{projektId}/pdf`

Alle Zeugnisse des Projekts als eine PDF, in der Reihenfolge der Liste, Fotos als eigene Seite. 404 ohne Zeugnis: „Zu diesem Projekt gibt es noch keine Zeugnisse.“ Lässt sich eine Datei nicht lesen, 422 mit Lieferant und Zeugnis im Text, nie eine unvollständige PDF. Dateiname `Zeugnisse_<Auftragsnummer>.pdf`. Alle PDF-Pfade laden zuerst ihre Daten und schneiden dann ohne Datenbankverbindung (`ZeugnisPdfVorlagen`, kein Open-in-View).

### `GET /suche?q=&projektId=&seite=0&groesse=20` → `Seite<Suchtreffer>`

`Suchtreffer { zeugnis: ProjektZeugnis, schonImProjekt: boolean }`. Sucht Bezeichnung, Werkstoff, Charge, Abmessung, Artikelnummer und Lieferant (alle Wörter). 400 unter 2 oder über 200 Zeichen.

### `POST /projekt/{projektId}/teile` · `{ teilId: number }` → 204 · `DELETE /projekt/{projektId}/teile/{teilId}` → 204

Nur von Hand hinzugefügte lassen sich entfernen, sonst 409: „Dieses Zeugnis gehört über die Rechnung zum Projekt. Ändere dort die Zuordnung.“ Doppelt hinzufügen ist kein Fehler.

## Änderungen an bestehenden Antworten

- `GET /api/projekte/{id}/eingangsrechnungen`: In `dokumentenKette` stehen Werkstoffzeugnisse nur noch, wenn mindestens ein Teil zu diesem Projekt gehört. Ihr `pdfUrl` ist `/api/werkstoffzeugnisse/{dokumentId}/pdf?projektId={id}`. Beim Lieferanten und in der Bestellübersicht bleiben alle.
- `DokumentPositionenDto.Position` bekommt `aufteilung: { projektId, projektName, projektAuftragsnummer, projektKunde, kostenstelleId, kostenstelleName, menge }[]`, leer bei einem Ziel, das direkt an der Position steht.
- `DokumentPositionenDto.Uebersicht` bekommt `neuAufteilenHinweis: string|null`, einen fertigen Satz zum erneuten Auslesen.
- `DokumentPositionenDto.PositionsZiel` (Vorschau und Speichern) bekommt `aufteilung: { projektId: number|null, kostenstelleId: number|null, menge: number }[]|null`. Gesetzt sind dann `projektId` und `kostenstelleId` der Position `null`. 400 mit `{error}` wie dort üblich, z. B. „Die Teilmengen müssen zusammen 10 Stk ergeben.“

## Im Code

| Was | Wo |
|---|---|
| Zeilen und Teile nach dem Auslesen, KI-Lauf | `service/zeugnis/ZeugnisAblage`, `ZeugnisListener`, `ZeugnisLesen`, `ZeugnisKiAntwort` |
| Von Hand aufteilen und zuordnen | `ZeugnisAufteilen`, `ZeugnisUmbau`, `ZeugnisEntscheiden` |
| Material von Hand | `ZeugnisZeilenVonHand` |
| Glocke | `ZeugnisPruefbedarf`, `service/benachrichtigung/ZeugnisBenachrichtigungen` |
| Welche Position passt | `Erzeugnis`, `Massvergleich`, `MerkmalsVergleich`, `ZeugnisZuordnung` (rein, ohne Datenbank), `ZeugnisZuordnungen` lädt die Belege dazu |
| Projektordner, Lager, PDF | `ProjektZeugnisRechner`, `ProjektZeugnisOrdner`, `LagerZeugnisse`, `ZeugnisPdf`, `ZeugnisPdfVorlagen` |
| Zeugnisse in der Kette am Projekt | `ProjektBelegKetten` |
| Position nach Menge geteilt | `LieferantDokumentPosition.zielanteile()`, `PositionsAufteilung`, `PositionsAuswahl` |
| Aufteilung nach erneutem Auslesen | `PositionsWiederfinden` (rein), `service/AufteilungsUebernahme`, `AufteilungsBetraege`, `NeuAufteilenHinweis`, `service/benachrichtigung/RechnungsAufteilungBenachrichtigungen` |

Doppelte Belege: Ein von Hand aufgeteiltes oder zugeordnetes Zeugnis gilt als bearbeitet und bleibt. Von Hand gewählte Positionen zeigen danach auf den bleibenden Beleg (`DoppelZusammenfuehrung`).

Tabellen: Kopfkommentare von `V493__werkstoffzeugnisse_aufteilen.sql` und `V494__aufteilung_neu_pruefen.sql`.
