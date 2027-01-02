# Organigramm und Positionen: Schnittstelle

Issue #599, Schritte 1 und 2. Die Arbeitsverträge (Schritte 3 und 4) folgen getrennt.

## Fachliche Regeln

- Es gibt **ein** Organigramm je Betrieb. Bearbeiten dürfen nur Admins (PC), ansehen jeder am PC Angemeldete. Die Handy-App bekommt keinen Zugang.
- Es zeigt nur Name, Position und Abteilung, nie Lohn, Kontakt oder andere private Daten. System-Mitarbeiter (`MitarbeiterArt.SYSTEM`) erscheinen nie.
- Karten sind mit den Stammdaten **verknüpft**. Umbenannte Mitarbeiter, Abteilungen und Positionen ziehen von selbst nach.
- Umbenennen auf der Karte (`titel`, `rolle`) gilt **nur im Organigramm**, Stammdaten bleiben unverändert.
- Ist der Mitarbeiter ausgeschieden (`aktiv = false`) oder gelöscht, bleibt die Karte stehen und gilt als `offen`: Anzeige „Position offen“, auch wenn ein eigener `titel` gesetzt war. Die Rolle bleibt sichtbar.
- Ist die Abteilung oder Position gelöscht, bleibt die Karte mit dem zuletzt gespeicherten Namen stehen (`stammFehlt = true`).
- Dieselbe Person darf mehrfach vorkommen.
- Neue Mitarbeiter und Abteilungen werden **nie** von selbst eingesetzt. Dafür meldet sich die Glocke.

## Maße

Alle Koordinaten und Größen sind **Millimeter auf dem gewählten Blatt**, Ursprung oben links, höchstens zwei Nachkommastellen. Bildschirm und PDF nutzen dieselben Werte.

| Blatt | quer (Breite × Höhe) |
| --- | --- |
| A4 | 297 × 210 |
| A3 | 420 × 297 |
| A2 | 594 × 420 |
| A1 | 841 × 594 |

`HOCH` vertauscht Breite und Höhe. Blattfaktor `f` = kurze Seite ÷ 210. Rand ringsum `10 × f` mm. Kopf (Logo links, Titel) belegt die obersten `28 × f` mm, die Fußzeile (Firmenname links, Datum rechts) die untersten `14 × f` mm; beides jeweils einschließlich Rand. Dazwischen liegt die Zeichenfläche.

Beim Wechsel des Formats rechnet das Frontend alle Werte samt `schriftPt` um. Der Server rechnet nichts um.

## Inhalt (`OrganigrammInhalt`)

```json
{
  "format": "A3",
  "ausrichtung": "QUER",
  "titel": "Organigramm",
  "schriftPt": 10,
  "karten": [{
    "id": "k-1", "art": "MITARBEITER",
    "mitarbeiterId": 12, "abteilungId": null, "positionId": null,
    "titel": null, "rolle": null,
    "x": 120.5, "y": 40, "breite": 52, "hoehe": 20,
    "gesperrt": false, "stil": "SCHLICHT"
  }],
  "verbindungen": [{
    "id": "v-1", "von": "k-1", "nach": "k-2",
    "vonSeite": "UNTEN", "nachSeite": "OBEN", "linie": "DURCHGEZOGEN",
    "punkte": [{ "x": 146.5, "y": 60 }, { "x": 146.5, "y": 70 }]
  }]
}
```

- `format`: `A4|A3|A2|A1`, `ausrichtung`: `QUER|HOCH`
- `schriftPt`: Größe des Namens in Punkt auf dem Blatt, 4 bis 60. Die Rolle hat 80 % davon.
- `art`: `MITARBEITER` (`mitarbeiterId` Pflicht), `ABTEILUNG` (`abteilungId` Pflicht), `POSITION` (unbesetzte Stelle; `positionId` oder `rolle` Pflicht), `FREI` (`titel` Pflicht)
- An einer Mitarbeiter-Karte überschreibt eine gesetzte `positionId` die Position aus den Stammdaten, `rolle` überschreibt beides mit freiem Text.
- `titel`, `rolle`: höchstens 100 Zeichen; `null` = Wert aus den Stammdaten
- `gesperrt`: Karte ist festgesetzt (Schloss)
- `stil`: `KRAEFTIG|HELL|SCHLICHT`, fehlt er, gilt `SCHLICHT`. Das Aussehen wählt nur der Nutzer, Verbindungen ändern es nie. Bei einer Verbindung ist `von` die übergeordnete Karte.
- `vonSeite`, `nachSeite`: `OBEN|RECHTS|UNTEN|LINKS`; `linie`: `DURCHGEZOGEN|GESTRICHELT`
- `punkte`: fertiger rechtwinkliger Linienzug vom Frontend, 2 bis 40 Punkte. Das PDF zeichnet genau diesen.
- Grenzen: 500 Karten, 1000 Verbindungen; Karten 5 bis 400 mm breit und 3 bis 200 mm hoch, vollständig auf dem Blatt; IDs eindeutig, 1 bis 64 Zeichen aus `[A-Za-z0-9_-]`; keine Verbindung einer Karte mit sich selbst; beide Enden müssen existieren. Unbekannte Mitarbeiter-, Abteilungs- oder Positions-IDs sind erlaubt, wenn sie schon im gespeicherten Organigramm standen, sonst 400.

Aussehen: `KRAEFTIG` = Fläche in Firmenfarbe, Schrift weiß (bei heller Firmenfarbe dunkel, Kontrast mindestens 4,5 : 1). `HELL` = helle Tönung mit Rand in Firmenfarbe. `SCHLICHT` = weiß, rundum gleichmäßiger Rand in slate-400 (`#94a3b8`). Der Text steht immer mittig über die ganze Kartenbreite abzüglich Innenabstand. `offen` oder `POSITION` = weiß, gestrichelter grauer Rand, Name „Position offen“. Linien slate-400. Der Titel oben auf dem Blatt steht in der Firmenfarbe; hat sie auf Weiß weniger als 4,5 : 1 Kontrast, bleibt er dunkel (slate-800, `#1e293b`). Lange Namen: erst umbrechen (2 Zeilen), dann verkleinern bis 70 %, dann kürzen mit „…“.

## Antwort-Karte

`GET` liefert jede Karte zusätzlich mit (beim Speichern werden diese Felder ignoriert):

| Feld | Bedeutung |
| --- | --- |
| `stammName` | aktueller Name aus den Stammdaten, `null` bei `FREI`, `POSITION` und ausgeschiedenen Mitarbeitern |
| `stammRolle` | Name der geltenden Position, `null` wenn keine |
| `stammAbteilung` | Abteilungen des Mitarbeiters, mit Komma getrennt, sonst `null` |
| `offen` | Stelle ist unbesetzt |
| `stammFehlt` | Abteilung oder Position gibt es nicht mehr |

Anzeige: Name = `offen` ? „Position offen“ : (`titel` ?? `stammName`), Rolle = `rolle` ?? `stammRolle`.

## Endpunkte Organigramm

Alle unter `/api/organigramm`. Fehler als `{message}`.

| Aufruf | Recht | Antwort |
| --- | --- | --- |
| `GET /` | angemeldet am PC | `Organigramm`, siehe unten |
| `PUT /` | Admin | Body `{version, inhalt, bekannt}` → `Organigramm`. 400 bei ungültigem Inhalt, 409 mit `code`, siehe unten |
| `GET /bausteine` | Admin | `{mitarbeiter:[{id,name,positionId,positionName,abteilungen:[{id,name}],geschaeftsfuehrung}], abteilungen:[{id,name}], positionen:[{id,name}]}` nur aktive Menschen, nach Name sortiert. Ohne Seiten: durch die Betriebsgröße begrenzt, der Editor braucht alle für „Vorschlag erstellen“ |
| `GET /pdf` | angemeldet am PC | PDF des gespeicherten Stands, 404 wenn noch keins gespeichert ist |
| `POST /pdf` | Admin | Body `inhalt` → PDF des noch ungespeicherten Inhalts, speichert nichts |
| `GET /staende?seite=0&groesse=25` | Admin | `Seite<{id,nummer,erstelltAm,erstelltVon,notiz,anzahlKarten,format,ausrichtung}>`, neueste zuerst, höchstens 100 |
| `POST /staende` | Admin | Body `{notiz}` (höchstens 200 Zeichen, darf leer sein) hält den **gespeicherten** Stand fest → 201 mit der Zeile, 404 wenn noch keins gespeichert ist |
| `GET /staende/{id}` | Admin | Zeile plus `inhalt` mit den Namen **von damals** |
| `GET /staende/{id}/pdf` | Admin | PDF mit den Namen von damals und dem Datum des Stands |
| `POST /staende/{id}/wiederherstellen` | Admin | Body `{version, bekannt}` → `Organigramm`; 409 mit `code`, siehe unten |

**`bekannt`** = `{"mitarbeiterIds": [1, 2], "abteilungIds": [7]}`: alle IDs aus den zuletzt geladenen `/bausteine`, also was der Nutzer im Editor vor sich hatte. Nur das gilt nach dem Speichern als gesehen; was danach dazukam oder wegfiel, bleibt in `aenderungen` und in der Glocke stehen. Regeln im Abschnitt „Glocke“.

**409** bei `PUT /` und Wiederherstellen kommt als `{message, code}`:

| `code` | Bedeutung | Was hilft |
| --- | --- | --- |
| `VERALTET` | Jemand hat inzwischen gespeichert, auch beim gleichzeitigen ersten Speichern | Neu laden. Beim Speichern auch „Meinen Stand speichern“: `GET /`, `POST /staende` (je fremder Version einmal), dann `PUT /` mit der neuen Version |
| `BELEGT` | Die Zeile ist gerade gesperrt | Dasselbe gleich noch einmal senden |

`Organigramm`:

```json
{
  "vorhanden": true, "version": 4,
  "geaendertAm": "2026-12-30T10:15:00", "geaendertVon": "Max Mustermann",
  "inhalt": { },
  "firma": { "name": "Muster GmbH", "farbe": "#500010", "logoVorhanden": true },
  "aenderungen": { "neueMitarbeiter": [{"id":1,"name":"Max Mustermann"}], "ausgeschieden": 1, "neueAbteilungen": [{"id":2,"name":"Montage"}], "entfallen": 0 }
}
```

Noch nichts gespeichert: `vorhanden = false`, `version = 0`, `geaendertAm`, `geaendertVon` und `inhalt` sind `null`, `aenderungen` ist leer. `farbe` ist immer gesetzt (Rückfall wie im PDF). `aenderungen` ist nur für Admins gefüllt, sonst leer. Das Logo lädt das Frontend über den vorhandenen Logo-Endpunkt.

**Wiederherstellen** hält vorher den aktuellen Stand fest, wenn er vom neuesten Stand abweicht (Notiz „Vor dem Wiederherstellen von Stand n“), und übernimmt dann den alten Inhalt. Nichts wird gelöscht. Danach gelten wieder die aktuellen Namen; inzwischen Ausgeschiedene erscheinen als offene Stelle.

**Festhalten** friert die aufgelösten Namen ein. Ein Stand ändert sich nie.

## Glocke

Beim Speichern und Wiederherstellen merkt sich der Server, welche Mitarbeiter und Abteilungen der Nutzer gesehen hat:

- alles aus `bekannt`, was es heute noch gibt (Mitarbeiter: was heute aktiv ist)
- alles, was auf dem Blatt steht und heute aktiv bzw. vorhanden ist
- Steht jemand auf dem Blatt, war laut `bekannt` noch aktiv und ist es heute nicht mehr, ist er **nach** dem Laden ausgeschieden: Die Stelle wird weiter gemeldet. Fehlt er in `bekannt`, hat der Nutzer die offene Stelle schon gesehen, und die Meldung ist erledigt. Für Abteilungen auf dem Blatt, die es nicht mehr gibt, gilt dasselbe.
- Andere unbekannte oder verschwundene IDs in `bekannt` fallen still weg, kein 400. Mehr als 5000 IDs je Liste: 400.
- Fehlt `bekannt` oder eine der beiden Listen, bleibt dafür gemerkt, was vorher gemerkt war. Nichts Neues gilt dann still als gesehen.

`aenderungen` in der Antwort enthält danach genau das noch nicht Gesehene. Um es zu bestätigen, lädt der Editor `/bausteine` neu und speichert noch einmal.

Die Glocke meldet nur diese **noch nicht gesehenen Änderungen**, nur Admins und nur, wenn ein Organigramm gespeichert ist:

- „Neuer Mitarbeiter: {Name}“, „Neue Abteilung: {Name}“
- „{Name der Rolle} ist jetzt unbesetzt“ bzw. „Eine Stelle ist jetzt unbesetzt“ (Karte eines Ausgeschiedenen, der zuletzt noch als aktiv gemerkt ist; den Namen nicht nennen)
- „Abteilung im Organigramm gibt es nicht mehr: {Name}“

Kategorie `ORGANIGRAMM`, Überschrift „Organigramm prüfen“, Link `/organigramm-editor`. Die Meldung verschwindet mit dem nächsten Speichern, wenn der Editor die Änderung schon geladen hatte. Weggeklickt erinnert sie nach 7 Tagen erneut.

## Positionen

`Position` ist die Aufgabe im Betrieb (Werkstattleiter, Bauleiter, Büro). Die Qualifikation (Auszubildender, Facharbeiter, Meister) bleibt daneben unverändert.

| Aufruf | Recht | Antwort |
| --- | --- | --- |
| `GET /api/positionen` | angemeldet am PC | `[{id,name,beschreibung,anzahlMitarbeiter}]` nach Name. Ohne Seiten: kleine Stammdatenliste |
| `POST /api/positionen` | Admin | `{name,beschreibung}` → 201; 400 ohne Name oder über 100 bzw. 2000 Zeichen; 409 „Eine Position „…“ gibt es schon.“ |
| `PUT /api/positionen/{id}` | Admin | wie POST, 404 wenn unbekannt |
| `DELETE /api/positionen/{id}` | Admin | 204; 409 mit Anzahl, solange Mitarbeiter (auch ausgeschiedene) sie haben |

Mitarbeiter: Lese-DTO bekommt `positionId` und `positionName` (beide `null` ohne Position), das Erstellen- und Bearbeiten-DTO `positionId`. Fehlt `positionId` beim Bearbeiten im JSON, bleibt die Position unverändert; `null` ausdrücklich gesendet nimmt sie weg.

## Austrittsdatum am Mitarbeiter

`austrittsdatum` (`yyyy-MM-dd`, letzter Tag im Betrieb, `null` = keins) steht im Lese-, Erstellen- und Bearbeiten-DTO des Mitarbeiters. Fehlt das Feld beim Bearbeiten im JSON, bleibt es unverändert; `null` ausdrücklich gesendet nimmt es weg.

- Am Tag **nach** dem Austrittsdatum (Europe/Berlin) stellt das Programm den Mitarbeiter von selbst auf nicht aktiv: täglich kurz nach Mitternacht und zusätzlich beim Start, falls der Server aus war. Bis einschließlich Austrittsdatum bleibt er aktiv.
- Wird beim Speichern ein **neues oder geändertes** Austrittsdatum gesetzt, das schon vorbei ist, ist er sofort nicht aktiv, auch wenn `aktiv = true` mitkommt.
- Wer einen Ausgeschiedenen wieder auf aktiv stellt, muss das vergangene Austrittsdatum herausnehmen, sonst 400: „Das Austrittsdatum ist schon vorbei. Nimm es heraus, um den Mitarbeiter wieder auf aktiv zu stellen.“
- Liegt es vor dem Eintrittsdatum: 400 „Das Austrittsdatum liegt vor dem Eintrittsdatum.“
- Von Hand auf nicht aktiv stellen geht weiterhin ohne Datum. Das Programm trägt dann keins ein.
- Die Automatik stellt nie jemanden auf aktiv und löscht nichts. Zeiten, Lohnabrechnungen und Dokumente bleiben.
- **Nicht** enthalten: Resturlaub und Stundenkonto werden wegen des Austrittsdatums nicht anders berechnet als bisher.

## Genaues Verhalten (Stand der Umsetzung)

**Prüfen und Bereinigen** (`OrganigrammPruefung`, gilt für `PUT /` und `POST /pdf` gleich)

- Der Server bereinigt, statt abzulehnen: Leerzeichen am Rand weg, leere Texte werden `null`, Maße auf zwei Nachkommastellen, `gesperrt` fehlt → `false`, `stil` fehlt → `SCHLICHT`, leerer Blatttitel → „Organigramm“. IDs, die nicht zur Art der Karte gehören, fallen weg. Unbekannte Felder werden ignoriert.
- Karten dürfen höchstens 0,05 mm über den Rand ragen (Rundung). `punkte` einer Linie dürfen bis 100 mm außerhalb des Blatts liegen, weil Linien um Karten am Rand herumlaufen.
- `POST /pdf` bekommt den `inhalt` direkt als Body, ohne Hülle und ohne `version`. Auch hier ergeben unbekannte IDs 400.
- Unlesbares JSON, ein unbekannter Wert (`"format": "A0"`, `"stil": "BUNT"`) oder eine ID, die keine Zahl ist, ergeben 400 `{message}`.
- 409 `BELEGT` kommt, wenn die Zeile länger als fünf Sekunden von einem anderen Vorgang gesperrt ist, auch beim Festhalten eines Stands. Positionen antworten bei gleichzeitigem Ändern ebenso.

**PDF**

- Text steht mittig in der Karte, die Rolle unter dem Namen. Schriften: Open Sans, Titel Montserrat.
- Zeichen außerhalb von Windows-1252 kann die Schrift nicht: Sie werden zum Grundbuchstaben („Łukasz“ → „Lukasz“), sonst zu „?“.
- Datum in der Fußzeile: heute, bei einem Stand der Tag des Festhaltens. Farbe und Logo sind immer die heutigen, auch bei alten Ständen.

**Stände**

- `POST /staende` geht auch ganz ohne Body. Zweimal Festhalten ohne Änderung ergibt zwei Stände.
- Namen in Ständen bleiben, auch wenn der Mitarbeiter später gelöscht wird. Im gespeicherten Organigramm selbst stehen nur IDs.

**Änderungen und Glocke**

- `ausgeschieden` zählt Personen, die Glocke meldet Stellen: Wer zwei Karten mit verschiedenen Rollen hat, zählt einmal und ergibt zwei Meldungen.
- Wer schon auf dem Blatt steht und wieder aktiv wird, gilt nicht als neuer Mitarbeiter.
- Weggeklickt erinnert eine Meldung nach sieben Tagen erneut. Wird vorher gespeichert und ist die Änderung dann immer noch nicht gesehen, meldet sie sich sofort. Scheidet jemand nach einer Rückkehr erneut aus, kommt eine neue Meldung (Zeitpunkt aus `mitarbeiter.nicht_aktiv_seit`).
- Schlüssel: `ORGANIGRAMM:{version}-` und `M-{id}` (neuer Mitarbeiter), `A-{id}` (neue Abteilung), `W-{id}` (Abteilung weg), `P-{mitarbeiterId}-{zeitpunkt}-{n}` (Stelle unbesetzt).

**Rechte:** `@NurAdminAmPc`, ohne Admin-Rolle 403 „Das Organigramm bearbeiten nur Admins.“ bzw. „Positionen ändern nur Admins.“. Mit dem Handy-Code ist kein Pfad erreichbar (401).

**Austritt:** Der Tageslauf (`service/austritt/`) läuft um 00:05 Uhr und nach jedem Start. Nicht mehr aktiv heißt: Anmeldung in der Handy-App geht nicht mehr, der Mitarbeiter fehlt in Auswahllisten für Aktive und im FRITZ!Box-Telefonbuch, und Rechte aus seinen Abteilungen oder dem Geschäftsführer-Haken entfallen. Sein **PC-Benutzer bleibt bestehen** und kann sich weiter anmelden, bis ein Admin ihn unter Benutzer sperrt.
