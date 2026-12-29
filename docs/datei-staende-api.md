# Frühere Stände von Planungsdateien – API und Regeln

Excel-, HiCAD- und Tenado-Dateien an Projekten und Anfragen werden direkt im freigegebenen
Datei-Ordner (Samba) bearbeitet, am ERP vorbei. Auf Wunsch hebt das ERP je Datei die **fünf
letzten Stände** als ganze Dateien auf. Der aktuelle Stand zählt mit.

## Regeln

- **Dateiarten:** `.xls`, `.xlsx`, `.xlsm`, `.sza`, `.tcd`. PDFs und Bilder nicht: Sie werden nicht
  unter demselben Namen weiterbearbeitet.
- **Schlüssel** ist der gespeicherte Dateiname (UUID + Endung). Er bleibt gleich, wenn aus einer
  Anfrage ein Projekt wird, die Stände wandern also mit.
- **Einschalten** sichert sofort den ersten Stand. **Ausschalten** löscht alle Stände, die Datei
  selbst bleibt. Wird das Dokument im ERP gelöscht, verschwinden auch seine Stände.
- **Erkennen:** Das ERP prüft alle 2 Minuten Größe und Änderungszeit. War die Datei 10 Minuten
  lang unverändert und hat sie einen anderen Inhalt (SHA-256) als der neueste Stand, wird ein
  neuer Stand gesichert. Mehrfaches Speichern hintereinander ergibt so einen Stand. Die 10 Minuten
  zählen ab dem Moment, in dem das ERP die Änderung bemerkt, nicht ab der Änderungszeit der Datei
  (die schreiben die PCs, sie kann alt sein). Ein neuer Stand erscheint daher etwa 10 bis 14 Minuten
  nach dem letzten Speichern; ein Neustart des ERP beginnt die Wartezeit neu.
- **Sechster Stand:** Der älteste wird gelöscht.
- **Wiederherstellen** sichert zuerst den aktuellen Inhalt, falls er noch in keinem Stand steckt.
  Der zurückgeholte Inhalt wird danach selbst zum neuesten Stand. Hat die Datei schon genau diesen
  Inhalt, ändert sich nichts. Scheitert das Ersetzen, bleiben Datei und gewünschter Stand erhalten.
- **Freier Platz:** Nach dem Sichern müssen auf der Platte mindestens 1 GiB frei bleiben. Sonst
  entsteht kein Stand (im Hintergrund steht dann `letzterFehler: "KEIN_PLATZ"` am Dokument, sonst 409).
- **Ablage:** `<file.upload-dir>/staende/<gespeicherter Dateiname>/<Platz>.<Endung>` mit den festen
  Plätzen 1 bis 6, außerhalb des freigegebenen Ordners. Die tägliche Sicherung spiegelt die Uploads
  ohne zu löschen. Durch die festen Plätze liegen auch dort nie mehr als sechs Dateien je Dokument.
  Dazu kann `neu.tmp` kommen: So heißt ein Stand, während er entsteht. Läuft die Sicherung genau dann oder
  nach einem Absturz, landet auch sie dort und bleibt liegen, höchstens eine je Dokument.
- **Aufräumen:** 5 Minuten nach dem Start und dann täglich löscht das ERP unter `staende/`, was zu keinem Stand
  gehört (Reste nach einem Absturz oder einer gesperrten Datei), und Stände, deren Dokument es nicht mehr gibt.
  Andere Ordner und Dateien dort bleiben unberührt. Kennt die Datenbank noch kein einziges Projekt- oder
  Anfragedokument (Umzug, Rückspielen einer Sicherung), löscht der Lauf nichts.
- **Beschädigte Stände:** Ein Stand wird nur ausgeliefert oder zurückgeholt, wenn Größe und Prüfsumme stimmen.
  Ist der neueste Stand kaputt und hat die Datei im Ordner noch denselben Inhalt, wird er vor dem
  Wiederherstellen erneuert.
- **Speicherbedarf:** bis zu fünfmal die Dateigröße zusätzlich.
- **Wer** geändert hat, ist unbekannt: Alle PCs nutzen denselben Zugang zum Ordner.

## Endpunkte

Unter `/api/**`, Anmeldung am PC, nicht für die Handy-App. `{dateiname}` ist der gespeicherte
Dateiname. Er muss zu einem Projekt- oder Anfragedokument gehören, sonst 404. Eine unbekannte oder
fremde `standId` gibt 404, eine, die keine Zahl ist, 400. Fehler kommen als `{message}`.

### Antwort `DateiStaendeDto`

```json
{
  "aktiv": true,
  "maxStaende": 5,
  "dateigroesse": 4100000,
  "zusatzSpeicherMax": 20500000,
  "belegterSpeicher": 8200000,
  "letzterFehler": null,
  "staende": [
    { "id": 12, "gespeichertAm": "2026-12-29T14:30:00", "dateigroesse": 4100000,
      "aktuell": true, "anlass": "GEAENDERT" }
  ]
}
```

- `dateigroesse`: Größe der Datei im Ordner in Byte, `null`, wenn sie dort fehlt; dann ist auch
  `zusatzSpeicherMax` `null`.
- `belegterSpeicher`: Summe aller Stände in Byte, ohne Stände `0`.
- `letzterFehler`: `null`, `"KEIN_PLATZ"` oder `"NICHT_LESBAR"`: warum die letzte Änderung nicht gesichert ist.
  Verschwindet, sobald der Inhalt wieder gesichert ist oder die Datei wieder dem neuesten Stand entspricht.
  - `KEIN_PLATZ` kommt beim ersten gescheiterten Versuch.
  - `NICHT_LESBAR` kommt erst, wenn es zweimal hintereinander nicht ging, und nie, solange Excel oder
    LibreOffice die Datei geöffnet hat. Eine kurz gesperrte Datei ist kein Fehler.
  - Scheitert schon das Einschalten, bleibt es aus: Die Antwort ist 409, `letzterFehler` bleibt `null`.
- `staende`: neueste zuerst, höchstens 5 (fest begrenzt, deshalb ohne Seiten). Aus → leere Liste.
- `gespeichertAm`: Änderungszeit der Datei (deutsche Ortszeit, ohne Zone), nicht die Zeit der Prüfung.
- `aktuell`: nur beim neuesten Stand `true`, und nur, wenn die Datei seither unverändert ist
  (Größe und Änderungszeit; ohne Änderung neu gespeichert → `false` bis zur nächsten Prüfung).
- `anlass`: `EINGESCHALTET`, `GEAENDERT`, `VOR_WIEDERHERSTELLEN`, `WIEDERHERGESTELLT`.

### Aufrufe

| Aufruf | Wirkung | Fehler |
| --- | --- | --- |
| `GET /api/datei-staende/{dateiname}` | Stand der Dinge; bei anderer Dateiart `aktiv: false` | 404 |
| `PUT /api/datei-staende/{dateiname}` mit `{"aktiv": true}` oder `false` | ein- oder ausschalten, wiederholbar; antwortet mit `DateiStaendeDto` | 400 falsche Dateiart oder `aktiv` fehlt, 404, 409 Datei fehlt im Ordner, wird gerade geändert, ist nicht lesbar, zu wenig Platz oder die Stände werden gerade gesichert |
| `GET /api/datei-staende/{dateiname}/{standId}/download` | Datei als Download (`attachment`, `nosniff`), Name `<Originalname> (Stand 2026-12-29 14-30).<endung>` | 404, 409 Stand fehlt auf der Platte oder ist beschädigt (Größe oder SHA-256 stimmt nicht) |
| `POST /api/datei-staende/{dateiname}/{standId}/wiederherstellen` | Stand zurückholen; antwortet mit `DateiStaendeDto` | 404, 409 Datei ist geöffnet, wird gerade geändert, fehlt oder lässt sich nicht ersetzen, zu wenig Platz, Stand beschädigt oder die Stände werden gerade gesichert |

Geöffnete Excel-Dateien erkennt das ERP an der Sperrdatei `~$<Dateiname>` (Excel) oder
`.~lock.<Dateiname>#` (LibreOffice). Bei HiCAD und
Tenado geht das nicht, darauf weist die Rückfrage im Programm hin. Bleibt die Sperrdatei nach einem
Absturz des Programms liegen, geht das Wiederherstellen erst, wenn sie weg ist.

Beim Löschen eines Dokuments wartet das ERP höchstens 5 Sekunden auf eine laufende Sicherung, danach
kommt 409 und das Dokument bleibt. Beim Löschen eines Projekts gilt das für alle Dokumente zusammen.
Die Dateien verschwinden erst, wenn die Datenbank fertig ist. Lässt sich eine dann nicht löschen, ist das
Dokument trotzdem weg und im Log steht eine Warnung mit der ID.

### Hochladen

`POST /api/projekte/{id}/dokumente` und `POST /api/anfragen/{id}/dokumente` nehmen zusätzlich
`staende=true|false` (Standard `false`). Bei `true` werden die Stände für alle passenden Dateien
eingeschaltet, andere Dateien bleiben unberührt. Scheitert nur das Einschalten, ist die Datei
trotzdem hochgeladen und kommt mit `staendeAktiv: false` zurück.

### Dokumentlisten

Die Dokumente von Projekt und Anfrage (Liste und Antwort beim Hochladen) tragen zusätzlich:

- `gespeicherterDateiname` (String): Schlüssel für die Aufrufe oben
- `staendeMoeglich` (boolean): passende Dateiart
- `staendeAktiv` (boolean): eingeschaltet

## Code

`service/dateistaende/`: `StaendeVerwaltung` (ein, aus, sichern, löschen), `StandWiederherstellung`,
`StaendePruefung` (alle 2 Minuten), `StaendeAufraeumung` (täglich), `StandDatei` (Prüfsumme beim Lesen), `StandSicherung` und `StaendeAblage` (Plätze), `DokumentStaende`
(Dokumentlisten und Hochladen). Tabellen `datei_staende` und `datei_stand` (V485).
