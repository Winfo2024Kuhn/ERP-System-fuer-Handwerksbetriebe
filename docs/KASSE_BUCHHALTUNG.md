# Kasse & Buchhaltung (Doppik-Variante A)

> **Zielgruppe:** Inhaber, Buchhalter, Steuerberater.
> **Modul:** Finanzen & Controlling › Buchhaltung › **Kasse** (Pfad: `/kasse`) und **Belege** (Pfad: `/belege`).
> **Stand:** Dezember 2026 (Issue #597, V491: aus „Belege & Kasse“ wurden zwei Seiten). Die Kasse entstand in den Migrationen V302–V320 und wurde in V372 um Kassenbuchungen und DATEV-Export erweitert; alle diese Migrationen stecken heute im Basis-Schema `db/postgresql/basis/V1__basis_schema.sql`.

Das Kasse-Modul ist das doppisch geführte Bar-Kassenbuch des Handwerksbetriebs. Es führt jede Bar-Bewegung als Beleg mit Soll-/Haben-Buchung, verhindert, dass der Bar-Bestand unter den Mindestbestand fällt, schließt Monate lückenlos ab und stellt monatlich ein steuerberater-fertiges Paket bereit (Kassenbuch als PDF, DATEV-Buchungsstapel, Eingangsrechnungen, Belegdateien).

Zwei Seiten teilen sich, was gescannt und bezahlt wird: **„Kasse“** zeigt nur Bargeld (Bestand, was bar noch zu prüfen ist, Kassenbuch, Ehegattengehalt). **„Belege“** zeigt alles andere mit den Reitern **„Noch zu prüfen“** (Rechnungen und Bons vom Handy oder hochgeladen) und **„Kassenbons“** (geprüft, nicht bar bezahlt). Alte Adressen `/belege-kasse` leiten weiter. Eine Kurzanleitung für Anwender steht in [KASSE_ANLEITUNG.md](KASSE_ANLEITUNG.md) und im Programm.

---

## 1. Bar-Saldo: die vier Kategorien

Der Bar-Saldo besteht ausschließlich aus Belegen mit einer der folgenden Kategorien (siehe `BelegKategorie.java`):

| Kategorie | Richtung | Beispiel |
|-----------|----------|----------|
| `KASSE_EINNAHME` | + Bar | Barzahlung von Kunde, Geld von der Bank geholt |
| `KASSE_AUSGABE` | − Bar | Material bar bezahlt, Geld zur Bank gebracht |
| `PRIVATEINLAGE` | + Bar | Inhaber legt Geld aus dem Privaten in die Firma |
| `PRIVATENTNAHME` | − Bar | Inhaber entnimmt Bargeld für privat |

Die übrigen Kategorien (`UNZUGEORDNET`, `BANK`, `KREDITKARTE`, `SONSTIGER_BELEG`) zählen nicht ins Bar-Kassenbuch.

### Kasse oder Belege? (`service/beleg/BelegPlatz`)

**Bar** ist ein Beleg mit einer der vier Kategorien oben. **Kassenbon** ist er mit Dokumentart `BELEG` oder ohne erkannte Art (`null`/`SONSTIG`) und ohne Lieferant. Alles andere ist ein Papier vom Lieferanten; ohne erkannte Art mit Lieferant gilt es als Rechnung. Daraus folgt, wohin der Beleg nach dem Prüfen gehört (`platz` in der Antwort):

| Beleg | `platz` | Steht nach dem Prüfen |
|---|---|---|
| bar, Kassenbon oder Buchung ohne Papier | `KASSE` | im Kassenbuch |
| bar, Rechnung oder Gutschrift mit Lieferant | `KASSE_UND_RECHNUNGEN` | im Kassenbuch und als bezahlte Rechnung |
| nicht bar, Rechnung oder Gutschrift, bezahlt | `RECHNUNGEN` | in den Rechnungen |
| nicht bar, Rechnung oder Gutschrift, offen | `RECHNUNGEN_UND_OFFENE_POSTEN` | in Rechnungen und Offenen Posten |
| nicht bar, Kassenbon | `KASSENBONS` | unter Belege, „Kassenbons“ |
| Lieferschein, Angebot, Auftragsbestätigung, Zeugnis mit Lieferant, nicht bar | `BESTELLUNGEN` | in den Bestellungen |

Vor dem Prüfen wartet ein barer Beleg auf der Seite „Kasse“, jeder andere unter „Belege“, „Noch zu prüfen“ (`seite` = `KASSE` oder `BELEGE`). Eine gescannte Rechnung steht erst nach dem Prüfen in den Rechnungen. Dieselbe Regel steht als Abfrage in `BelegRepository` (`BAR`, `KASSENBON`); beide zusammen ändern, `BelegPlatzAbfrageTest` prüft sie mit denselben Fällen.

### Regeln beim Prüfen (`PUT /api/buchhaltung/belege/{id}`, `service/beleg/Zahlungsregeln`)

- Die **Zahlungsart** entscheidet, ob ein Beleg bar ist. Umbuchungen, Privateinlagen und Privatentnahmen behalten ihre Kategorie, ebenso festgeschriebene Belege. Eine selbst angelegte, unbekannte Zahlungsart gilt nie als bar.
- Ein **Konto** („Wofür?“) gibt es nur bei Bargeld. Dort ist es bei Ausgaben Pflicht: beim ersten Prüfen und wenn ein geprüfter Beleg später bar wird; entfernen lässt es sich dann nicht mehr. Alte Barausgaben ohne Konto bleiben änderbar, schon gespeicherte Konten bleiben stehen.
- **„Noch nicht bezahlt“** gibt es weder bei Bargeld noch beim Kassenbon.
- **Projekt oder Kostenstelle** (`kostenZuordnung`) ist bei Barausgaben gleich wählbar, freiwillig und mit 100 % (`BarausgabeKosten`). Bei allem anderen geschieht das unter Bestellungen.
- **Von bar auf nicht bar:** Der Beleg verlässt das Kassenbuch und wartet neu unter „Belege“, „Noch zu prüfen“. Er steht dann immer auf `NEU`, auch wenn er schon geprüft war. Der Wechsel steht im Verlauf. Festgeschriebene Belege lassen sich nicht wechseln (409).
- **Eine Bareinnahme bleibt bar** (400): Außerhalb der Kasse gilt jeder Beleg als Ausgabe, sie zählte dort als Kosten. War es kein Bargeld, wird die offene Buchung verworfen, die fest gebuchte storniert.

Nur Belege im Status `VALIDIERT` zählen mit (Status: `NEU` = frisch gescannt oder hochgeladen, `VALIDIERT` = geprüft, `VERWORFEN` = ausgeblendet, z. B. doppelt gescannt). Die zentrale Berechnung liegt in `KasseSaldoService.berechneAktuellenSaldo()` bzw. `berechneSaldoBis(stichtag)` – andere Services dürfen die Saldo-Mathematik **nicht** selbst nachbauen, sondern müssen den Service aufrufen.

### Belege in der Erfolgsanalyse

Geprüfte Kassenbons und Barausgaben zählen dort als eigener Posten „Kassenbons & Barausgaben“, netto und im Monat des Belegdatums. Nicht dabei sind Privates, Umbuchungen, Bareinnahmen, Stornos, Löhne und Belege, die auf „noch nicht bezahlt“ stehen. Steht dieselbe Ausgabe als Lieferantenrechnung im Programm, zählt sie nur unter „Einkauf“, sobald sie bezahlt ist. Alle Regeln: [erfolgsanalyse-finanzen-api.md](erfolgsanalyse-finanzen-api.md), Abschnitt „Kassenbons & Barausgaben“.

### Saldo-Validierung

Vor jeder Buchung, die den Saldo senkt, rechnet `KasseSaldoService.projiziereSaldo(...)` den neuen Bestand vorab aus. Liegt er unter dem **Mindestbestand** (`KasseEinstellung.mindestbestand`, Standard 0 €, einstellbar unter „Mindestbestand der Kasse“), wirft `assertSaldoMindestensMindestbestand` eine `KasseUnterdeckungException` – das Frontend zeigt eine Meldung, der Beleg wird nicht gespeichert. Belege im Status `NEU` werden nicht geprüft, weil sie noch nicht zählen.

Bargeld in einem bereits abgeschlossenen Monat lehnt `KassenbuchSchreibschutz` ab (siehe Abschnitt 5).

---

## 2. Geld eintragen: sechs Vorgänge

Die Seite „Kasse“ hat die Knöpfe **„Geld ausgegeben“** und **„Geld eingenommen“**; die vier Bewegungen mit Bank und Privat stehen im Menü daneben. Jeder steht für einen Vorgang, den ein Handwerksbetrieb bar erledigt. Alle sechs laufen über denselben Backend-Pfad `KassenbuchungService.buche(...)` (`POST /api/buchhaltung/kassenbuch/buchungen`, `multipart/form-data`, Teil `daten` mit den Feldern, optionaler Teil `datei` mit dem Belegfoto).

| Vorgang im Programm (`KassenbuchungDto.Art`) | Kategorie | Quelle | Sachkonto | Beleg |
|---|---|---|---|---|
| „Geld eingenommen“ – Kunde hat bar bezahlt (`GELD_EINGENOMMEN`) | KASSE_EINNAHME | QUITTUNG | im Programm Pflicht; ohne Angabe „8400 Erlöse 19 %“ | Quittung-PDF |
| „Geld ausgegeben“ – bar bezahlt (`GELD_AUSGEGEBEN`, mit Datei) | KASSE_AUSGABE | SCAN | Pflicht („Wofür?“) | hochgeladene Datei (JPG, PNG, WEBP, HEIC, PDF, max. 25 MB) |
| „Geld ausgegeben“ mit „Kein Beleg vorhanden“ | KASSE_AUSGABE | EIGENBELEG | Pflicht | Ersatzbeleg-PDF, MwSt zwingend 0 %, Grund Pflicht |
| „Geld von der Bank geholt“ (`VON_BANK_GEHOLT`) | KASSE_EINNAHME | TRANSFER | „1200 Bank-Kassen-Umbuchung“ | Ersatzbeleg-PDF |
| „Geld zur Bank gebracht“ (`ZUR_BANK_GEBRACHT`) | KASSE_AUSGABE | TRANSFER | „1200 Bank-Kassen-Umbuchung“ | Ersatzbeleg-PDF |
| „Eigenes Geld eingelegt“ (`EIGENES_GELD_EINGELEGT`) | PRIVATEINLAGE | TRANSFER | `KasseEinstellung.privateinlageSachkonto`, sonst „1810 Privateinlage“ | Ersatzbeleg-PDF |
| „Geld privat entnommen“ (`GELD_PRIVAT_ENTNOMMEN`) | PRIVATENTNAHME | TRANSFER | „1800 Privatentnahme“ | Ersatzbeleg-PDF |

Weitere Regeln aus `KassenbuchungService`:

- Kein Datum in der Zukunft, in der Zeitzone des Betriebs (400, `KassenbuchSchreibschutz.assertBuchbar`). Das gilt auch beim Ändern, für Bank- und Privatbewegungen und Lohn.
- Betrag positiv, höchstens zwei Nachkommastellen; MwSt nur 0, 7 oder 19 %. Bank-, Privat- und Ersatzbeleg-Buchungen haben immer 0 % MwSt.
- „Von wem?“ / „An wen?“ (`gegenpartei`) höchstens 120 Zeichen.
- Nur bei „Geld eingenommen“ lässt sich eine Kundenrechnung wählen („Zu welcher Rechnung?“); sie wird dann automatisch als bezahlt markiert. Fehlt etwas zum offenen Betrag, zählt es in der Frist als Skonto; jeder andere Rest braucht die Bestätigung, dass er nicht mehr verlangt wird (`restErlassen`), sonst wird nichts gebucht (400). Eine offene Buchung so zu ändern oder zurückzuholen, dass ein neuer oder größerer Rest entsteht, lehnt der Server ab. Details: [skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md), Abschnitt „Barzahlung in der Kasse“.
- Bei „Geld ausgegeben“ lassen sich ein Projekt (`projektId`) oder eine Kostenstelle (`kostenstelleId`) gleich mitgeben, höchstens eins davon und nur bei dieser Art (sonst 400). Bleibt das Feld leer, steht die Ausgabe unter Bestellungen, „Kosten zuordnen“ ([BESTELLWESEN.md](BESTELLWESEN.md), Abschnitt 7.5).
- Ein Ersatzbeleg („Kein Beleg vorhanden“) trägt seit V491 Kosten wie jeder andere Bon (`istUmbuchung = false`); Kontierung, MwSt 0 und DATEV-Zeile sind gleich geblieben. Ältere Ersatzbelege bleiben Umbuchungen ohne Kosten.
- Fehlt ein Standardkonto (z. B. 1200), antwortet das Backend „Konto … fehlt – bitte in den Stammdaten anlegen“.

Die Spalte `quelle` (`beleg.quelle`) hält fest, wie der Beleg entstanden ist: `SCAN` = fotografiert oder hochgeladen, `QUITTUNG` = vom Programm erzeugte Kundenquittung, `EIGENBELEG` = vom Programm erzeugter Ersatzbeleg, `TRANSFER` = Bank↔Kasse oder privat, ohne Fremdbeleg. Jeder Vorgang legt sofort einen validierten Beleg mit Belegdatei an — auch eine Buchung ohne Fremdbeleg bekommt so ihre eigene Datei und einen Fingerabdruck (SHA-256, `dateiHash`).

Der Endpoint `POST /api/buchhaltung/umbuchungen` (`BelegBuchhaltungController.createUmbuchung`) bleibt erhalten, ist für die vier Kassenbewegungen (Bank↔Kasse, Privateinlage, Privatentnahme) aber nur noch ein **Alias**: Er übersetzt seine Anfrage in einen Aufruf von `KassenbuchungService.buche` und ändert an Statuscodes oder Antwortform nichts. Bank- und Kreditkartenbuchungen (keine Kassenbewegungen) laufen weiterhin über `BelegUmbuchung`.

Auth: Session-Cookie (PC-Frontend) oder `?token=…` (Mobile) – delegiert an `BelegZugriff.aufrufer()`.

### Shortcuts (weiterhin bestehend)

Neben den sechs Vorgängen bleiben die Schnellbuchungen unter `/api/buchhaltung/kasse/*` (siehe `KasseShortcutController`) erhalten:

| Shortcut | Endpoint | Wirkung |
|----------|----------|---------|
| Bank-Abhebung | `POST /bank-abhebung` | Bargeld vom Bankkonto in die Kasse (zählt **nicht** als Privateinlage) |
| Privateinlage | `POST /privateinlage` | Inhaber legt Bar aus dem Privaten in die Firma; nutzt auch der Buchungsdialog, wenn vor einer Ausgabe Geld fehlt („Privateinlage vor Buchung“) |
| Privatentnahme | `POST /privatentnahme` | Inhaber entnimmt Bar fürs Private |
| Saldo abfragen | `GET /saldo` | Aktueller Bar-Bestand und Mindestbestand |
| Übersicht | `GET /uebersicht` (`KasseUebersichtController`) | Kopf der Seite: Bestand, letzte Zählung, was noch zu prüfen ist, fälliges Ehegattengehalt |
| Einstellungen | `GET/PUT /einstellung` | Mindestbestand, Ehegattengehalt, DATEV-Stammdaten und Kontonummern (siehe Abschnitt 3, 4 und 7) |

---

## 3. Ehegattengehalt

Das Programm bucht das Ehegattengehalt **nie von selbst**. Es erinnert am Stichtag; ins Kassenbuch kommt es erst, wenn jemand auf der Seite „Kasse“ bestätigt, dass das Geld übergeben ist, mit dem Tag, an dem das wirklich war. Ein Kassenbuch darf nur zeigen, was passiert ist. Die frühere tägliche Automatik und der Sofort-Knopf (`POST /lohn-zahlung`) sind mit V491 entfallen.

| Was | Regel |
|---|---|
| Fällig (`EhegattengehaltFaelligkeit`) | jeder Monat ab dem Einschalten (`ehegattengehaltErinnerungAb`), dessen Stichtag erreicht ist und der nicht erledigt ist, höchstens 12 Monate zurück, ältester zuerst |
| Erledigt | Überweisung vermerkt oder Lohnbuchung, die nicht storniert ist. Buchungen von vor V491 haben keinen Eintrag; dort zählt nur eine Buchung der alten Automatik oder des alten Knopfs (Barausgabe auf 4120 mit `istUmbuchung = true`, kein Ersatzbeleg) mit Belegdatum im Monat. Barlohn an jemand anderen erledigt den Monat nicht |
| Betrag und Name | immer vom Mitarbeiter (fester Monatslohn), nie aus der Anfrage (`EhegattengehaltKonfiguration`) |
| Geld übergeben (`EhegattengehaltAuszahlung.uebergib`) | bucht die Barausgabe auf „4120 Löhne & Gehälter“ und hängt die Lohnquittung als PDF an, ohne Kostenstelle |
| Geld reicht nicht | Bis zum Mindestbestand fehlt etwas: Ohne Auswahl kommt 409 mit dem Fehlbetrag. Mit „eigenes Geld“ oder „von der Bank“ wird zuerst genau der Fehlbetrag gebucht, beides in einer Transaktion |
| Überwiesen (`ueberwiesen`) | hakt nur den Monat ab, das Kassenbuch ändert sich nicht |
| Nie doppelt | Die Einstellungszeile ist während der Buchung gesperrt, und der Monat ist in `ehegattengehalt_zahlung` eindeutig. Ein zweiter Klick bekommt 409 |
| Abgelehnt (400) | Datum in der Zukunft, Monat nicht fällig, Person fehlt oder ist nicht aktiv, kein Monatslohn, Konto fehlt |
| Storno | Wird die Lohnbuchung storniert, ist der Monat wieder offen. Eine irrtümlich vermerkte Überweisung lässt sich im Programm nicht zurücknehmen |
| Glocke | „Ehegattengehalt fällig“ (`EhegattengehaltBenachrichtigungen`, nur Admins): je offenem Monat Name und Monat oder der Grund, warum es noch nicht geht. Kein Betrag, weil die Glocke das Leserecht der Kasse nicht prüft |

Die unterschriebene Quittung lässt sich danach als Foto an die Buchung hängen (Abschnitt 5, „Dateien anhängen“).

Eingestellt wird es in den **Kassen-Einstellungen**: an oder aus, Person, Tag des Monats (1–28) und Zahlweg (bar oder Überweisung). Beim Einschalten merkt sich das Programm den laufenden Monat; für ältere fragt es nicht nach.

---

## 4. Doppik (Variante A): Buchungssatz-Ableitung

Jeder validierte Beleg erhält automatisch einen Buchungssatz `Soll an Haben` (siehe `BuchungssatzAbleitung`). Variante A bedeutet: **Soll/Haben werden aus der Kombination `BelegKategorie + Sachkonto` abgeleitet**, der Anwender wählt nur das Sachkonto.

| Beleg-Kategorie | Soll (Aufwand/Aktiv) | Haben (Ertrag/Passiv) |
|-----------------|----------------------|------------------------|
| `KASSE_EINNAHME` | Kasse (1000) | gewähltes Ertrags-Sachkonto; bei „Geld von der Bank geholt“ Bank (1200) |
| `KASSE_AUSGABE` | gewähltes Aufwands-Sachkonto; bei „Geld zur Bank gebracht“ Bank (1200) | Kasse (1000) |
| `PRIVATEINLAGE` | Kasse (1000) | gewähltes Sachkonto, Standard 1810 Privateinlage |
| `PRIVATENTNAHME` | gewähltes Sachkonto, Standard 1800 Privatentnahme | Kasse (1000) |
| `KASSE_AUSGABE`, Ehegattengehalt | 4120 Löhne & Gehälter | Kasse (1000) |

Fehlt bei einer Einnahme das Sachkonto, steht im Kassenbuch-PDF „Bank“, bei einer Ausgabe „?“ – so sieht man sofort, wo nachgepflegt werden muss.

Die Standard-Sachkonten (SKR03, handwerker-typisch, u. a. 8400, 8300, 1800, 1810, 1200, 4120) bringt das Basis-Schema mit. Eine eigene Seite zum Pflegen der Sachkonten gibt es nicht; neue Konten lassen sich nur über die API anlegen (`POST /api/buchhaltung/sachkonten`, `PUT /api/buchhaltung/sachkonten/{id}`, nur für Mitarbeiter mit Scan-Recht für Belege).

### Kontonummern für den DATEV-Export

Für den DATEV-Buchungsstapel reicht eine Bezeichnung wie „1000 Kasse“ nicht — DATEV braucht reine Kontonummern. Dafür gibt es `BuchungssatzAbleitung.ableitenKonten(beleg, einstellung)`: Sie liefert ein `Konten`-Record mit `sollKontoNr` und `habenKontoNr`, abgeleitet aus `BelegKategorie`, `beleg.quelle` und dem gewählten Sachkonto. Fehlt bei einer Privatbuchung das Sachkonto, nimmt der Export 1810 (Einlage) bzw. 1800 (Entnahme). Die Methode `ableiten(...)` (Soll/Haben als Klartext-Labels, für das Kassenbuch-PDF) bleibt davon unberührt.

Kassen- und Bankkontonummer stehen nicht fest im Code, sondern in `KasseEinstellung.kassenkontoNummer` (Standard „1000“) und `.bankkontoNummer` (Standard „1200“) — beide sind in den Kassen-Einstellungen unter „Für den Steuerberater“ („Kassenkonto“, „Bankkonto“) änderbar.

Der DATEV-Writer (`KasseDatevExportService`, unabhängig vom Lohn-Export `DatevExportService`) schreibt für jede Zeile immer das Soll/Haben-Kennzeichen `S`. Die Richtung steckt nicht im Kennzeichen, sondern in der Reihenfolge der Konten: Das erste Konto der Zeile (`ableitenKonten(...).sollKontoNr()`) steht im Soll, das zweite (`.habenKontoNr()`) im Haben.

### Projekt und Kostenstelle

Bei Barausgaben wählt man Projekt oder Kostenstelle gleich in der Kasse. Alles andere und jede Aufteilung geschieht unter Bestellungen, auch bei festgeschriebenen Belegen. Beides nutzt dieselbe Ablage:

- **Ohne Lieferanten-Dokument** (Kassenbon) hängen die Kosten am Beleg: eine Kostenstelle allein als `beleg.kostenstelle`, Projekte und Aufteilungen als `BelegKostenstellenAnteil`. Jeder Anteil hat genau ein Ziel (CHECK in der Datenbank): Projekte rechnen brutto, Kostenstellen netto. `BelegkostenZuordnung` prüft: höchstens 100 % und höchstens der zu buchende Betrag. Kassen-Umbuchungen und Bareinnahmen tragen keine Kosten; eine früher an einer Einnahme gespeicherte Zuordnung bleibt stehen, zählt aber nirgends. Rechnungen und Gutschriften lassen sich unter Bestellungen erst nach dem Prüfen zuordnen. Wird in der Kasse schon beim Zwischenspeichern ein Projekt gewählt, bleibt die Wahl stehen, zählt aber erst nach dem Prüfen als Kosten. Dasselbe Ziel darf nur einmal vorkommen.
- **Mit Lieferanten-Dokument** hängen sie dort (`LieferantDokumentProjektAnteil`). Entsteht das Dokument beim Prüfen, ziehen die Anteile dorthin um; wird aus der Rechnung ein Kassenbon, ziehen sie zurück (`BelegKostenUmzug`). Sie zählen immer genau einmal, auch in Nachkalkulation und Projekt (`BelegKostenstellenAnteilRepository`, `ProjektBelegkosten`).
- **Bon zuerst, Rechnung später per E-Mail:** War der ungeprüfte Bon schon zugeordnet und bekommt auch die gemailte Rechnung Kosten, zählen bis zum Prüfen nur die der Rechnung (`BelegRepository.ZAEHLT_SCHON_AM_DOPPEL`). Beim Prüfen fallen die am Bon weg.
- **Lieferschein:** Daran zählen nie Kosten, egal ob er aus dem Scan entstand oder schon vorher da war. Sie bleiben am Beleg (`BelegDokumente.traegtKosten`).
- **Was unter Bestellungen festgelegt ist, überschreibt die Kasse nicht** (409, `BarausgabeKosten`): Lagerbestellungen, und die Zuordnung einer Rechnung, die der Beleg nur wiederholt. Eine genehmigte Rechnung lässt sich dagegen zuordnen, wie unter Bestellungen auch.
- **Projekt löschen** geht nicht, solange Belege daran hängen (409). Zählen ihre Kosten noch, verlangt die Meldung das Umordnen und nennt die Anzahl. Verworfene, stornierte und Bareinnahmen lassen sich nicht umordnen; sind nur sie übrig, sagt die Meldung, dass das Projekt stehen bleibt.

Die KI trägt bei hoher Sicherheit nur das Sachkonto selbst ein, und nur bei Bargeld; sonst bleibt es ein Vorschlag. Die Kostenstelle ist immer ein Vorschlag. Das Steuerberater-Paket liest die Kostenstelle vom Beleg oder vom Lieferanten-Dokument (`KostenstellenFuerExport`), Projekte gehen nicht mit.

Mischbelege („Mischbeleg – nur ein Teil ist betrieblich“, z. B. privater Einkauf und Büro-Kaffee auf einem Bon) lassen sich positionsweise aufteilen (`BelegAufteilungsModus.TEILWEISE`). Das Kassenbuch rechnet trotzdem mit dem vollen Betrag, weil das ganze Bargeld abgeflossen ist.

---

## 5. Kasse zählen, Monatsabschluss und Storno

### Kasse zählen (`KassenzaehlungService`)

Über **„Kasse zählen“** (Leiste über dem Kassenbuch) gibt man das gezählte Geld nach Scheinen und Münzen (200 € bis 1 ct) ein. Das Programm vergleicht mit dem Bestand laut Kassenbuch zum Stichtag (`GET /api/buchhaltung/kassenbuch/zaehlungen/erwartet`). Gibt es einen Unterschied, ist eine Begründung Pflicht. Mit dem Haken „Unterschied gleich ausbuchen, damit Kasse und Kassenbuch wieder übereinstimmen.“ entsteht eine zusätzliche Buchung (Einnahme bei Überschuss, Ausgabe bei Fehlbetrag). Jede Zählung wird gespeichert (`Kassenzaehlung`, `POST /zaehlungen`).

### Monatsabschluss (`KassenbuchAbschlussService`)

Der Knopf **„<Monat> abschließen“** zeigt vorher eine Vorschau (Kassenstand am Monatsanfang und -ende, „Buchungen, die fest werden“). Der Abschluss
1. gibt jeder geprüften Buchung des Monats eine dauerhafte, lückenlose Nummer (`laufendeNummer`),
2. schreibt diese Buchungen fest (`festgeschrieben`): Datum, Betrag, MwSt, Kategorie, Zahlungsart, Verwendungszweck und Art des Belegs (Rechnung, Lieferschein …) sind danach gesperrt; Sachkonto, Lieferant und Notiz bleiben änderbar, die Kostenstelle unter Bestellungen; jede Änderung wird protokolliert,
3. hält Anfangs- und Endbestand fest (`KassenbuchMonatsabschluss`).

Ein abgeschlossener Monat wird nie wieder geöffnet. Der Abschluss ist blockiert, solange
- der Monat noch nicht vorbei ist (erst ab dem Ersten des Folgemonats),
- ein früherer Monat noch offen ist (Monate müssen lückenlos aufeinander folgen),
- im Zeitraum ungeprüfte Belege liegen, auch nicht bare: Der Abschluss schreibt alle geprüften Belege des Monats fest. Die Vorschau zählt sie getrennt (`anzahlUngeprueftBar` für die Kasse, `anzahlUngeprueftSonstige` für „Belege“),
- geprüftes Bargeld aus einem schon abgeschlossenen Monat offen ist (nur aus alter Zeit möglich): neues Datum geben oder verwerfen,
- Belege kein Datum haben (`anzahlOhneDatum`, davon bar `anzahlOhneDatumBar`), egal aus welchem Monat: alles Ungeprüfte und alles Geprüfte, das Geld bewegt. Geprüfte Lieferscheine, Angebote, Auftragsbestätigungen und Zeugnisse zählen nur, wenn sie schon bezahlt sind: bar oder mit EC-Karte, Kreditkarte, PayPal, Online-Zahlung oder „Privat bezahlt“. Mit Datum stünden sie im Paket für den Steuerberater, ohne fehlten sie dort unbemerkt. Das Kassenbuch zeigt Belege ohne Datum in keinem Monat, zu finden sind sie über `GET /api/buchhaltung/belege?ansicht=ohnedatum`.

**Belege, die zu spät kommen** (die Rechnung vom 20.11. trifft im Dezember ein, der November ist abgeschlossen):

- **Nicht bar:** prüfen geht ganz normal, mit dem echten Datum. Der nächste Abschluss gibt dem Beleg seine Nummer und schreibt ihn fest; die Vorschau zählt ihn mit. Anfangs- und Endbestand der Kasse berührt er nicht. Im Steuerberater-Paket steht er unter dem Monat seines Belegdatums, das Paket für November muss also noch einmal erzeugt werden.
- **Bar:** prüfen, auf bar umstellen und in den Monat verschieben sind gesperrt (409), denn der feste Kassenbestand würde nicht mehr stimmen. Ausweg: als Datum einen Tag im laufenden Monat nehmen und das echte Datum in die Notiz schreiben, oder verwerfen.

Ein noch nicht übergebenes Ehegattengehalt blockiert den Abschluss nicht. Eine Übergabe mit einem Datum in einem abgeschlossenen Monat wird abgelehnt (409).

Vor dem Abschluss zeigt das Kassenbuch eine vorläufige Position in Klammern, danach die feste Nummer.

### Storno

Falsch gebuchte, festgeschriebene Belege werden **storniert** (`POST /api/buchhaltung/kassenbuch/belege/{id}/storno`, Fenster „Buchung stornieren“ mit Grund): Eine Gegenbuchung im laufenden Monat hebt den Betrag auf. Das Original bleibt sichtbar und trägt im Kassenbuch die Markierung „Storniert“, die neue Zeile „Gegenbuchung“ (`stornoFuerBelegId`, `storniertDurchBelegId`, `storniertAm`, `stornoGrund`). So verlangt es § 146 Abs. 4 AO. Noch nicht geprüfte Belege lassen sich stattdessen „verwerfen“ (Status `VERWORFEN`, z. B. „Doppelt gescannt“).

War der Beleg die Barzahlung einer Kundenrechnung, ist sie nach Storno oder Verwerfen wieder offen. Steht dort inzwischen eine andere Zahlung, bleibt sie bezahlt; Verlauf und Storno-Antwort (`hinweis`) sagen das. Wird ein noch offener Beleg in Tag oder Betrag korrigiert, zieht die Zahlung mit (Regeln: `ZAHLUNGSVERKEHR.md` 1.2).

Steht der Beleg mit Lieferant in den Bestellungen, geht sein Dokument beim Storno samt Zuordnung der Kosten heraus, damit nur die Neubuchung zählt. Kam das Dokument auch per E-Mail, bleibt es mit seiner Zuordnung und verliert nur die Verbindung zum Beleg. Gilt es als bezahlt, bleibt es das auch; der Verlauf weist darauf hin. Beides steht im Verlauf, mit jeder entfernten Kostenstelle, jedem Projekt und dem Betrag („… samt Zuordnung der Kosten: Fuhrpark 60,00 €, Werkstatt 40,00 €.“). Ist die Rechnung genehmigt oder der Lieferschein reklamiert, wird nichts storniert (409 mit dem Hinweis, was zuerst zu tun ist). Die Gegenbuchung bekommt nie ein eigenes Dokument. Hängen die Kosten am Beleg selbst (Kassenbon), fällt die Zuordnung dort ebenso weg („… Zuordnung der Kosten entfernt: Fuhrpark 100,00 €.“).

### Dateien anhängen (`BelegAnhaenge`)

Zu einem Beleg kann später eine Datei dazukommen, z. B. das Foto der unterschriebenen Lohnquittung (`POST /api/buchhaltung/belege/{id}/anhaenge`): dieselben Dateitypen und 25 MB wie beim Hochladen, höchstens 10 je Beleg. Das geht auch nach dem Monatsabschluss, denn es kommt nur etwas dazu. Jeder Anhang bekommt einen Fingerabdruck und einen Eintrag im Verlauf. Löschen gibt es nicht, und eine hochgeladene Belegdatei wird nie ersetzt. Ins Steuerberater-Paket gehen Anhänge nicht mit.

**Vor dem Monatsabschluss korrigieren:** Ändert sich Betrag oder MwSt-Satz, rechnet der Server das Netto neu (`Belegbetraege`); ein ausdrücklich geändertes Netto oder eines mit gemischten Steuersätzen auf einem fremden Beleg bleibt. Die Kundenquittung vom Programm wird neu geschrieben, wenn sich Betrag, Satz, Datum, Verwendungszweck oder Konto ändern (`ErzeugteQuittung`); die alte Datei bleibt liegen. Ersatzbeleg und Lohnquittung bleiben, wie sie sind: Grund und Lohnmonat stehen nicht am Beleg. Dann besser verwerfen und neu buchen.

### Protokoll und Verfahrensdokumentation

Jede Änderung an einem Beleg landet in einer verketteten Protokollkette (`BelegAudit`). Per API abrufbar, ohne eigenen Knopf in der Oberfläche:

| Endpoint | Inhalt |
|---|---|
| `GET /api/buchhaltung/kassenbuch/belege/{id}/verlauf` | Wer hat wann was an einem Beleg geändert |
| `GET /api/buchhaltung/kassenbuch/pruefung` | Rechnet die Protokollkette nach – Nachweis, dass nichts nachträglich verändert wurde |
| `GET /api/buchhaltung/kassenbuch/verfahrensdokumentation` | Verfahrensdokumentation (GoBD) zum Herunterladen, aus dem Code erzeugt |
| `GET /api/buchhaltung/kassenbuch/abschluss/vorschau`, `GET /abschluesse`, `POST /abschluss` | Monatsabschluss |

---

## 6. Was der Steuerberater bekommt

Über den Knopf **„Für den Steuerberater“** auf der Seite „Belege“ lässt sich für einen Monat ein ZIP-Paket erzeugen (`SteuerberaterExportService.erzeugeZip`, `GET /api/buchhaltung/steuerberater/paket?jahr=&monat=&trotzdem=`, Dateiname `JJJJ-MM_Kasse_<Firma>.zip`). Im Fenster wählt man Monat und Jahr; danach „Paket erstellen“ (Download) oder „Per E-Mail an den Steuerberater“. Das Paket enthält fünf Bausteine:

| Datei | Inhalt |
|---|---|
| `01_Kassenbuch_<JJJJ-MM>.pdf` | das Kassenbuch als PDF (`BelegeKasseExportPdfService`), je Zeile Datum, Beleg-Nr., Buchungstext, Sachkonto, Betrag und Bestand danach |
| `02_Buchungen_DATEV_<JJJJ-MM>.csv` | der DATEV-Buchungsstapel (EXTF 700) aus `KasseDatevExportService` |
| `03_Eingangsrechnungen_<JJJJ-MM>.csv` | Nr, Datum, Lieferant, Netto, MwSt, Brutto, Konto, Kostenstelle, Zahlungsart, bezahlt am / offen |
| `04_Belege/` | die Originaldateien, benannt nach laufender Nummer, Belegdatum und Lieferant |
| `LIESMICH.txt` | Klartext-Erklärung, was in welcher Datei steht, Kontenrahmen, Kassen-/Bankkonto, Hinweis auf die Verfahrensdokumentation |

**Vorprüfung.** Vor dem Export prüft `SteuerberaterExportService.pruefe`, ob im Monat bare Belege stecken, denen für die Buchung ein Konto fehlt, oder Belege ohne Zahlungsart (Bank- und Privatbewegungen brauchen keine Zahlungsart). Nicht bare Belege haben kein Konto und gelten deshalb nicht als offen (`KasseDatevExportService.fehltKonto`, dieselbe Regel wie für „PRÜFEN: “). Außerdem prüft es, ob eine Kassen-Einnahme oder -Ausgabe einen anderen MwSt-Satz als 0, 7 oder 19 % trägt („MwSt-Satz prüfen“). Ein leerer Satz wird nicht gemeldet, Privat- und Umbuchungen sind ausgenommen. Festgeschriebene Belege mit z. B. 16 oder 20 % lassen sich nicht mehr ändern und werden deshalb bei jedem Export ihres Monats erneut gemeldet („Trotzdem erstellen“). `GET /api/buchhaltung/steuerberater/vorpruefung` liefert die Liste der offenen Punkte und ob Berater- oder Mandantennummer fehlen; das Fenster zeigt sie mit Link zum Beleg („… Belege sind noch nicht fertig geprüft.“). `GET /paket` antwortet bei offenen Punkten mit HTTP 409, solange nicht `trotzdem=true` gesetzt ist (Knopf „Trotzdem erstellen“). Bei einem Export trotz offener Punkte bleibt das fehlende Konto bzw. der Steuerschlüssel in der CSV leer, und der Buchungstext bekommt das Präfix „PRÜFEN: “. Fehlende Berater- oder Mandantennummer blockieren den Export nicht.

**Bewusst nicht dabei: Bank- und Kreditkartenbuchungen.** Das Programm kennt keine Bankumsätze — die holt sich der Steuerberater weiterhin selbst vom Kontoauszug. Ob und wann eine Eingangsrechnung bezahlt wurde, steht trotzdem in Datei 03, damit beim Abgleich nichts fehlt.

Daneben gibt es im Menü der Seite „Kasse“ **„Monats-Export (PDF)“** (Fenster „Kassenbuch-Export (Steuerberater)“), der nur das Kassenbuch-PDF eines Monats erzeugt.

Die Seite „Kasse“ zeigt das Kassenbuch als fortlaufende Tabelle (Nr., Datum, Was, Beleg, Einnahme, Ausgabe, Bestand danach) mit Anfangsbestand, Summen und „Bestand am Ende“ statt der früheren T-Konto-Darstellung. Gezeigt wird ein Monat, geblättert wird mit den Pfeilen. Die Suche blendet Zeilen aus; Summen und Bestände gelten weiter für den ganzen Monat.

---

## 7. Datenmodell (vereinfacht)

```
Beleg
 ├─ belegKategorie         : BelegKategorie (Enum)
 ├─ status                 : BelegStatus (NEU | VALIDIERT | VERWORFEN)
 ├─ betragBrutto / betragNetto / mwstSatz (Prozent: 19)
 ├─ zahlungsart            : String (Klartext, z. B. "Bar")
 ├─ sachkonto              : FK Sachkonto
 ├─ dokumentTyp            : RECHNUNG | GUTSCHRIFT | LIEFERSCHEIN | … (von der KI oder im Prüf-Fenster)
 ├─ lieferant              : FK Lieferanten (optional; mit Lieferant auch in der Bestellkette)
 ├─ kostenstelle           : FK Kostenstelle (nur ohne Lieferanten-Dokument)
 ├─ kostenstellenAnteile   : BelegKostenstellenAnteil (Projekt ODER Kostenstelle je Zeile; Projekte und Aufteilungen)
 ├─ aufteilungsModus       : VOLLSTAENDIG | TEILWEISE (Mischbeleg)
 ├─ uploadedBy / validiertVon : FK Mitarbeiter
 ├─ quelle                 : BelegQuelle (SCAN | QUITTUNG | EIGENBELEG | TRANSFER)
 ├─ gegenpartei            : String, 120 Zeichen – „Von wem" / „An wen"
 ├─ ausgangsrechnungId     : FK ProjektGeschaeftsdokument, nullable
 ├─ kiZahlungsart / kiBelegdatum / kiBetragBrutto : Rohwerte der KI-Lesung
 ├─ kiKostenkontoHinweis   : String, 255 Zeichen – Grund, warum kein Konto-Vorschlag kam
 ├─ laufendeNummer         : feste Nummer ab Monatsabschluss
 ├─ festgeschrieben / festgeschriebenAm / monatsabschlussId
 ├─ stornoFuerBelegId / storniertDurchBelegId / storniertAm / stornoGrund
 └─ dateiHash              : SHA-256 der Belegdatei

Sachkonto                    KasseEinstellung
 ├─ nummer (z.B. "4120")      ├─ mindestbestand              (Standard 0)
 ├─ bezeichnung               ├─ ehegattengehaltAktiv
 └─ kontoTyp                  ├─ ehegattengehaltBetrag
    (AUFWAND/ERTRAG/          ├─ ehegattengehaltTag          (Tag des Monats 1–28)
     PRIVAT/NEUTRAL)          ├─ ehegattengehaltEmpfaengerName
                              ├─ privateinlageSachkonto      (FK Sachkonto)
                              ├─ ehegattengehaltZahlweg      (BAR | UEBERWEISUNG)
                              ├─ ehegattengehaltErinnerungAb (Monat, ab dem erinnert wird)
                              ├─ datevBeraternummer          (max. 7 Ziffern)
                              ├─ datevMandantennummer        (max. 5 Ziffern)
                              ├─ wirtschaftsjahrBeginnMonat  (Standard 1 = Januar)
                              ├─ kassenkontoNummer           (Standard "1000")
                              └─ bankkontoNummer             (Standard "1200")

Kassenzaehlung: stichtag, gezaehlterBestand, rechnerischerBestand, differenz,
                stueckelungJson, bemerkung, ausgleichBelegId
KassenbuchMonatsabschluss: jahr, monat, anfangsbestand, endbestand, Summen,
                erste/letzte laufende Nummer, Hash der Protokollkette
EhegattengehaltZahlung: monat (eindeutig), zahlweg, datum, betrag,
                beleg (leer = überwiesen), erfasstVon, erfasstAm
BelegAnhang: beleg, originalDateiname, gespeicherterDateiname, mimeType,
                dateiHash, hochgeladenAm, hochgeladenVon
```

**Einheit des MwSt-Satzes.** Am Beleg und an seinen Positionen steht Prozent (`19`), an der Lieferantenrechnung (`LieferantGeschaeftsdokument.mwstSatz`) der Anteil (`0.19`), auch die KI liefert den Anteil. Umgerechnet wird nur über `util/MwstSatz` (`alsProzent`, `alsAnteil`). Ausnahme ist der `ZugferdExtractorService`: Die E-Rechnung liefert immer Prozent, er teilt deshalb selbst durch 100.

**Altbestand (Issue #577).** Bis zur Korrektur schrieb der Belegscanner 0,19 statt 19 an den Beleg. `MwstSatzNachlauf` berichtigt das bei jedem Start im Hintergrund (idempotent, abschaltbar mit `beleg.mwstsatz.nachlauf-on-start=false`):
- Nicht festgeschriebene Belege und ihre Positionen werden auf Prozent umgestellt, je Beleg mit einem Eintrag im Prüfprotokoll („Automatische Korrektur: …“, ohne Bearbeiter). Umgerechnet wird nur, was eindeutig ist: 0,07 → 7 und 0,19 → 19.
- Andere Werte zwischen 0 und 1 waren beim Speichern schon gerundet (10,7 % stand als 0,11 da). Sie bleiben, wie sie sind; ihre Beleg-IDs stehen bei jedem Start als „MwSt-Satz unklar, bitte prüfen“ im Log.
- Lieferantenrechnungen mit einem Satz ab 1 werden auf den Anteil umgestellt, auch genehmigte.
- Festgeschriebene Belege bleiben unverändert. Kassenbuch, Kassenbuch-PDF, Steuerberater-Liste und DATEV-Datei zeigen 0,07 und 0,19 trotzdem richtig als 7 und 19 % (ein früher gerundetes 0,11 erscheint als 11 %, auch wenn es 10,7 % war), eine Stornobuchung bekommt ihn in Prozent. Detaildialog und Belegliste zeigen dagegen den gespeicherten Wert, bei festgeschriebenen Altbelegen also weiter 0,19, wo das Kassenbuch 19 zeigt.
- Beträge ändern sich nie. Bei Mischbelegen kann der Firmenanteil (netto) mit dem falschen Satz gerechnet sein; dann steht „Firmenanteil netto bitte prüfen“ im Prüfprotokoll des Belegs und eine Warnung mit der Beleg-ID im Log.

Historische Migrationen (heute im Basis-Schema): **V302** (Beleg-Tabelle), **V303** (Sachkonto), **V307** (Standard-Sachkonten Handwerker), **V308** (Zahlungsart-Stammdaten), **V309** (Typen für Beleg+Sachkonto), **V310** (Privateinlage-Kategorie), **V312–V313** (Kostenstellen-Splits & KI-Vorschläge), **V318** (Anteile-Detail), **V319–V320** (Kasse-Einstellungen + Ehegattengehalt-Vereinfachung), **V372** (Kassenbuchungen und Export: neue `beleg`- und `kasse_einstellung`-Spalten, Backfill der Zahlungsart-Werte auf Klartext). Danach **V491** (Projekt am Belegkosten-Anteil, Zahlungsart „Privat bezahlt“, `ehegattengehalt_zahlung`, `beleg_anhang`; vorhandene Buchungen bleiben unverändert) und **V492** (`beleg.bezahlt`, `bezahlt_am`, `bezahlt_dokument_id`: Zahlstand ohne eigenes Lieferanten-Dokument; alte Belege bleiben leer). Neue Änderungen kommen als eigene Migration nach `db/postgresql/migration/` (ab V407).

---

## 8. Zahlungsart-Mapping

Die KI liest am Beleg einen Rohcode (`ki_zahlungsart`), die Stammdaten-Tabelle `zahlungsart` kennt dagegen feste Klartext-Bezeichnungen. `ZahlungsartMapper` (statische Utility-Klasse, kein Spring-Bean) ist die **einzige** Stelle, die zwischen KI-Code, Stammdaten-Bezeichnung, Belegkategorie und Bezahlt-Status vermittelt:

| KI-Code | Stammdaten-Bezeichnung | BelegKategorie | gilt als bezahlt |
|---|---|---|---|
| `BAR` | Bar | KASSE_AUSGABE / KASSE_EINNAHME | ja |
| `EC`, `EC_KARTE`, `GIROCARD` | EC-Karte | BANK | ja |
| `UEBERWEISUNG` | Überweisung | BANK | nein |
| `SEPA_LASTSCHRIFT`, `LASTSCHRIFT` | Lastschrift | BANK | nein |
| `KREDITKARTE` | Kreditkarte | KREDITKARTE | ja |
| `PAYPAL` | PayPal | BANK | ja |
| `AMAZON_PAY` | Online-Zahlung (auch von Hand gewählt) | BANK | ja |
| `VORAUSKASSE` | Überweisung | BANK | ja |
| `RECHNUNG` | Rechnung | SONSTIGER_BELEG | nein |
| `SCHECK` | Scheck | BANK | nein |
| `PRIVAT_BEZAHLT` | Privat bezahlt (V491) | SONSTIGER_BELEG | ja |
| `SONSTIGE`, leer, unbekannt | `null` | `null` | nein |

**Bezahlt oder offen bei Belegen mit Lieferant.** Die Auswahl im Prüf-Fenster (`zahlungsstatus` BEZAHLT/OFFEN) gilt immer, auch bei Belegen ohne erkannte Art. Kommt keine Auswahl, gilt die Rechnung beim Anlegen (also beim ersten Prüfen) als bezahlt, wenn
- sie aus der Kasse bezahlt ist (`KASSE_AUSGABE`),
- ihre Zahlungsart laut Tabelle als bezahlt gilt,
- die KI „bereits gezahlt“ gelesen hat und niemand die Zahlungsart geändert hat, oder
- der Lieferant auf „Zahlung im Voraus“ steht.

Sonst ist sie offen. Damit das Prüf-Fenster diese Regeln nicht mit seiner eigenen Vorbelegung überschreibt, nennt `zahlstandVorschlag` das Ergebnis samt Grund (`ScanZahlstand`), dieselbe Quelle wie beim Anlegen und für `platz`. Eine gespeicherte oder gesendete Wahl geht immer vor.

**Rechnung schon per E-Mail da:** Wird der Beleg geprüft und gilt er als bezahlt (Auswahl, bar oder Kassenbon), übernimmt die vorhandene Rechnung „bezahlt“ samt Datum, mit Eintrag im Verlauf (`DoppelZahlung`). Das gilt auch für genehmigte Rechnungen, deren übrige Werte bleiben. Voraussetzung: noch offen, voller Betrag gleich, kein Mischbon.

- **Nur bei einer echten Änderung:** Übertragen wird, wenn der Beleg die Zahlung durch genau dieses Speichern neu belegt (gerade geprüft, von offen auf bezahlt gestellt, Betrag, Nummer oder Aufteilung korrigiert). Hat jemand die Rechnung von Hand wieder geöffnet, bezahlt sie eine Notiz nicht erneut, auch wenn „bezahlt“ mitgesendet wird.
- **Auf offen zurückgesetzt wird nie.** Stellt jemand den Beleg auf „noch nicht“, bleibt die Rechnung bezahlt; `vorhandenesDokument.bezahlt` sagt es dem Fenster.
- **Die Auswahl steht am Beleg** (`beleg.bezahlt`, `bezahlt_am`), solange er kein eigenes Lieferanten-Dokument hat. Sobald eins entsteht, zählt nur noch dessen Zahlstand und die Felder am Beleg werden leer (`BelegZahlstand`).
- **Gleichzeitiges Speichern:** Die vorhandene Rechnung wird vorher gesperrt und neu geladen. Wer sie im selben Moment in den Offenen Posten bezahlt, verliert seinen Betrag nicht.

**Gezahlter Betrag:** Setzt das Prüfen eine Rechnung auf bezahlt, trägt es auch den gezahlten Betrag ein, sonst rechnete die Erfolgsanalyse bei Skonto mit dem vollen Betrag. Bar und Kassenbon: voller Betrag. Sonst der Vorschlag zum Zahldatum (mit Skonto, solange die Frist läuft); nennt die Rechnung Skonto, zeigen die Offenen Posten „Betrag bestätigen“. Ein schon eingetragener Betrag bleibt.

**Zahldatum:** Wird „bezahlt“ ohne Datum gewählt, zählt bei Kassen-Ausgaben und Zahlungsarten, die laut Tabelle als bezahlt gelten (Bar, EC-Karte …), das Belegdatum, sonst der heutige Tag. Setzt das Programm „bezahlt“ selbst (Handy, KI), ist es immer das Belegdatum; wird das beim Prüfen korrigiert, geht das Zahldatum mit.

`zuStammdaten` akzeptiert zusätzlich die Klartext-Bezeichnungen selbst („Bar“, „Überweisung“, …) und gibt sie unverändert zurück — der Mapper ist damit auch für bereits migrierte Werte idempotent. Die Backfill-`CASE`-Anweisung aus V372 spiegelt exakt diese Tabelle; ändert sich das Mapping, muss `ZahlungsartMapper` **und** eine neue Migration angepasst werden, nie nur eine Seite.

---

## 9. Frontend (PC)

| Ort unter `react-pc-frontend/src/` | Zuständigkeit |
|---|---|
| `pages/KasseSeite.tsx`, `features/kasse/` | Seite „Kasse“: Kennzahlen, Hinweise, Kassenbuch; `buchen/` (sechs Vorgänge), `zaehlen/`, `abschluss/`, `gehalt/` |
| `pages/BelegeSeite.tsx`, `features/belege/` | Seite „Belege“: „Noch zu prüfen“, „Kassenbons“; `pruefen/` ist das gemeinsame Prüf-Fenster beider Seiten |
| `pages/BelegeKasseWeiterleitung.tsx` | alte Adresse `/belege-kasse` |
| `components/kasse/` | Kassen-Einstellungen, Anleitung, Fenster „Für den Steuerberater“, Vorschlagskarte |

Gemeinsam genutzte Typen (`Beleg`, `Sachkonto`, `Zahlungsart`, `BelegKategorie`, …) liegen zentral in `react-pc-frontend/src/types.ts`. Eigene Tastenkürzel hat die Kasse nicht.

---

## 10. Häufige Fehler & Diagnose

| Symptom | Ursache | Lösung |
|---------|---------|--------|
| Meldung, dass der Kassenbestand unter den Mindestbestand fallen würde | `KasseUnterdeckungException` aus `KasseSaldoService` | Vorher „Geld von der Bank geholt“ oder „Eigenes Geld eingelegt“ buchen – mit dem echten Betrag |
| Buchung wird abgelehnt, Monat ist abgeschlossen | `KassenbuchSchreibschutz` | Bargeld im laufenden Monat buchen; falsche Buchungen stornieren |
| „<Monat> abschließen“ geht nicht | Monat noch nicht vorbei, Vormonat offen, ungeprüfte Belege oder Belege ohne Datum | Hinweise in der Vorschau abarbeiten |
| Ehegattengehalt wird angemahnt, obwohl gezahlt | Für den Monat gibt es keinen Eintrag, oder die Lohnbuchung wurde storniert | Übergabe oder Überweisung unter „Kasse“ bestätigen; Stand: `SELECT monat, zahlweg, beleg_id FROM ehegattengehalt_zahlung;` |
| „Ein Konto gibt es nur bei Bargeld.“ | Konto bei Karte, Überweisung usw. geschickt | Konto weglassen; der Steuerberater bucht diese Belege vom Kontoauszug |
| „Konto … fehlt – bitte in den Stammdaten anlegen“ | Standardkonto (z. B. 1200, 1800, 1810, 8400) gelöscht oder nie angelegt | Konto über `POST /api/buchhaltung/sachkonten` anlegen (keine eigene Seite im Programm) |
| Export-PDF leer | Falscher Monat oder keine validierten Belege | Status der Belege prüfen (`NEU` zählt nicht) |

---

## 11. Weiterführende Docs

- [KASSE_ANLEITUNG.md](KASSE_ANLEITUNG.md) – kurze Bedienungsanleitung für die Seite „Kasse“
- [GOBD_COMPLIANCE.md](GOBD_COMPLIANCE.md) – Unveränderbarkeit & Audit-Trail aller Belege
- [ZAHLUNGSVERKEHR.md](ZAHLUNGSVERKEHR.md) – Bankkonto-Zahlungen & offene Posten
- [DOKUMENTEN_LIFECYCLE.md](DOKUMENTEN_LIFECYCLE.md) – Eingangsbelege & KI-Erkennung
- [API_REFERENZ.md](API_REFERENZ.md) – REST-Endpoints aller Module

📖 *Zurück zum [Doku-Index](README.md)*
