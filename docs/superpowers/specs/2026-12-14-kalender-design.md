# Kalender: Überarbeitung, Geburtstage, Antwortfrist für Website-Anfragen, Wer-sieht-was

Stand: 14.12.2026 · Status: freigegeben (Brainstorming mit dem Nutzer), gegengelesen gegen origin/main 4546e1a94 · Umsetzung in zwei PRs nacheinander

> **Für die umsetzende Session:** Diese Spec ist eigenständig, du brauchst das ursprüngliche Gespräch nicht.
>
> - Arbeite nach `/fullstack-parallel` in einem eigenen Worktree unter `../ERP-worktrees/`, ausgehend von `origin/main`.
> - Lege diese Datei im ersten PR als `docs/superpowers/specs/2026-12-14-kalender-design.md` ab.
> - Die Zeilenangaben gelten für den Stand 4546e1a94. Prüfe sie vor dem Bauen nach.
> - Das Brainstorming ist erledigt. Rückfragen an den Nutzer stellst du nur, wenn der Code der Spec widerspricht.

## Ziel

Der PC-Kalender (`/kalender`) soll moderner, hochwertiger und intuitiver werden. Vorbild ist der Kalender in der Handy-Zeiterfassung, den der Nutzer gut findet. Dazu kommt Neues:

1. **Antwortfrist für Website-Anfragen.** Zu jeder Website-Anfrage entsteht automatisch ein Termin „Spätestens zurückmelden“. Er hat einen Link zur Anfrage und eine eigene Farbe in der Legende (Pink).
   - Die Frist („3–4 Werktage“) stellt man an einer Stelle ein.
   - Sie steht als Platzhalter im Mailtext der automatischen Anfragebestätigung.
2. **Geburtstage.**
   - Die Geburtstage der Mitarbeiter (Feld gibt es schon) stehen automatisch in jedem Kalender.
   - Kunden und Lieferanten-Ansprechpartner bekommen ein Geburtstagsfeld. Ihre Geburtstage erscheinen ebenfalls im Kalender.
   - Geburtstage bekommen eine eigene Farbe in der Legende (Indigo).
3. **Details für alles.** Jeder Eintrag lässt sich anklicken und zeigt seine Details, auch Urlaub, Krankheit und Feiertag. Das geht heute nicht.
4. **Wer sieht was.** Unter Einstellungen gibt es einen neuen Reiter „Kalender“. Dort legt man fest, wer welche Art von Einträgen sieht, etwa welche Abteilung Krankheiten sieht. Das bleibt so einfach wie möglich.

## Entscheidungen des Nutzers (14.12.2026)

| Frage | Entscheidung |
| --- | --- |
| Wer bekommt den Frist-Termin? | Alle aktiven Mitarbeiter, deren Abteilung das Recht `darfWebseitenAnfragenPushen` („Webseiten-Anfragen“) hat. Gibt es keine, wird er ein Firmentermin. |
| Was passiert nach der Antwort? | Ist die Anfrage beantwortet, wird der Termin automatisch als **erledigt** markiert und durchgestrichen angezeigt. Er wird nicht gelöscht. |
| Farben | Website-Anfrage **Pink/Fuchsia `#d946ef`**, Geburtstag **Indigo `#6366f1`**. Pink und Rot fallen als frei wählbare Terminfarben weg. Rot ist für Feiertage reserviert, auf dem Handy schon heute. |
| Geburtstag beim Kunden | **Ein Feld direkt am Kunden.** Kunden bekommen keine eigenen Ansprechpartner-Datensätze. Lieferanten-Ansprechpartner bekommen je ein eigenes Feld. |
| Sichtbarkeit | **Pro Art: „Alle“ oder „Nur diese Abteilungen“.** Admin und Geschäftsführung sehen immer alles. Jeder sieht seine eigenen Einträge. Wer Krankheit nicht sehen darf, sieht „Abwesend“. |
| Design | Gründliche Überarbeitung von Ansicht und Termin-Dialog: modern, hochwertig, schlicht. Firmenfarbe Rose/Slate, Lucide-Icons. |

## Ist-Stand (origin/main 4546e1a94)

Kürzel: `KP` = `src/main/java/org/example/kalkulationsprogramm`, `FE` = `react-pc-frontend/src`, `ZE` = `react-zeiterfassung/src`.

### Termine
- Die Entity ist `KP/domain/KalenderEintrag.java` (Tabelle `kalender_eintrag`, Teilnehmer in `kalender_eintrag_teilnehmer`).
- Felder:
  - `titel`, `beschreibung` (max. 2000), `datum`, `startZeit`, `endeZeit`, `ganztaegig`
  - `farbe` (Hex), `ersteller` (null = Firmentermin), `teilnehmer`
  - optionale Verknüpfung zu `projekt`, `kunde`, `lieferant`, `anfrage`
- Es gibt keine Art-Spalte, keine Serien und keine Mehrtages-Termine.
- `KP/service/KalenderService.java` regelt Sichtbarkeit und Bearbeitung:
  - Ersteller, Teilnehmer und Admin sehen den Termin; Firmentermine sehen alle.
  - Das Anlegen läuft über `erstellen(TerminDaten, KalenderBetrachter)` (ca. Z. 159).
  - Firmentermine darf nur ein Admin anlegen (`FIRMENTERMIN_NUR_ADMIN`).
- `KP/controller/KalenderController.java` (`/api/kalender`):
  - `GET ?von&bis` mit höchstens 100 Tagen;
  - `GET /mobile?token…` und `GET /mobile/tag`;
  - `GET/PUT/DELETE /{id}` und `POST`.
  - Das Handy fragt mit `admin=false` (ca. Z. 230).
- Die letzte Flyway-Migration ist **V468**, der Ordner `src/main/resources/db/postgresql/migration/`.

### Abwesenheiten
- Die Entity ist `KP/domain/Abwesenheit.java`, eine Zeile pro Tag und Mitarbeiter.
  - Felder: `typ` (`URLAUB`, `KRANKHEIT`, `FORTBILDUNG`, `ZEITAUSGLEICH`), `stunden`, `notiz`, `urlaubsantrag`.
  - Urlaubsanträge liegen in `KP/domain/Urlaubsantrag.java` mit `vonDatum`, `bisDatum` und `status`.
- `GET /api/abwesenheit/team?von&bis` (`KP/controller/AbwesenheitController.java` ca. Z. 117–154):
  - Liefert eine `Map` mit `id`, `datum`, `typ`, `stunden`, `mitarbeiterId`, `mitarbeiterName`.
  - Alle angemeldeten Nutzer sehen alles.
  - Krankheit wird für Unberechtigte zu `ABWESEND` (`sichtbarerTyp`, über `KP/service/GesundheitsdatenSichtService.java`). Am PC dürfen sie Admin, Geschäftsführung und Abteilungen mit `darfZeiterfassungSehen` sehen, auf dem Handy nur die Geschäftsführung.
- Feiertage kommen aus `GET /api/zeiterfassung/feiertage?jahr=`, Quelle ist `KP/service/FeiertagService.java` mit `istFeiertag(LocalDate)`.

### PC-Kalender
- `FE/pages/TerminKalender.tsx` hat **1474 Zeilen** in einer Datei. Die Logik liegt in `FE/pages/terminKalenderLogik.ts`, Tests in `TerminKalender.test.tsx` und `terminKalenderLogik.test.ts`.
- Ansichten: Monat, Woche, Tag. Alles ist selbst gebaut, ohne Kalender-Bibliothek.
- Bausteine in der Datei:
  - `HinweisEintrag` (ca. Z. 168) zeigt Abwesenheiten und Feiertage **nur zum Lesen, ohne Klick**.
  - `EventModal` (ca. Z. 953) ist der Termin-Dialog.
- Farben (Z. 101–127):

| Art | Farbe |
| --- | --- |
| Urlaub | `#0ea5e9` |
| Krankheit und Abwesend | `#64748b` |
| Fortbildung | `#10b981` |
| Zeitausgleich | `#f59e0b` |
| Feiertag | `#f43f5e` |

- Termine können aus 8 Farben wählen, darunter Rot `#dc2626` und Pink. Standard ist Violett `#7c3aed`.
- Der Zeit-Kalender (`FE/pages/ZeiterfassungKalender.tsx`, `FE/features/zeitkalender/AbwesenheitKarte.tsx`) nutzt **andere** Farben für Abwesenheiten.

### Handy-Kalender (Vorbild)
- Die Seite ist `ZE/pages/KalenderPage.tsx`, die Bausteine liegen in `ZE/features/kalender/`: `MonatsRaster`, `TagesSheet`, `TagesListe`, `TerminKarte`, `kalenderDaten.ts`, `typen.ts`, `icons.ts`, `useKalenderDaten.ts`.
- Das Detail für jede Art liegt in `ZE/pages/TerminDetailPage.tsx`.
- Der Aufbau:
  - Monatsraster im Apple-Stil, die Tageszahl im Kreis. Heute ist `bg-rose-600`, der gewählte Tag `bg-slate-900`.
  - Farbpunkte pro Tag, Wischen wechselt den Monat.
  - Ein Tipp auf einen Tag öffnet ein Bottom-Sheet mit Karten: Zeit, Farbbalken, Titel, Icon.
  - Die Legende steht unter dem Raster.
- Die Farben in `typen.ts` (Z. 53–61) sind dieselben wie am PC. Rot wird in `terminFarbe()` auf Violett umgebogen.
- Die Icons:

| Art | Icon |
| --- | --- |
| Urlaub | Plane |
| Krankheit | Stethoscope |
| Abwesend | UserX |
| Fortbildung | GraduationCap |
| Zeitausgleich | Clock |
| Feiertag | Flag |
| Termin | CalendarDays |

### Website-Anfragen und Mailtext
- Anfragen kommen über `POST /api/internal/anfrage` (`KP/controller/AnfrageFunnelController.java`) an. Verarbeitet werden sie in `KP/service/AnfrageFunnelService.verarbeiteFunnelAnfrage` (ca. Z. 70).
  - Der Dienst legt Kunde, `Anfrage` und `AnfrageNotiz` an, Autor ist `__SYSTEM_FUNNEL__`.
  - Nach dem Commit verschickt er die automatische Bestätigung über `KP/service/AnfrageBestaetigungVersandService.versendeBestaetigung`, Vorlage `WEBSITE_ANFRAGE_BESTAETIGUNG`.
  - Diese Mail wird als `Email` OUT mit `automatischeBestaetigung=true` gespeichert.
- Eine Anfrage gilt als „unbeantwortet“ nach `AnfrageRepository.findUnbeantworteteFunnelAnfragen(systemKennung)`. Die PC-Glocke nutzt dafür `BenachrichtigungService` (ca. Z. 414).
- Der Link zu einer Anfrage am PC ist `/anfragen?anfrageId=<id>`, in der Handy-App `/zeiterfassung/anfragen?id=<id>`.
- Die Mailvorlagen liegen in der Tabelle `email_text_template`. Platzhalter haben die Form `{{TOKEN}}`.
  - `KP/service/EmailTextTemplateService.render` setzt sie ein.
  - Den Kontext für die Anfragebestätigung baut `AnfrageBestaetigungVersandService.baueKontext` (ca. Z. 217).
  - Die Liste der Platzhalter für die Oberfläche steht in `KP/controller/EmailTextTemplateController.PLACEHOLDERS` (Z. 62–88).
  - Die Oberfläche ist `FE/pages/EmailTextvorlagenEditor.tsx` (`SAMPLE_CONTEXT` ca. Z. 84).
- Der Text „3 bis 4 Werktage“ steht **nur in der Live-Datenbank**, weil der Nutzer ihn über die Oberfläche geändert hat. Im Repo-Seed steht „1–2 Werktage“.
- Werktage werden nur privat in `KP/service/UrlaubsantragService.java` gerechnet: `werktageOhneFeiertage` (ca. Z. 560) und `istWerktag` (Z. 567).

### Kontakte
- `Mitarbeiter.geburtstag` (`LocalDate`) gibt es schon. Gepflegt wird es in `FE/features/mitarbeiter/PersoenlicheDatenFelder.tsx`.
- `KP/domain/Kunde.java` hat nur den Text `ansprechspartner` und **kein Geburtstagsfeld**.
  - Das Formular ist `FE/pages/Kundeneditor.tsx`, das DTO `KundeCreateRequestDto`.
  - Gesperrte oder anonymisierte Kunden erkennt man an `gesperrtAm` und `anonymisiertAm`.
- `KP/domain/LieferantAnsprechpartner.java` hat **kein Geburtstagsfeld**.
  - Der Dialog ist `FE/features/lieferanten/LieferantAnsprechpartnerDialog.tsx` mit `ansprechpartnerEntwurf.ts`.
  - Die API ist `/api/lieferanten/{id}/ansprechpartner`.

### Einstellungen und Rechte
- Die Seite `/einstellungen` ist nur für Admins. Sie besteht aus `FE/components/settings/SystemSetupConfigurator.tsx` (`TabId`, `TABS`, Render-Block) und den Bereichen in `FE/components/settings/sections/*`. Die Bausteine stehen in `settingsUi.tsx`.
- Einen Reiter „Kalender“ gibt es noch nicht.
- Kleine Einstellungen speichert `system_setting` über `KP/service/SystemSettingsService`. Vorbild ist `ZeiterfassungEinstellungService`.
- Rechte hängen an der Abteilung (`KP/domain/Abteilung.java`, Boolean-Flags) und am Flag `Mitarbeiter.istGeschaeftsfuehrer`. Geprüft wird in `KP/service/AbteilungsRechtPruefung` mit `adminOderAbteilungDarf` und `zugehoerigkeit()`.
- Endpunkte für das Handy werden in `KP/config/MobileApiPolicy.java` und `KP/config/SecurityConfig.java` freigegeben.

---

## Umsetzung: zwei PRs nacheinander

PR B baut auf PR A auf, denn beide bauen am selben Kalender-Frontend. Deshalb startet PR B erst, wenn PR A gemergt ist.

## PR A – Kalender-Überarbeitung am PC und Details für Abwesenheiten

### Backend
`GET /api/abwesenheit/team` bekommt ein eigenes DTO statt der `Map`, etwa `TeamAbwesenheitDto`. Es behält die bisherigen Felder und ergänzt diese:

| Feld | Typ | Bedeutung |
| --- | --- | --- |
| `zeitraumVon`, `zeitraumBis` | Datum | Der zusammenhängende Block: vom Urlaubsantrag, sonst aus lückenlos aufeinanderfolgenden Werktagen derselben Person und desselben sichtbaren Typs. |
| `urlaubsantragId` | Zahl oder `null` | |
| `antragStatus` | Text oder `null` | |
| `notiz` | Text oder `null` | **Nur** wenn der Typ im Klartext sichtbar ist. Bei `ABWESEND` (versteckte Krankheit) immer `null`. |

Die Krankheitsregel bleibt in PR A unverändert. Sie kommt weiter aus `GesundheitsdatenSichtService`. Die Antwort am Handy bleibt dabei verträglich, denn es kommen nur Felder dazu.

### Frontend PC
`FE/pages/TerminKalender.tsx` wird in `FE/features/kalender/` zerlegt. Das ist Teil des Umbaus und durch die dauerhafte Freigabe zum Auslagern gedeckt. Jede Komponente bleibt deutlich unter 300 Zeilen.

| Datei | Aufgabe |
| --- | --- |
| `kalenderArten.ts` | Die **eine** Quelle für Art, Farbe, Lucide-Icon und Bezeichnung, mit denselben Werten wie `ZE/features/kalender/typen.ts`. |
| `kalenderModell.ts` | Termine, Abwesenheiten und Feiertage werden zu einem Anzeigemodell. Abwesenheitstage derselben Person mit `zeitraumVon`/`bis` werden zu **einem durchgehenden Balken**. Übernimmt die Logik aus `terminKalenderLogik.ts`; die alte Datei wird gelöscht. |
| `KalenderKopf.tsx` | Monat und Jahr, Pfeile vor und zurück, Pille „Heute“, ein Umschalter Monat/Woche/Tag, ein Rose-Knopf „+ Termin“. |
| `MonatsAnsicht.tsx` | Die Tageszahl steht im Kreis wie am Handy. Wochenenden und Tage anderer Monate sind gedämpft. Einträge erscheinen als Chips mit Farbbalken links und Icon. Mehrtägiger Urlaub ist ein durchgehender Balken über die Tage. Bei Überlauf steht „+n weitere“ da, ein Klick darauf öffnet die Tagesliste. Der Feiertag steht neben der Tageszahl. |
| `WochenAnsicht.tsx`, `TagesAnsicht.tsx` | Ganztägiges (Abwesenheit, Feiertag, später Geburtstag und Frist) steht in einer Leiste oben, Termine im Stundenraster. Die Spaltenaufteilung bei Überschneidung bleibt erhalten. |
| `KalenderLegende.tsx` | Die Legende ist zugleich **Filter**. Ein Klick blendet eine Art ein oder aus, die Auswahl bleibt in `localStorage`. Ausgeblendete Arten sind deutlich als „aus“ erkennbar. |
| `EintragDetail.tsx` | Ein **Seitenpanel** (Sheet rechts) für **jede** Art, Tastatur und Escape inklusive. Was es je Art zeigt, steht unter der Tabelle. |
| `TerminDialog.tsx` | Neue Optik für den bisherigen `EventModal`, die Funktionen bleiben gleich. Die Farbauswahl ist ohne Rot und Pink, Standard bleibt Violett. Alte Termine mit Rot oder Pink werden wie am Handy als Violett angezeigt. |
| `TerminKalender.tsx` | Bleibt als schlanke Seitenhülle. |

Inhalt von `EintragDetail.tsx` je Art:
- **Termin:**
  - Datum, Uhrzeit oder „ganztägig“, Beschreibung, Teilnehmer, „Erstellt von“.
  - Links zu verknüpftem Projekt, Kunden, Lieferanten oder Anfrage.
  - Knöpfe „Bearbeiten“ (öffnet `TerminDialog`) und „Löschen“ nach Lösch-UX, nur bei `darfBearbeiten`.
- **Urlaub, Fortbildung, Zeitausgleich, Krankheit oder Abwesend:**
  - Person, Zeitraum von–bis, Anzahl Werktage im Block, Status des Antrags, Notiz.
  - Link „Urlaubsanträge öffnen“ (`/urlaubsantraege`), nur wenn der Nutzer das Recht hat.
  - Bei „Abwesend“ nur Person und Zeitraum.
- **Feiertag:** Name, ganzer oder halber Tag.

Weitere Punkte:
- `AbwesenheitKarte.tsx` im Zeit-Kalender nutzt jetzt `kalenderArten.ts`. Damit gelten überall dieselben Farben.
- Design-Regeln:
  - Skill `handwerkerprogramm-design`, vorher `ui-consistency:finding-patterns` und `ui-consistency:planning`.
  - Vorhandene Bausteine aus `FE/components/ui` wiederverwenden: Sheet, InfoButton, DatePicker, SearchableSelect.
  - Keine aufwendigen Animationen, Leistung geht vor.
- Toter Code wird gelöscht: `HinweisEintrag`, doppelte Farbkonstanten, `terminKalenderLogik.ts` mit dem dazugehörigen Test, sobald alles umgezogen ist.

### Tests PR A
- **Backend:** `AbwesenheitControllerTest` bzw. ein Service-Test.
  - Der Zeitraum wird aus dem Antrag und aus Folgetagen gebildet.
  - `notiz` ist bei `ABWESEND` `null`.
- **Frontend Vitest:**
  - `kalenderModell`: Balken über das Wochenende und über den Monatswechsel, Filter.
  - `EintragDetail` je Art.
  - `KalenderLegende`: Filter an und aus, Wert in `localStorage`.
- **Playwright** mit `page.route`-Mocks: Urlaub anklicken öffnet das Panel mit Zeitraum, der Legenden-Filter blendet aus, ein Termin lässt sich anlegen. Dazu die Design-Prüfung nach `PRUEFUNG.md` in drei Größen.

---

## PR B – Antwortfrist, Geburtstage, Reiter „Kalender“ mit Wer-sieht-was

### Datenbank (Flyway ab V469, Nummer vor dem Bauen gegen origin/main prüfen)
```sql
ALTER TABLE kunde ADD COLUMN geburtstag DATE NULL;
ALTER TABLE lieferant_ansprechpartner ADD COLUMN geburtstag DATE NULL;
ALTER TABLE kalender_eintrag ADD COLUMN art VARCHAR(30) NOT NULL DEFAULT 'TERMIN'; -- TERMIN | ANFRAGE_FRIST
ALTER TABLE kalender_eintrag ADD COLUMN erledigt_am TIMESTAMP NULL;

CREATE TABLE kalender_sichtregel (
  art VARCHAR(40) PRIMARY KEY,          -- URLAUB | KRANKHEIT | FORTBILDUNG_ZEITAUSGLEICH | GEBURTSTAG_MITARBEITER | GEBURTSTAG_KONTAKTE
  nur_abteilungen BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE TABLE kalender_sichtregel_abteilung (
  art VARCHAR(40) NOT NULL REFERENCES kalender_sichtregel(art) ON DELETE CASCADE,
  abteilung_id BIGINT NOT NULL REFERENCES abteilung(id) ON DELETE CASCADE,
  PRIMARY KEY (art, abteilung_id)
);
```
Startwerte:
- Für alle fünf Arten wird eine Zeile angelegt, mit `nur_abteilungen = false`.
- Ausnahme `KRANKHEIT`: `nur_abteilungen = true`, Abteilungen sind alle mit `darf_zeiterfassung_sehen = true`. Das entspricht dem heutigen Verhalten am PC.
- In `system_setting` kommen `kalender.anfrage-frist.aktiv = true`, `kalender.anfrage-frist.von-werktage = 3` und `kalender.anfrage-frist.bis-werktage = 4`.

Die genauen Tabellen- und Spaltennamen gleicht der Backend-Agent mit dem Basisschema ab, z. B. ob die Tabelle `abteilung` heißt.

### Backend

**`WerktageRechner`** (neu, `KP/service/`)
- Methoden:
  - `boolean istWerktag(LocalDate)`: Mo–Fr und kein Feiertag laut `FeiertagService.istFeiertag`. Ein halber Feiertag zählt als Werktag.
  - `LocalDate plusWerktage(LocalDate start, int n)`: der n-te Werktag **nach** `start`.
  - `int werktageZwischen(LocalDate von, LocalDate bis)`.
- `UrlaubsantragService` nutzt ihn und verliert seine privaten Kopien. Das Ergebnis muss gleich bleiben; die bestehenden Urlaubstests laufen grün.

**`KalenderEinstellungService`** (neu, nach dem Vorbild `ZeiterfassungEinstellungService`)
- Liest und speichert die Antwortfrist über `SystemSettingsService` und die Sichtregeln über ein Repository.
- Regeln beim Speichern:
  - `1 ≤ von ≤ bis ≤ 30`.
  - Bei `nurAbteilungen = true` sind auch leere Abteilungslisten erlaubt. Dann sehen es nur Admin, Geschäftsführung und der Betroffene.

**`KalenderSichtService`** (neu)
- Methode: `boolean darfSehen(KalenderSichtArt art, Betrachter b, Long betroffenerMitarbeiterId)`.
- Reihenfolge der Prüfung:
  1. Admin oder Geschäftsführung: ja.
  2. Betroffener ist der Betrachter selbst: ja.
  3. Regel „Alle“: ja.
  4. Sonst: ja, wenn sich die Abteilungen des Betrachters mit den Regel-Abteilungen schneiden.
- Er gilt für **PC und Handy gleich**.
- `/api/abwesenheit/team` wendet ihn an:
  - Ist `KRANKHEIT` nicht erlaubt, wird der Typ zu `ABWESEND` und `notiz` zu `null`.
  - Ist `URLAUB` oder `FORTBILDUNG_ZEITAUSGLEICH` nicht erlaubt, fehlt der Eintrag ganz.
- Die Krankheitsregel im Kalender kommt damit aus der Einstellung. `GesundheitsdatenSichtService` bleibt für alle anderen Stellen außerhalb des Kalenders unverändert.
- Hinweis für den Info-Text: Auf dem Handy sah bisher nur die Geschäftsführung Krankheiten. Künftig gilt dort dieselbe Abteilungsregel wie am PC.

**`AnfrageAntwortFristService`** (neu)
- `legeFristAn(Anfrage)` wird in `AnfrageFunnelService.verarbeiteFunnelAnfrage` in derselben Transaktion aufgerufen, in der die Anfrage angelegt wird.
- Ist `kalender.anfrage-frist.aktiv` aus, passiert nichts.
- Datum: `werktageRechner.plusWerktage(heute, bisWerktage)`, ganztägig.
- Titel: `Rückmeldung: {Kundenname} – {Bauvorhaben}`, gekürzt auf 255 Zeichen.
- Beschreibung: „Website-Anfrage vom {dd.MM.yyyy}. Spätestens heute zurückmelden.“
- Weitere Felder: `art = ANFRAGE_FRIST`, `anfrage = <die Anfrage>`, `kunde = <Kunde>`.
- Teilnehmer sind alle **aktiven** Mitarbeiter in Abteilungen mit `darfWebseitenAnfragenPushen = true`. Gibt es keine, wird es ein Firmentermin ohne Ersteller und Teilnehmer.
- Angelegt wird über `KalenderService` mit System-Betrachter (`admin = true`). Die Farbe kommt aus der Art, nicht aus `farbe`.
- Ein Fehler beim Anlegen darf die Anfrage **nicht** verhindern: loggen und weiter, wie bei der Bestätigungsmail.

**Automatisch erledigt**
- Gibt es zu einer Anfrage eine ausgehende Mail, die **keine** `automatischeBestaetigung` ist, wird `erledigt_am = now()` an allen offenen `ANFRAGE_FRIST`-Einträgen dieser Anfrage gesetzt.
  - Das Kriterium muss genau zu `AnfrageRepository.findUnbeantworteteFunnelAnfragen` passen.
  - Der Backend-Agent sucht die zentrale Stelle, an der ausgehende Mails einer Anfrage zugeordnet bzw. gespeichert werden, und hängt sich dort ein, möglichst über ein Event nach dem Commit.
- Ebenso, wenn die Anfrage abgeschlossen wird (`abgeschlossen`) oder zum Projekt wird. Beim Projekt beachten: `ProjektManagementService` (ca. Z. 1616) hängt Kalendereinträge auf das Projekt um.
- Von Hand: `PUT /api/kalender/{id}/erledigt`. Rechte wie bei der Bearbeitung.

**Platzhalter im Mailtext**
- `{{ANTWORTFRIST}}` ergibt „3–4 Werktage“, bei gleichen Werten „3 Werktage“, bei 1 „1 Werktag“.
- `{{ANTWORTFRIST_DATUM}}` ergibt das Datum des Frist-Termins als `dd.MM.yyyy`.
- Beide werden in `AnfrageBestaetigungVersandService.baueKontext` gesetzt und in `EmailTextTemplateController.PLACEHOLDERS` aufgenommen.
- Der Live-Mailtext wird **nicht** per Migration geändert. Der Nutzer ersetzt „3 bis 4 Werktage“ selbst durch `{{ANTWORTFRIST}}`.
- Den Seed-Text im Basisschema nicht anfassen. Optional: eine Migration ersetzt nur den **unveränderten** Seed-Text „1–2 Werktage“ durch den Platzhalter (`WHERE html_body LIKE '%1–2 Werktage%'`). Neue Installationen haben ihn dann gleich.

**Geburtstage**
- Neuer Endpunkt, Details unter „API-Vertrag“.
- Berechnet, nicht gespeichert. Für jedes Jahr im Zeitraum wird der Geburtstag gesucht. Der 29.02. erscheint in Nicht-Schaltjahren am 28.02.
- Quellen:
  - Aktive Mitarbeiter mit `geburtstag`, Art `GEBURTSTAG_MITARBEITER`.
  - Kunden mit `geburtstag`, die nicht gesperrt und nicht anonymisiert sind, Art `GEBURTSTAG_KONTAKTE`.
  - Lieferanten-Ansprechpartner mit `geburtstag` bei aktiven Lieferanten, Art `GEBURTSTAG_KONTAKTE`.
- Die Sichtregel wird angewendet. Bei Mitarbeitern zählt der eigene Geburtstag als „sich selbst“.
- **Kein Alter** in der Antwort (Datenschutz).
- Abfrage in der Datenbank über Monat und Tag, nicht alle Datensätze laden. Beispiel: `EXTRACT(MONTH/DAY …)`, bzw. bei einem Zeitraum über den Jahreswechsel zwei Bereiche.
- Für das Handy in `MobileApiPolicy` und `SecurityConfig` freigeben. Den Betrachter wie bei `/api/kalender/mobile` aus dem Token bestimmen.

**DTO-Änderungen**
- `KalenderEintragDto` bekommt `art` und `erledigtAm`.
- Kunden-DTOs (Request und Response) bekommen `geburtstag`.
- `LieferantAnsprechpartner{,Request,Kurz}Dto` bekommen `geburtstag`.

**Doku**
- `docs/API_REFERENZ.md`, `docs/ANFRAGEWESEN.md` (Antwortfrist) und `docs/ADMIN_ENDPUNKTE.md` (Einstellungen).
- Kopfkommentar der Migration.
- Abschnitt „Kalender-Sichtbarkeit“ in `BACKEND_ARCH.md`.

### API-Vertrag PR B

`GET /api/kalender/geburtstage?von=YYYY-MM-DD&bis=YYYY-MM-DD`
- Zeitraum höchstens 100 Tage, sonst 400 „Bitte höchstens 100 Tage auf einmal abfragen.“ Ohne Seiten, weil der Zeitraum fest begrenzt ist.
- Antwort 200, sortiert nach `datum`, dann `name`:
```json
[{ "datum": "2026-12-17", "art": "MITARBEITER" | "KUNDE" | "LIEFERANT_ANSPRECHPARTNER",
   "name": "Max Mustermann", "firma": "Muster GmbH" | null,
   "mitarbeiterId": 1 | null, "kundeId": null, "lieferantId": null }]
```

`GET /api/kalender/mobile/geburtstage?token=…&von&bis` (oder die gleiche Route mit Mobile-Principal, wie es zum bestehenden Muster passt)
- Liefert dieselbe Antwort.

`GET /api/kalender/einstellungen` (nur Admin, sonst 403)
```json
{ "anfrageFrist": { "aktiv": true, "vonWerktage": 3, "bisWerktage": 4 },
  "sichtregeln": [ { "art": "URLAUB", "nurAbteilungen": false, "abteilungIds": [] },
                   { "art": "KRANKHEIT", "nurAbteilungen": true, "abteilungIds": [2, 5] } ] }
```

`PUT /api/kalender/einstellungen` (nur Admin)
- Body wie die Antwort von GET. Antwort 200 mit dem gespeicherten Stand.
- Mögliche 400-Meldungen:
  - „Die Frist muss zwischen 1 und 30 Werktagen liegen.“
  - „‚Von‘ darf nicht größer als ‚Bis‘ sein.“
  - „Unbekannte Abteilung.“

`GET /api/kalender/anfrage-frist/vorschau` (nur Admin)
- Antwort: `{ "beispielDatum": "2026-12-18" }`. Das ist das Datum, das ein Frist-Termin für eine heute eingehende Anfrage bekäme, mit der **gespeicherten** Frist.
- Optional, wenn die Vorschau im Frontend mit ungespeicherten Werten rechnen soll: `?bisWerktage=n`.

`PUT /api/kalender/{id}/erledigt`
- Body: `{ "erledigt": true | false }`. Antwort 200 mit `KalenderEintragDto`.
- 403 oder 404 wie bei `PUT /api/kalender/{id}`.

`GET /api/kalender` und `GET /api/kalender/mobile`
- Jeder Eintrag bekommt zusätzlich `"art": "TERMIN" | "ANFRAGE_FRIST"` und `"erledigtAm": "…" | null`.

`GET /api/abwesenheit/team`
- Wie in PR A, jetzt nach `KalenderSichtService` gefiltert.

### Frontend PC (PR B)

**Neuer Reiter „Kalender“** in `SystemSetupConfigurator.tsx`, Inhalt in `sections/KalenderSettingsSection.tsx` mit den Bausteinen aus `settingsUi.tsx`. Den Untertitel in `EinstellungenEditor.tsx` ergänzen.

Karte **„Website-Anfragen“**:
- Schalter „Rückmelde-Termin automatisch anlegen“.
- Zwei Zahlenfelder: „Antwort innerhalb von [3] bis [4] Werktagen“.
- Ein Beispiel direkt darunter: „Kommt heute eine Anfrage, steht der Termin am Freitag, 18.12.“
- Hinweisbox: „Damit die Frist auch in der Bestätigungsmail steht, trag im Mailtext `{{ANTWORTFRIST}}` ein.“ Dazu ein Kopierknopf und ein Link „Mailtexte für Dokumente öffnen“ (`/email-textvorlagen`).
- **InfoButton** neben der Überschrift:
  - *Was passiert im Hintergrund?* Kommt eine Anfrage über die Website, legt das Programm einen ganztägigen Termin „Rückmeldung“ an. Datum ist der letzte Tag der Frist. Werktage sind Montag bis Freitag ohne Feiertage. Den Termin bekommen alle, deren Abteilung „Webseiten-Anfragen“ bekommt; gibt es niemanden, sieht ihn die ganze Firma.
  - *Was bewirkt das?* Der Termin erscheint pink im Kalender und verlinkt die Anfrage. Sobald jemand dem Kunden eine Mail schreibt, wird er automatisch als erledigt durchgestrichen. Ändert man die Frist, gilt sie nur für neue Anfragen; bestehende Termine bleiben.

Karte **„Wer sieht was im Kalender“**:
- Je eine Zeile für Urlaub, Krankheit, Fortbildung und Zeitausgleich, Geburtstage der Mitarbeiter sowie Geburtstage von Kunden und Lieferanten.
- Jede Zeile hat einen Umschalter „Alle | Nur Abteilungen“. Bei „Nur Abteilungen“ erscheinen die Abteilungen als Chips zum Anklicken.
- **InfoButton:**
  - *Was passiert im Hintergrund?* Admin und Geschäftsführung sehen immer alles, jeder sieht seine eigenen Einträge. Bei „Nur Abteilungen“ sehen den Eintrag nur Mitarbeiter in den gewählten Abteilungen.
  - *Was bewirkt das?* Wer Krankheit nicht sehen darf, sieht nur „Abwesend“ ohne Grund und Notiz. Bei den anderen Arten fehlt der Eintrag ganz. Das gilt am PC und in der Handy-App gleich.

**Kalender:**
- Neue Arten in `kalenderArten.ts`:
  - Anfrage-Frist, Farbe `#d946ef`, Icon `Inbox`, Bezeichnung „Website-Anfrage“;
  - Geburtstag, Farbe `#6366f1`, Icon `Cake`, Bezeichnung „Geburtstag“.
- Beide kommen in Legende und Filter.
- Geburtstage lädt das Frontend über den neuen Endpunkt und zeigt sie in der Ganztagsleiste bzw. als Chip.
- `EintragDetail` für die neuen Arten:
  - **Website-Anfrage:**
    - Kunde, Bauvorhaben, Eingangsdatum und Frist.
    - Knopf „Anfrage öffnen“ (`/anfragen?anfrageId=<id>`).
    - Knopf „Als erledigt markieren“ bzw. „Wieder öffnen“.
    - Erledigte Fristen sind im Kalender durchgestrichen und blass.
  - **Geburtstag:**
    - Name, Firma.
    - Link zum Kunden (`/kunden`) oder zum Lieferanten (`/lieferanten`, Reiter Ansprechpartner), bzw. für Mitarbeiter mit Recht zu `/mitarbeiter`.
    - Kein Alter.

**Formulare:**
- `Kundeneditor.tsx`: ein DatePicker „Geburtstag“ beim Ansprechpartner.
- `LieferantAnsprechpartnerDialog.tsx` und `ansprechpartnerEntwurf.ts`: das Feld „Geburtstag“.
- Das Feld ist optional, ein Datum in der Zukunft ist nicht erlaubt.

### Frontend Handy (PR B)
- `ZE/features/kalender/typen.ts` und `icons.ts`: die Arten Website-Anfrage (`#d946ef`, Inbox) und Geburtstag (`#6366f1`, Cake) kommen dazu, die Legende wird erweitert.
- `useKalenderDaten.ts` lädt die Geburtstage, `kalenderDaten.ts` setzt sie ins Modell.
- `TerminDetailPage.tsx`:
  - Website-Anfrage: „erledigt“ wird angezeigt, Link zur Anfrage `/zeiterfassung/anfragen?id=<id>`.
  - Geburtstag: Name und Firma.
- Sonst bleibt der Handy-Kalender, wie er ist.

### Tests PR B (test-first)
- `WerktageRechnerTest`: Freitag plus 1 ergibt Montag, Feiertag wird übersprungen, Jahreswechsel, halber Feiertag.
- `AnfrageAntwortFristServiceTest`:
  - Datum, Titel, Teilnehmer aus den Abteilungen mit Recht.
  - Firmentermin ohne Abteilung.
  - Schalter aus heißt kein Termin.
  - Ein Fehler beim Anlegen bricht die Anfrage nicht ab.
- Erledigt-Test:
  - Eine ausgehende Mail ohne automatische Bestätigung setzt `erledigt_am`, die automatische Bestätigung nicht.
  - Abgeschlossen oder zum Projekt geworden setzt es ebenfalls.
- `KalenderSichtServiceTest`:
  - Fälle: alle, Abteilung, keine Abteilung, Admin, Geschäftsführung, man selbst.
  - Krankheit wird zu `ABWESEND` und die Notiz zu `null`.
  - Urlaub ohne Recht fehlt.
- Geburtstage-Test:
  - 29.02. im Nicht-Schaltjahr, Zeitraum über Silvester.
  - Ein gesperrter oder anonymisierter Kunde fehlt, ebenso ein inaktiver Mitarbeiter.
  - Die Sichtregel wird angewendet.
- Platzhalter-Test in `AnfrageBestaetigungVersandService`: „3–4 Werktage“, „3 Werktage“, „1 Werktag“ und das Datum.
- Einstellungen-Controller-Test: 403 für Nicht-Admin, 400-Meldungen.
- Frontend:
  - Vitest für `KalenderSettingsSection` (Speichern, Prüfung von „Von“ und „Bis“, Kopierknopf) sowie `EintragDetail` für Website-Anfrage und Geburtstag.
  - Playwright für den Ablauf in den Einstellungen und das Frist-Detail mit „erledigt“.
  - Handy-Vitest für `kalenderDaten` mit den neuen Arten.

---

## Leitplanken
- **Datenschutz:** Tests nutzen nur Dummy-Daten (Max Mustermann). Geburtstage sind personenbezogen, deshalb kein Alter, die Sichtregeln gelten, und in Logs stehen keine Geburtstage.
- **Sprache:** Alle Texte im Programm duzen oder bleiben neutral, nie „Sie“. Keine Fachbegriffe, also „Website-Anfrage“, „Rückmeldung“, „Wer sieht was“.
- **Prod-Kopie:** Es kommt keine neue Verbindung nach außen und kein neuer `@Scheduled`-Dienst dazu. `scripts/prodkopie/abschotten.sql` bleibt deshalb unverändert.
- **Frontend-Builds sind eingecheckt:** Nach Änderungen am Frontend `npm run build` in beiden Apps laufen lassen und `static/` mit committen.
- **Builds:** Nur ein großer Lauf zur Zeit. Vorher `pgrep -fl "[c]argo|[m]vn|[s]urefire"` prüfen und Tests gezielt starten, z. B. `./mvnw -q test -Dtest='Kalender*,WerktageRechner*,AnfrageAntwortFrist*,AnfrageBestaetigung*,Abwesenheit*,Urlaubsantrag*'`.

## Abnahme (je PR, vor Commit und PR)
1. Backend-Tests gezielt laufen lassen. Im Frontend beider Apps `npm run lint`, `npm run test -- --run` und `npm run build`.
2. Prod-Kopie mit `scripts/prodkopie/prodkopie-starten.sh` starten, **ohne** `--neu`. Der Nutzer meldet sich selbst an und prüft:
   - **PR A:** Monat, Woche und Tag; Urlaub anklicken zeigt Details mit Zeitraum; der Legenden-Filter wirkt; Termine anlegen und bearbeiten.
   - **PR B:** Den Reiter „Kalender“ einstellen. Eine Test-Anfrage per `POST /api/internal/anfrage` mit Dummy-Daten schicken. Dann prüfen: Der Frist-Termin ist pink, das Datum stimmt, der Link öffnet die Anfrage, „erledigt“ funktioniert von Hand. Einen Geburtstag beim Kunden und beim Lieferanten-Ansprechpartner eintragen und im Kalender wiederfinden.
3. Danach `/review-and-ship`, PR mit Auto-Merge und Auto-fix, nach dem Merge aufräumen (Branch, Worktree, Prod-Kopie-Backend). Kein Issue verlinkt, außer der Nutzer legt eines an.
