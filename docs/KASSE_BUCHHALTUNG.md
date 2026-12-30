# Kasse & Buchhaltung (Doppik-Variante A)

> **Zielgruppe:** Inhaber, Buchhalter, Steuerberater.
> **Modul:** Finanzen & Controlling › Buchhaltung › **Belege & Kasse**, Reiter **„Kassenbuch“** (Pfad: `/belege-kasse`).
> **Stand:** Oktober 2026. Die Kasse entstand in den Migrationen V302–V320 und wurde in V372 um Kassenbuchungen und DATEV-Export erweitert; alle diese Migrationen stecken heute im Basis-Schema `db/postgresql/basis/V1__basis_schema.sql`.

Das Kasse-Modul ist das doppisch geführte Bar-Kassenbuch des Handwerksbetriebs. Es führt jede Bar-Bewegung als Beleg mit Soll-/Haben-Buchung, verhindert, dass der Bar-Bestand unter den Mindestbestand fällt, schließt Monate lückenlos ab und stellt monatlich ein steuerberater-fertiges Paket bereit (Kassenbuch als PDF, DATEV-Buchungsstapel, Eingangsrechnungen, Belegdateien).

Die Seite „Belege & Kasse“ hat vier Reiter: **„Eingang (Validierung)“** (Handy-Scans prüfen, ohne schon beim Lieferanten abgelegte Lieferscheine), **„Alle Belege“**, **„Kassenbuch“** und **„Auswertung“**. Im Seitenkopf stehen „Neu laden“, im Kassenbuch zusätzlich „Monats-Export (PDF)“, dazu **„Für den Steuerberater“** und **„Beleg hochladen“**. Eine Kurzanleitung für Anwender steht in [KASSE_ANLEITUNG.md](KASSE_ANLEITUNG.md) und im Programm unter „So funktioniert die Kasse“ › „Mehr dazu“.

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

Nur Belege im Status `VALIDIERT` zählen mit (Status: `NEU` = frisch gescannt oder hochgeladen, `VALIDIERT` = geprüft, `VERWORFEN` = ausgeblendet, z. B. doppelt gescannt). Die zentrale Berechnung liegt in `KasseSaldoService.berechneAktuellenSaldo()` bzw. `berechneSaldoBis(stichtag)` – andere Services dürfen die Saldo-Mathematik **nicht** selbst nachbauen, sondern müssen den Service aufrufen.

### Saldo-Validierung

Vor jeder Buchung, die den Saldo senkt, rechnet `KasseSaldoService.projiziereSaldo(...)` den neuen Bestand vorab aus. Liegt er unter dem **Mindestbestand** (`KasseEinstellung.mindestbestand`, Standard 0 €, einstellbar unter „Mindestbestand der Kasse“), wirft `assertSaldoMindestensMindestbestand` eine `KasseUnterdeckungException` – das Frontend zeigt eine Meldung, der Beleg wird nicht gespeichert. Belege im Status `NEU` werden nicht geprüft, weil sie noch nicht zählen.

Buchungen in einem bereits abgeschlossenen Monat lehnt `KassenbuchSchreibschutz` ab (siehe Abschnitt 5).

---

## 2. Neue Buchung — sechs Kacheln

Der Button **„Neue Buchung“** im Reiter „Kassenbuch“ öffnet sechs Kacheln. Jede Kachel steht für einen Vorgang, den ein Handwerksbetrieb bar erledigt. Alle sechs laufen über denselben Backend-Pfad `KassenbuchungService.buche(...)` (`POST /api/buchhaltung/kassenbuch/buchungen`, `multipart/form-data`, Teil `daten` mit den Feldern, optionaler Teil `datei` mit dem Belegfoto).

| Kachel im Programm (`KassenbuchungDto.Art`) | Kategorie | Quelle | Sachkonto | Beleg |
|---|---|---|---|---|
| „Geld eingenommen“ – Kunde hat bar bezahlt (`GELD_EINGENOMMEN`) | KASSE_EINNAHME | QUITTUNG | im Programm Pflicht; ohne Angabe „8400 Erlöse 19 %“ | Quittung-PDF |
| „Geld ausgegeben“ – bar bezahlt (`GELD_AUSGEGEBEN`, mit Datei) | KASSE_AUSGABE | SCAN | Pflicht („Wofür?“) | hochgeladene Datei (JPG, PNG, WEBP, HEIC, PDF, max. 25 MB) |
| „Geld ausgegeben“ mit „Kein Beleg vorhanden“ | KASSE_AUSGABE | EIGENBELEG | Pflicht | Ersatzbeleg-PDF, MwSt zwingend 0 %, Grund Pflicht |
| „Geld von der Bank geholt“ (`VON_BANK_GEHOLT`) | KASSE_EINNAHME | TRANSFER | „1200 Bank-Kassen-Umbuchung“ | Ersatzbeleg-PDF |
| „Geld zur Bank gebracht“ (`ZUR_BANK_GEBRACHT`) | KASSE_AUSGABE | TRANSFER | „1200 Bank-Kassen-Umbuchung“ | Ersatzbeleg-PDF |
| „Eigenes Geld eingelegt“ (`EIGENES_GELD_EINGELEGT`) | PRIVATEINLAGE | TRANSFER | `KasseEinstellung.privateinlageSachkonto`, sonst „1810 Privateinlage“ | Ersatzbeleg-PDF |
| „Geld privat entnommen“ (`GELD_PRIVAT_ENTNOMMEN`) | PRIVATENTNAHME | TRANSFER | „1800 Privatentnahme“ | Ersatzbeleg-PDF |

Weitere Regeln aus `KassenbuchungService`:

- Betrag positiv, höchstens zwei Nachkommastellen; MwSt nur 0, 7 oder 19 %. Bank-, Privat- und Ersatzbeleg-Buchungen haben immer 0 % MwSt.
- „Von wem?“ / „An wen?“ (`gegenpartei`) höchstens 120 Zeichen.
- Nur bei „Geld eingenommen“ lässt sich eine Kundenrechnung wählen („Zu welcher Rechnung?“); sie wird dann automatisch als bezahlt markiert.
- Eine Baustelle oder Kostenstelle gibt man hier nicht an. Die Ausgabe steht danach unter Bestellungen: mit Lieferant in der Kette, ohne hinter „Belegkosten zuordnen“ ([BESTELLWESEN.md](BESTELLWESEN.md), Abschnitt 7.5).
- Fehlt ein Standardkonto (z. B. 1200), antwortet das Backend „Konto … fehlt – bitte in den Stammdaten anlegen“.

Die Spalte `quelle` (`beleg.quelle`) hält fest, wie der Beleg entstanden ist: `SCAN` = fotografiert oder hochgeladen, `QUITTUNG` = vom Programm erzeugte Kundenquittung, `EIGENBELEG` = vom Programm erzeugter Ersatzbeleg, `TRANSFER` = Bank↔Kasse oder privat, ohne Fremdbeleg. Jede Kachel legt sofort einen validierten Beleg mit Belegdatei an — auch eine Buchung ohne Fremdbeleg bekommt so ihre eigene Datei und einen Fingerabdruck (SHA-256, `dateiHash`).

Der Endpoint `POST /api/buchhaltung/umbuchungen` (`BelegBuchhaltungController.createUmbuchung`) bleibt erhalten, ist für die vier Kassenbewegungen (Bank↔Kasse, Privateinlage, Privatentnahme) aber nur noch ein **Alias**: Er übersetzt seine Anfrage in einen Aufruf von `KassenbuchungService.buche` und ändert an Statuscodes oder Antwortform nichts. Bank- und Kreditkartenbuchungen (keine Kassenbewegungen) laufen weiterhin über `BelegUmbuchung`.

Auth: Session-Cookie (PC-Frontend) oder `?token=…` (Mobile) – delegiert an `BelegZugriff.aufrufer()`.

### Shortcuts (weiterhin bestehend)

Neben den sechs Kacheln bleiben die Schnellbuchungen unter `/api/buchhaltung/kasse/*` (siehe `KasseShortcutController`) erhalten:

| Shortcut | Endpoint | Wirkung |
|----------|----------|---------|
| Bank-Abhebung | `POST /bank-abhebung` | Bargeld vom Bankkonto in die Kasse (zählt **nicht** als Privateinlage) |
| Privateinlage | `POST /privateinlage` | Inhaber legt Bar aus dem Privaten in die Firma; nutzt auch der Buchungsdialog, wenn vor einer Ausgabe Geld fehlt („Privateinlage vor Buchung“) |
| Privatentnahme | `POST /privatentnahme` | Inhaber entnimmt Bar fürs Private |
| Lohn-Zahlung | `POST /lohn-zahlung` | Lohn aus der Kasse zahlen; bei Unterdeckung wird automatisch eine Privateinlage vorgeschaltet |
| Saldo abfragen | `GET /saldo` | Aktueller Bar-Bestand und Mindestbestand |
| Einstellungen | `GET/PUT /einstellung` | Mindestbestand, Ehegattengehalt, DATEV-Stammdaten und Kontonummern (siehe Abschnitt 3, 4 und 7) |

---

## 3. Ehegattengehalt-Scheduler

Monatliche Auto-Buchung des Ehegattengehalts (siehe `EhegattengehaltSchedulerService`).

| Property | Wert |
|----------|------|
| Cron | `0 30 6 * * *` (täglich 06:30, `Europe/Berlin`); gebucht wird, sobald der eingestellte Tag erreicht ist |
| Sachkonto | hart `4120 Löhne & Gehälter` |
| Kostenstelle | bewusst **keine** – reine Buchhaltung |
| Idempotenz | `KasseEinstellung.letzteBuchungJahrmonat` pro `YYYY-MM` |
| Bar-Sicherung | Bei Saldo-Unterdeckung wird vorher automatisch eine Privateinlage gebucht |
| Glocke | `EHEGATTENGEHALT_FEHLT` (`service/benachrichtigung/EhegattengehaltBenachrichtigungen`, nur Admins): Automatik an, Stichtag erreicht und im laufenden Monat noch keine Kassen-Ausgabe auf 4120 – Text nennt den Grund (Person fehlt/inaktiv, kein Monatslohn, Konto fehlt, Buchung gescheitert, noch nicht gebucht), ohne Betrag. Verschwindet, sobald gebucht ist (auch von Hand) |

Konfiguriert wird der Scheduler im Reiter „Kassenbuch“ über das **Zahnrad** neben „Neue Buchung“ (Tooltip „Mindestbestand & Automatik einstellen“) → Fenster **„Kassen-Einstellungen“** → Abschnitt **„Ehegattengehalt-Automatik“**:

- „Jeden Monat automatisch buchen“ (an/aus)
- „Monatlicher Betrag“ (€)
- „Tag des Monats (1–28)“
- „Empfänger (Name)“
- Knopf „Jetzt einmalig auszahlen“ (bucht sofort über `POST /lohn-zahlung`)

Ziel: am Monatsende möglichst wenig Bar in der Kasse, ohne dass die Buchhaltung unter den Mindestbestand läuft.

---

## 4. Doppik (Variante A): Buchungssatz-Ableitung

Jeder validierte Beleg erhält automatisch einen Buchungssatz `Soll an Haben` (siehe `BuchungssatzAbleitung`). Variante A bedeutet: **Soll/Haben werden aus der Kombination `BelegKategorie + Sachkonto` abgeleitet**, der Anwender wählt nur das Sachkonto.

| Beleg-Kategorie | Soll (Aufwand/Aktiv) | Haben (Ertrag/Passiv) |
|-----------------|----------------------|------------------------|
| `KASSE_EINNAHME` | Kasse (1000) | gewähltes Ertrags-Sachkonto; bei „Geld von der Bank geholt“ Bank (1200) |
| `KASSE_AUSGABE` | gewähltes Aufwands-Sachkonto; bei „Geld zur Bank gebracht“ Bank (1200) | Kasse (1000) |
| `PRIVATEINLAGE` | Kasse (1000) | gewähltes Sachkonto, Standard 1810 Privateinlage |
| `PRIVATENTNAHME` | gewähltes Sachkonto, Standard 1800 Privatentnahme | Kasse (1000) |
| Lohn-Zahlung (Ehegatte) | 4120 Löhne & Gehälter | Kasse (1000) |

Fehlt bei einer Einnahme das Sachkonto, steht im Kassenbuch-PDF „Bank“, bei einer Ausgabe „?“ – so sieht man sofort, wo nachgepflegt werden muss.

Die Standard-Sachkonten (SKR03, handwerker-typisch, u. a. 8400, 8300, 1800, 1810, 1200, 4120) bringt das Basis-Schema mit. Eine eigene Seite zum Pflegen der Sachkonten gibt es nicht; neue Konten lassen sich nur über die API anlegen (`POST /api/buchhaltung/sachkonten`, `PUT /api/buchhaltung/sachkonten/{id}`, nur für Mitarbeiter mit Scan-Recht für Belege).

### Kontonummern für den DATEV-Export

Für den DATEV-Buchungsstapel reicht eine Bezeichnung wie „1000 Kasse“ nicht — DATEV braucht reine Kontonummern. Dafür gibt es `BuchungssatzAbleitung.ableitenKonten(beleg, einstellung)`: Sie liefert ein `Konten`-Record mit `sollKontoNr` und `habenKontoNr`, abgeleitet aus `BelegKategorie`, `beleg.quelle` und dem gewählten Sachkonto. Fehlt bei einer Privatbuchung das Sachkonto, nimmt der Export 1810 (Einlage) bzw. 1800 (Entnahme). Die Methode `ableiten(...)` (Soll/Haben als Klartext-Labels, für das Kassenbuch-PDF) bleibt davon unberührt.

Kassen- und Bankkontonummer stehen nicht fest im Code, sondern in `KasseEinstellung.kassenkontoNummer` (Standard „1000“) und `.bankkontoNummer` (Standard „1200“) — beide sind in den Kassen-Einstellungen unter „Für den Steuerberater“ („Kassenkonto“, „Bankkonto“) änderbar.

Der DATEV-Writer (`KasseDatevExportService`, unabhängig vom Lohn-Export `DatevExportService`) schreibt für jede Zeile immer das Soll/Haben-Kennzeichen `S`. Die Richtung steckt nicht im Kennzeichen, sondern in der Reihenfolge der Konten: Das erste Konto der Zeile (`ableitenKonten(...).sollKontoNr()`) steht im Soll, das zweite (`.habenKontoNr()`) im Haben.

### Kostenstellen

„Belege & Kasse“ kennt nur das Sachkonto. Kostenstelle und Projekt ordnet man unter Bestellungen zu, auch bei festgeschriebenen Belegen:

- **Ohne Lieferant** hängt die Kostenstelle am Beleg: eine allein als `beleg.kostenstelle`, mehrere als `BelegKostenstellenAnteil` (Prozent oder fester Betrag). `BelegkostenZuordnung` prüft: höchstens 100 % und höchstens der zu buchende Nettobetrag. Kassen-Umbuchungen bekommen keine Kostenstelle.
- **Mit Lieferant** hängt sie am Lieferanten-Dokument (`LieferantDokumentProjektAnteil`). Bekommt ein Beleg später einen Lieferanten, ziehen seine Anteile dorthin um (`BelegKostenUmzug`).

Die KI trägt bei hoher Sicherheit nur das Sachkonto selbst ein, die Kostenstelle ist immer ein Vorschlag. Das Steuerberater-Paket liest die Kostenstelle vom Beleg oder vom Lieferanten-Dokument (`KostenstellenFuerExport`), Projekte gehen nicht mit.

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
- im Zeitraum ungeprüfte Belege liegen,
- Belege kein Datum haben.

Vor dem Abschluss zeigt das Kassenbuch eine vorläufige Position in Klammern, danach die feste Nummer.

### Storno

Falsch gebuchte, festgeschriebene Belege werden **storniert** (`POST /api/buchhaltung/kassenbuch/belege/{id}/storno`, Fenster „Buchung stornieren“ mit Grund): Eine Gegenbuchung im laufenden Monat hebt den Betrag auf. Das Original bleibt sichtbar und trägt im Kassenbuch die Markierung „Storniert“, die neue Zeile „Gegenbuchung“ (`stornoFuerBelegId`, `storniertDurchBelegId`, `storniertAm`, `stornoGrund`). So verlangt es § 146 Abs. 4 AO. Noch nicht geprüfte Belege lassen sich stattdessen „verwerfen“ (Status `VERWORFEN`, z. B. „Doppelt gescannt“).

Steht der Beleg mit Lieferant in den Bestellungen, geht sein Dokument beim Storno samt Zuordnung der Kosten heraus, damit nur die Neubuchung zählt. Kam das Dokument auch per E-Mail, bleibt es mit seiner Zuordnung und verliert nur die Verbindung zum Beleg. Beides steht im Verlauf, mit jeder entfernten Kostenstelle, jedem Projekt und dem Betrag („… samt Zuordnung der Kosten: Fuhrpark 60,00 €, Werkstatt 40,00 €.“). Ist die Rechnung genehmigt oder der Lieferschein reklamiert, wird nichts storniert (409 mit dem Hinweis, was zuerst zu tun ist). Die Gegenbuchung bekommt nie ein eigenes Dokument.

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

Über den Knopf **„Für den Steuerberater“** im Seitenkopf von „Belege & Kasse“ lässt sich für einen Monat ein ZIP-Paket erzeugen (`SteuerberaterExportService.erzeugeZip`, `GET /api/buchhaltung/steuerberater/paket?jahr=&monat=&trotzdem=`, Dateiname `JJJJ-MM_Kasse_<Firma>.zip`). Im Fenster wählt man Monat und Jahr; danach „Paket erstellen“ (Download) oder „Per E-Mail an den Steuerberater“. Das Paket enthält fünf Bausteine:

| Datei | Inhalt |
|---|---|
| `01_Kassenbuch_<JJJJ-MM>.pdf` | das Kassenbuch als PDF (`BelegeKasseExportPdfService`), je Zeile Datum, Beleg-Nr., Buchungstext, Sachkonto, Betrag und Bestand danach |
| `02_Buchungen_DATEV_<JJJJ-MM>.csv` | der DATEV-Buchungsstapel (EXTF 700) aus `KasseDatevExportService` |
| `03_Eingangsrechnungen_<JJJJ-MM>.csv` | Nr, Datum, Lieferant, Netto, MwSt, Brutto, Konto, Kostenstelle, Zahlungsart, bezahlt am / offen |
| `04_Belege/` | die Originaldateien, benannt nach laufender Nummer, Belegdatum und Lieferant |
| `LIESMICH.txt` | Klartext-Erklärung, was in welcher Datei steht, Kontenrahmen, Kassen-/Bankkonto, Hinweis auf die Verfahrensdokumentation |

**Vorprüfung.** Vor dem Export prüft `SteuerberaterExportService.pruefe`, ob im Monat Belege ohne Sachkonto oder ohne Zahlungsart stecken (Bank- und Privatbewegungen brauchen keine Zahlungsart) und ob eine Kassen-Einnahme oder -Ausgabe einen anderen MwSt-Satz als 0, 7 oder 19 % trägt („MwSt-Satz prüfen“). Ein leerer Satz wird nicht gemeldet, Privat- und Umbuchungen sind ausgenommen. Festgeschriebene Belege mit z. B. 16 oder 20 % lassen sich nicht mehr ändern und werden deshalb bei jedem Export ihres Monats erneut gemeldet („Trotzdem erstellen“). `GET /api/buchhaltung/steuerberater/vorpruefung` liefert die Liste der offenen Punkte und ob Berater- oder Mandantennummer fehlen; das Fenster zeigt sie mit Link zum Beleg („… Belege sind noch nicht fertig geprüft.“). `GET /paket` antwortet bei offenen Punkten mit HTTP 409, solange nicht `trotzdem=true` gesetzt ist (Knopf „Trotzdem erstellen“). Bei einem Export trotz offener Punkte bleibt das fehlende Konto bzw. der Steuerschlüssel in der CSV leer, und der Buchungstext bekommt das Präfix „PRÜFEN: “. Fehlende Berater- oder Mandantennummer blockieren den Export nicht.

**Bewusst nicht dabei: Bank- und Kreditkartenbuchungen.** Das Programm kennt keine Bankumsätze — die holt sich der Steuerberater weiterhin selbst vom Kontoauszug. Ob und wann eine Eingangsrechnung bezahlt wurde, steht trotzdem in Datei 03, damit beim Abgleich nichts fehlt.

Daneben gibt es im Reiter „Kassenbuch“ den Knopf **„Monats-Export (PDF)“** (Fenster „Kassenbuch-Export (Steuerberater)“), der nur das Kassenbuch-PDF eines Monats erzeugt.

Die Oberfläche zeigt im Reiter „Kassenbuch“ eine fortlaufende Journal-Tabelle (Nr., Datum, Was, Beleg, Einnahme, Ausgabe, Bestand danach) mit Anfangsbestand, Summen und „Bestand am Ende“ statt der früheren T-Konto-Darstellung. Zeitraum-Schnellwahl: „Dieser Monat“, „Letzter Monat“, „Dieses Jahr“. Die Suche blendet Zeilen aus; Summen und Bestände gelten weiter für den ganzen Zeitraum.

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
 ├─ kostenstellenAnteile   : BelegKostenstellenAnteil (wie kostenstelle, bei mehreren)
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
                              ├─ letzteBuchungJahrmonat      (Idempotenz-Lock)
                              ├─ datevBeraternummer          (max. 7 Ziffern)
                              ├─ datevMandantennummer        (max. 5 Ziffern)
                              ├─ wirtschaftsjahrBeginnMonat  (Standard 1 = Januar)
                              ├─ kassenkontoNummer           (Standard "1000")
                              └─ bankkontoNummer             (Standard "1200")

Kassenzaehlung: stichtag, gezaehlterBestand, rechnerischerBestand, differenz,
                stueckelungJson, bemerkung, ausgleichBelegId
KassenbuchMonatsabschluss: jahr, monat, anfangsbestand, endbestand, Summen,
                erste/letzte laufende Nummer, Hash der Protokollkette
```

**Einheit des MwSt-Satzes.** Am Beleg und an seinen Positionen steht Prozent (`19`), an der Lieferantenrechnung (`LieferantGeschaeftsdokument.mwstSatz`) der Anteil (`0.19`), auch die KI liefert den Anteil. Umgerechnet wird nur über `util/MwstSatz` (`alsProzent`, `alsAnteil`). Ausnahme ist der `ZugferdExtractorService`: Die E-Rechnung liefert immer Prozent, er teilt deshalb selbst durch 100.

**Altbestand (Issue #577).** Bis zur Korrektur schrieb der Belegscanner 0,19 statt 19 an den Beleg. `MwstSatzNachlauf` berichtigt das bei jedem Start im Hintergrund (idempotent, abschaltbar mit `beleg.mwstsatz.nachlauf-on-start=false`):
- Nicht festgeschriebene Belege und ihre Positionen werden auf Prozent umgestellt, je Beleg mit einem Eintrag im Prüfprotokoll („Automatische Korrektur: …“, ohne Bearbeiter). Umgerechnet wird nur, was eindeutig ist: 0,07 → 7 und 0,19 → 19.
- Andere Werte zwischen 0 und 1 waren beim Speichern schon gerundet (10,7 % stand als 0,11 da). Sie bleiben, wie sie sind; ihre Beleg-IDs stehen bei jedem Start als „MwSt-Satz unklar, bitte prüfen“ im Log.
- Lieferantenrechnungen mit einem Satz ab 1 werden auf den Anteil umgestellt, auch genehmigte.
- Festgeschriebene Belege bleiben unverändert. Kassenbuch, Kassenbuch-PDF, Steuerberater-Liste und DATEV-Datei zeigen 0,07 und 0,19 trotzdem richtig als 7 und 19 % (ein früher gerundetes 0,11 erscheint als 11 %, auch wenn es 10,7 % war), eine Stornobuchung bekommt ihn in Prozent. Detaildialog und Belegliste zeigen dagegen den gespeicherten Wert, bei festgeschriebenen Altbelegen also weiter 0,19, wo das Kassenbuch 19 zeigt.
- Beträge ändern sich nie. Bei Mischbelegen kann der Firmenanteil (netto) mit dem falschen Satz gerechnet sein; dann steht „Firmenanteil netto bitte prüfen“ im Prüfprotokoll des Belegs und eine Warnung mit der Beleg-ID im Log.

Historische Migrationen (heute im Basis-Schema): **V302** (Beleg-Tabelle), **V303** (Sachkonto), **V307** (Standard-Sachkonten Handwerker), **V308** (Zahlungsart-Stammdaten), **V309** (Typen für Beleg+Sachkonto), **V310** (Privateinlage-Kategorie), **V312–V313** (Kostenstellen-Splits & KI-Vorschläge), **V318** (Anteile-Detail), **V319–V320** (Kasse-Einstellungen + Ehegattengehalt-Vereinfachung), **V372** (Kassenbuchungen und Export: neue `beleg`- und `kasse_einstellung`-Spalten, Backfill der Zahlungsart-Werte auf Klartext). Neue Änderungen kommen als eigene Migration nach `db/postgresql/migration/` (ab V407).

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
| `AMAZON_PAY` | Online-Zahlung | BANK | ja |
| `VORAUSKASSE` | Überweisung | BANK | ja |
| `RECHNUNG` | Rechnung | SONSTIGER_BELEG | nein |
| `SCHECK` | Scheck | BANK | nein |
| `SONSTIGE`, leer, unbekannt | `null` | `null` | nein |

**Bezahlt oder offen bei Belegen mit Lieferant.** Die Auswahl im Prüf-Fenster (`zahlungsstatus` BEZAHLT/OFFEN) gilt immer, auch bei Belegen ohne erkannte Art. Kommt keine Auswahl (Handy-Scan, KI), gilt die Rechnung beim Anlegen als bezahlt, wenn
- sie aus der Kasse bezahlt ist (`KASSE_AUSGABE`),
- ihre Zahlungsart laut Tabelle als bezahlt gilt,
- die KI „bereits gezahlt“ gelesen hat und niemand die Zahlungsart geändert hat, oder
- der Lieferant auf „Zahlung im Voraus“ steht.

Sonst ist sie offen. Eine von Hand gewählte „Online-Zahlung“ ohne KI-Code `AMAZON_PAY` gilt nicht als bezahlt.

**Zahldatum:** Wird „bezahlt“ ohne Datum gewählt, zählt bei Kassen-Ausgaben und Zahlungsarten, die laut Tabelle als bezahlt gelten (Bar, EC-Karte …), das Belegdatum, sonst der heutige Tag. Setzt das Programm „bezahlt“ selbst (Handy, KI), ist es immer das Belegdatum; wird das beim Prüfen korrigiert, geht das Zahldatum mit.

`zuStammdaten` akzeptiert zusätzlich die Klartext-Bezeichnungen selbst („Bar“, „Überweisung“, …) und gibt sie unverändert zurück — der Mapper ist damit auch für bereits migrierte Werte idempotent. Die Backfill-`CASE`-Anweisung aus V372 spiegelt exakt diese Tabelle; ändert sich das Mapping, muss `ZahlungsartMapper` **und** eine neue Migration angepasst werden, nie nur eine Seite.

---

## 9. Frontend (PC)

Die Seite ist `react-pc-frontend/src/pages/BelegeKasseEditor.tsx`; die Kasse ist auf mehrere Dateien unter `react-pc-frontend/src/components/kasse/` aufgeteilt:

| Datei | Zuständigkeit |
|---|---|
| `KassenbuchTab.tsx` | der Reiter „Kassenbuch“ (Erklärkasten, Knöpfe, Journal) |
| `KasseErklaerkasten.tsx`, `KasseAnleitungDialog.tsx` | „So funktioniert die Kasse“ und „Mehr dazu“ (Text identisch mit `docs/KASSE_ANLEITUNG.md`) |
| `KasseShortcuts.tsx` | Knopf „Neue Buchung“ und Zahnrad für die Einstellungen |
| `NeueBuchungDialog.tsx` | die sechs Kacheln aus Abschnitt 2 |
| `KasseEinstellungenDialog.tsx` | „Kassen-Einstellungen“: Mindestbestand, Ehegattengehalt-Automatik, „Für den Steuerberater“ (DATEV-Nummern, Wirtschaftsjahr, Kassen-/Bankkonto) |
| `KassenbuchJournal.tsx` | die Journal-Tabelle |
| `KassenbuchAbschlussLeiste.tsx` | „Kasse zählen“ und Monatsabschluss |
| `StornoDialog.tsx`, `VerwerfenDialog.tsx` | „Buchung stornieren“, „Beleg verwerfen“ |
| `SteuerberaterPaketDialog.tsx` | „Für den Steuerberater“ – ZIP-Paket |
| `BelegDetailModal.tsx` | der Prüfen-Dialog für einen einzelnen Beleg |
| `VorschlagsChip.tsx` | die KI-/Historie-Vorschlagskarte |

Gemeinsam genutzte Typen (`Beleg`, `Sachkonto`, `Zahlungsart`, `BelegKategorie`, …) liegen zentral in `react-pc-frontend/src/types.ts`. Eigene Tastenkürzel hat die Kasse nicht.

---

## 10. Häufige Fehler & Diagnose

| Symptom | Ursache | Lösung |
|---------|---------|--------|
| Meldung, dass der Kassenbestand unter den Mindestbestand fallen würde | `KasseUnterdeckungException` aus `KasseSaldoService` | Vorher „Geld von der Bank geholt“ oder „Eigenes Geld eingelegt“ buchen – mit dem echten Betrag |
| Buchung wird abgelehnt, Monat ist abgeschlossen | `KassenbuchSchreibschutz` | Im laufenden Monat buchen; falsche Buchungen stornieren |
| „<Monat> abschließen“ geht nicht | Monat noch nicht vorbei, Vormonat offen, ungeprüfte Belege oder Belege ohne Datum | Hinweise in der Vorschau abarbeiten |
| Scheduler bucht 2× | Theoretisch verhindert durch `letzteBuchungJahrmonat`; bei Test-Eingriff DB-Wert prüfen | `SELECT letzte_buchung_jahrmonat FROM kasse_einstellung;` |
| „Konto … fehlt – bitte in den Stammdaten anlegen“ | Standardkonto (z. B. 1200, 1800, 1810, 8400) gelöscht oder nie angelegt | Konto über `POST /api/buchhaltung/sachkonten` anlegen (keine eigene Seite im Programm) |
| Export-PDF leer | Falscher Monat oder keine validierten Belege | Status der Belege prüfen (`NEU` zählt nicht) |

---

## 11. Weiterführende Docs

- [KASSE_ANLEITUNG.md](KASSE_ANLEITUNG.md) – kurze Bedienungsanleitung für den Kassenbuch-Reiter (Kacheln, Kassensturz, Monatsabschluss)
- [GOBD_COMPLIANCE.md](GOBD_COMPLIANCE.md) – Unveränderbarkeit & Audit-Trail aller Belege
- [ZAHLUNGSVERKEHR.md](ZAHLUNGSVERKEHR.md) – Bankkonto-Zahlungen & offene Posten
- [DOKUMENTEN_LIFECYCLE.md](DOKUMENTEN_LIFECYCLE.md) – Eingangsbelege & KI-Erkennung
- [API_REFERENZ.md](API_REFERENZ.md) – REST-Endpoints aller Module

📖 *Zurück zum [Doku-Index](README.md)*
