# Skonto bei Kundenrechnungen (Issue #472)

Vertrag zwischen Backend und Frontend. Prozent sind Zahlen wie `2` oder `2.5` (nicht 0,02), Beträge brutto in Euro, Daten `yyyy-MM-dd`.

## Begriffe und Regeln

- **Skonto** = Prozent und Tage. Gültig: Prozent > 0 und ≤ 20 (höchstens 2 Nachkommastellen), Tage ganz, 1 bis 365. Skonto „aus“ heißt: beide `null`.
- **Dokumente mit Skonto:** Angebot, Nachtragsangebot, Auftragsbestätigung, Rechnung, Teil-, Abschlags- und Schlussrechnung. Nie Gutschrift, Storno und Mahnung.
- **Woher kommt das Skonto eines neuen Dokuments?** Zuerst von der stornierten Rechnung, die es ersetzt, sonst vom Vorgänger (siehe „Übernahme vom Vorgänger“). Nur ohne beide zählen Einstellung und Kunde:
  1. Vorgabe in den Einstellungen mit `modus`:
     - `AUS`: Im Betrieb gibt es kein Skonto. Weder am Kunden noch auf einem Dokument lässt sich eines neu eintragen; gespeicherte Kundenwerte bleiben liegen, zählen aber nicht.
     - `FUER_ALLE`: Die Vorgabe gilt für jeden Kunden. Am Kunden ist nichts änderbar; dort gespeicherte Werte bleiben liegen, zählen aber nicht.
     - `JE_KUNDE`: Der Kunde entscheidet über `skontoRegel`: `STANDARD` (wie in den Einstellungen), `EIGENES` (eigene Prozent/Tage), `KEIN`.
  2. Auslieferungszustand: `AUS`, Vorgabe leer (`null`/`null`), jeder Kunde `STANDARD`. Es ändert sich also nichts, bis ein Admin Skonto einschaltet.
- **Auf dem einzelnen Dokument** lässt es sich immer an- und abschalten und ändern, auch bei `FUER_ALLE`, bei `AUS` nur abschalten. Schlechter als dem Kunden zugesagt geht nur mit Bestätigung (siehe „Zugesagtes Skonto einhalten“). Ist das Dokument gebucht oder angenommen, ist es fest.
- **Umschalten auf `AUS`** lässt Bestehendes stehen: Gebuchte Rechnungen behalten ihr Skonto samt Frist in den offenen Posten und im Bezahlt-Dialog. Ein Entwurf mit Skonto behält es, es lässt sich dort nur noch abschalten. Zugesagtes läuft in die Folgedokumente weiter.
- Spätere Änderungen an Vorgabe oder Kunde wirken nur auf neue Dokumente ohne Vorgänger, nie auf bestehende.
- **Skontofrist** (nur Rechnungen) = Rechnungsdatum + Tage (der letzte Tag zählt mit). Verschiebt sich das Rechnungsdatum beim Versand, verschiebt sich die Frist mit.
- **Skontobetrag** = Zahlbetrag × Prozent / 100, auf Cent kaufmännisch gerundet; Betrag mit Skonto = Zahlbetrag − Skontobetrag. Grundlage ist der Zahlbetrag dieser Rechnung (bei der Schlussrechnung der Rest), in den offenen Posten der offene Betrag nach Gutschriften.
- **Abzug** beim Bezahlen = offener Betrag − gezahlter Betrag, nie unter 0.
  - `SKONTO`: Rechnung hat Skonto, `bezahltAm` ≤ Skontofrist und der Abzug ist höchstens der Skontobetrag (+ 0,01 €).
  - `NACHLASS`: jeder andere Abzug, auch Skonto nach Fristablauf (Kulanz). Geht nur, wenn der Nutzer den Rest ausdrücklich erlässt (`restErlassen`). Teilzahlungen gibt es noch nicht (#588).
- **Umsatzsteuer:** Der Abzug wird mit Netto/Brutto der Rechnung in `abzugNetto` und `abzugSteuer` geteilt (Summe ergibt genau den Abzug) und zählt im Monat von `bezahltAm` (§ 17 UStG).
- Die Rechnung selbst ändert sich durch die Zahlung nie.

## Einstellungen

`GET /api/firma/skonto` (jeder Angemeldete) und `PUT /api/firma/skonto` (nur Admin am PC, sonst 403):

```json
{ "modus": "JE_KUNDE", "prozent": 2, "tage": 10 }
```

`modus` = `AUS`, `FUER_ALLE` oder `JE_KUNDE`. `prozent` und `tage` beide gesetzt oder beide `null`; bei `FUER_ALLE` sind sie Pflicht. Bei `AUS` bleiben gesendete Werte für ein späteres Einschalten gespeichert. Antwort von PUT = gespeicherter Stand. 400 mit `{message}` bei ungültigen Werten.

## Kunde

Neue Felder in `KundeCreateRequestDto` (Anlegen und Ändern), `KundeListItemDto`, `KundeDetailDto`:
`skontoRegel` (`STANDARD` | `EIGENES` | `KEIN`), `skontoProzent`, `skontoTage`.

- Fehlt `skontoRegel` in der Anfrage, bleibt der bisherige Stand (neu: `STANDARD`).
- `EIGENES` verlangt Prozent und Tage, bei den anderen Regeln werden beide geleert.
- Bei Modus `FUER_ALLE`: Weichen die gesendeten Werte vom gespeicherten Stand ab → 403 „Das Skonto ist in den Einstellungen für alle Kunden festgelegt. Ändern kann es dort nur ein Admin.“ Gleiche Werte sind kein Fehler.
- Bei Modus `AUS` ebenso → 403 „Skonto ist in den Einstellungen ausgeschaltet. Einschalten kann es nur ein Admin.“

`GET /api/kunden/{id}/skonto` liefert, was für ein neues Dokument ohne Vorgänger gilt: `{ "prozent": 2, "tage": 10, "herkunft": "EINSTELLUNGEN" }`; `herkunft` = `EINSTELLUNGEN` oder `KUNDE`; bei `AUS` immer leer mit `EINSTELLUNGEN`; ohne Skonto sind `prozent` und `tage` `null`. 404 bei unbekanntem Kunden.

## Dokument (Ausgangsdokument)

Erstellen-, Update-DTO: `skontoAktiv` (Boolean), `skontoProzent`, `skontoTage`, `skontoAbweichungBestaetigt` (Boolean). Antwort-DTO und Stand-DTO: `skontoProzent`, `skontoTage`; Antwort-DTO zusätzlich `skontoZusage`.

- `skontoAktiv` fehlt beim Erstellen → Übernahme oder Vorgabe nach den Regeln oben, nie ein 409. Fehlt beim Ändern → Stand bleibt.
- `true` verlangt gültige Werte, sonst 400. `false` leert beide.
- Modus `AUS`: `skontoAktiv: true` → 403 mit derselben Meldung wie beim Kunden, außer das Dokument hat genau diese Werte schon oder es sind genau die zugesagten (Zurückstellen nach versehentlichem Abschalten).
- Früheren Stand wiederherstellen: Das Skonto des Stands kommt mit zurück. Bei `AUS` fällt es weg (kein Fehler), außer der Entwurf hat genau dieses Skonto schon. Wäre das Ergebnis schlechter als zugesagt, behält der Entwurf sein Skonto.
- Bei anderen Dokumentarten bleibt Skonto immer leer.

PDF und E-Rechnung (`kopfdaten` der Anfrage an den Dokument-Generator): zusätzlich `skontoProzent`, `skontoTage` (`null` = kein Skonto) und `skontoImText`. Gedruckt wird unter dem Summenblock der Satz wie bei `{{SKONTO}}` (siehe „Platzhalter“). Die E-Rechnung nennt das Skonto auch bei `skontoImText`.

## Offene Posten (Kundenrechnungen)

Zusätzlich in `ProjektDokumentResponseDto` (`GET /api/projekte/offene-posten` und `/bezahlt`), alle `null`, wenn nicht zutreffend:

| Feld | Bedeutung |
| --- | --- |
| `skontoProzent`, `skontoTage`, `skontoFrist` | Skonto der Rechnung, letzter Tag |
| `skontoAbgelaufen` | `true`, wenn die Frist heute vorbei ist; ohne Skonto `false` |
| `betragMitSkonto` | offener Betrag minus Skonto, unabhängig von der Frist |
| `bezahltAm` | Tag des Geldeingangs; `null` bei bezahlt = „Datum unbekannt“ (Altbestand) |
| `gezahltBrutto` | eingegangener Betrag |
| `abzugBrutto`, `abzugNetto`, `abzugSteuer`, `abzugArt` | Abzug, `abzugArt` = `SKONTO` / `NACHLASS` |

`PUT /api/projekte/dokumente/{id}/bezahlt` (ersetzt das frühere `PATCH …?bezahlt=`; Recht „Finanzen“ wie bisher):

```json
{ "bezahlt": true, "bezahltAm": "2027-01-11", "gezahltBrutto": 1166.20, "restErlassen": false }
```

- `bezahlt: true` verlangt `bezahltAm` (nicht in der Zukunft, nicht vor dem Rechnungsdatum; ein schon gespeichertes früheres Datum einer Barzahlung darf unverändert bleiben) und `gezahltBrutto` (> 0, höchstens 2 Nachkommastellen). Auf einer schon bezahlten Rechnung ändert der Aufruf die Zahlung.
- Ergibt sich `NACHLASS` ohne `restErlassen: true` → 400 „Es fehlen noch 23,80 €. Lass die Rechnung offen oder bestätige, dass du den Rest nicht mehr verlangst.“
- Mehr als der offene Betrag ist erlaubt (z. B. Mahngebühr), dann kein Abzug.
- Mahnungen werden immer abgelehnt, auch mit `bezahlt: false`: 400 „Eine Mahnung lässt sich nicht als bezahlt markieren. Markier die Rechnung als bezahlt.“
- `bezahlt: false` leert alle Zahlungsfelder. Auf einer offenen Rechnung ändert es nichts (200). Stornierte Rechnungen bleiben erledigt (400 „Diese Rechnung wurde storniert und bleibt deshalb erledigt.“), ganz gutgeschriebene ohne Zahlung ebenso (400 „Diese Rechnung ist ganz gutgeschrieben und bleibt deshalb erledigt.“).
- Antwort: 200 mit dem aktualisierten `ProjektDokumentResponseDto`. 400/404 mit `{message}`.
- Jede Zahlung, Änderung und Rücknahme wird mit Bearbeiter protokolliert: bei im Programm geschriebenen Rechnungen im Protokoll des Dokuments (`ZAHLUNG_ERFASST`, `ZAHLUNG_GEAENDERT`, `ZAHLUNG_ZURUECK`), sonst in `kundenzahlung_protokoll`. Dieselbe Zahlung noch einmal gespeichert ergibt keinen zweiten Eintrag.
- Gutschrift nach der Zahlung (oder deren Storno): Die Rechnung bleibt bezahlt, der Abzug wird mit dem neuen offenen Betrag neu gerechnet und protokolliert; wächst der Nachlass, sagt das `hinweis` (siehe „Alte Dokumente und Gutschriften“). Storno der Rechnung nach der Zahlung: Die Zahlung bleibt stehen, zählt aber in keiner Auswertung mehr.
- Erledigt durch Storno oder volle Gutschrift ist keine Zahlung: kein `bezahltAm`, kein Abzug.
- Barzahlung über die Kasse setzt `bezahltAm` (Belegdatum) und `gezahltBrutto` (Kassenbetrag) mit denselben Regeln (siehe „Barzahlung in der Kasse“). Das Belegdatum darf vor dem Rechnungsdatum liegen. Das Storno der Barzahlung öffnet die Rechnung wieder. Abgeglichen wird über den Kassenbeleg, den sich die Zahlung merkt (`kassenbelegId`, nur intern): In den Offenen Posten nur das Datum zu ändern behält ihn; ein anderer Betrag oder zurücknehmen und neu erfassen löst ihn. Barzahlungen von vor V495 kennen keinen Beleg und gehen beim Storno immer zurück.
- Solange der Kassenbeleg nicht festgeschrieben ist, folgt ihm die Zahlung: Ein neuer Tag oder Betrag zieht Zahlung, Abzug und Protokoll mit, bei nur neuem Betrag bleibt ein in den Offenen Posten geändertes Zahldatum. Ohne Datum oder Betrag über 0 € und bei einem neuen oder größeren Rest ohne Skonto lehnt der Server mit 400 ab. Verwerfen öffnet die Rechnung wieder, ein zurückgeholter Beleg bezahlt sie wieder, wenn sie noch offen ist. Steht dort eine andere Zahlung, bleibt sie unverändert.
- `POST /api/buchhaltung/kassenbuch/belege/{id}/storno` liefert neben der Gegenbuchung `hinweis` (String oder `null`): „Die Rechnung RE-… bleibt bezahlt, weil dort eine andere Zahlung steht. Prüf sie in den Offenen Posten.“ Derselbe Satz steht im Verlauf des Belegs, auch beim Verwerfen; dessen Antwort enthält ihn nicht. Alle anderen Antworten lassen `hinweis` leer.

## Auswertungen

- `MonatsumsatzDto`: `kundenabzuege` und `kundenabzuegeVorjahr` (Zahl, netto, Skonto und Nachlässe nach Monat von `bezahltAm`; Kleinunternehmer brutto = netto). Nicht im Umsatz verrechnet: „Bleibt übrig“ zieht sie ab. Stornierte Rechnungen zählen nicht.
- `ProjektNachkalkulationDto`: `kundenabzuege` (Zahl, netto). `ergebnis` ist schon um sie gemindert.
- Ein Projekt gilt auch mit Abzug als voll bezahlt.
- Mahnungen nennen immer den vollen offenen Betrag.

## Übernahme vom Vorgänger

- Ein neues Folgedokument übernimmt das Skonto seines Vorgängers (Angebot → Auftragsbestätigung → Rechnung, Teil-, Abschlags-, Schlussrechnung), auch wenn es dort bewusst abgeschaltet ist. Was dem Kunden zugesagt ist, hat Vorrang vor Einstellungen und Kunde. Die Vorgabe zählt nur ohne Vorgänger; ein Vorgänger von vor dieser Funktion hat keines. Ist der Vorgänger storniert und weiter vorne mehr zugesagt, gilt die Zusage.
- Ebenso übernimmt der Ersatz nach einem Storno genau das Skonto der stornierten Rechnung, auch „keines“.
- Das gilt auch bei Modus `AUS`.
- Digitale Annahme: Der Link friert das Skonto des Angebots ein, die Auftragsbestätigung bekommt genau dieses, auch „keines“. Links von vor dieser Funktion nennen keines, also bekommt auch die Auftragsbestätigung keines. `GET /api/internal/freigabe/{uuid}` liefert den Satz in `skontoHinweis` (sonst `null`).
- Angebote haben keine Frist mit Datum: Die Tage zählen ab dem Rechnungsdatum.

## Platzhalter in Textbausteinen

Gruppe „Zahlung“ im Platzhalter-Katalog. Werte ohne Skonto: immer leer.

| Platzhalter | Rechnungen | Angebot, Nachtragsangebot, Auftragsbestätigung |
| --- | --- | --- |
| `{{SKONTO}}` | „Bei Zahlung bis 12.01.2027 2 % Skonto (23,80 €): 1.166,20 €“ | „2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum“ |
| `{{SKONTO_PROZENT}}` | `2` (deutsches Komma, z. B. `2,5`) | gleich |
| `{{SKONTO_TAGE}}` | `10` | gleich |
| `{{SKONTO_DATUM}}` | `12.01.2027` | leer |
| `{{SKONTO_BETRAG}}` | `23,80 €` | leer |
| `{{SKONTO_ZAHLBETRAG}}` | `1.166,20 €` | leer |

- `{{SKONTO}}` ist der empfohlene Platzhalter: Ohne Skonto verschwindet der ganze Satz. Steht er allein in einem Absatz, bleibt auch keine Leerzeile.
- **Kein doppelter Satz:** Der automatische Skontosatz unter der Summe wird auf allen Dokumentarten mit Skonto gedruckt, aber weggelassen, sobald ein Skonto-Platzhalter im Dokumenttext oder in der Briefvorlage steht. Weil der Editor Platzhalter vor dem Senden auflöst, schickt er in `kopfdaten` das Feld `skontoImText` (Boolean, fehlt = `false`) mit; Platzhalter, die erst der Server auflöst, erkennt er selbst; in der Briefvorlage zählt nur Seite 1, weil Folgeseiten fehlen können.
- Groß/klein und Leerzeichen in den Klammern sind egal (`{{ skonto }}`), überall gleich (`util/Platzhalter`).
- Gespeichert wird immer der Platzhalter, nie der eingesetzte Wert.
- Beträge zählen vom Zahlbetrag, der auf der Rechnung steht, bei der Schlussrechnung also vom Rest.
- Gleiche Werte überall: Editor-Vorschau, PDF, E-Mail-Text (`POST /api/email/template`, aus dem gespeicherten Dokument zu `dokumentId` und `dokumentnummer`), automatisch verschickte Auftragsbestätigung und digitale Freigabe. In Mahnungen sind alle sechs leer.

## Der automatische Satz ist der Normalfall

- Niemand muss einen Textbaustein pflegen. Ein neues Angebot bekommt das Skonto beim Erstellen automatisch aus Einstellung oder Kunde, und der Satz steht ohne Zutun unter der Summe, im Editor sichtbar und im PDF gleich.
- Ausschalten am Dokument, am Kunden oder in den Einstellungen wirkt ohne Textänderung auf jedes neu erstellte Dokument ohne Vorgänger. Mitgelieferte Textbausteine und Vorlagen enthalten deshalb keinen Skonto-Platzhalter und keinen festen Skontosatz.
- Platzhalter sind freiwillig, für Betriebe mit eigener Formulierung oder anderer Stelle.
- Steht im Text von Hand geschriebenes „Skonto“ ohne Platzhalter, weist der Editor darauf hin (blockiert nicht), weil dieser Text beim Ausschalten stehen bliebe.

## Zugesagtes Skonto einhalten

- Dokument-DTO, nur Antwort: `skontoZusage` = `{dokumentNummer, dokumentArt, prozent, tage}` oder `null`. Quelle ist das nächste nicht stornierte Dokument der Vorgängerkette (ohne Gutschrift und Storno), egal ob es gedruckt, übergeben oder verschickt ist (auch ein Entwurf); hat es kein Skonto, ist der Wert `null`. Hat der Kunde dieses Dokument online angenommen, zählt das Skonto, das er dabei gesehen hat, nicht das später geänderte. Das Feld steht nur bei `GET /api/ausgangs-dokumente/{id}` und in Antworten auf Anlegen und Ändern, in Listen ist es `null`.
- Schlechter als zugesagt heißt: Skonto aus, weniger Prozent oder weniger Tage. Besser geht ohne Rückfrage.
- Schlechter stellen verlangt eine Bestätigung. Der Editor fragt nach. Der Server lehnt beim Speichern ohne `skontoAbweichungBestaetigt: true` mit 409 ab: „Im Angebot AN-2027-001 sind dem Kunden 2 % Skonto bei Zahlung in 10 Tagen zugesagt.“ Die Bestätigung bleibt am Dokument gespeichert und gilt für die bestätigten Werte; eine weitere Verschlechterung fragt neu. Folgedokumente übernehmen sie mit dem Skonto. Hält das Dokument die Zusage wieder ein, erlischt die Bestätigung, auch beim Zurückholen eines alten Stands; die nächste Verschlechterung fragt wieder. Im Protokoll des Dokuments (Aktion `GEAENDERT`) steht jede Änderung auf weniger als zugesagt und der Weg zurück („Skonto wieder wie zugesagt: …“), mit altem und neuem Wert und der Nummer des Dokuments mit der Zusage. Unverändertes Speichern protokolliert nichts. Automatisch erstellte Dokumente übernehmen die Zusage und scheitern nie daran. 409 hat bei `PUT` auch andere Gründe (fehlende Bearbeitungssperre als reiner Text, `wiederherstellungsZaehler`); der Editor erkennt diesen Fall daran, dass seine Eingabe schlechter ist als `skontoZusage`.
- Solange das Dokument schlechter ist als zugesagt, zeigt der Editor das dauerhaft an, auch nach der Bestätigung.

## Barzahlung in der Kasse

- `GET /api/buchhaltung/kassenbuch/offene-ausgangsrechnungen` liefert je Rechnung zusätzlich `offenerBetrag` (nach Gutschriften), `skontoProzent`, `skontoTage`, `skontoFrist` und `skontoBetrag`, gleich benannt und gerechnet wie in den Offenen Posten. `skontoBetrag` ist der Abzug in Euro, unabhängig von der Frist. Ohne Skonto sind die Skontofelder `null`.
- Beim Buchen (`POST /api/buchhaltung/kassenbuch/buchungen`) gilt der eingetragene `betragBrutto`. Neues Feld `restErlassen` (Boolean, fehlt = `false`). Es gelten dieselben Regeln wie bei `PUT .../bezahlt`: Skonto nur in der Frist, jeder andere Rest nur mit `restErlassen: true`, sonst 400 mit Betrag. Nichts wird dann gebucht.
- Ein Betrag über dem offenen Betrag wird wie in den Offenen Posten behandelt.
- Ein Datum in der Zukunft (Zeitzone des Betriebs) lehnt der Server beim Buchen und Ändern mit 400 ab: „Das Datum liegt in der Zukunft. Nimm den Tag, an dem das Geld geflossen ist.“
- Ändert sich an einem offenen Beleg nur Betrag oder Satz, rechnet der Server das Netto neu. Die Quittung vom Programm entsteht dabei mit den neuen Angaben neu (`docs/KASSE_BUCHHALTUNG.md`, Abschnitt 5).
- Einen offenen Kassenbeleg so zu ändern oder zurückzuholen, dass ein neuer oder größerer Rest ohne Skonto entsteht, lehnt der Server mit 400 ab: „An der Rechnung RE-… würden dann 30,00 € fehlen. Verwirf die Buchung und trag sie unter „Geld eingenommen“ neu ein.“ Ein schon bestätigter Nachlass bleibt bestätigt, solange er nicht wächst. Verwerfen nimmt die Zahlung samt Bestätigung zurück: Ein zurückgeholter Beleg mit Rest ohne Skonto wird deshalb immer abgelehnt, mit „An der Rechnung RE-… würden dann 30,00 € fehlen. Lass die Buchung verworfen und trag sie unter „Geld eingenommen“ neu ein.“

## Alte Dokumente und Gutschriften

- Ein Folgedokument übernimmt immer genau das Skonto seines Vorgängers, auch „keines“ und auch bei Vorgängern von vor V495. Die Vorgabe aus Einstellung oder Kunde zählt nur für Dokumente ganz ohne Vorgänger. Der Kunde bekommt so nie ein Skonto, das nicht in seinem Angebot stand, außer jemand schaltet es bewusst ein.
- Entsteht oder wächst an einer bezahlten Rechnung durch eine Gutschrift oder deren Storno ein Nachlass, steht das in der Antwort von `POST /api/ausgangs-dokumente/{id}/buchen`, `/email-versendet` und `/storno` im Feld `hinweis` (String oder `null`): „Die Rechnung RE-… ist mit 50,00 € Nachlass bezahlt. Prüf sie in den Offenen Posten.“
