# Erweiterungen: private Zusatzfunktionen für einzelne Betriebe

Das ERP ist öffentlich und für alle Betriebe gleich. Braucht ein Betrieb eine eigene Funktion, zum Beispiel eine eigene Planung, kommt sie als **Erweiterung** dazu. Ihr Code liegt in einem eigenen, privaten Repository und wird nur beim Bau des Programms für diesen Betrieb dazugelegt. Ohne Erweiterung verhält sich das Programm genau wie immer.

Der Beispielname in diesem Dokument ist `beispiel`. In dieses öffentliche Repository gehören keine Erweiterungen und keine Kundennamen. Die Ordner der Erweiterungen stehen deshalb in der `.gitignore`. Den Frontend-Build unter `src/main/resources/static` **nie committen**, wenn beim Bauen eine Erweiterung danebenlag: Ihr Code steckt dann darin.

## Grundregel: nur hinzufügen, nie überschreiben

Eine Erweiterung bringt neue Dateien in ihren eigenen Ordnern mit. Sie ändert und ersetzt keine Datei des Programms. Fehlt eine Andockstelle, wird sie im Programm neutral für alle ergänzt.

Die Andockstellen hier sind ein langfristiges Versprechen. Wer Ordner, Adressen, Tabellennamen oder Flyway-Einstellungen ändert, legt das Programm bei Betrieben mit Erweiterung lahm.

## Name und Ordner

Der Name beginnt mit einem Kleinbuchstaben, danach folgen nur Kleinbuchstaben und Ziffern, höchstens 30 Zeichen (`[a-z][a-z0-9]{0,29}`). Er ist überall derselbe. Java-Schlüsselwörter wie `new` gehen nicht, weil der Name auch im Paketnamen steht. `testerweiterung` ist für die Tests des Programms reserviert.

| Was | Wohin |
| --- | --- |
| Java-Klassen | `src/main/java/org/example/kalkulationsprogramm/erweiterung/<name>/` |
| Java-Tests | `src/test/java/org/example/kalkulationsprogramm/erweiterung/<name>/` |
| Migrationen | `src/main/resources/db/erweiterungen/<name>/V1__….sql`, `V2__….sql`, … |
| Seiten am PC | `react-pc-frontend/src/erweiterungen/<name>/index.tsx` und weitere Dateien daneben |

Controller, Dienste, Entities und Repositories in diesem Paket findet Spring von selbst. Dabei gilt:

- **Klassennamen beginnen mit dem Namen der Erweiterung:** `BeispielPlanungController`, `BeispielPlanungService`, `BeispielPlanRepository`, `BeispielConfig`, Entity `BeispielPlan`. Spring und JPA leiten Bean- und Entity-Namen vom Klassennamen ohne Paket ab, und die müssen im ganzen Programm eindeutig sein. Ein zweiter `PlanungService` verhindert den Start, vielleicht erst nach einem späteren Update des Programms. Auch `@Bean`-Methoden heißen so (`beispielUhr`).
- **Keine Beans, die das ganze Programm verändern:** kein `@ControllerAdvice` ohne Paketgrenze (erlaubt ist `basePackages` mit dem eigenen Paket), keine `SecurityFilterChain`, kein `WebMvcConfigurer`, keine zweite Bean eines Typs, den das Programm selbst bereitstellt (`ObjectMapper`, `DataSource`, `Executor` …).

## Adressen und Rechte

| Adresse | Wer darf |
| --- | --- |
| `/api/erweiterungen/<name>/…` | jeder, der am PC angemeldet ist |
| `/api/admin/erweiterungen/<name>/…` | nur Admins |
| `/erweiterungen/<name>/…` | Seiten im Browser, nach der Anmeldung; direkt aufrufen und neu laden geht |

Ohne Anmeldung antworten die `/api`-Adressen mit 401, ohne Admin-Rolle mit 403. Eine Seite leitet ohne Anmeldung zur Anmeldung und danach zurück. Schreibende Aufrufe brauchen wie überall das CSRF-Token. Das hält `ErweiterungAdressenSecurityTest` fest.

- **`@PreAuthorize` wirkt nicht:** Method-Security ist im Programm nicht eingeschaltet, die Annotation wird still ignoriert. Was nur Admins dürfen, gehört unter `/api/admin/erweiterungen/…`.
- Feinere Rechte (eigene Abteilung, eigene Daten) prüft die Erweiterung selbst im Dienst.
- Andere Adressen sind tabu, vor allem öffentliche Pfade und die der Handy-App.
- Im letzten Teil einer Seitenadresse darf kein Punkt stehen, der Server hält sie sonst für eine Datei.

## Datenbank

Die Migrationen laufen beim Start immer **nach** dem Basis-Schema und den Migrationen des Programms, bei mehreren Erweiterungen alphabetisch (`config/ErweiterungMigrationen`). Jede Erweiterung zählt ab `V1` für sich und hat ihre eigene Historie in `flyway_erweiterung_<name>`.

Regeln:

- **Eigene Tabellen heißen `erw_<name>_…`**, zum Beispiel `erw_beispiel_plan`. PostgreSQL erlaubt höchstens 63 Zeichen. Auch Indizes beginnen so, denn Indexnamen gelten im ganzen Schema.
- **Tabellen des Programms nie verändern:** keine Spalten, Indizes, Trigger oder Daten. Zusätzliche Angaben kommen in eine eigene Tabelle mit Fremdschlüssel.
- **Fremdschlüssel auf Tabellen des Programms nur mit `ON DELETE CASCADE` oder `ON DELETE SET NULL`.** Sonst lässt sich im Programm zum Beispiel ein Projekt nicht mehr löschen.
- **Eine ausgelieferte Migration nie ändern, umbenennen oder löschen.** Eine Korrektur ist immer eine neue Datei mit der nächsten Nummer. Flyway prüft das beim Start, auch die Reihenfolge: Eine nachgereichte kleinere Nummer wird abgelehnt.
- **Nur `V<n>__beschreibung.sql`**, ganze Nummern ab 1, zwei Unterstriche. Wiederholbare Migrationen (`R__…`), Callbacks (`beforeMigrate.sql` …) und `V0` (würde Flyway überspringen) lehnt das Programm beim Start ab. Platzhalter wie `${…}` bleiben unverändert stehen.
- Enums, Datentypen und Rechte der Datenbank-Rolle wie in `src/main/resources/db/postgresql/migration/README.md`.

**Worauf sich eine Erweiterung verlassen darf:** Tabellenname und Spalte `id` der Haupttabellen (`projekt`, `kunde`, `mitarbeiter`, `anfrage` …) werden im Programm nicht umbenannt oder gelöscht, ohne die Erweiterungen zu bedenken. Alle anderen Spalten, Java-Klassen und Dienste des Programms können sich mit jedem Update ändern.

```sql
CREATE TABLE erw_beispiel_plan (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    projekt_id BIGINT REFERENCES projekt (id) ON DELETE CASCADE,
    titel VARCHAR(100) NOT NULL
);
```

**Wenn etwas schiefgeht:** Scheitert eine Migration, wurde sie nachträglich geändert oder ist ein Ordner- oder Dateiname ungültig, startet das Programm nicht. Die Meldung nennt die Erweiterung, und das Nachtupdate geht auf die vorherige Version zurück.

**Erweiterung entfernen:** Ohne ihren Ordner laufen ihre Migrationen nicht mehr. Ihre Tabellen und Daten bleiben liegen, gelöscht wird nichts.

**Datenschutz (DSGVO):** Sperren und Anonymisieren im Programm kennen die `erw_`-Tabellen nicht. Speichert eine Erweiterung Personendaten, zum Beispiel Namen oder Notizen zu Kunden und Mitarbeitern, muss sie das Löschen und Anonymisieren selbst lösen. Am besten speichert sie nur die `id` und keine Kopie der Daten. Wird die Erweiterung entfernt, bleiben auch Personendaten liegen und müssen bewusst gelöscht werden.

## Seiten und Menü am PC

`react-pc-frontend/src/erweiterungen/<name>/index.tsx` hat einen Default-Export vom Typ `Erweiterung`:

```ts
{
  name: string;
  seiten: { pfad: string; seite: ComponentType; nurAdmin?: boolean }[];
  menue: { kategorie: string; gruppe: string; eintrag: NavItem }[];
}
```

Die Seiten liegen unter `/erweiterungen/<name>/…` und werden mit `lazy()` geladen. `nurAdmin` schützt nur die Seite im Browser, die Daten schützt die Adresse im Backend. Details stehen in [FRONTEND_UI.md](agent%20instructions/docs/FRONTEND_UI.md).

## Verbindungen nach außen

Spricht eine Erweiterung mit fremden Diensten oder verschickt sie etwas, kennt der Testserver mit Prod-Kopie das nicht: `scripts/prodkopie/abschotten.sql` leert nur die Zugänge des Programms. Die Erweiterung braucht dann einen eigenen Schalter, der dort aus ist.
