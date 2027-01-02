# Admin- und Wartungs-Endpunkte ohne Knopf im Frontend

Diese Endpunkte gibt es nur im Backend. Es gibt im PC-Frontend und in der
Zeiterfassungs-App keinen Knopf dafür, man ruft sie direkt im Browser auf.
Stand: 12.10.2026, abgeglichen mit Controllern und `SecurityConfig`.
Alle übrigen Endpunkte stehen in der [API-Referenz](API_REFERENZ.md).

## So geht's

1. Im Chrome normal im ERP anmelden (als Admin, wo „nur Admin“ steht).
2. **GET-Endpunkte:** Adresse in die Adresszeile kopieren und Enter drücken.
   `localhost:8080` durch die eigene Serveradresse ersetzen.
3. **POST-/DELETE-Endpunkte:** Diese gehen nicht über die Adresszeile. Im
   ERP-Tab mit `F12` (Mac: `Cmd`+`Alt`+`J`) die Konsole öffnen, die Zeile
   einfügen und Enter drücken. Die Zeile schickt den CSRF-Schutz-Token
   (`XSRF-TOKEN`-Cookie) automatisch mit. Chrome fragt beim ersten Einfügen
   eventuell nach `allow pasting`. Das einmal eintippen, dann geht's.

Platzhalter in `{...}` (z. B. `{lieferantId}`) durch die echte ID ersetzen.

> **Vorsicht:** Fast alle POST-Aufrufe schreiben über den ganzen Bestand
> oder kosten KI-Aufrufe. Vorher ein Backup ziehen und möglichst
> außerhalb der Arbeitszeit starten.

---

## 1. Nur lesen (GET, Adresszeile)

| Was | Adresse | Wer |
| --- | --- | --- |
| Status Microsoft/Amazon/Apple-Rechnungsabruf | `http://localhost:8080/api/admin/vendor-invoices/status` | nur Admin |
| Doppelte Lieferanten-Dokumente anzeigen (zeigt je Gruppe, was das Löschen tun würde und welche Gruppen von Hand zu prüfen sind; ändert nichts) | `http://localhost:8080/api/lieferant-dokumente/duplicates` | nur Admin |
| Spam-Auswertung der letzten 30 Tage (Zahlen: von Hand korrigiert, automatisch aussortiert, KI-Prüfungen, offene „Vielleicht Spam“; `?tage=1…365`) | `http://localhost:8080/api/emails/spam-auswertung` | nur Admin |
| Ist die KI-Mailzuordnung (Gemini) an? | `http://localhost:8080/api/email-ki/status` | angemeldet |
| Kassenbuch-Protokoll auf Veränderungen prüfen | `http://localhost:8080/api/buchhaltung/kassenbuch/pruefung` | Abteilungsrecht „Belege sehen“ |
| GoBD-Verfahrensdokumentation herunterladen (.txt), mit den eingestellten Nummernregeln | `http://localhost:8080/api/buchhaltung/kassenbuch/verfahrensdokumentation` | Abteilungsrecht „Belege sehen“ |

---

## 2. Wartungsläufe unter `/api/admin` (nur Admin, Konsole)

### Projekte: fehlende Auftragspreise nachtragen
Trägt bei Projekten ohne Auftragspreis den Preis nach (Regeln in
`ANGEBOTSWESEN.md` 5.3: nach der Endabrechnung die Rechnungssumme, sonst der
höhere Betrag aus Angebot/AB/Nachtrag und Rechnungen). Projekte mit Preis bleiben
unverändert. Angebote und ABs ohne gespeicherten Betrag ergänzt der Hintergrundlauf
`FehlendeDokumentbetraegeNachtrag` nach jedem Start von selbst.
```js
await fetch('/api/admin/projekte/preise-nachtragen',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Rechnungen mit Rabatt: Beträge neu rechnen
Rechnet Netto/Brutto bei Bestandsdokumenten mit Rabatt aus den Positionen
neu, auch bei gebuchten Rechnungen (landet im Audit-Trail). Wiederholbar.
**Nur nach Feierabend:** Blockiert während des Laufs Buchen, Versenden,
Stornieren und die Online-Annahme durch Kunden.
```js
await fetch('/api/admin/projekte/rabatt-betraege-korrigieren',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Werkstoffzeugnisse von der KI nachlesen lassen
Liest alle Werkstoffzeugnisse ohne Nummer oder ohne Positionen per KI und
hängt sie in ihre Belegkette. Kostet KI-Aufrufe, antwortet erst am Ende.
Läuft schon einer, kommt `409`.
```js
await fetch('/api/admin/lieferant-dokumente/werkstoffzeugnisse/nachlesen',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Händler-Rechnungen abrufen (Microsoft/Amazon)
Alle zusammen:
```js
await fetch('/api/admin/vendor-invoices/fetch',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```
Nur Microsoft:
```js
await fetch('/api/admin/vendor-invoices/fetch/microsoft',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```
Nur Amazon:
```js
await fetch('/api/admin/vendor-invoices/fetch/amazon',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

---

## 3. E-Mails

### Verläufe bereinigen (nur Admin)
Löst falsche Verknüpfungen, die nur über den Betreff entstanden sind, und
verknüpft neu. **Standard ist ein Probelauf**, der nichts speichert:
```js
await fetch('/api/emails/admin/rebuild-threads',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```
Wirklich speichern:
```js
await fetch('/api/emails/admin/rebuild-threads?probelauf=false',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Anhang-Dateinamen reparieren (nur Admin)
Dekodiert Dateinamen, die noch als `=?iso-8859-1?Q?...?=` gespeichert sind.
Wiederholbar.
```js
await fetch('/api/emails/admin/backfill-attachment-filenames',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Lieferanten-Dokumente: E-Rechnungen nachziehen (nur Admin)
Belege, die noch die XML statt eines PDFs anzeigen, bekommen die PDF aus derselben Mail –
oder, wenn es keine gibt, eine Lesefassung (aus der XML erzeugtes PDF). Bei alten
PDF+XML-Paaren wird die XML als Original vermerkt, damit sie sich herunterladen lässt.
Danach berichtigt der Lauf alte Dokumentnummern: Steht statt der Rechnungsnummer die
Profilkennung der E-Rechnung da (`urn:…`), kommt die Nummer aus der Original-XML hinein, auch
bei bezahlten und genehmigten Rechnungen. Das ist die einzige Änderung an den Geschäftsdaten;
Beträge, Freigabe und Zahlstatus bleiben. Fehlt die XML-Datei oder ist sie unlesbar, bleibt der
Beleg unverändert.
Läuft in Blöcken von 50, ohne KI, und ist beliebig oft wiederholbar. Die Antwort nennt, wie viele
Belege jetzt ein PDF zeigen; die Zahl der berichtigten Nummern und die ID
jedes berichtigten Dokuments stehen im Log. Durch die richtigen
Nummern können Doppel sichtbar werden: danach die Doppel-Liste aus Abschnitt 1 ansehen.
```js
await fetch('/api/emails/admin/backfill-xml-to-pdf',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Antworten mit ihrer Ursprungsmail verknüpfen (nur Admin)
Verknüpft bestehende Mails nachträglich mit der Mail, auf die sie antworten,
und übernimmt deren Zuordnung (Projekt/Anfrage/Lieferant).
```js
await fetch('/api/emails/backfill-parents',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Postfach sofort abrufen (nur Admin)
Startet den Mail-Import jetzt statt beim nächsten Zeitplan. Läuft schon ein Abruf oder ist die
E-Mail-Funktion ausgeschaltet, kommt sofort `0 Emails processed`. Im E-Mail-Center gibt es dafür den
Knopf „Synchronisieren“ (für alle Benutzer).
```js
await fetch('/api/emails/import',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.text())
```

### Nicht zugeordnete Mails neu zuordnen (nur Admin)
Versucht alle Posteingangs-Mails ohne Zuordnung automatisch zuzuordnen.
Spam bleibt außen vor; Spam/Newsletter werden nicht neu geprüft (das macht
nur der Einordnungs-Kern beim Import und in seinem Nachlauf).
```js
await fetch('/api/emails/scan-assignments',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Anfrage-Erkennung für noch nicht geprüfte Mails (nur Admin)
```js
await fetch('/api/emails/scan-inquiries',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Steuerberater-Mails (Lohnabrechnungen, BWA) nachträglich verarbeiten (nur Admin)
BWAs (Dateiname mit „bwa“, „summen“, „salden“, „vorjahresvergleich“ …) werden dabei auf dem
eigenen Server gelesen; an eine KI gehen sie nur, wenn unter Einstellungen → KI-Funktionen
„Steuerberater-Auswertungen (BWA) auslesen“ eingeschaltet ist. Andere PDFs vom Steuerberater
(z. B. Lohnabrechnungen) ordnet weiterhin die KI ein. Bei Lohnabrechnungen liest sie je Abschnitt
einen Namen; zugeordnet wird er wie bei „Sammel-PDF zuordnen“ über `LohnNamensAbgleich` (ganze Wörter,
Umlaut-Schreibweisen egal, mehrdeutig = keine Zuordnung). Nicht zugeordnete Abschnitte bleiben liegen
und lassen sich über „Sammel-PDF zuordnen“ von Hand ablegen.
```js
await fetch('/api/emails/scan-steuerberater',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Eine Mail per KI einordnen (angemeldet)
Geht nur für Mails, die man selbst sehen darf, sonst kommt `404`.
Nur ansehen, was die KI vorschlägt:
```js
await fetch('/api/email-ki/classify/{emailId}',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```
Einordnen und direkt zuordnen (ab 60 % Sicherheit):
```js
await fetch('/api/email-ki/classify-and-assign/{emailId}',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

---

## 4. Lieferanten-Dokumente

### Doppelte Dokumente löschen (nur Admin, endgültig)
Ein Doppel ist ein Dokument mit gleichem Lieferanten, gleicher Dokumentart und gleicher Nummer.
Lieferschein und Rechnung mit derselben Nummer sind keine Doppel, ebenso wenig Dokumente ohne
Nummer oder mit der Profilkennung `urn:…` statt einer Nummer. Auch geänderte Fassungen eines Angebots
oder einer Auftragsbestätigung (gleiche Nummer, anderer Inhalt) sind keine Doppel und bleiben stehen.

**Welches Dokument bleibt?** Es gelten dieselben Regeln wie beim automatischen Aufräumen (unten):
- Genau eins ist von Hand gepflegt: Dieses bleibt, auch wenn es das jüngere ist. Von Hand gepflegt
  heißt: Angaben von Hand gespeichert, bezahlt, freigegeben, Lagerbestellung, einem Projekt oder einer Kostenstelle zugeordnet,
  aus einem gescannten Beleg oder mit Reklamation. Das zählt auch, wenn das Programm es selbst
  gesetzt hat (z. B. Standard-Kostenstelle des Lieferanten, Zahlung im Voraus).
- Keins ist gepflegt: Ein sichtbares bleibt vor einem ausgeblendeten, eine bestimmte Dokumentart vor
  „Sonstiges“, eins mit Mail-Anhang vor einem ohne. Ist alles gleich, bleibt das älteste.
- Mehrere sind gepflegt: Die ganze Gruppe bleibt stehen, wie sie ist. Sie steht in der Antwort mit
  `vonHandPruefen: true`, den IDs (`dokumentIds`) und dem Grund. Bitte selbst klären. Dasselbe gilt,
  wenn mehrere Lieferscheine der Gruppe am Handy kontrolliert wurden.

Ein freigegebenes Dokument ist damit immer gepflegt und bleibt. Als zweites Netz prüft das Löschen
zusätzlich das Recht „Rechnungen genehmigen“; im Normalfall greift das nie.

**Was geht über?** Das bleibende Dokument übernimmt die Verknüpfungen der gelöschten zu anderen
Dokumenten, von Hand gelöste Verknüpfungen bleiben gelöst. Auch die Mail-Anhänge hängen danach am
bleibenden Dokument und werden nicht neu ausgelesen, ebenso eine Wareneingangskontrolle vom Handy. Fehlt ihm die Original-XML der E-Rechnung,
übernimmt es die des Doppels. Zeigt es nur eine Lesefassung oder die rohe XML und ein Doppel das PDF
des Lieferanten, zeigt es danach das PDF, außer die Datei fehlt auf der Platte. Hat es schon ein
eigenes PDF, bleibt dieses die Anzeige. Von den Dateien wird nur eine nicht mehr gebrauchte
Lesefassung gelöscht, nie eine Original-XML oder ein PDF des Lieferanten.

**Alles oder nichts:** Lässt sich ein Doppel nicht löschen, zum Beispiel weil noch andere Daten daran
hängen, kommt `409` mit der ID dieses Dokuments, und es wurde nichts gelöscht. Eine Reklamation führt
nicht dazu: Das reklamierte Dokument gilt als von Hand gepflegt und bleibt.

**Arbeitet gerade jemand an einem der Dokumente?** Speichert die Buchhaltung ein Doppel im selben
Moment als bezahlt oder freigegeben, wartet das Löschen darauf und entscheidet nach dem neuen Stand.
Dauert das länger als 5 Sekunden, kommt `409` „… wird gerade bearbeitet …“, und es wurde nichts
gelöscht. Dann einfach noch einmal starten.

Im Log steht je bereinigter Gruppe, welche ID blieb und welche gelöscht wurden
(`Duplikat-Bereinigung: Beleg … bleibt, gelöscht: […]`).

**Bei Altbestand vorher „E-Rechnungen nachziehen“ (Abschnitt 3) laufen lassen**, damit die XML
an jedem Beleg vermerkt ist und alte `urn:`-Nummern berichtigt sind.

**Nicht übernommen werden** und mit dem Doppel weg sind:
- von Hand korrigierte Rechnungsdaten eines Doppels aus der Zeit vor Migration V496, das sonst nicht
  gepflegt ist (z. B. Betrag, Zahlungsziel, Bestellnummer)
- seine ausgelesenen Artikelpositionen samt Werkstoff und Charge. Fehlen sie dem bleibenden Dokument,
  dort neu auslesen.

**Vorher mit der GET-Adresse aus Abschnitt 1 prüfen, was weg kommt.** Die Vorschau zeigt genau das,
was das Löschen tut, solange sich dazwischen nichts ändert.
```js
await fetch('/api/lieferant-dokumente/duplicates',{method:'DELETE',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Belegketten ergänzen (nur Admin)
Ergänzt fehlende Verknüpfungen zwischen den Dokumenten eines Lieferanten.
Vorhandene Verknüpfungen bleiben. Danach sucht das Programm im Hintergrund noch
in den PDFs der E-Rechnungen nach Auftrags- und Lieferscheinnummern; diese Treffer
kommen etwas später dazu und stehen nicht in der gemeldeten Zahl.

Alle Lieferanten:
```js
await fetch('/api/lieferant-dokumente/relink-all',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```
Ein Lieferant:
```js
await fetch('/api/lieferant-dokumente/lieferant/{lieferantId}/relink',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Dokumente neu von der KI lesen lassen
Alle Dokumente eines Lieferanten (nur Admin, überschreibt die gelesenen
Daten, kostet KI-Aufrufe). Dokumente, deren Angaben jemand von Hand gespeichert hat,
behalten alle Angaben; gelesen werden dort nur die Positionen. Das gilt auch beim
einzelnen Dokument:
```js
await fetch('/api/lieferant-dokumente/lieferant/{lieferantId}/reanalyze',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```
Ein einzelnes Dokument (angemeldet; nur Dokumenttypen, die die eigene Abteilung
sehen darf, sonst `404`):
```js
await fetch('/api/lieferant-dokumente/{dokumentId}/reanalyze',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Mail-Anhänge zu Lieferanten-Dokumenten machen (nur Admin)
Legt aus PDF-/XML-Anhängen von Lieferanten-Mails Dokumente an und lässt sie
von der KI lesen.

Alle Lieferanten-Mails:
```js
await fetch('/api/lieferant-dokumente/process-assigned-emails',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```
Alle Mails eines Lieferanten:
```js
await fetch('/api/lieferant-dokumente/lieferant/{lieferantId}/process-emails',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```
Eine Mail:
```js
await fetch('/api/lieferant-dokumente/process-email/{emailId}',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Alle Anhänge eines Lieferanten neu verarbeiten (nur Admin)
Setzt die „schon verarbeitet“-Markierung der PDF-Anhänge zurück. Anhänge, zu denen
es schon ein Dokument gibt, werden nur wieder damit verknüpft – es entsteht kein
zweites Dokument und kein KI-Aufruf. Nur Anhänge ohne Dokument werden neu gelesen
(kostet KI-Aufrufe). Bestehende Dokumente neu lesen lassen: siehe „reanalyze“ oben.
```js
await fetch('/api/admin/lieferanten/{lieferantId}/reprocess-attachments',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Doppelte Lieferanten-Dokumente (läuft automatisch, kein Endpoint)
Beim Start löscht `LieferantDokumentDuplikatBackfillRunner` Dokumente, die beim selben
Lieferanten dieselbe gespeicherte Datei zeigen oder deren Mail-Anhang Byte für Byte
gleich ist (z. B. die Widerrufsbelehrung in jeder Mail); je Gruppe bleibt eins. Welches bleibt und
was es übernimmt, steht oben unter „Doppelte Dokumente löschen“.
Neue Mails schicken einen schon bekannten Anhang gar nicht erst an die KI.
Gruppen, in denen mehrere Exemplare von Hand gepflegt sind, bleiben stehen und erscheinen im
Log unter `[Duplikate] Gruppe … übersprungen` – dann bei jedem Start erneut, bis sie von
Hand bereinigt sind. Erledigt ist der Lauf, wenn in den System-Einstellungen
`lieferant.duplikate.version` = `2` steht.

---

## 5. Sonstiges

### Mahnlauf sofort starten (nur Admin)
Verschickt **echte** Zahlungserinnerungen/Mahnungen an Kunden, wie der
tägliche Lauf. Bei Kunden ohne E-Mail-Adresse liegt die Mahnung danach zum
Drucken in den Offenen Posten (`zumDrucken`). Läuft schon einer, kommt `409`.
Ob überhaupt gemahnt wird und mit welchen Fristen, steht unter Einstellungen →
Nummern & Belege (`GET`/`PUT /api/firma/mahnverfahren`, nur Admin).
```js
await fetch('/api/mahnwesen/lauf',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

### Alte BWAs lokal nachlesen (läuft automatisch, kein Endpoint)
`BwaAltbestandNachlesen` liest 90 Sekunden nach dem Start (danach alle 6 Stunden) jede BWA, die
noch nie gelesen wurde, einmal auf dem eigenen Server – nie per KI. Jede BWA wird dabei nur einmal
angefasst. Abschalten mit `bwa.nachlesen.aktiv=false`. Eine einzelne BWA liest der Knopf „Neu
lesen“ im Stundensatz-Rechner erneut (`POST /api/bwa/{id}/neu-lesen`, nur Admin).

### Zeitkonten-Zwischenspeicher neu füllen (nur Admin)
Rechnet die Monatssalden aller aktiven Mitarbeiter neu in den Cache.
```js
await fetch('/api/zeitverwaltung/saldo-cache/warmup',{method:'POST',headers:{'X-XSRF-TOKEN':document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1]}}).then(r=>r.json())
```

---

## Wer darf was? (So ist es abgesichert)

- **„nur Admin“** prüft die `SecurityConfig` über Pfad-Regeln mit
  `hasRole("ADMIN")`. `@PreAuthorize` gibt es im Projekt nicht. Von den
  Endpunkten oben betrifft das:
  - alles unter `/api/admin/**` (Projekte, Werkstoffzeugnisse,
    Händler-Rechnungen, `reprocess-attachments`)
  - alles unter `/api/settings/**` (Einstellungen, auch
    `/api/settings/nummern` für die Nummern der Belege)
  - `POST /api/emails/admin/**` (Verläufe bereinigen, Dateinamen, XML durch PDF)
  - `GET /api/lieferant-dokumente/duplicates` und jedes
    `DELETE /api/lieferant-dokumente/**`
  - `POST /api/lieferant-dokumente/relink-all`,
    `POST /api/lieferant-dokumente/lieferant/{lieferantId}/relink` und
    `POST /api/lieferant-dokumente/lieferant/{lieferantId}/reanalyze`
  - `POST /api/mahnwesen/lauf` und `/api/firma/mahnverfahren`
  - die Massenläufe (`SecurityConfig.ADMIN_MASSENLAEUFE`, jede Methode):
    Postfach-Abruf `POST /api/emails/import`, `scan-*`, `backfill-parents`,
    die `process-*`-Läufe der
    Lieferanten-Dokumente und `POST /api/zeitverwaltung/saldo-cache/warmup`
- **„angemeldet“** heißt: jede angemeldete Person darf es, eine Rolle wird
  nicht geprüft. Das gilt für die
  KI-Einordnung und das Neu-Lesen eines einzelnen Dokuments. Eingeschränkt
  wird nur, *was* man sieht:
  bei der KI-Einordnung die Mails aus freigegebenen Postfächern, beim
  einzelnen Dokument die Dokumenttypen der eigenen Abteilung.
- **Kassenbuch-Prüfung und Verfahrensdokumentation** brauchen das
  Abteilungsrecht „Belege sehen“, sonst kommt `403`.
- Mit dem Handy-Token der Zeiterfassungs-App geht keiner dieser Aufrufe;
  sie laufen nur mit einer PC-Anmeldung.

---

## Antworten verstehen

| Code | Bedeutung |
| --- | --- |
| `200` | Hat geklappt, Ergebnis steht in der Antwort |
| `400` | Aufruf passt nicht, z. B. fehlende oder falsche Angaben |
| `401` | Nicht angemeldet: erst im ERP einloggen |
| `403` | Angemeldet, aber kein Admin bzw. Recht fehlt, oder CSRF-Token fehlt (Seite neu laden und nochmal) |
| `404` | Gibt es nicht, oder man darf es nicht sehen (Mail, Dokument, Lieferant) |
| `409` | Derselbe Lauf läuft gerade schon. Beim Löschen doppelter Dokumente: Das genannte Dokument lässt sich nicht löschen, oder jemand bearbeitet gerade eins davon. Es wurde nichts gelöscht |
