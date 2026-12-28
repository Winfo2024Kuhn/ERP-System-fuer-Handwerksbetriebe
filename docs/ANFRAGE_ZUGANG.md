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
5. Gibt der Dienst eine Wartezeit vor, geht die Mail erst danach raus (siehe „Mail erst später“).

**Verlängern** ist derselbe Aufruf. War die Adresse schon frei, heißt die Notiz „Demo verlängert für …“. Das neue Datum bestimmt der Dienst; der Interessent bekommt wieder eine Mail, wenn der Dienst eine mitgibt. Sie ersetzt eine Mail, die noch wartet. Gibt der Dienst keine mit, geht die wartende wie geplant raus.

**Entziehen** sperrt die Adresse im Dienst und schreibt „Demo entzogen für …“. Der Interessent bekommt keine Mail; eine noch wartende Mail an diese Adresse wird zuerst gelöscht, auch wenn sie aus einer anderen Anfrage stammt und auch wenn der Dienst danach nicht antwortet. War die Adresse gar nicht frei, passiert nichts, und es gibt auch keine Notiz.

**Mail erst später:** Braucht der Zugang nach der Freigabe noch etwas Zeit, kann der Dienst bis zu 60 Minuten Wartezeit vorgeben (`verzoegerungMinuten`).

- Das ERP merkt sich die fertige Mail in der Tabelle `anfrage_zugang_mail`, höchstens eine je Anfrage und Adresse. Sie übersteht einen Neustart. Alle 30 Sekunden verschickt es, was fällig ist; bis dahin steht der Zeitpunkt als `mailGeplantUm` beim Stand.
- Klappt der Versand nicht, folgen zwei weitere Versuche im Abstand von 5 Minuten. Danach steht im Tagebuch, unter dem Namen dessen, der freigegeben hat: „Demo: Die Mail an max@example.com ging nicht raus. Bitte noch einmal verlängern oder selbst schreiben.“ Dieselbe Notiz kommt ohne weiteren Versuch, wenn die Mail über einen Tag überfällig ist, zum Beispiel weil das ERP aus war.
- Ohne Versand und ohne Notiz verschwindet eine wartende Mail, wenn die Adresse nicht mehr in der Anfrage steht, wenn die Anfrage gelöscht oder in ein Projekt übernommen wird und wenn die Daten des Kunden gelöscht oder gesperrt werden.
- Auf den Mailserver wartet das ERP dabei bis zu 2 Minuten je Schritt (beim sofortigen Versand 20 Sekunden). Hängt er, sind Freigeben und Entziehen dieser Adresse so lange gesperrt.
- **Doppelt** kann die Mail nur in seltenen Fällen ankommen: Der Mailserver nimmt sie an, bestätigt das aber nicht rechtzeitig, oder das ERP wird genau zwischen Versand und Löschen des Eintrags beendet.
- Ist die Funktion nicht mehr eingerichtet, verschickt das ERP nichts.

Der Stand der Freigabe selbst wird im ERP nicht gespeichert, er kommt bei jedem Öffnen der Anfrage vom Dienst. Klicken zwei Leute gleichzeitig auf denselben Knopf, läuft der Vorgang nur einmal, und beide sehen dasselbe Ergebnis. Läuft für eine Adresse gerade das Freigeben, wird ein gleichzeitiges Entziehen mit einem Hinweis abgewiesen und umgekehrt, auch aus einer anderen Anfrage. Dasselbe gilt, solange eine wartende Mail an die Adresse gerade rausgeht. Eine Anfrage mit verschickter Mail oder Notiz lässt sich nicht mehr löschen (siehe [ANFRAGEWESEN.md](ANFRAGEWESEN.md), Abschnitt 7). Wird eine Anfrage beendet oder gelöscht oder in ein Projekt übernommen, bleibt die Freigabe im Dienst bestehen, bis sie abläuft.

**Vor dem Ändern von Adresse oder Titel entziehen:** Wird die E-Mail-Adresse in der Anfrage geändert oder das Stichwort aus dem Titel genommen, läuft der Zugang der alten Adresse bis zu seinem Datum weiter und lässt sich hier nicht mehr entziehen. Soll er vorher enden, zuerst entziehen, dann ändern.

## Wenn etwas nicht klappt

| Was du siehst | Bedeutung |
|---|---|
| Kein Knopf | Nicht vollständig eingerichtet, oder das Stichwort steht nicht im Titel |
| Hinweis, dass der Stand nicht abrufbar ist | Der Dienst hat in 5 Sekunden nicht oder unbrauchbar geantwortet. Die Freigaben selbst laufen weiter |
| „Die Freigabe hat gerade nicht geklappt …“ (HTTP 502) | Der Dienst ist nicht erreichbar, lehnt ab oder antwortet unbrauchbar. Mail und Notiz gibt es dann nicht. Bei einer Zeitüberschreitung kann der Dienst trotzdem schon geschaltet haben: Stand neu laden, noch einmal klicken schadet nicht |
| „Das Entziehen hat gerade nicht geklappt, der Zugang kann noch frei sein …“ (HTTP 502) | Gleiche Ursachen. Der Zugang kann noch gelten: Stand neu laden und noch einmal entziehen. Eine Notiz gibt es nicht, eine wartende Mail ist gelöscht |
| „Für diese Adresse läuft gerade schon eine Änderung …“ (HTTP 409) | Jemand gibt dieselbe Adresse gerade frei oder entzieht sie, oder eine wartende Mail an sie geht gerade raus. Kurz warten, Stand neu laden |
| Freigegeben, aber die Mail ging nicht raus (`mailVerschickt: false`) | Mailserver nicht eingerichtet oder gestört, der Mailtext war unbrauchbar, oder die Mail ließ sich nicht für später vormerken. Der Zugang gilt trotzdem. „Verlängern“ verschickt die Mail erneut |
| Notiz „Die Mail an … ging nicht raus“ | Eine wartende Mail ließ sich in drei Versuchen nicht verschicken oder war über einen Tag überfällig. Der Zugang gilt trotzdem. „Verlängern“ verschickt die Mail erneut |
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
  "mail": { "betreff": "Dein Zugang", "html": "<p>Hallo Max …</p>",
    "verzoegerungMinuten": 5 } }
```

`name` ist der Ansprechpartner, sonst der Kundenname, und kann leer sein. `mail` darf `null` sein, dann verschickt das ERP nichts. `verzoegerungMinuten` ist freiwillig: ganze Zahl von 0 bis 60, so lange wartet das ERP mit der Mail. Fehlt sie oder ist sie `null` oder 0, geht die Mail sofort raus. Bei jedem anderen Wert ebenso, dazu steht eine Warnung im Log.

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

`service/anfragezugang/`: `AnfrageZugangService` (Ablauf), `ZugangDienstClient` (HTTP), `ZugangAntwortLeser` (prüft die Antworten), `WartendeZugangMails` und `ZugangMailZeitgeber` (Mail erst später), `ZugangVorgaenge` (je Adresse nur ein Vorgang zur Zeit), `AnfrageZugangEinstellungen`. Endpunkte: `AnfrageZugangController`, siehe [API_REFERENZ.md](API_REFERENZ.md). Die Testkopie mit echten Daten (`scripts/prodkopie/prodkopie-starten.sh`) startet immer ohne diese Einstellungen; `abschotten.sql` löscht dort wartende Mails.
