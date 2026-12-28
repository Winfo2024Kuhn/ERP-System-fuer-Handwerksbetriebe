# Zugang zu einer Anfrage freigeben

Manche Betriebe haben etwas, das Interessenten erst nach einer Freigabe nutzen dürfen, zum Beispiel eine Demo oder einen Kundenbereich. Das ERP kann dafür einen **eigenen Freigabe-Dienst** des Betriebs ansprechen: Steht ein bestimmtes Stichwort im Titel der Anfrage, erscheint dort ein Knopf wie „Demo freigeben“. Ein Klick schaltet die E-Mail-Adresse des Interessenten im Dienst frei.

Das ERP liefert nur die Bedienung. Was freigeschaltet wird, wie lange und wie, bestimmt der Dienst. Ohne Einrichtung ist nichts davon zu sehen.

## Einrichten

| Einstellung | Umgebungsvariable | Bedeutung |
|---|---|---|
| `anfrage.zugang.base-url` | `ANFRAGE_ZUGANG_BASE_URL` | Adresse des Dienstes, z. B. `https://zugang.example.com` |
| `anfrage.zugang.api-key` | `ANFRAGE_ZUGANG_API_KEY` | Schlüssel, mit dem sich das ERP ausweist |
| `anfrage.zugang.stichwort` | `ANFRAGE_ZUGANG_STICHWORT` | Text, der im Titel der Anfrage stehen muss (Groß-/Kleinschreibung egal), z. B. `Demo-Zugang` |
| `anfrage.zugang.bezeichnung` | `ANFRAGE_ZUGANG_BEZEICHNUNG` | Wort im Knopf und in der Notiz, Vorgabe `Zugang`, höchstens 40 Zeichen |

- Fehlt Adresse, Schlüssel oder Stichwort, ist die Funktion aus. Ist nur ein Teil gesetzt, steht beim Start eine Warnung im Log.
- Die Werte gehören in die `app.env` (Docker) oder in die `application-local.properties`, nie ins Repository. Nach einer Änderung das ERP neu starten.
- **`http://` ist nur dafür gedacht, dass der Dienst auf demselben Rechner oder im selben Docker-Netz läuft.** Sonst muss es `https://` sein: Schlüssel, Namen und E-Mail-Adressen gingen sonst unverschlüsselt durchs Netz. Das ERP prüft das nicht.
- Im Docker-Paket sperrt die Netzsperre Adressen im Firmennetz und im Tailscale-Netz. Steht der Dienst dort, kommt er als `ziel:port` in `NETZSPERRE_AUSNAHMEN` (siehe `deployment/docker-server/README.md`).

## Was beim Klick passiert

**Freigeben**

1. Das ERP prüft: eingerichtet, Stichwort im Titel, Adresse steht in der Anfrage. Es fragt den Dienst nach dem aktuellen Stand; antwortet er nicht, wird nichts freigegeben.
2. Der Dienst schaltet die Adresse frei und nennt den letzten Tag.
3. Im Tagebuch steht zum Beispiel „Demo freigegeben für max@example.com bis 27.01.2027.“ mit dem Namen des angemeldeten Mitarbeiters. Die Notiz ist in der Handy-App nicht zu sehen.
4. Gibt der Dienst einen Mailtext mit, verschickt ihn das ERP mit dem Absender und der Signatur für automatische Mails an den Interessenten. Die Mail steht im Reiter „E-Mails“ der Anfrage. Sie zählt als Antwort: Die Anfrage gilt als beantwortet, der Rückmelde-Termin im Kalender ist erledigt.

**Verlängern** ist derselbe Aufruf. War die Adresse schon frei, heißt die Notiz „Demo verlängert für …“. Das neue Datum bestimmt der Dienst; der Interessent bekommt wieder eine Mail, wenn der Dienst eine mitgibt.

**Entziehen** sperrt die Adresse im Dienst und schreibt „Demo entzogen für …“. Der Interessent bekommt keine Mail. War die Adresse gar nicht frei, passiert nichts, und es gibt auch keine Notiz.

Im ERP wird kein Stand gespeichert, er kommt bei jedem Öffnen der Anfrage vom Dienst. Klicken zwei Leute gleichzeitig auf denselben Knopf, läuft der Vorgang nur einmal, und beide sehen dasselbe Ergebnis. Läuft für eine Adresse gerade das Freigeben, wird ein gleichzeitiges Entziehen mit einem Hinweis abgewiesen und umgekehrt, auch aus einer anderen Anfrage. Eine Anfrage mit verschickter Mail oder Notiz lässt sich nicht mehr löschen (siehe [ANFRAGEWESEN.md](ANFRAGEWESEN.md), Abschnitt 7). Wird eine Anfrage beendet oder gelöscht oder in ein Projekt übernommen, bleibt die Freigabe im Dienst bestehen, bis sie abläuft.

**Vor dem Ändern von Adresse oder Titel entziehen:** Wird die E-Mail-Adresse in der Anfrage geändert oder das Stichwort aus dem Titel genommen, läuft der Zugang der alten Adresse bis zu seinem Datum weiter und lässt sich hier nicht mehr entziehen. Soll er vorher enden, zuerst entziehen, dann ändern.

## Wenn etwas nicht klappt

| Was du siehst | Bedeutung |
|---|---|
| Kein Knopf | Nicht vollständig eingerichtet, oder das Stichwort steht nicht im Titel |
| Hinweis, dass der Stand nicht abrufbar ist | Der Dienst hat in 5 Sekunden nicht oder unbrauchbar geantwortet. Die Freigaben selbst laufen weiter |
| „Die Freigabe hat gerade nicht geklappt …“ (HTTP 502) | Der Dienst ist nicht erreichbar, lehnt ab oder antwortet unbrauchbar. Mail und Notiz gibt es dann nicht. Bei einer Zeitüberschreitung kann der Dienst trotzdem schon geschaltet haben: Stand neu laden, noch einmal klicken schadet nicht |
| „Das Entziehen hat gerade nicht geklappt, der Zugang kann noch frei sein …“ (HTTP 502) | Gleiche Ursachen. Der Zugang kann noch gelten: Stand neu laden und noch einmal entziehen. Eine Notiz gibt es nicht |
| „Für diese Adresse läuft gerade schon eine Änderung …“ (HTTP 409) | Jemand gibt dieselbe Adresse gerade frei oder entzieht sie. Kurz warten, Stand neu laden |
| Freigegeben, aber die Mail ging nicht raus (`mailVerschickt: false`) | Mailserver nicht eingerichtet oder gestört, oder der Mailtext war unbrauchbar. Der Zugang gilt trotzdem. „Verlängern“ verschickt die Mail erneut |
| HTTP 403 mit Hinweis | Dem Benutzer ist kein Mitarbeiter zugeordnet |

Im Log stehen dazu Zeilen mit „Freigabe-Dienst“: Vorgang und HTTP-Status oder die Art der Störung. Die Meldung des Dienstes, Schlüssel, Namen und Adressen werden nie protokolliert.

## Schnittstelle für einen eigenen Dienst

Alle Aufrufe sind `POST` mit JSON (UTF-8) und `Authorization: Bearer <api-key>`. E-Mail-Adressen stehen nur im Body, nie in der Adresse. Erfolg ist genau HTTP 200; Weiterleitungen verfolgt das ERP nicht.

**`POST {base}/zugang/stand`** – Stand für alle Adressen einer Anfrage

```json
{ "emails": ["max@example.com", "erika@example.com"] }
```
```json
{ "zugaenge": [
  { "email": "max@example.com", "frei": true, "gueltigBis": "2027-01-27" },
  { "email": "erika@example.com", "frei": false, "gueltigBis": null } ] }
```

Fehlende Adressen gelten als nicht frei.

**`POST {base}/zugang/freigeben`** – freischalten oder verlängern

```json
{ "email": "max@example.com", "name": "Max Mustermann" }
```
```json
{ "email": "max@example.com", "frei": true, "gueltigBis": "2027-01-27",
  "mail": { "betreff": "Dein Zugang", "html": "<p>Hallo Max …</p>" } }
```

`name` ist der Ansprechpartner, sonst der Kundenname, und kann leer sein. `mail` darf `null` sein, dann verschickt das ERP nichts.

**`POST {base}/zugang/entziehen`** – sperren, auch ohne vorherige Freigabe mit 200

```json
{ "email": "max@example.com" }
```
```json
{ "email": "max@example.com", "frei": false, "gueltigBis": null }
```

**Fehler:** 4xx oder 5xx mit `{ "message": "…" }`. Das ERP wertet nur den Status aus; die Meldung wird weder angezeigt noch protokolliert.

Regeln, die der Dienst einhalten muss, sonst gilt die Antwort als Störung:

- `email` in der Antwort ist die angefragte Adresse (Groß-/Kleinschreibung egal).
- `gueltigBis` ist der letzte gültige Tag als `JJJJ-MM-TT`. Bei `frei: true` ist er Pflicht und darf beim Freigeben nicht in der Vergangenheit liegen.
- Antwort innerhalb von 5 Sekunden (`stand`) bzw. 15 Sekunden (`freigeben`, `entziehen`), höchstens 512 KB.
- `freigeben` und `entziehen` dürfen mehrfach hintereinander kommen, ohne Schaden anzurichten.

Der Mailtext gilt als fremder Inhalt: Das ERP entfernt Skripte und gefährliche Links, macht den Betreff einzeilig (höchstens 200 Zeichen) und verschickt Texte über 100.000 Zeichen nicht. Eine Signatur gehört nicht hinein, die hängt das ERP an.

## Im Code

`service/anfragezugang/`: `AnfrageZugangService` (Ablauf), `ZugangDienstClient` (HTTP), `ZugangAntwortLeser` (prüft die Antworten), `AnfrageZugangEinstellungen`. Endpunkte: `AnfrageZugangController`, siehe [API_REFERENZ.md](API_REFERENZ.md). Die Testkopie mit echten Daten (`scripts/prodkopie/prodkopie-starten.sh`) startet immer ohne diese Einstellungen.
