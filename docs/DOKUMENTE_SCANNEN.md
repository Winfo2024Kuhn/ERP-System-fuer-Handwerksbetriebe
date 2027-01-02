# Dokumente scannen (Handy-App)

Wer in seiner Abteilung mindestens eine Dokumentart scannen darf, fotografiert am Handy jedes Papier. Das Programm erkennt Art und Lieferant im Hintergrund und legt das Papier ab. Anleitung für Anwender: [benutzer/dokumente-scannen.md](benutzer/dokumente-scannen.md). Endpunkte: [API_REFERENZ.md](API_REFERENZ.md), `ScanController`.

## Der Weg eines Scans

1. `POST /api/scans` speichert die Datei als `Beleg` (derselbe Weg wie der Upload am PC, `BelegUpload`) und antwortet sofort. Der Scan steht auf „wird gelesen“.
2. `BelegKiAnalyseService` liest das Papier aus. Während sie das Bild liest, ist der Beleg nicht gesperrt: Das Handy bekommt solange 409, das Büro kann ihn aber ändern. Speichert das Büro in dieser Zeit, scheitert die KI beim Schreiben am Versionszähler (`@Version`), und die Änderung des Büros bleibt. Die gelesenen Werte verfallen dann ganz, auch für leere Felder. Das Speichern oder Verwerfen am PC (auch Zwischenspeichern) beendet das erste Lesen selbst (`DONE`, kein Hinweis); wartet der Beleg noch, liest ihn die KI danach gar nicht mehr. Kam die Änderung von woanders, wird in einer neuen Transaktion nur das Lesen beendet (`FAILED` mit Hinweis), sodass der Scan sofort von Hand ausfüllbar ist; die KI liest nicht noch einmal. Klappt auch das nicht, setzt `BelegRepository.beendeOffenesLesen` nur den Status. War das Papier eine nicht erlaubte Art, wird es in diesem Fall nicht automatisch abgelehnt, weil das Büro den Beleg schon bearbeitet. Gesperrt ist er, sobald die gelesenen Werte geschrieben werden. Das kann schon vor dem Konto-Vorschlag der KI passieren; speichert das Büro dann, wartet es, bis der Vorschlag fertig ist.
3. `ScanAnnahme` legt die Art fest und prüft sie gegen die Rechte des Mitarbeiters **in diesem Moment**. Das passiert vor Lieferanten-Dokument und Kontierung.
4. Darf er die Art scannen und ist ein Lieferant bekannt, legt `BelegKette` bei Lieferschein, Angebot, Auftragsbestätigung und Werkstoffzeugnis gleich das Lieferanten-Dokument an. Eine Rechnung oder Gutschrift bekommt es erst, wenn das Büro sie geprüft hat, ein Kassenbon nie ([LIEFERANTEN_DOKUMENTEN.md](LIEFERANTEN_DOKUMENTEN.md), Abschnitt 3.6).

Zweimal dasselbe Papier (gleicher Mitarbeiter, gleicher Hash) ergibt keinen zweiten Beleg, sondern den vorhandenen Scan (war er nicht angenommen, siehe unten). Auch gleichzeitiges Senden ist abgesichert (Sperre auf dem Mitarbeiter, `MitarbeiterRepository.sperreFuerScan`).

## Rechte

Grundlage ist „Dokumente & Belege“ unter Einstellungen → Abteilungen & Rechte (`ScanRechte`, `ScanZugriff`):

| Recht | Wirkung am Handy |
|---|---|
| „Scannen“ für eine Art | darf diese Art scannen und am Scan auswählen |
| „Scannen“ für Belege (Kasse, Bank) | darf jede Art scannen, dazu „Nur Teile“ für die Firma |
| „Sehen“ für Belege | sieht den Betrag, sonst ist `betragBrutto` leer |

Jeder sieht nur eigene Scans. Fremde und fehlende sind nicht unterscheidbar (404).

## Welche Art bekommt der Scan?

In dieser Reihenfolge (`ScanAnnahme`):

1. Die beim Hochladen mitgeschickte Art. Sie geht der KI vor, ebenso ein mitgeschickter Lieferant.
2. Die Art, die die KI gelesen hat, mit zwei Ausnahmen:
   - **Kassenbon:** Die KI kennt diese Art nicht und meldet eine Rechnung. Darf der Mitarbeiter Belege scannen, wurde bar oder mit EC-Karte bezahlt und gibt es zum gelesenen Namen weder einen Lieferanten noch einen Vorschlag, wird daraus `BELEG` („Kassenbon oder Beleg“). Sonst bliebe der Bon auf „Lieferant fehlt“ stehen. Das gilt auch für Uploads am PC.
   - **Unlesbar:** Die KI meldet Unlesbares als `SONSTIG`. Fehlt dafür das Recht, bleibt die Art offen, statt den Scan abzulehnen.
3. Ohne Antwort der KI (kein Schlüssel, Fehler): die einzige Art, die der Mitarbeiter scannen darf (nicht bei „Belege“). Der Beleg steht dann auf `FAILED`, `kiFehlerText` ist ein fester Satz ohne technische Meldung.
4. Sonst bleibt die Art offen. Es entsteht kein Lieferanten-Dokument, der Beleg wartet im Büro.

## Stand (`ScanStand`)

Der Server berechnet ihn, die erste zutreffende Zeile gilt:

| Stand | Wann |
|---|---|
| `WIRD_GELESEN` | KI liest oder wartet. Nach 15 Minuten gilt das Lesen als abgebrochen (Neustart mittendrin), dann lässt sich der Scan von Hand ausfüllen |
| `NICHT_ERLAUBT` | Art gehört nicht zu den Rechten |
| `GEPRUEFT` | vom Büro geprüft |
| `POSITIONEN_OFFEN` | „Nur Teile“ gewählt, Auswahl noch nicht gespeichert |
| `ART_OFFEN` | Art unbekannt |
| `LIEFERANT_OFFEN` | Lieferantenpapier ohne Lieferant (alles außer `BELEG` und `SONSTIG`) |
| `FERTIG` | alles erkannt |

Bei `LIEFERANT_OFFEN` schlägt `LieferantVorschlaege` höchstens drei aktive Lieferanten mit ähnlichem Namen vor, der beste zuerst. Automatisch zugeordnet wird nur bei eindeutigem Namen, nie aus diesen Vorschlägen.

## Nicht angenommen

Der Beleg wird `VERWORFEN` und bekommt `beleg.scan_ablehnung = OFFEN`. So bleibt er von einem Beleg unterscheidbar, den das Büro verworfen hat. Kein Lieferanten-Dokument, keine Kosten, keine Kontierung. Das Handy zeigt die Art und einen fertigen Satz, aber weder Nummer, Lieferant noch Betrag. Der Mitarbeiter kann:

- die Meldung wegtippen (`POST /api/scans/{id}/gesehen`, `GESEHEN`): Der Scan verschwindet aus seiner Liste, Datei und Protokoll bleiben,
- eine erlaubte Art wählen: Der Beleg wird wieder `NEU` und normal eingeordnet. `lieferantId: null` heißt hier nicht „kein Lieferant“, denn das Handy kennt ihn nicht: Der erkannte Lieferant bleibt, sonst wird der gelesene Name noch einmal gesucht. Ist er nicht eindeutig, folgt `LIEFERANT_OFFEN` mit Vorschlägen. Einen Vorschlag fürs Sachkonto gibt es dann nicht.

**Später freigeschaltet:** Darf der Mitarbeiter die erkannte Art inzwischen scannen, ist `nachtraeglichErlaubt` wahr, und die Meldung lautet „Das ist eine Rechnung. Du darfst sie jetzt scannen.“ Der Stand bleibt `NICHT_ERLAUBT`, bis er annimmt. Lädt er dieselbe Datei noch einmal hoch (auch nach dem Wegtippen), wird der vorhandene Scan angenommen, wenn die mitgeschickte oder erkannte Art jetzt erlaubt ist; mitgeschickte Art und Lieferant gelten, das Protokoll hält es fest. Sonst steht die Ablehnung wieder da.

Holt das Büro den Beleg am PC zurück, fällt das Kennzeichen ebenfalls weg.

## „Nur Teile“ für die Firma

Wird nach dem Scan gewählt, nur mit dem Recht „Scannen“ für Belege und für jede Art außer Lieferschein. Eine schon gespeicherte Aufteilung darf jeder unverändert mitschicken; wird der Scan zum Lieferschein, gilt er wieder ganz für die Firma. Die Positionen liest `ScanPositionenNachlesen` dann im Hintergrund; gibt es sie schon, läuft keine neue KI-Abfrage. Findet die KI keine, steht der Scan trotzdem auf `POSITIONEN_OFFEN`, mit `positionenGelesen = false`. Der Mitarbeiter kann dann „Ganz für die Firma“ wählen oder den Beleg dem Büro überlassen, dort steht er unter „Neu“.

**Welcher Betrag zählt:** Bis eine Auswahl gespeichert ist, der volle. Die Felder `betrag_firma_*` bleiben leer, denn 0,00 hieße „alles privat“ und fehlte in Kasse, DATEV und Bestellungen. 0,00 steht dort nur, wenn jemand bewusst nichts für die Firma angehakt hat. `beleg.positionen_gewaehlt` hält fest, dass die Auswahl gespeichert ist, auch wenn nichts für die Firma dabei war.

## Wie lange lässt sich am Handy ändern?

Solange der Beleg `NEU` (oder nicht angenommen), nicht festgeschrieben und nicht storniert ist und gerade nicht gelesen wird. Sonst 409. Dasselbe gilt für die Auswahl der Positionen.

Hat inzwischen jemand anderes gespeichert, antwortet der Server ebenfalls mit 409, statt dessen Arbeit zu überschreiben: `Scan.version` ist der Versionszähler des Belegs, das Ändern schickt sie mit. Die App lädt den Scan dann neu.

## Lieferschein: Ware kontrollieren

Ist die Wareneingangskontrolle eingeschaltet, nennt `Scan.lieferungId` den Lieferschein, der noch zu kontrollieren ist, auch wenn die E-Mail schneller war und der Scan nur ein Doppel ist (`LieferungZuScan`). Nur dann speichert der Scan auch die Positionen des Lieferscheins. Ein kontrollierter Lieferschein behält seine Art und bleibt in den Bestellungen (409). Alles Weitere: [WARENEINGANG.md](WARENEINGANG.md).

## Was wartet im Büro auf die Prüfung?

Bar Bezahltes wartet auf der Seite „Kasse“, alles andere unter „Belege“, „Noch zu prüfen“, getrennt nach Rechnungen und Bons ([KASSE_BUCHHALTUNG.md](KASSE_BUCHHALTUNG.md), Abschnitt 1).

Ein Lieferschein mit Nummer, der beim Lieferanten schon steht (eigenes Dokument oder Doppel), braucht keine Prüfung. Er fehlt dort und in den Zahlen, steht aber unter Bestellungen. Der Status bleibt `NEU`. Beim Monatsabschluss der Kasse zählt er nicht als ungeprüft, sonst würde er den Abschluss blockieren, ohne auffindbar zu sein. **Bar bezahlte Lieferscheine warten trotzdem in der Kasse**, weil sie ins Kassenbuch gehören. Bedingung: `BelegRepository.IM_EINGANG`, eine Quelle für Listen, Zahlen und Abschluss.
