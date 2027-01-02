# API-Referenz – REST-Endpunkte

Stand: 12.10.2026. Abgeglichen mit den Controllern unter
`src/main/java/org/example/kalkulationsprogramm/controller` (einschließlich
Unterpaket `miete`) und der `SecurityConfig`.

## Übersicht

- **Port:** `8080` (`server.port` in `application.properties`, im Docker-Image
  ebenso). Lokal also `http://localhost:8080`.
- **Umfang:** 167 Controller mit zusammen 934 Endpunkt-Methoden
  (Stand 02.01.2027; einige Pfade gibt es zweimal, getrennt nach JSON oder multipart bzw. nach
  Query-Parameter). Dazu kommt `RestExceptionHandler` (`@ControllerAdvice`,
  wandelt Fehler in Antworten um, keine eigenen Endpunkte).
- `ZeiterfassungController` und `SpaErrorController` sind `@Controller` und
  liefern Seiten aus, alle anderen sind `@RestController`.

### Legende

- Pfade in den Tabellen sind relativ zur **Basis-URL** (das `@RequestMapping`
  der Klasse). `/` heißt: genau die Basis-URL, ohne Schrägstrich am Ende.
- Hat ein Controller kein eigenes Klassen-Mapping, stehen volle Pfade da.
- `{…}` ist ein Platzhalter im Pfad. Wichtige Query-Parameter stehen in der
  Beschreibung in Backticks, z. B. `jahr`.
- *(nur Admin)*: in der `SecurityConfig` auf die Rolle `ADMIN` beschränkt,
  andere bekommen `403`.
- „multipart“ heißt Upload als `multipart/form-data`.
- **Seitenweise Listen (Standard):** Parameter `seite` (ab 0) und `groesse`
  (der Server begrenzt sie, meist auf 100; negative `seite` → 0). Antwort `Seite`:
  `{"eintraege": […], "gesamt": 123, "seite": 0, "seitenGroesse": 50}`
  (`gesamt` = alle Treffer über alle Seiten). Gilt für alle neuen Listen;
  ältere Listen mit `page`/`size` und eigenen Antwortformen werden nach und
  nach umgestellt.
- Wartungs-Endpunkte ohne Knopf im Frontend und wie man sie aufruft:
  [`ADMIN_ENDPUNKTE.md`](ADMIN_ENDPUNKTE.md).

### Absicherung (Kurzfassung)

Die `SecurityConfig` hat fünf Filterketten, geprüft in dieser Reihenfolge:

1. **`/api/internal/**`** – nur Server-zu-Server für die Firmen-Website
   (Abschnitt 20). Kein Login; jeder Aufruf braucht den Header
   `X-ERP-Website-Key` (ohne eingetragenen Schlüssel wird alles abgelehnt).
   Mit `cloudflare.access.enabled=true` ersetzt ein gültiges
   Cloudflare-Access-Token den Schlüssel. CORS ist hier aus.
2. **Pfade der Handy-App** (`ZEITERFASSUNG_PATHS`): `/zeiterfassung/**`,
   `/api/zeiterfassung/**`, `/api/mitarbeiter/by-token/**`, `/api/urlaub/**`,
   `/api/mein-urlaub/antraege`, `/api/mein-urlaub/antraege/*/zurueckziehen`,
   `/api/kalender/mobile/**`, `/api/push/**`, `/api/dokumente/**`,
   `/api/images/**`, `/api/projekte/**`, `/api/anfragen/**`,
   `/api/kunden/**`, `/api/lieferanten/**`, `/api/produktkategorien/**`,
   `/api/arbeitsgaenge/**`, `/api/abwesenheit/**`, die Reklamationspfade
   `/api/reklamationen/lieferant/**`, `/api/reklamationen/*` und
   `/api/reklamationen/*/bilder`, `/api/zeitverwaltung/feiertage/zwischen`,
   `/api/buchhaltung/mobile/**`, `/api/scans/**`, `/api/wareneingang/**` und
   `/api/spracheingabe/**`.
   Angemeldet ist man hier per PC-Sitzung **oder** per Mitarbeiter-Token
   (Header `X-Auth-Token`, Parameter `token`, Token im Pfad, bei lesenden
   Aufrufen auch Cookie `ze_token`). Mit Token sind nur die Aufrufe erlaubt,
   die in `MobileApiPolicy` stehen (siehe unten), alles andere gibt `403`.
   Die App-Seiten unter `/zeiterfassung` sind ohne Anmeldung erreichbar.
3. **Öffentliche Dateien ohne Login:** `/`, `/index.html`, `/favicon.ico`,
   `/app-icon.png`, `/assets/**`, `/static/**`, `/manifest.json`, `/sw.js`,
   `/dokument-editor/**`, `/login/**`, `/onboarding/**`, `/error/**` und
   `/actuator/health`. Hier gibt es nur lesende Aufrufe.
4. **Alle übrigen `/api/**`** – PC-Sitzung (Formular-Login unter
   `/api/auth/login`) mit CSRF-Schutz: Schreibende Aufrufe schicken den
   Header `X-XSRF-TOKEN` mit dem Wert des Cookies `XSRF-TOKEN`. Ohne
   Anmeldung erreichbar sind nur `/api/auth/login`, `/api/auth/logout`,
   `/api/auth/register` und `/api/auth/bootstrap-status`.
5. **Alles andere** – Anmeldung nötig.

**Nur für Admins** (Rolle `ADMIN`, alles in Kette 4):

- `PUT /api/abteilungen/*/berechtigungen`
- `POST /api/abteilungen`, `PUT /api/abteilungen/*`, `DELETE /api/abteilungen/*` (Abteilungen anlegen, umbenennen, löschen)
- `POST`, `PUT`, `DELETE /api/positionen/**` und alles unter `/api/organigramm` außer `GET /api/organigramm` und `GET /api/organigramm/pdf` (Vertrag in [`organigramm-api.md`](organigramm-api.md))
- `GET` und `PUT /api/firmendokumente/ordner/*/rechte` (wer welchen obersten Ordner der Firmendokumente sehen oder ändern darf; Vertrag in [`firmendokumente-api.md`](firmendokumente-api.md))
- `/api/firma/**` – außer lesend `GET /api/firma`, `GET /api/firma/umsatzsteuer`, `GET /api/firma/skonto`, `GET /api/firma/logo`,
  `GET /api/firma/steuerberater` und `GET /api/firma/steuerberater/*`, die dürfen alle Angemeldeten
- `/api/settings/**`, `/api/frontend-users/**`, `/api/postfaecher/**`
- `/api/email/signatures/firmenstandard`, `/benutzer/**`, `/automatische-mails`, `/eigenes-html/**`, `/ki/**`
  (alles unter `/api/email/signatures`, jede Methode, auch lesend); eigene Angaben unter `/meine` ändert jeder selbst
- `POST`, `PUT`, `DELETE /api/formulare/**` – außer `POST /api/formulare/dokumentnummer`
- `/api/verrechnungslohn/**` und `/api/bwa/**` – jede Methode, auch lesend (Lohnkosten je Mitarbeiter, Firmenzahlen; Vertrag in [`stundensatz-rechner-api.md`](stundensatz-rechner-api.md))
- `POST /api/mahnwesen/lauf`
- `POST /api/emails/admin/**`
- `GET /api/emails/spam-auswertung` (Spam-Auswertung über alle Postfächer)
- Massenläufe ohne Knopf (`ADMIN_MASSENLAEUFE`, jede Methode): `/api/emails/import`,
  `/api/emails/scan-inquiries|scan-assignments|scan-steuerberater`,
  `/api/emails/backfill-parents`,
  `/api/lieferant-dokumente/process-assigned-emails`,
  `/api/lieferant-dokumente/process-email/*`,
  `/api/lieferant-dokumente/lieferant/*/process-emails`,
  `/api/zeitverwaltung/saldo-cache/warmup`
- `DELETE /api/lieferant-dokumente/**`, `GET /api/lieferant-dokumente/duplicates`,
  `POST /api/lieferant-dokumente/relink-all`,
  `POST /api/lieferant-dokumente/lieferant/*/relink`,
  `POST /api/lieferant-dokumente/lieferant/*/reanalyze`
- `/api/admin/**`, `/api/beitraege/**`
- `/api/telefon/einstellungen/**`, `/api/telefon/admin/**`

**Nur für Admins in Kette 2** (Pfade, die auch die Handy-App liest):

- `POST`, `PUT`, `DELETE /api/arbeitsgaenge/**` (Arbeitsgänge und Stundensätze pflegen; lesen dürfen alle)
- `DELETE /api/kunden/*`, `POST /api/kunden/*/datenschutz-sperre`, `POST /api/kunden/*/anonymisieren`

`@PreAuthorize` wird nirgends verwendet. Feinere Rechte prüfen die Controller
bzw. Services selbst, meist über die Abteilungsrechte: Belege und Kasse,
sichtbare Lieferanten-Dokumenttypen, Eingangsrechnungen sehen/genehmigen,
Telefon (`darfTelefonSehen`), Aufschläge ändern (`darfAufschlaegeAendern`, Administratoren immer), Monatsabschluss, sichtbare Postfächer,
Anmeldecodes der Mitarbeiter und die Ordnerrechte der Firmendokumente (je oberstem Ordner und Abteilung `ANSEHEN`/`AENDERN`,
Administratoren immer; `FirmendokumentZugriff`).

**Mit Handy-Token erlaubt** (`MobileApiPolicy`, abschließende Liste):

- `GET /api/zeiterfassung/mein/profil|arbeitsgaenge|aktiv|heute|saldo|buchungen|urlaubsverfall|buchungszeitfenster|langzeitkrankmeldung`
  – eigene Daten, Code nur im Header `X-Auth-Token` (GET auch Cookie `ze_token`), Mitarbeiter aus der
  geprüften Anmeldung; gleiche Query-Parameter und Antworten wie die Übergangs-Adressen darunter. Ohne
  Handy-Anmeldung `403 {message: "Nur in der Handy-App verfügbar."}`, ohne/mit falschem Code `401`.
- `GET /api/zeiterfassung/…`: `projekte`, `kategorien`, `lieferanten`,
  `feiertage`, `projekte/{id}`, `kategorien/{id}`, `projekte/{id}/bilder`
- **Übergang, entfällt später** (alte App-Fassung, alte QR-Codes, Offline-Warteschlange):
  `GET /api/mitarbeiter/by-token/{token}` und
  `GET /api/zeiterfassung/arbeitsgaenge|aktiv|heute|saldo|buchungen|urlaubsverfall|buchungszeitfenster|langzeitkrankmeldung/{token}`
  sowie `?token=` als Query-Parameter
- `POST /api/zeiterfassung/start|stop|pause`
- `GET /api/urlaub/antraege|resturlaub|typen|vorschau`, `POST /api/urlaub/antraege`,
  `GET /api/urlaub/antraege/neue-entscheidungen`, `PUT /api/urlaub/antraege/{id}/entscheidung-gesehen`,
  `PUT /api/urlaub/antraege/{id}/storno` (Übergang für ältere App-Stände: nur eigene offene Anträge)
- `GET /api/mein-urlaub/antraege`, `POST /api/mein-urlaub/antraege/{id}/zurueckziehen`
- `GET /api/kalender/mobile`, `GET /api/kalender/mobile/tag`, `GET /api/kalender/mobile/geburtstage` (Code nur im Header `X-Auth-Token`)
- `GET /api/abwesenheit/team`
- `GET /api/push/vapid-key`, `POST /api/push/subscribe`
- `GET /api/kunden`, `GET /api/arbeitsgaenge`, `GET /api/anfragen`, `GET /api/anfragen/{id}`
- `GET /api/lieferanten/{id}`, `GET /api/lieferanten/bilder/file/{datei}` (auch `/vorschau`),
  `GET /api/lieferanten/{id}/dokumente`, `GET /api/lieferanten/{id}/dokumente/{dokId}/download`
- Projekte und Anfragen (`/api/projekte/{id}` bzw. `/api/anfragen/{id}`):
  `GET`/`POST …/dokumente`, `GET`/`POST …/notizen`, `PATCH`/`DELETE …/notizen/{nid}`,
  `POST`/`DELETE …/notizen/{nid}/bilder…`
- `GET` und `POST /api/reklamationen/lieferant/{id}`, `GET /api/reklamationen/{id}`,
  `POST /api/reklamationen/{id}/bilder`
- `GET /api/zeitverwaltung/feiertage/zwischen`
- `GET /api/scans/rechte`, `GET`/`POST /api/scans`, `GET`/`PUT /api/scans/{id}`,
  `GET /api/scans/{id}/vorschau`, `POST /api/scans/{id}/gesehen`
- `GET /api/wareneingang/stand`, `GET /api/wareneingang/lieferungen`, `GET /api/wareneingang/lieferungen/{id}`,
  `POST /api/wareneingang/lieferungen/{id}/kontrolle`, `GET /api/wareneingang/kontrollen/vorgang/{vorgangId}`,
  `POST /api/wareneingang/kontrollen/{id}/fotos`
- `GET /api/buchhaltung/mobile/belege/{id}`, `PUT /api/buchhaltung/mobile/belege/{id}/positionen`,
  `POST /api/buchhaltung/mobile/mwst-rechner`
- `POST /api/spracheingabe/transkribieren`, `GET /api/spracheingabe/verfuegbar`
- `GET /api/images/{datei}`, `GET /api/dokumente/{datei}` (auch `/thumbnail` und `/anzeige`)

**Antwortcodes der Absicherung:** `401` = nicht angemeldet bzw. Token
ungültig, `403` = angemeldet, aber nicht berechtigt (oder CSRF-Token fehlt).
Ausnahme ohne Anmeldung: Ein Seitenaufruf im Browser (GET/HEAD mit `Accept: text/html`,
kein `/api`-, `/actuator`-, `/zeiterfassung`-, `/assets/`- oder `/static/`-Pfad, keine
Dateiendung) bekommt statt `401` ein `302` auf `/login?weiter=<kodierter Pfad + Query>`
(nur bei sicherem Ziel, sonst `/login`); nach dem Anmelden geht es dorthin zurück.
API-Aufrufe bleiben `401 {"success":false,"message":"Nicht authentifiziert."}`.

---

## 1. Anmeldung, Benutzer und Rechte

### AuthController

**Basis-URL:** `/api/auth`

Anmelden und Abmelden selbst haben keine Controller-Methode: `POST /api/auth/login` (Formular-Login mit `username` und `password`) und `POST /api/auth/logout` stellt Spring Security bereit. `login`, `logout`, `register` und `bootstrap-status` gehen ohne Anmeldung.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/bootstrap-status` | Gibt es schon Login-Benutzer, ist die Ersteinrichtung nötig? (ohne Anmeldung) |
| `POST` | `/register` | Ersten Benutzer anlegen, nur in der Einrichtungsphase, sonst `403` (ohne Anmeldung) |
| `GET` | `/me` | Angemeldeter Benutzer mit Rollen, verknüpftem Mitarbeiter und Einrichtungs-Hinweisen |
| `PUT` | `/me/credentials` | Eigenen Benutzernamen und/oder eigenes Passwort ändern |

### FrontendUserController

**Basis-URL:** `/api/frontend-users`

Ganzer Pfad nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Login-Benutzer *(nur Admin)* |
| `POST` | `/` | Login-Benutzer anlegen oder ändern *(nur Admin)* |
| `DELETE` | `/{id}` | Login-Benutzer löschen *(nur Admin)* |

### AbteilungBerechtigungController

**Basis-URL:** `/api/abteilungen`

Rechte je Abteilung (welche Dokumenttypen sie sehen, ob sie Rechnungen genehmigen darf usw.). Seit V462 zusätzlich `darfFinanzenSehen` (Bereich „Finanzen & Controlling“) und `darfLohnSehen` (Löhne, Lohnabrechnungen und Lohnfelder der Mitarbeiter, siehe `LohnZugriff`).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/berechtigungen` | Alle Abteilungen mit ihren Berechtigungen |
| `GET` | `/{id}/berechtigungen` | Berechtigungen einer Abteilung |
| `PUT` | `/{id}/berechtigungen` | Berechtigungen einer Abteilung ändern *(nur Admin)* |
| `GET` | `/dokumenttypen` | Alle Dokumenttypen, für die es Rechte gibt |

### DatensatzLockController

**Basis-URL:** `/api/datensatz-locks`

Bearbeitungssperre, damit nicht zwei Personen gleichzeitig dasselbe Dokument bearbeiten. `typ` ist `AUSGANG` oder `EINGANG`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/{typ}/{id}/acquire` | Sperre holen oder übernehmen; `409`, wenn jemand anderes sie hält |
| `POST` | `/{typ}/{id}/heartbeat` | Sperre am Leben halten |
| `DELETE` | `/{typ}/{id}` | Sperre freigeben |

### EntityLastAccessedController

**Basis-URL:** `/api/last-accessed`

„Zuletzt aufgerufen“-Reihenfolge je Liste, pro Benutzer und geräteübergreifend.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{entityType}` | Zuletzt aufgerufene Einträge einer Liste (z. B. Projekte, Anfragen) |
| `POST` | `/{entityType}/{entityId}` | Aufruf eines Eintrags merken |

---

## 2. Anfragen

### AnfrageController

**Basis-URL:** `/api/anfragen`

Den früheren `AngebotController` unter `/api/angebote` gibt es nicht mehr; Angebote hängen an Anfragen bzw. sind Ausgangsdokumente (Abschnitt 5).

Antworten mit einer Anfrage tragen neben `betrag` (brutto) auch `betragNetto`; beim Kleinunternehmer sind beide gleich.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/freigabe-status` | Jüngste digitale Freigabe (Angebot/AB) je Anfrage (`ids`) |
| `POST` | `/` | Anfrage anlegen (JSON) |
| `POST` | `/` | Anfrage mit Bild anlegen (multipart) |
| `GET` | `/` | Anfragen suchen, ohne Seiten (wenn kein `page` mitkommt) |
| `GET` | `/` | Anfragen seitenweise (sobald `page` gesetzt ist), mit Filtern für Freigabe, Status, Herkunft und Sortierung |
| `GET` | `/jahre` | Jahre mit Anfragen (für den Filter) |
| `DELETE` | `/{id}` | Anfrage löschen (`cascadeKunde=true` löscht den Kunden mit, wenn möglich) |
| `PUT` | `/{id}` | Anfrage ändern (JSON) |
| `PATCH` | `/{id}/kurzbeschreibung` | Kurzbeschreibung ändern (reiner Text) |
| `PATCH` | `/{id}/abgeschlossen` | Haken „Beendet“ setzen oder entfernen (`abgeschlossen`), ohne andere Felder zu ändern |
| `PUT` | `/{id}` | Anfrage mit Bild ändern (multipart) |
| `GET` | `/{id}` | Einzelne Anfrage, mit `emailAnzahl` (Zahl der E-Mail-Verläufe für den Reiter; die Mails selbst: `GET /api/emails/reiter/anfrage/{id}`) |
| `GET` | `/{id}/projekt-vorlage` | Daten zum Anlegen eines Projekts aus der Anfrage |
| `GET` | `/{id}/produktkategorien-vorschlag` | Produktkategorien aus Angebot/AB als Vorschlag für das Projekt |
| `POST` | `/{anfrageId}/emails` | E-Mail-Adresse zur Anfrage hinzufügen |

### AnfrageDokumentController

**Basis-URL:** `/api/anfragen`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/{anfrageID}/dokumente` | Dokumente zur Anfrage hochladen (optional `staende=true`: frühere Stände aufheben) |
| `GET` | `/{anfrageID}/dokumente` | Dokumente der Anfrage (optional `gruppe`) |
| `GET` | `/{anfrageID}/email-dokumente` | Versendbare Dokumente (Anfrage, AB) für den Mail-Dialog |
| `DELETE` | `/{anfrageID}/dokumente/{dokumentID}` | Dokument der Anfrage löschen |

### AnfrageNotizController

**Basis-URL:** `/api/anfragen`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{anfrageId}/notizen` | Notizen der Anfrage |
| `POST` | `/{anfrageId}/notizen` | Notiz anlegen |
| `PATCH` | `/{anfrageId}/notizen/{notizId}` | Notiz ändern |
| `DELETE` | `/{anfrageId}/notizen/{notizId}` | Notiz löschen |
| `POST` | `/{anfrageId}/notizen/{notizId}/bilder` | Bild zu einer Notiz hochladen |
| `DELETE` | `/{anfrageId}/notizen/{notizId}/bilder/{bildId}` | Bild einer Notiz löschen |

### AnfrageZugangController

**Basis-URL:** `/api/anfragen/{id}/zugang` – nur am PC, nicht für die Handy-App. Hintergrund und Vertrag mit dem Freigabe-Dienst: [ANFRAGE_ZUGANG.md](ANFRAGE_ZUGANG.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Stand je E-Mail-Adresse der Anfrage. Antwortet der Dienst nicht: 200 mit `stoerung` |
| `POST` | `/` | Freigeben oder verlängern, Body `{email}` |
| `POST` | `/entziehen` | Freigabe entziehen, Body `{email}` |

Antwort immer `{sichtbar, bezeichnung, stoerung, zugaenge: [{email, frei, gueltigBis, mailGeplantUm}], mailVerschickt}`. `mailVerschickt` nur nach dem Freigeben: `true`/`false` beim sofortigen Versand, `false` auch, wenn sich die Mail nicht vormerken ließ, sonst `null`. `mailGeplantUm` ist der Zeitpunkt (ISO, UTC), zu dem eine wartende Mail rausgeht, sonst `null`. Fehler als `{message}`: `400` Adresse fehlt, ist ungültig oder steht nicht in der Anfrage; `403` Benutzer ohne zugeordneten Mitarbeiter (nur `POST`); `404` Anfrage gibt es nicht; `409` nicht eingerichtet, Stichwort fehlt im Titel oder für die Adresse läuft gerade schon eine andere Änderung (nur `POST`); `502` Dienst nicht erreichbar oder lehnt ab.

---

## 3. Projekte

### ProjektController

**Basis-URL:** `/api/projekte`

Antworten mit einem Projekt tragen neben `bruttoPreis` auch `nettoPreis`; beim Kleinunternehmer sind beide gleich.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/freigabe-status` | Jüngste digitale Freigabe (Angebot/AB) je Projekt (`ids`) |
| `POST` | `/` | Projekt mit Bild und Dokumenten anlegen (multipart) |
| `POST` | `/` | Projekt anlegen (JSON). Mit `auftragsnummerAutomatisch: true` vergibt der Server die Nummer beim Speichern (nur bei eigenem Muster; eine mitgeschickte zählt dann nicht) |
| `POST` | `/{projektId}/anfragen/{anfrageId}/zusammenfuehren` | Anfrage in das Projekt übernehmen (`409` bei Konflikt) |
| `GET` | `/{projektID}/stueckliste.pdf` | Stückliste als PDF |
| `PUT` | `/{projektID}` | Projekt mit Bild ändern (multipart) |
| `PUT` | `/{projektID}` | Projekt ändern (JSON) |
| `PATCH` | `/{projektID}/abgeschlossen` | Haken „Beendet“ setzen oder entfernen |
| `POST` | `/{projektID}/materialkosten` | Einen manuellen Materialkosten-Eintrag anhängen (vorhandene bleiben) |
| `PATCH` | `/{projektID}/kurzbeschreibung` | Kurzbeschreibung ändern (reiner Text) |
| `POST` | `/{projektID}/materialkosten/artikel` | Artikel als Materialkosten hinzufügen |
| `DELETE` | `/{projektID}/materialkosten/artikel/{artikelInProjektID}` | Artikel aus den Materialkosten entfernen |
| `PATCH` | `/{projektID}/materialkosten/artikel/{artikelInProjektID}` | Artikel in den Materialkosten ändern |
| `DELETE` | `/{projektID}/materialkosten/{materialID}` | Materialkosten-Eintrag entfernen |
| `POST` | `/{projektID}/produktkategorien` | Produktkategorien zum Projekt hinzufügen |
| `PATCH` | `/{projektID}/produktkategorien/{kategorieID}` | Produktkategorie im Projekt ändern |
| `DELETE` | `/{projektID}/produktkategorien/{kategorieID}` | Produktkategorie aus dem Projekt entfernen |
| `GET` | `/{projektID}/produktkategorien/{ppkId}/referenziert` | Hängen Zeitbuchungen an dieser Projekt-Kategorie? |
| `DELETE` | `/{projektID}` | Projekt löschen; 409 `{message}`, solange Belege daran hängen. Zählen ihre Kosten noch, nennt die Meldung die Anzahl zum Umordnen; sind nur noch verworfene, stornierte oder Bareinnahmen übrig, sagt sie, dass das Projekt bleibt |
| `POST` | `/{projektID}/dokumente` | Dokumente zum Projekt hochladen (optional `staende=true`: frühere Stände aufheben) |
| `GET` | `/{projektID}/dokumente` | Dokumente des Projekts |
| `GET` | `/{projektID}/rechnungen` | Rechnungen des Projekts |
| `GET` | `/{projektID}/eingangsrechnungen` | Zugeordnete Lieferanten-Rechnungen (Nachkalkulation „Materialkosten“) und Belege ohne Dokument (Kassenbon, Ersatzbeleg). Bei Belegen ist `dokumentId` leer und `belegId` gesetzt; `pdfUrl` steht dort nur mit dem Recht „Belege sehen“. In `dokumentenKette` stehen Werkstoffzeugnisse nur, wenn ein Teil zum Projekt gehört ([WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md)) |
| `GET` | `/{projektID}/nachkalkulation` | Ergebnis laut Nachkalkulation: `{netto, arbeitskosten, material, kundenabzuege, ergebnis}` (`kundenabzuege` = Skonto und Nachlässe netto, im Ergebnis schon abgezogen), netto mit zwei Nachkommastellen. Rechte wie `/eingangsrechnungen` (ohne Anmeldung 401, für die Handy-App nicht freigegeben). Ohne Recht auf Lieferantenrechnungen sind `material` und `ergebnis` `null`, sonst immer die volle Summe. Unbekanntes Projekt 404. Regeln: `docs/erfolgsanalyse-finanzen-api.md` |
| `GET` | `/{projektID}/email-dokumente` | Versendbare Dokumente für den Mail-Dialog |
| `GET` | `/offene-posten` | Offene Geschäftsdokumente aller Projekte; Mahnungen mit `perPost` (ohne E-Mail, zum Drucken) und `gedrucktAm`, weder gedruckt noch gemailt ist ihr `faelligkeitsdatum` `null`; Rechnungen mit Skonto, Frist und Zahlung ([skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md)) |
| `GET` | `/umsatz/statistiken` | Erfolgsanalyse für Jahr/Monat (`jahr`, optional `monat`). Umsatz überall netto aus allen gestellten Rechnungen (wie die Rechnungsübersicht, egal ob bezahlt; Gutschrift/Storno mindern). `monatsUmsaetze[]`: `diesesJahr`/`letztesJahr` (Umsatz netto nach Rechnungsdatum), `lieferantenkosten`/`…Vorjahr` (bezahlte Eingangsrechnungen netto, je einmal), `belegausgaben`/`belegausgabenVorjahr` („Kassenbons & Barausgaben“: geprüfte Belege ohne Lieferantenrechnung nach Belegdatum, netto, beim Kleinunternehmer brutto; nie `null`), `kundenabzuege`/`kundenabzuegeVorjahr` (Skonto und Nachlässe netto im Monat der Zahlung), `lohnkosten`/`lohnkostenVorjahr` (Brutto laut Lohnabrechnungen + AG-Anteil SV + BG). `fehlendeLohnabrechnungen[]` = `{mitarbeiterId, mitarbeiterName, jahr, monat}`, sortiert nach Monat, dann Name; nur das angefragte Jahr, mit `monat` nur Januar bis dahin. Fehlt = Monat vorbei, Mitarbeiter aktiv, Mensch, nicht „Geschäftsführer sozialversicherungsfrei“, mit Haken „Geschäftsführer“ nur bei „Geschäftsführer sozialversicherungspflichtig“ (Inhaber zählt nicht), zu Monatsende eingetreten, keine Abrechnung mit Bruttolohn, kein Vermerk „Kein Lohn“. `keineLohnabrechnungenImJahr` = vergangenes Jahr ohne eine einzige Abrechnung mit Bruttolohn (Liste dann leer). Ohne Lohnrecht (Admin, Geschäftsführung oder Abteilung mit „Löhne sehen“, `LohnZugriff`) sind `lohnkosten*`, `fehlendeLohnabrechnungen` und `keineLohnabrechnungenImJahr` `null`. Nur mit Finanzen-Recht: `monatsUmsaetze[].festeKosten`/`festeKostenVorjahr` (feste Kosten gleichmäßig je Monat), `offeneKundenrechnungen {anzahl, summeBrutto}` und `bwaAbgleich {jahr, bisMonat, ergebnisVorSteuern} \| null`, sonst `null` – Details in `docs/erfolgsanalyse-finanzen-api.md`. `topKunden[].umsatzNetto` = Nettosumme der Rechnungen je Kunde (kein `umsatzBrutto` mehr), `ortHeatmap[].umsatz` netto; `topKunden[].ergebnisNachkalkulation` = Summe der Projektergebnisse, dieselbe Zahl wie `/{projektID}/nachkalkulation` |
| `GET` | `/umsatz/lieferantenkosten-jahresuebersicht` | Lieferantenkosten je Jahr (Erfolgsanalyse) |
| `GET` | `/umsatz/lieferanten-performance` | Lieferanten-Auswertung (optional Jahr/Monat) |
| `DELETE` | `/{projektID}/dokumente/{dokumentID}` | Dokument des Projekts löschen |
| `GET` | `/` | Projekte suchen und filtern (`page`, `size`) |
| `GET` | `/jahre` | Jahre mit Projekten (Jahres-Filter) |
| `GET` | `/export-pdf` | PDF-Liste aller nicht beendeten Projekte (Vorschau im Browser) |
| `GET` | `/simple` | Schlanke Projektliste für Auswahlfelder |
| `GET` | `/suche` | Schnellsuche (höchstens 10 Treffer) für die Bestellungs-Zuordnung |
| `GET` | `/naechste-auftragsnummer` | Voraussichtliche Auftragsnummer (`datum`, `kundeId`), verbraucht nichts. Mit eigenem Muster `eigenesMuster: true`: `auftragsnummer` ist nur eine Vorschau, `prefix` leer; fehlt der nötige Kunde, ist sie leer und `hinweis` sagt warum |
| `GET` | `/auftragsnummer-verfuegbar` | Ist eine Auftragsnummer noch frei? |
| `GET` | `/{id}` | Einzelnes Projekt, mit `emailAnzahl` (Zahl der E-Mail-Verläufe für den Reiter, auch in den Antworten der Änderungs-Aufrufe; die Mails selbst: `GET /api/emails/reiter/projekt/{id}`) |
| `GET` | `/{projektId}/notizen` | Notizen des Projekts (neueste zuerst) |
| `POST` | `/{projektId}/emails` | E-Mail-Adresse zum Projekt hinzufügen |
| `POST` | `/{projektId}/notizen` | Notiz anlegen |
| `PATCH` | `/{projektId}/notizen/{notizId}` | Notiz ändern |
| `DELETE` | `/{projektId}/notizen/{notizId}` | Notiz löschen |
| `POST` | `/{projektId}/notizen/{notizId}/bilder` | Bild zu einer Notiz hochladen |
| `DELETE` | `/{projektId}/notizen/{notizId}/bilder/{bildId}` | Bild einer Notiz löschen |

### KundenzahlungController

**Basis-URL:** `/api/projekte/dokumente`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `PUT` | `/{id}/bezahlt` | Zahlung einer Ausgangsrechnung erfassen, ändern oder zurücknehmen: `{bezahlt, bezahltAm, gezahltBrutto, restErlassen}`. Mahnungen: `400`. Rechte wie Offene Posten (Finanzen). Felder, Skonto-Regel und Meldungen: [skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md) |

### DateiStaendeController

**Basis-URL:** `/api/datei-staende/{dateiname}` – frühere Stände von Excel-, HiCAD- und Tenado-Dateien, Regeln und Felder in `docs/datei-staende-api.md`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Aufgehobene Stände, Speicherbedarf und `letzterFehler` (`null`, `KEIN_PLATZ`, `NICHT_LESBAR`) |
| `PUT` | `/` | Aufheben ein- oder ausschalten (`{"aktiv": true}`); Ausschalten löscht alle Stände |
| `GET` | `/{standId}/download` | Stand herunterladen (409, wenn er beschädigt ist) |
| `POST` | `/{standId}/wiederherstellen` | Stand in den Datei-Ordner zurückholen |

### BaustellenblattController

Baustellenblatt zum Ausdrucken (A4 hoch, eine Seite): oben Firmenlogo, Titel und die Angaben Projekt (Bauvorhaben), Auftragsnummer bzw. bei der Anfrage „Anfrage: Nr. &lt;id&gt;“, Kunde, Adresse, Kundennummer und Druckdatum (heute, Berliner Zeit), dann eine Linie in Firmenfarbe und bis zum unteren Rand ein hellgraues 5-mm-Karo für Skizzen und Notizen. Adresse = Baustellen-Adresse (Projekt: Straße/PLZ/Ort, Anfrage: Projekt-Straße/-PLZ/-Ort); ist sie leer, die Kundenadresse. Leere Angaben stehen als „–“ da. Das PDF wird **nicht** gespeichert (anders als die Stückliste). Antwort `200 application/pdf`, `Content-Disposition: inline; filename="…"`, `Cache-Control: no-store`; unbekannte ID → `404 {message}`, keine Zahl als ID → `400`. Nur angemeldete PC-Sitzung (wie Projekt/Anfrage lesen), nicht für die Handy-App.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/projekte/{id}/baustellenblatt.pdf` | Baustellenblatt eines Projekts, Datei `Baustellenblatt_<Auftragsnummer>.pdf` (nur `A–Z a–z 0–9 _ -`, Rest `_`, höchstens 60 Zeichen; ohne Auftragsnummer die ID); `404` „Projekt nicht gefunden.“ |
| `GET` | `/api/anfragen/{id}/baustellenblatt.pdf` | Baustellenblatt einer Anfrage, Datei `Baustellenblatt_Anfrage_<id>.pdf`; `404` „Anfrage nicht gefunden.“ |

### ProjektWartungController

**Basis-URL:** `/api/admin/projekte`

Wartungsläufe ohne Knopf im Frontend, Aufruf siehe `ADMIN_ENDPUNKTE.md`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/preise-nachtragen` | Fehlende Auftragspreise nachtragen (nach Endabrechnung Rechnungssumme, sonst höherer Betrag aus Angebot/AB/Nachtrag und Rechnungen) *(nur Admin)* |
| `POST` | `/rabatt-betraege-korrigieren` | Netto/Brutto von Bestandsdokumenten mit Rabatt neu rechnen *(nur Admin)* |

---

## 4. Kunden

### KundeController

**Basis-URL:** `/api/kunden`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Kunden suchen (`q`, `name`, `nummer`, `ort`, `email`, `typ`, `kundenart`, `angabenFehlen`, `page`, `size` – höchstens 50 je Seite, Antwort mit `gesamt`) |
| `GET` | `/duplikat-check` | Mögliche Dubletten beim Anlegen (E-Mail, Telefon, Name + PLZ …) |
| `POST` | `/` | Kunde anlegen; bei Dubletten-Verdacht `409` mit Trefferliste, bestätigen per Header `X-Duplikat-Bestaetigt: true` |
| `PUT` | `/{id}` | Kunde ändern |
| `GET` | `/next-kundennummer` | Nächste freie Kundennummer |
| `GET` | `/{id}` | Kunde mit Details, mit `emailAnzahl` (Zahl der E-Mail-Verläufe seiner Projekte und Anfragen; die Mails selbst: `GET /api/emails/reiter/kunde/{id}`) und `statistik` (`gesamtUmsatz` = Auftragspreise brutto, `gesamtErgebnis` = Summe der Projektergebnisse netto, siehe `GET /api/projekte/{projektID}/nachkalkulation`) |
| `POST` | `/{id}/emails` | E-Mail-Adresse zum Kunden hinzufügen |
| `GET` | `/{id}/notizen` | Notizen des Kunden (optional Suche `q`) |
| `POST` | `/{id}/notizen` | Notiz anlegen |
| `DELETE` | `/{id}/notizen/{notizId}` | Notiz löschen |

`q` und `email` suchen auch in allen Ansprechpartnern (`q`: Name, Aufgabe, Telefon, Handy, E-Mail; `email`: Adresse).

**Ansprechpartner in den Antworten (V482):** `ansprechspartner` („Vorname Nachname“ des Hauptansprechpartners oder `null`) ist nur noch lesbar; Anlegen/Ändern übergehen das Feld, gepflegt wird über den `KundeAnsprechpartnerController`. `anredeAnschreiben` ist die Anrede für Briefe und Mails: Gibt es einen Hauptansprechpartner, zählt nur seine (ohne Eintrag `null` = „Sehr geehrte Damen und Herren“), sonst `anrede` des Kunden. Dasselbe liefert `kundenAnrede` in Projekt- und Anfrage-Antworten. `GET /{id}` hat zusätzlich `ansprechpartnerAnzahl`.

Feld `geburtstag` (`YYYY-MM-DD` oder `null`): schreiben über Anlegen/Ändern (`POST /`, `PUT /{id}`), lesen nur in den Details (`GET /{id}`, auch die Antworten von Datenschutz-Sperre und Anonymisieren) – Datenminimierung: Suche/Liste, die Antwort von Anlegen/Ändern und der Kunde in Projekt-Antworten tragen ihn nicht. Ansprechpartner haben ihren eigenen Geburtstag. Ein Datum in der Zukunft → 400 („Der Geburtstag darf nicht in der Zukunft liegen.“ im Feldfehler). Sperren und Anonymisieren (Datenschutz) leeren ihn. Im Kalender erscheint er ohne Jahr (`GET /api/kalender/geburtstage`).

**Kundenart, USt-IdNr., Leitweg-ID (V470):** Felder `kundenart` (`PRIVAT` | `FIRMA` | `OEFFENTLICH`, in Antworten nie `null`), `ustIdNr` und `leitwegId` (je `string` oder `null`) in Liste, Details, Anlegen/Ändern und im Kunden der Projekt-Antwort. Regeln beim Speichern (`util/kunde/KundenSteuerAngaben`):
- `kundenart` fehlt → beim Anlegen `PRIVAT`, beim Ändern unverändert; unbekannter Wert → 400 „Bitte wähle, ob es ein Privatkunde, eine Firma oder ein öffentlicher Auftraggeber ist.“
- `ustIdNr`: Leerraum weg, groß; leer → `null`; Länderkürzel + 2–12 Zeichen, bei `DE` genau 9 Ziffern, sonst 400 „Die USt-IdNr. stimmt nicht. Sie beginnt mit dem Länderkürzel, z. B. DE123456789.“
- `leitwegId`: getrimmt, groß; leer → `null`; `Grob(2–12 Ziffern)[-Fein(1–30 Buchstaben/Ziffern)]-Prüfziffer(2)`, Prüfziffer ISO/IEC 7064 Mod 97-10, sonst 400 „Die Leitweg-ID stimmt nicht. Sie steht im Auftrag der Behörde, z. B. 04011000-1234512345-06.“
- Je Art: `PRIVAT` → beide Felder werden geleert; `FIRMA` → `leitwegId` wird geleert; `OEFFENTLICH` → beide erlaubt. Geprüft wird nur, was stehen bleibt. Beim Ändern gelten `ustIdNr`/`leitwegId` wie alle Felder als neuer Stand (fehlen sie, werden sie geleert).
- Suche: `kundenart` filtert nach Art (unbekannt → 400 wie oben), `angabenFehlen=true` liefert nur Firmen ohne USt-IdNr. und öffentliche Auftraggeber ohne Leitweg-ID (in der Datenbank).
- Bestand: V470 ordnet vorhandene Kunden einmalig nach dem Namen zu – Rechtsform oder Firmenwort (GmbH, Hausverwaltung …) → `FIRMA`, ganzes Behördenwort (Stadt, Gemeinde, Landkreis, Zweckverband, Freistaat, Bauamt, Schule, Grundschule, Gymnasium …) → `OEFFENTLICH`, sonst `PRIVAT` (auch WEG, Fahrschule). Namen wie „Markt …“, „Staatliches …“ oder „Bundesamt …“ erkennt sie nicht automatisch; solche Kunden stellt das Büro im Kundeneditor selbst um. Regeln im Kopf der Migration, PG-Test `DatenbankKompatibilitaetKundenartMigrationTest`.
- Anonymisieren leert USt-IdNr. und Leitweg-ID; die Kundenart bleibt. Die Datenschutz-Sperre lässt beide stehen (wie die Anschrift).
- Die ausgehende E-Rechnung nimmt beide aus dem Kunden des Dokuments (`ZUGFERD_E_INVOICING.md`).

**Skonto (V495):** Felder `skontoRegel` (`STANDARD` | `EIGENES` | `KEIN`), `skontoProzent`, `skontoTage` in Liste, Details und Anlegen/Ändern. Änderbar nur, wenn in den Einstellungen „je Kunde“ gilt, sonst 403; unveränderte Werte gehen immer durch ([skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md)).

---

### KundeAnsprechpartnerController

**Basis-URL:** `/api/kunden/{kundeId}/ansprechpartner`

Ansprechpartner eines Kunden (Reiter „Ansprechpartner“). Für angemeldete Büro-Nutzer (Session + CSRF), nicht für die Handy-App. Felder, Grenzen und Fehlertexte wie beim `LieferantAnsprechpartnerController` (gemeinsame Prüfung `AnsprechpartnerEingabe`), in Antworten zusätzlich `hauptansprechpartner`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Hauptansprechpartner zuerst, dann nach Nachname, Vorname; höchstens 200. Gesperrter Kunde → leere Liste |
| `POST` | `/` | Anlegen → 201 (höchstens 200 je Kunde). Der erste wird von selbst Hauptansprechpartner |
| `PUT` | `/{ansprechpartnerId}` | Ändern (alle Felder, leere werden geleert; die Markierung bleibt) |
| `PUT` | `/{ansprechpartnerId}/haupt` | Zum Hauptansprechpartner machen → 200 mit der ganzen Liste |
| `DELETE` | `/{ansprechpartnerId}` | Löschen → 204. War es der Hauptansprechpartner, rückt niemand nach |

Fehler: 400 wie bei Lieferanten; 404 „Kunde nicht gefunden.“ bzw. „Ansprechpartner nicht gefunden.“; 409 bei Kunden, die aus Datenschutzgründen gesperrt sind.

Im Hintergrund:
- Höchstens ein Hauptansprechpartner je Kunde (Teilindex); Änderungen sperren die Kundenzeile, gleichzeitige Klicks laufen nacheinander.
- Name und Anrede des Hauptansprechpartners stehen auf neuen Dokumenten, Mahnungen, automatischen Auftragsbestätigungen und in Mail-Vorlagen. Schon gespeicherte Dokumente ändern sich nicht.
- Telefon und Handy kennen Anruferkennung und FRITZ!Box-Telefonbuch, die E-Mail schlägt das E-Mail-Center vor. Mails von genau dieser Adresse gehören zum Kunden, die Domain zählt nicht. Eine neue Adresse holt automatisch einsortierten Spam zurück.
- Kunde löschen, sperren oder anonymisieren löscht alle Ansprechpartner.
- V482 hat das frühere Textfeld übernommen: ganzer Text als Nachname, Anrede und Geburtstag des Kunden dazu; der Geburtstag steht danach nur noch beim Ansprechpartner.

---

## 5. Ausgangsdokumente: Angebote, Auftragsbestätigungen, Rechnungen

### AusgangsGeschaeftsDokumentController

**Basis-URL:** `/api/ausgangs-dokumente`

Angebote, Auftragsbestätigungen, Rechnungen, Mahnungen usw. als Ausgangsdokumente.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/freigabe-status` | Jüngste digitale Freigabe je Dokument (`ids`) |
| `GET` | `/{id}/freigabe-audit` | Nachweis einer angenommenen Freigabe (E-Mail, IP, Zeit, Hash) |
| `GET` | `/{id}` | Einzelnes Dokument. Leistungsdatum: `leistungsdatum` (Tag oder Beginn) und `leistungsdatumBis` (Ende; `null` = einzelner Tag), ISO `JJJJ-MM-TT`, beide `null` = nichts eingetragen. Wie alle Antworten mit diesem Dokument (auch die Listen) mit `ersatzFuerId`/`ersatzFuerNummer` bzw. `ersetztDurchId`/`ersetztDurchNummer` („Neue Rechnung aus Storno“; `ersetztDurch…` auch an der Stornorechnung; sonst `null`). Umsatzsteuer: `steuerart` (`REGEL`, `KLEINUNTERNEHMER`, `BAULEISTUNG_13B`), `mwstSatz` (Anteil, nie `null`), `steuerHinweis` (Pflichttext oder `null`). Nur hier und in Antworten auf `POST`/`PUT`: `steuerartVorschlag` (worauf sich das noch änderbare Dokument umstellen lässt, sonst `null`), `steuerartVorschlagGrund` (`VORGANG`: die gestellte Rechnung im Auftrag hat diese Steuerart; `ERSATZRECHNUNG` bzw. `FIRMENEINSTELLUNG`: kommt aus der Einstellung unter Firma; `null` ohne Vorschlag), `steuerartSperrgrund` (warum das Umstellen nicht geht) und `bauleistung` (Schalter „Bauleistung an Baubetrieb (§ 13b)“: `{aktiv, sperrgrund}`; `sperrgrund` = warum er sich gerade nicht umlegen lässt, sonst `null`; `bauleistung` selbst ist `null`, wenn es keinen Schalter gibt: Betrieb ist Kleinunternehmer (auch bei einem § 13b-Dokument), Storno/Gutschrift, nicht mehr änderbar) Skonto: `skontoProzent`, `skontoTage`, `skontoZusage` ([skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md)) |
| `GET` | `/projekt/{projektId}` | Alle Dokumente eines Projekts |
| `GET` | `/anfrage/{anfrageId}` | Alle Dokumente einer Anfrage |
| `GET` | `/projekt/{projektId}/geerbte-rechnungsadresse` | Zuletzt bearbeitete Rechnungsanschrift im Projekt (zum Vorbelegen) |
| `GET` | `/anfrage/{anfrageId}/geerbte-rechnungsadresse` | Dasselbe für eine Anfrage |
| `POST` | `/` | Dokument anlegen; holt gleich die Bearbeitungssperre. Die Umsatzsteuer bestimmt der Server (`SteuerartErmittlung`), ein `mwstSatz` im Body wird nicht beachtet (auch nicht bei `PUT`). Optional `leistungsdatum`, `leistungsdatumBis` (gleiches Ende wie Beginn wird zum einzelnen Tag); `400` `{message}`: „Bitte auch den Beginn der Arbeiten eintragen.“ bzw. „Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.“ Gutschrift ohne Angabe: Wert der Rechnung |
| `PUT` | `/{id}` | Dokument ändern (nur ungebucht und mit Bearbeitungssperre, sonst `409`). Erzeugt keinen Stand, merkt sich nur den Bearbeiter für den nächsten Stand. Optional `wiederherstellungsZaehler` (Wert aus `GET /{id}`): weicht er ab, wurde das Dokument inzwischen auf einen älteren Stand zurückgesetzt → `409` `{message}`, nichts gespeichert. Antwort und `GET /{id}` liefern `wiederherstellungsZaehler`. `leistungsdatum` und `leistungsdatumBis`: der gesendete Wert gilt immer, `null` oder fehlend löscht; `400` wie bei `POST` Weniger Skonto als dem Kunden zugesagt: `409` `{message}` ohne `skontoAbweichungBestaetigt: true`, ebenso bei `POST` |
| `POST` | `/{id}/buchen` | Dokument buchen, danach ist es gesperrt. `400` „In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer. Stell die Umsatzsteuer erst um.“, wenn die Rechnung davon abweicht (nicht bei Storno und Gutschrift); es wird nichts gespeichert. `hinweis` in der Antwort, wenn eine Gutschrift an der bezahlten Rechnung einen Nachlass entstehen oder wachsen lässt, sonst `null` |
| `POST` | `/{id}/email-versendet` | Nach dem Mail-Versand buchen und Versanddatum setzen. `400` und `hinweis` wie bei `/buchen`; der Editor bucht deshalb schon vor dem Senden |
| `DELETE` | `/{id}` | Entwurf mit Begründung (`begruendung`) löschen, Eintrag im Prüfprotokoll (nicht wenn gebucht, versandt, digital angenommen oder storniert) |
| `GET` | `/{id}/historie` | Änderungsverlauf (Prüfprotokoll) eines Dokuments |
| `GET` | `/historie/nummer/{dokumentNummer}` | Verlauf über die Dokumentnummer, auch für gelöschte Dokumente |
| `GET` | `/{id}/abrechnungsverlauf` | Bisherige Rechnungen und Restbetrag zu einem Basisdokument, dazu `naechsteSteuerart` und `naechsterSteuersatz` (Anteil): was die nächste Rechnung aus diesem Vorgang bekommt |

### AusgangsDokumentSteuerartController

**Basis-URL:** `/api/ausgangs-dokumente`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `PUT` | `/{id}/steuerart` | Dokument auf die Umsatzsteuer der gestellten Rechnung im Auftrag oder der Firmeneinstellung umstellen (siehe `steuerartVorschlag`) oder § 13b ein- (`BAULEISTUNG_13B`) und ausschalten (`REGEL`); beides nicht beim Kleinunternehmer (`400`), außer die gestellte Rechnung im Auftrag hat diese Steuerart. Body `{ "steuerart": "KLEINUNTERNEHMER" }`, Antwort wie `GET /{id}`. Der Nettobetrag bleibt, Brutto sowie Projekt- und Anfragepreis werden neu gerechnet, Eintrag im Prüfprotokoll; gleiche Steuerart = keine Änderung. Rechte wie `PUT /{id}` (`401`, `409` ohne Bearbeitungssperre). `404` „Dokument nicht gefunden.“ `400` `{message}`: ungültiger Wert, Wert passt weder zur gestellten Rechnung im Auftrag noch zur Einstellung unter Firma, Dokument schon verschickt oder gebucht, Storno/Gutschrift (hängt am Original), im Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer. Beim Einschalten von § 13b zusätzlich „Wähl zuerst einen Kunden aus.“, „Geht nur bei Kunden, die als Firma angelegt sind.“, „Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.“ – dieselben Texte kommen beim Buchen und beim Buchen nach dem E-Mail-Versand einer § 13b-Rechnung |

### AusgangsDokumentPdfController

**Basis-URL:** `/api/ausgangs-dokumente` (wie `AusgangsGeschaeftsDokumentController`; ausgelagert in Issue #438, Pfade und Antworten unverändert)

PDF-Ablage und PDF-Vorschauen der Ausgangsdokumente.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/{id}/pdf-speichern` | Exportiertes PDF ablegen (jeder Export eine eigene Datei, Body = PDF-Bytes). Hält danach einen Stand fest, wenn sich der Inhalt seit dem letzten Stand geändert hat (siehe `AusgangsDokumentStandController`); scheitert das, bleibt der Export trotzdem gültig. Antwort `{dateiname}`; `400` bei leerem Body oder Fehler beim Ablegen, `409` bei Versionskonflikt |
| `GET` | `/{id}/pdf` | Rückfall-Link für alte Projekt-Dokumente ohne gespeicherte PDF (`ProjektController` setzt ihn bei `ausgangs-dok-…`-Einträgen): antwortet immer `404` „PDF nicht verfügbar. Bitte exportieren Sie das Dokument erneut.“ Gespeicherte PDFs kommen über den Offenen Posten bzw. `GET /{id}/staende/{standId}/pdf` |

### AusgangsDokumentStornoController

**Basis-URL:** `/api/ausgangs-dokumente` (wie `AusgangsGeschaeftsDokumentController`; ausgelagert, Pfade und Antworten unverändert)

Storno von Rechnungen und „Neue Rechnung aus Storno“.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/{id}/storno` | Gebuchte Rechnung stornieren, legt ein Storno-Gegendokument an (nicht für Stornorechnungen und Entwürfe). Antwort: die Felder der Stornorechnung plus `hinweise` (Liste aus `{art, text}`, `art` = `MITSTORNIERT` oder `ENTWURF_PRUEFEN`) zu betroffenen Schlussrechnungen, dazu `hinweis` wie bei `/buchen` (Storno einer Gutschrift) |
| `POST` | `/{id}/neu-aus-storno` | Neue Rechnung aus einer stornierten Rechnung, Teil-, Abschlags- oder Schlussrechnung; `{id}` darf auch deren Stornorechnung sein (kein Body): Entwurf gleichen Typs mit denselben Inhalten, neuer Nummer und heutigem Datum, am Vorgänger der stornierten Rechnung; holt gleich die Bearbeitungssperre. Antwort wie `GET /{id}`. `404` unbekannt, `400` `{message}` kein Rechnungstyp, nicht storniert oder Regel des Anlegens (Restbetrag, Vorgang abgeschlossen …), `409` `{message}` schon ersetzt (je Rechnung ein Ersatz) bzw. Kunde gesperrt. Einfache Rechnung ohne Restbetrags-Prüfung (wie im Dialog); Abschlagsrechnung behält ihre Nummer. Details: `RECHNUNGSWESEN.md` 4.5 |

### AusgangsDokumentStandController

**Basis-URL:** `/api/ausgangs-dokumente/{id}/staende`

Versionsverlauf eines Ausgangsdokuments („Stände wie bei git“). Ein Stand entsteht nur beim Export (`POST /{id}/pdf-speichern` bei Rechnungstypen und E-Mail-Versand, `POST /{id}/staende/festhalten` bei Druck/PDF von Angebot, Nachtragsangebot, AB) und nur, wenn sich Betreff, Positionen, Netto, MwSt, Zahlungsziel, Skonto, Leistungsdatum oder Rechnungsadresse seit dem letzten Stand geändert haben (das Datum zählt nicht). Automatisches Speichern erzeugt keinen Stand. Stände werden nie geändert oder gelöscht – einzige Ausnahme: Hat der neueste Stand noch kein PDF und wird derselbe Inhalt mit PDF exportiert, bekommt er dieses PDF nachgetragen. Der Hard-Delete eines Entwurfs nimmt sie mit. GoBD-Quelle bleibt das Prüfprotokoll. Rechte wie `GET /api/ausgangs-dokumente/{id}`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/?page=0&size=25` | Seite der Stände, neueste zuerst (`size` 1–50, `page` ≥ 0). Antwort `{staende, gesamt, seite, seitenGroesse, hatMehr, offeneAenderungen, dokumentBearbeitbar}`; `offeneAenderungen` = Änderungen des aktuellen Inhalts gegenüber dem neuesten Stand (`[]` gleich, `null` noch kein Stand). Eintrag: `{id, nummer, art (EXPORT \| VOR_WIEDERHERSTELLEN), festgehaltenAm, festgehaltenVon, bearbeitetVon[], betragNetto, steuerart (Umsatzsteuer dieses Stands, nie null), aenderungen[], wiederhergestelltAusNummer, aktuell, pdfVorhanden}` |
| `POST` | `/festhalten` | Stand ohne PDF festhalten (Drucken und PDF-Knopf bei Angebot, Nachtragsangebot, AB – diese Wege rufen `pdf-speichern` nicht auf). Gleiche Regeln wie nach `pdf-speichern`, Benutzer aus der Anmeldung, keine Sperre nötig. Antwort `{festgehalten, stand}`; bei gleichem Inhalt `festgehalten=false`, `stand=null`. `404`, wenn das Dokument fehlt |
| `GET` | `/{standId}` | Ein Stand mit Inhalt (`betreff, datum, steuerart, mwstSatz, steuerHinweis, zahlungszielTage, leistungsdatum, leistungsdatumBis, rechnungsadresseOverride, positionenJson, htmlInhalt`) und `dokumentBearbeitbar` (ob das aktuelle Dokument noch geändert werden darf); `404`, wenn er nicht zu diesem Dokument gehört |
| `GET` | `/{standId}/pdf` | Das beim Export gespeicherte PDF (inline); `404`, wenn es nicht aufbewahrt ist |
| `POST` | `/{standId}/wiederherstellen` | Inhalt des Stands wieder zum aktuellen machen (Datum bleibt). Nicht exportierte Änderungen werden vorher als Stand `VOR_WIEDERHERSTELLEN` gesichert; Eintrag im Prüfprotokoll. Erhöht `wiederherstellungsZaehler` des Dokuments um 1 (ein Editor mit altem Zähler kann danach nicht mehr überschreiben). Antwort wie `PUT /{id}`. `400` Umsatzsteuer des Stands passt nicht zur gestellten Rechnung im Auftrag oder beim Kleinunternehmer nicht zur Einstellung unter Firma, § 13b-Stand und am Kunden fehlt etwas, gebucht/angenommen/storniert, Stand schon aktuell oder Übernahme fehlgeschlagen, `404` unbekannter Stand, `409` andere Person hält die Bearbeitungssperre |

### AusgangsGeschaeftsDokumentAuditController

**Basis-URL:** `/api/ausgangs-dokumente/audit`

Prüfprotokoll (GoBD) der Ausgangsdokumente.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/export` | Prüfprotokoll eines Zeitraums als CSV (mit Hash-Kette, letzte Spalte `Steuerart`) |
| `GET` | `/anzahl` | Anzahl Einträge im Zeitraum |
| `GET` | `/verify` | Hash-Kette prüfen (intakt oder erste Bruchstelle) |
| `GET` | `/z3-paket` | GoBD-Paket (ZIP) für die Datenträgerüberlassung an den Prüfer, mit `nummern_protokoll.csv` (alle Änderungen an den Nummern-Einstellungen) |

### DokumentGeneratorController

**Basis-URL:** `/api/dokument-generator`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/pdf` | PDF aus Dokumentdaten erzeugen |
| `POST` | `/preview` | PDF-Vorschau (im Browser statt Download) |
| `GET` | `/zugferd-pruefung` | Reichen die Firmendaten für eine E-Rechnung? `204` = ja, sonst `422` mit Meldung |
| `POST` | `/zugferd-pdf` | ZUGFeRD-PDF (E-Rechnung) erzeugen, nur für Rechnungen, Gutschriften und Stornos |

`/zugferd-pdf` lehnt vor jeder Arbeit mit `400` `{message}` ab, wenn `dokumentTyp` keine Rechnung, Teil-, Abschlags-, Schlussrechnung, Gutschrift oder kein Storno ist („Eine E-Rechnung gibt es nur für Rechnungen, Gutschriften und Stornos. Nimm bitte das normale PDF.“), sonst wenn `layoutBlocks` einen Block mit `type` oder `id` gleich `watermark` enthält („Aus einem Entwurf lässt sich keine E-Rechnung erstellen. Nimm bitte das normale PDF.“). `/pdf` und `/preview` gehen für alle Dokumentarten und Entwürfe.

Umsatzsteuer bei `/pdf`, `/preview` und `/zugferd-pdf`: `standId` (gespeicherter Stand wird gedruckt, es gelten dessen Steuerart und Satz; passt er nicht zur Dokumentnummer: `400` „Dieser Stand gehört nicht zum Dokument.“), sonst Steuerart und Satz des gespeicherten Dokuments mit dieser Nummer, sonst `steuerart` aus dem Request, sonst die Firmeneinstellung. `/zugferd-pdf`: `400` `{message}`, wenn das Dokument 0 % Umsatzsteuer ohne Grund (Kleinunternehmer oder § 13b) trägt oder bei § 13b die gültige USt-IdNr. des Kunden fehlt, auch bei Storno und Gutschrift (keine gültige E-Rechnung möglich).

Leistungsdatum in `kopfdaten`: `leistungsDatum` (Tag oder Beginn) und `leistungsDatumBis` (Ende), ISO oder `null`. `{{LEISTUNGSDATUM}}` in der Briefvorlage wird „15.12.2026“ bzw. „01.12.2026 bis 15.12.2026“, ohne Angabe leer; ohne Briefvorlage und in der E-Rechnung steht dann das Rechnungsdatum. `400` `{message}` bei unlesbarem Datum, Ende ohne Beginn oder Ende vor Beginn.

### FormularTemplateController

**Basis-URL:** keine eigene (volle Pfade in der Tabelle)

Briefpapier und Dokumentvorlagen. Schreiben (POST/PUT/DELETE) nur Admins, außer `POST /api/formulare/dokumentnummer`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/formulare/template` | Gespeicherte Vorlage laden (`preset=default` liefert die Werksvorlage) |
| `PUT` | `/api/formulare/template` | Vorlage speichern *(nur Admin)* |
| `POST` | `/api/formulare/template/logo` | Logo für die Vorlage hochladen *(nur Admin)* |
| `GET` | `/api/formulare/template/assets/{filename:.+}` | Datei einer Vorlage (z. B. Logo) |
| `GET` | `/api/formulare/templates` | Alle benannten Vorlagen |
| `POST` | `/api/formulare/templates` | Benannte Vorlage speichern *(nur Admin)* |
| `POST` | `/api/formulare/templates/{name}/copy` | Vorlage kopieren *(nur Admin)* |
| `GET` | `/api/formulare/templates/{name}` | Benannte Vorlage laden |
| `PUT` | `/api/formulare/templates/{name}/rename` | Vorlage umbenennen *(nur Admin)* |
| `DELETE` | `/api/formulare/templates/{name}` | Vorlage löschen *(nur Admin)* |
| `GET` | `/api/formulare/templates/selection` | Welche Vorlage gilt für einen Dokumenttyp (und Benutzer)? |
| `POST` | `/api/formulare/templates/selection` | Vorlage zuweisen *(nur Admin)* |
| `GET` | `/api/formulare/placeholders` | Platzhalter auflösen (optional Projekt, neue Dokumentnummer) |
| `POST` | `/api/formulare/dokumentnummer` | Neue Dokumentnummer vergeben |
| `GET` | `/api/formulare/templates/{name}/textbaustein-defaults` | Standard-Textbausteine je Dokumenttyp einer Vorlage |
| `PUT` | `/api/formulare/templates/{name}/textbaustein-defaults` | Standard-Textbausteine ersetzen *(nur Admin)* |
| `GET` | `/api/formulare/templates/{name}/textbaustein-defaults/resolve` | Vor- und Nachtexte für einen Dokumenttyp auflösen |

### TextbausteinController

**Basis-URL:** `/api/textbausteine`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Textbausteine (optional `typ`) |
| `GET` | `/{id}` | Einzelner Textbaustein |
| `POST` | `/` | Textbaustein anlegen |
| `PUT` | `/{id}` | Textbaustein ändern |
| `DELETE` | `/{id}` | Textbaustein löschen |
| `GET` | `/placeholders` | Verfügbare Platzhalter |
| `GET` | `/typen` | Textbaustein-Typen |
| `GET` | `/dokumenttypen` | Dokumenttypen |

### MahnwesenController

**Basis-URL:** `/api/mahnwesen`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/lauf` | Mahnlauf sofort starten (verschickt echte Mails); `409`, wenn schon einer läuft *(nur Admin)*. Antwort: `success`, `status`, `versendet` (nur E-Mails), `zumDrucken` (Kunden ohne E-Mail-Adresse), `fehlgeschlagen`, `message` |
| `POST` | `/mahnungen/{id}/druck-vorbereiten` | Mahnung per Post druckfertig machen, ohne Body. Solange ungedruckt, bei jedem Aufruf neue PDF mit heutigem Datum, neuer Frist, aktueller Anschrift und offenem Betrag (neue `url`). Setzt weder Druckdatum noch `faelligkeitsdatum`; wurde der Brief schon von Hand gemailt, bleibt dessen `faelligkeitsdatum` stehen. `400` auch, wenn nichts mehr offen ist |
| `POST` | `/mahnungen/{id}/gedruckt` | Heute als Druckdatum merken und `faelligkeitsdatum` auf die Frist setzen, die auf dem Brief steht, ohne Body; ein zweiter Aufruf ändert nichts |

Beide `/mahnungen`-Endpunkte antworten mit `{id, url, rechnungsdatum, faelligkeitsdatum, gedrucktAm}` (`gedrucktAm` leer = noch nicht gedruckt; `faelligkeitsdatum` leer = weder gedruckt noch gemailt; `url` kann sich beim Vorbereiten ändern). `404` ohne solche Mahnung, `400` bei einer E-Mail-Mahnung, beim Vorbereiten auch bei bezahlter Rechnung. Rechte wie `PATCH /api/projekte/dokumente/{id}/bezahlt`: Büro-Anmeldung mit Zugriff auf Finanzen & Controlling, nicht am Handy.

---

## 6. Rechnungsübersicht und offene Posten

### RechnungsuebersichtController

**Basis-URL:** `/api/rechnungsuebersicht`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/ausgang` | Gestellte Ausgangsrechnungen (`year`, `month`, `search`); je Zeile `nettoBetrag` und `bruttoBetrag` (Gutschrift/Storno negativ, `null` = fehlt); die Suche trifft auch beide Beträge |
| `GET` | `/eingang` | Eingangsrechnungen (`year`, `month`, `search`); je Zeile `pdfUrl`, `originalXmlUrl` (String oder `null`) und `lesefassung` (boolean) |
| `POST` | `/merge-pdf` | Ausgewählte Rechnungen zu einer PDF zusammenfügen; nur echte PDFs (eine XML-E-Rechnung mit ihrer Lesefassung), fehlende Eingangsrechnungen als IDs im Header `X-Nicht-Enthalten` |

### DokumentUebersichtController

**Basis-URL:** `/api/dokumentuebersicht`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/ausgang` | Ausgangsdokumente (Jahr, Monat, Suche, Nummer, Typ, Kunde, Betrag von/bis) |
| `GET` | `/eingang` | Eingangsdokumente (Jahr, Monat, Suche, Nummer, Typ, Lieferant, Betrag von/bis) |

### OffenePostenController

**Basis-URL:** `/api/offene-posten`

Was jemand sieht, regeln die Abteilungsrechte `darfRechnungenSehen` und `darfRechnungenGenehmigen`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/eingang` | Offene (unbezahlte) Eingangsrechnungen |
| `GET` | `/eingang/alle` | Alle Eingangsrechnungen, auch bezahlte |
| `PUT` | `/eingang/{id}/bezahlt` | Haken „Bezahlt“: `{bezahlt, gezahltBrutto?}`; ohne Betrag gilt `vorschlagGezahltBrutto` (Skonto, wenn die Frist heute läuft, sonst brutto). Gutschriften nur Haken (mit Betrag 400). Sichtbarkeit wie `GET /eingang`, sonst 404. Antwort `EingangsrechnungDto` (mit `betragMitSkonto`) |
| `PATCH` | `/eingang/{id}/gezahlt` | Gezahlten Betrag einer bezahlten Rechnung ändern `{gezahltBrutto}` (setzt „Betrag bestätigen“ zurück; Gutschrift 400; Sichtbarkeit wie oben) |
| `POST` | `/eingang/sammelueberweisung/vorschau` | Vorschau der Sammelüberweisung (mit `darfRechnungenSehen` oder `darfRechnungenGenehmigen`, sonst 403; mit nur „sehen“ fehlen nicht genehmigte Rechnungen) |
| `POST` | `/eingang/sammelueberweisung` | SEPA-Datei pain.001.001.09 zum Hochladen ins Online-Banking; speichert nichts (Rechte wie Vorschau; ohne `darfRechnungenGenehmigen` höchstens der Rechnungsbetrag, sonst 400) |
| `POST` | `/eingang/bezahlt-sammel` | Mehrere Rechnungen mit Betrag als bezahlt markieren; prüft jede noch einmal wie die Vorschau → `{anzahl, uebersprungen}` (Rechte und Höchstbetrag wie bei der Datei) |

Details, Sperrgründe und Fehlermeldungen: `docs/offene-posten-bezahlt-und-sammelueberweisung-api.md`.
| `PATCH` | `/eingang/{id}/genehmigen` | Eingangsrechnung genehmigen (nur mit `darfRechnungenGenehmigen`) |
| `POST` | `/ausgang/analyze` | Ausgangsrechnung per KI auslesen (nur Vorschau; derzeit ohne Oberfläche) |
| `POST` | `/ausgang/import` | Ausgangsrechnung als offenen Posten zu einem Projekt anlegen (derzeit ohne Oberfläche) |

### FinanzenSichtbarkeitController

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/finanzen/sichtbarkeit` | `{darfFinanzenSehen}` für den Angemeldeten (nie 403). Alle Pfade der Finanzen-Seiten sperrt `FinanzenZugriffInterceptor` ohne dieses Recht mit 403 – Liste in `docs/erfolgsanalyse-finanzen-api.md` |

### FesteKostenController

**Basis-URL:** `/api/feste-kosten` – nur mit Finanzen-Recht, sonst 403. Details: `docs/erfolgsanalyse-finanzen-api.md`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | `Seite<FesteKostenDto>` (`seite`, `groesse` Standard 50, max 100); laufende zuerst, dann nach Bezeichnung |
| `GET` | `/summe` | `{jeMonatAktuell}` – Summe der Monatsbeträge im aktuellen Monat |
| `GET` | `/vorschlaege` | Vorschläge aus der neuesten Summen- und Saldenliste (`{quelle, vorschlaege[]}`), speichert nichts |
| `POST` | `/` | Anlegen → 201 |
| `PUT` | `/{id}` | Ändern mit `version` → 200; 404 unbekannt; 409 Versionskonflikt |
| `DELETE` | `/{id}` | Löschen → 204; 404 unbekannt |

---

## 7. Lieferanten und Einkauf

### LieferantenController

**Basis-URL:** `/api/lieferanten`

Suche, Stammdaten, Details, Kennzahlen, Artikelpreise und E-Mail-Adresse ergänzen. Anlegen, Ändern und Adresse ergänzen laufen über `LieferantStammdatenService`. Die übrigen Bereiche unter derselben Basis-URL haben eigene Controller (unten, Issue #446); Pfade und Antworten sind dabei gleich geblieben. Dokumente und Statistiken nur für die Dokumenttypen, die die Abteilung sehen darf. Ein Teil ist auch mit Handy-Token erreichbar (siehe Absicherung).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Lieferanten suchen (`q`, `name`, `typ`, `ort`, `email`, `page`, `size`); `q` sucht auch in den Ansprechpartnern (Name, Aufgabe, Telefon, Handy, E-Mail). Jeder Eintrag hat `ansprechpartnerHinweis` („Max Mustermann +2“, ohne Ansprechpartner `null`) |
| `POST` | `/` | Lieferant anlegen (ohne Ansprechpartner; die pflegt der Reiter, siehe unten) |
| `PUT` | `/{id}` | Lieferant ändern. `kundenEmails` ist eine geordnete Liste: Der erste Eintrag ist die Haupt-E-Mail (in der Oberfläche das Feld „Haupt-E-Mail“); die Reihenfolge wird gespeichert (`lieferanten_emails.position`, V468) und beim Laden genauso zurückgegeben |
| `GET` | `/{id}` | Lieferant mit Details (`nurStammdaten=true` für die schnelle Variante); `emailAnzahl` zählt E-Mail-Verläufe, die Mails selbst: `GET /api/emails/reiter/lieferant/{id}`; `ansprechpartnerAnzahl` zählt die Ansprechpartner, `bankverbindungAnzahl` die aktiven Bankverbindungen |
| `GET` | `/{id}/statistik` | Kennzahlen des Lieferanten |
| `GET` | `/{id}/artikelpreise` | Artikelpreise des Lieferanten (seitenweise, Suche, Sortierung) |
| `PUT` | `/{id}/artikelpreise/{artikelId}` | Artikelpreis ändern |
| `POST` | `/{id}/artikelpreise` | Artikelpreis anlegen |

Neue Artikelnummern aus Belegen zuordnen: siehe `LieferantOffeneArtikelnummernController`.
| `POST` | `/{id}/emails` | E-Mail-Adresse zum Lieferanten hinzufügen (JSON), sie kommt ans Ende der Liste. Dieselbe Adresse als multipart sendet eine Mail, siehe `LieferantEmailVersandController` |

### LieferantDokumentAbrufController

**Basis-URL:** `/api/lieferanten`

Dokumente eines Lieferanten abrufen und verknüpfen – nur die Dokumenttypen, die der Aufrufer laut Abteilungsrechten sehen darf (`LieferantDokumentZugriffService`; Handy-Token oder PC-Session, beides fehlt → 401). Nicht zu verwechseln mit `LieferantDokumentController` (`/api/lieferant-dokumente`).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{id}/dokumente` | Dokumente des Lieferanten (optional `typ`). `hatDatei` sagt, ob `…/download` eine Datei liefern kann, auch bei Dokumenten aus einem Scan |
| `GET` | `/{id}/dokumente/positionssuche` | Dokumente über ihre Positionen suchen (Material, Charge, Abmessung …) |
| `POST` | `/{lieferantId}/dokumente/{dokumentId}/verknuepfen` | Dokument mit anderen Dokumenten verknüpfen (Belegkette) |
| `GET` | `/berechtigungen` | Rechte eines Mitarbeiters für Lieferanten-Dokumente (`token`) |
| `GET` | `/{lieferantId}/dokumente/{dokumentId}/download` | Lieferanten-Dokument herunterladen (bei einer XML-E-Rechnung das PDF: Lieferanten-PDF oder Lesefassung) |

### LieferantDokumentImportController

**Basis-URL:** `/api/lieferanten`

Manueller Dokument-Importer, nur am PC (die Handy-App scannt über `/api/scans`). Auslesen und Speichern macht `LieferantDokumentImportService`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/{id}/dokumente/analyze` | Dokument auslesen, ohne zu speichern (Import Schritt 1). Erlaubt sind PDF, XML, JPG und PNG (Endung und Inhalt), sonst 400 `{message}`. `analyzeResponse` ist nie `null`; ließ sich nichts lesen (auch ohne KI), steht dort `analyseQuelle: "KEINE"`, `dokumentTyp: "RECHNUNG"`, `aiConfidence: 0`. Nicht Erkanntes ist `null`, auch `dokumentDatum` und `bereitsGezahlt`. `bankkonto` (`iban`, `bic`, `kontoinhaber`, `quelle`) ist das Konto auf der Rechnung oder `null` |
| `POST` | `/{id}/dokumente/import` | Dokument mit geprüften Daten speichern (Import Schritt 2). Dieselben Dateiarten wie beim Auslesen. Danach gilt es als von Hand geprüft: Kein späteres Auslesen ändert die Angaben. Bezahlt ist es nur mit `bereitsGezahlt: true`. Gutschriften werden mit Minus gespeichert. 400 `{message}` bei Nummern oder Zahlungsart über 50 Zeichen und bei Beträgen, Prozenten oder Tagen außerhalb des Erlaubten. `bankkonto` aus Schritt 1 mitschicken: neue IBANs kommen direkt nach dem Speichern unbestätigt zum Lieferanten, ungültige oder fehlende werden übergangen; ein Fehler dabei verhindert den Import nicht. `.xml`: XML bleibt Original, Anzeige ist die Lesefassung; `datenquelle = "XML"` und `verifiziert = true` nur, wenn die Datei als E-Rechnung lesbar war. PDF zu einer Nummer, deren Beleg nur eine Lesefassung zeigt: das PDF ersetzt die Lesefassung (200 mit dem vorhandenen Beleg statt 409). XML zu einer Nummer, deren Beleg noch keine Original-XML hat: die XML wird dort vermerkt, PDF und Geschäftsdaten bleiben (200 mit dem vorhandenen Beleg). Alle anderen Fälle bei vorhandener Nummer: 409. Dieselbe Nummer auf einem Dokument anderer Art stört nicht, ebenso ein Scan über einen anderen Betrag. Scheitert das Speichern, antwortet der Weg mit 500 und rollt vollständig zurück (kein Beleg, keine Datei) |

Die E-Rechnungs-Endpunkte `POST /{id}/dokumente/lesefassung` und `GET /{lieferantId}/dokumente/{dokumentId}/original-xml` liegen im `LieferantERechnungController`:

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/{id}/dokumente/lesefassung` | Vorschau: multipart-Feld `datei` (nur `.xml`, höchstens 10 MB) → `application/pdf` inline, `Cache-Control: no-store`; speichert nichts. 400 `{message}`: „Bitte eine XML-Datei auswählen.“, „Die Datei ist zu groß (höchstens 10 MB).“, „Die Datei ist keine lesbare E-Rechnung.“; 404 unbekannter Lieferant. Nur PC |
| `GET` | `/{lieferantId}/dokumente/{dokumentId}/original-xml` | Original-XML der E-Rechnung, unverändert: `application/xml`, immer `Content-Disposition: attachment`, `X-Content-Type-Options: nosniff`, `Cache-Control: no-cache, private`. 404, wenn Lieferant oder Dokument fehlt, das Dokument nicht zum Lieferanten gehört, nicht sichtbar ist oder keine XML hat. Nur PC |

### LieferantNotizController

**Basis-URL:** `/api/lieferanten` – Logik in `LieferantNotizService`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{id}/notizen` | Notizen (optional Suche `q`) |
| `POST` | `/{id}/notizen` | Notiz anlegen |
| `DELETE` | `/{id}/notizen/{notizId}` | Notiz löschen |

### LieferantBildController

**Basis-URL:** `/api/lieferanten` – Logik in `LieferantBildService`, DTO über `LieferantBildMapper` (auch für die Bilder einer Reklamation). Die Handy-App sieht nur Fotos, die zu einer Reklamation desselben Lieferanten gehören.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{id}/bilder` | Bilder des Lieferanten |
| `GET` | `/bilder/file/{dateiname:.+}` | Bilddatei |
| `GET` | `/bilder/file/{dateiname:.+}/vorschau` | Verkleinerte Vorschau (höchstens 300 px) |
| `POST` | `/{id}/bilder` | Bild hochladen |
| `DELETE` | `/{id}/bilder/{bildId}` | Bild löschen; 409, wenn es aus einer Wareneingangskontrolle stammt |

### LieferantEmailVersandController

**Basis-URL:** `/api/lieferanten` – Signatur, Ablage im E-Mail-Archiv des Lieferanten und SMTP-Versand in `LieferantEmailVersandService`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/{id}/emails` | Mail an den Lieferanten senden (multipart: Teil `dto`, optional `attachments`); 404 unbekannter Lieferant, 500 wenn Ablage oder Versand scheitern. SMTP-Zugang über `SmtpVersandFabrik`. Anhang-Typ bereinigt über `VersandAnhang` (siehe UnifiedEmailController, „Anhang-Typ beim Versand“) |

Das frühere Textfeld `vertreter` gibt es nicht mehr (Migration V450 hat es in die Ansprechpartner übernommen, Aufgabe „Vertreter“). Schickt ein Client es noch mit, wird es ignoriert.

### LieferantAnsprechpartnerController

**Basis-URL:** `/api/lieferanten/{lieferantId}/ansprechpartner`

Ansprechpartner eines Lieferanten (Reiter „Ansprechpartner“). Für angemeldete Büro-Nutzer (Session + CSRF), nicht für die Handy-App. Felder: `id`, `anrede` (Wert von `Anrede` oder `null`), `vorname` (max. 100), `nachname` (Pflicht, max. 255), `aufgabe` (max. 100, freier Text), `telefon`, `mobiltelefon` (je max. 50), `email` (max. 255, gültiges Format), `notiz` (max. 1000), `geburtstag` (`YYYY-MM-DD` oder `null`; in der Zukunft → 400 „Der Geburtstag darf nicht in der Zukunft liegen.“, im Kalender ohne Jahr). Leere Texte werden `null`. Telefon und Handy kennen Anruferkennung und FRITZ!Box-Telefonbuch; die E-Mail schlägt das E-Mail-Center bei „An“/„CC“ vor (`GET /api/emails/contacts`, Typ `LIEFERANT`). Welcher Lieferant hinter einer Mail-Adresse steckt, entscheidet nur `LieferantEmailResolver`: Er kennt die Lieferanten-Adressen **und** die Adressen der Ansprechpartner (genaue Adresse immer, ihre Domain nur ohne Freemail; gehört eine Adresse/Domain zu mehreren Lieferanten, wird nicht zugeordnet). **Handelsvertreter** (Aufgabe enthält „vertret“, z. B. „Vertreter“, „Handelsvertreter“, „Vertretung“) zählen nur mit ihrer genauen Adresse, nie mit ihrer Domain – auch rückwirkend höchstens die genaue Adresse. **Eigene Firmen-Domains** (Domains der eigenen Absender-Postfächer) zählen nie als Lieferanten-Domain; eine genaue Adresse darauf kann trotzdem einem Lieferanten gehören. Nach Anlegen, Ändern und Löschen eines Ansprechpartners lädt er nach dem Commit neu – ab dann werden neue Mails von dort dem Lieferanten zugeordnet und ihre Rechnungen und Dokumente eingelesen. **Auch rückwirkend:** Eine neue oder geänderte Ansprechpartner-E-Mail wird wie eine neue Lieferanten-Adresse gemeldet (`EmailAddressChangedEvent` Typ `LIEFERANT`, ID des Lieferanten). Der Backfill (`EmailBackfillEventListener`, asynchron nach dem Commit) lädt den Resolver zuerst neu und fragt dann `LieferantEmailResolver.reichweite`: Gehört die Firmen-Domain nur diesem Lieferanten, werden alle noch unzugeordneten eingehenden Mails der Domain zugeordnet; bei Freemail (gmx.de, gmail.com …) oder einer Domain, die sich mehrere Lieferanten teilen, nur die Mails genau dieser Adresse; ist die Adresse selbst mehrdeutig, nichts. Zugeordnete Mails verlieren den Anfrage-Verdacht, ihre Anhänge werden eingelesen (`processLieferantAttachments`). Bereits zugeordnete Mails (Kunde, Projekt, Anfrage, anderer Lieferant), Spam und Papierkorb bleiben unberührt. Gelöschte Ansprechpartner lösen keinen Backfill aus, schon zugeordnete Mails bleiben beim Lieferanten. Für Ansprechpartner, die schon vorher eine E-Mail hatten, läuft nach dem Update **einmalig** ein Nachlauf (`AnsprechpartnerMailNachlauf`, angestoßen nach dem Start und nachts um 03:30, bis er erledigt ist; Merker `lieferant.ansprechpartner.mail-nachlauf.version` in `system_setting`) nach denselben Regeln. Zuordnen kostet nichts; weil das Einlesen der Anhänge die KI fragt, liest er höchstens 200 Mails mit offenem PDF/XML-Anhang am Tag ein (Zähler `DOKUMENT_ANALYSE_NACHLAUF` in `ki_tagesverbrauch`); der Rest kommt beim nächsten Lauf dran. Fortschritt: Lieferanten laufen nach ID, nach jedem fertigen steht seine ID unter `lieferant.ansprechpartner.mail-nachlauf.fortschritt`, die zuletzt versuchte Mail des angefangenen unter `lieferant.ansprechpartner.mail-nachlauf.fortschritt-mail` (`lieferantId:mailId`). Jede Mail kostet so höchstens einmal Budget; ein Anhang, der scheitert (z. B. Datei fehlt), bleibt offen, hält den Nachlauf aber nicht fest. Zugeordnet wird per gezieltem UPDATE nur, solange die Mail noch frei ist – was der Nutzer währenddessen ändert (gelesen, Stern, Papierkorb, andere Zuordnung), bleibt erhalten. Prod-Kopie: Der Nachlauf läuft dort beim Start mit und ordnet in der Kopie Mails zu; die KI ist abgeschaltet und die Anhang-Dateien fehlen meist, die Anhänge bleiben also offen (abschaltbar mit `--lieferant.ansprechpartner.mail-nachlauf-on-start=false`).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Ansprechpartner, sortiert nach Nachname, Vorname (leer zuerst); höchstens 200 |
| `POST` | `/` | Ansprechpartner anlegen → 201 (höchstens 200 je Lieferant) |
| `PUT` | `/{ansprechpartnerId}` | Ansprechpartner ändern (alle Felder, leere werden geleert) |
| `DELETE` | `/{ansprechpartnerId}` | Ansprechpartner löschen → 204 |

Fehler: 400 „Bitte einen Nachnamen eintragen.“, „Die E-Mail-Adresse ist ungültig.“, „Die Anrede ist ungültig.“, „&lt;Feld&gt; ist zu lang.“, „Höchstens 200 Ansprechpartner je Lieferant.“, ungültige ID (0, negativ); 404 „Lieferant nicht gefunden.“ bzw. „Ansprechpartner nicht gefunden.“ (auch wenn er zu einem anderen Lieferanten gehört). Wird der Lieferant gelöscht, verschwinden seine Ansprechpartner mit.


### LieferantBankverbindungController

**Basis-URL:** `/api/lieferanten/{lieferantId}/bankverbindungen`

Bankverbindungen eines Lieferanten (Reiter „Bankdaten“, höchstens 50, ohne Seiten). Bestätigen und „sofort bestätigt anlegen“ nur mit `darfRechnungenGenehmigen`. Neue IBANs aus eingelesenen Rechnungen (ZUGFeRD, XRechnung, KI – per E-Mail, von Hand hochgeladen oder gescannt) kommen unbestätigt dazu und erscheinen in der Glocke (`BANKVERBINDUNG_NEU`). Kein Löschen.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | `{eintraege, darfBestaetigen}`, Standard zuerst, dann aktive |
| `POST` | `/` | Anlegen → 201 (IBAN mit Prüfziffer, BIC 8/11 Zeichen); `standard: true` nur mit Recht (sonst 403) |
| `PUT` | `/{id}` | Ändern; neue IBAN hebt die Bestätigung auf (mit Recht gleich wieder bestätigt); geänderter Kontoinhaber/BIC ohne Recht ebenso; `standard` ändern nur mit Recht (403) |
| `POST` | `/{id}/bestaetigen` | Bestätigen (403 ohne Recht) |
| `PATCH` | `/{id}/aktiv` | `{aktiv}`; deaktiviert ist nie Standard; Deaktivieren darf jeder, wieder aktivieren ohne Recht hebt die Bestätigung auf |

Details: `docs/offene-posten-bezahlt-und-sammelueberweisung-api.md`, Abschnitt B.

### LieferantOffeneArtikelnummernController

**Basis-URL:** `/api/lieferanten/{lieferantId}/offene-artikelnummern`

„Neue Artikelnummern“ eines Lieferanten: Nummern aus gespeicherten Rechnungen, Angeboten und Auftragsbestätigungen (nur Warenpositionen mit Preis über 0), zu denen der Lieferant keinen aktuellen Preisstand führt und die nicht ausgeblendet sind. Verglichen wird getrimmt und ohne Groß-/Kleinschreibung. Typischer Fall: Der Lieferant hat seine Artikelnummern geändert, die Preisübernahme findet den Artikel unter der neuen Nummer nicht. Für angemeldete Büro-Nutzer (Session + CSRF), nicht für die Handy-App. Fachlogik in `service/preisuebernahme/` (`OffeneArtikelnummern`, `ArtikelnummerZuordnung`, `ArtikelVorschlaege`).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/?seite=0&groesse=25` | `Seite<OffeneArtikelnummerDto>` (`eintraege`, `gesamt`, `seite`, `seitenGroesse`); Standard 25, höchstens 100, `seite` unter 0 wird 0. Neuestes Belegdatum zuerst (ohne Datum zuletzt), dann Nummer. Je Nummer die Position aus dem neuesten Beleg: `externeArtikelnummer`, `bezeichnung`, `einzelpreis`, `preiseinheit`, `mengeneinheit`, `belegnummer`, `belegDatum`, `dokumentId`, `anzahlBelege`, `vorschlag` |
| `POST` | `/zuordnen` | Body `{externeArtikelnummer, artikelId}` → 200 `{zugeordnet, preisUebernommen, neuerPreis, hinweis}`; `zugeordnet=false` heißt: nichts gespeichert, die Nummer bleibt offen (kein Beleg mit Datum und Preis, Preis rundet auf 0, Einheitenwiderspruch ohne bisherige Preiszeile) |
| `POST` | `/ignorieren` | Body `{externeArtikelnummer}` → 204; Nummer bei diesem Lieferanten dauerhaft ausblenden (Tabelle `lieferant_artikelnummer_ignoriert`, V471), zweimal ist kein Fehler; nur Nummern, die der Aufrufer in der Liste sieht |

`vorschlag` (`{artikelId, artikelName, bisherigeArtikelnummer, aktuellerPreis, verrechnungseinheit}` oder `null`): ein Artikel **dieses** Lieferanten mit aktuellem Preis (die jüngsten 2000), dessen Name, Produkttext und Werkstoff am besten zur Positionsbezeichnung passen (`ArtikelVorschlagRegel`: Wortübereinstimmung, Abmessung „50x5“ zählt als „50“ und „5“). Nur bei eindeutigem Treffer, sonst `null`.

**Zuordnen**, Artikel hat schon einen Preis bei diesem Lieferanten: Die neue Nummer wird als neuer aktueller Preisstand gemerkt (bisheriger Preis, Quelle und Preisdatum bleiben, Notiz „Artikelnummer geändert, vorher …“; die alte Zeile bleibt im Preisverlauf). Danach laufen alle gespeicherten Belege mit dieser Nummer, älteste zuerst, durch die normale Preisübernahme: Am Ende steht der Preis des neuesten Belegs (Quelle Rechnung bzw. Angebot, Notiz „Beleg …“); ältere Belege überschreiben keinen jüngeren gespeicherten Preis, gleicher Preis legt keinen neuen Stand an. Artikel ohne Preis bei diesem Lieferanten: neue Preiszeile mit Preis, Datum und Quelle des neuesten Belegs. Der Preis wird immer auf eine Verrechnungseinheit des Artikels umgerechnet (z. B. „100 kg“ → je kg). `hinweis` erklärt, warum kein Preis übernommen wurde: Einheitenwiderspruch („Die Rechnung nennt einen Stückpreis, der Artikel wird in Kilogramm geführt. Der Preis bleibt unverändert.“ – ohne bisherige Preiszeile „… Die Nummer wurde nicht zugeordnet, bitte einen passenden Artikel wählen.“, dann wird nichts gespeichert), „Der gespeicherte Preis ist neuer als die Belege und bleibt unverändert.“, „Der Preis aus dem neuesten Beleg ist schon eingetragen.“. Die neue Nummer ersetzt die bisherige Lieferanten-Nummer des Artikels bei diesem Lieferanten. Belege aus ZUGFeRD/XML zählen nur, wenn die gespeicherte Datei den Typ selbst ausweist (TypeCode, `AusgewiesenerBelegTyp`); fehlt die Datei, wird der Beleg übersprungen. Zwei gleichzeitige Zuordnungen für denselben Artikel warten aufeinander (Zeilensperre, höchstens 5 s). Artikel, Projekte und Belege selbst ändern sich nicht.

**Rechte** wie `GET /{id}/statistik`: Gezeigt und genutzt werden nur Belegarten, die der Aufrufer laut Abteilungsrechten sehen darf (`LieferantDokumentZugriffService.sichtbareTypen`, Schnittmenge mit Rechnung/Angebot/AB). Sieht er keine davon: `GET` → 200 mit leerer Seite (`gesamt` 0), `zuordnen`/`ignorieren` → 400 „Diese Artikelnummer ist nicht offen.“. Lassen sich seine Rechte nicht ermitteln (nicht angemeldet): 401.

Fehler: 400 `{message}` „Bitte eine Artikelnummer angeben.“ (leer oder über 64 Zeichen), „Artikel nicht gefunden.“, „Diese Artikelnummer ist nicht offen.“, „Ungültige ID.“; 404 „Lieferant nicht gefunden.“.

### LieferantEmailDomainsController

**Basis-URL:** `/api/lieferanten/{lieferantId}/email-domains` – wie die Ansprechpartner für angemeldete Büro-Nutzer (Session), nicht für die Handy-App.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Firmen-Domains des Lieferanten für die Endungs-Auswahl beim Ansprechpartner: `{ "domains": string[] }`. Kleingeschrieben, ohne Doppelte, ohne Freemail-Domains (gmail, gmx …), ohne die eigenen Firmen-Domains (Absender-Postfächer) und ohne Domains von Handelsvertretern (Aufgabe enthält „vertret“). Reihenfolge: Domain der Haupt-E-Mail (`kundenEmails[0]`), dann die übrigen Lieferanten-Adressen in Listenreihenfolge, dann die Domains der Ansprechpartner alphabetisch. Höchstens 20 (feste Auswahlliste, keine Seiten). Fehler: 400 ungültige ID (0, negativ, kein Zahlwert); 404 „Lieferant nicht gefunden.“ |

### LieferantDokumentController

**Basis-URL:** `/api/lieferant-dokumente`

Löschen (jedes DELETE) nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `PUT` | `/{dokumentId}` | Dokument und Geschäftsdaten ändern (nur mit Bearbeitungssperre, sonst `409`; Rechnungsdaten einer freigegebenen Rechnung nur mit `darfRechnungenGenehmigen`, sonst `403`, siehe `docs/LIEFERANTEN_DOKUMENTEN.md` 6.3). Felder mit `null` bleiben unverändert. Mit `geschaeftsdaten.zahlungsangabenVollstaendig: true` werden `zahlungsziel`, `nettoTage`, `skontoTage`, `skontoProzent`, `zahlungsart`, `bezahltAm`, `tatsaechlichGezahlt`, `mitSkonto` und `mwstSatz` 1:1 übernommen – `null` bzw. leerer Text löscht sie (z. B. kein einheitlicher MwSt-Satz). `bezahlt: false` setzt auch `bereitsGezahlt` zurück; `bezahlt: true` ohne Datum → Bezahlt am = heute. |
| `POST` | `/lieferant/{lieferantId}/reanalyze` | Alle Dokumente eines Lieferanten neu per KI lesen. **Von Hand geprüfte Dokumente** (`von_hand_geprueft_am`) behalten alle Angaben, auch absichtlich leere; neu gelesen werden nur ihre Positionen; `uebersprungen` zählt freigegebene Rechnungen, wenn das Recht „genehmigen“ fehlt *(nur Admin)* |
| `GET` | `/{dokumentId}` | Einzelnes Dokument mit Geschäftsdaten und Verknüpfungen |
| `POST` | `/{dokumentId}/reanalyze` | Ein Dokument neu per KI lesen (freigegebene Rechnung ohne `darfRechnungenGenehmigen` → 403). Ein von Hand geprüftes Dokument behält alle Angaben, neu gelesen werden nur die Positionen |
| `POST` | `/relink-all` | Fehlende Belegketten-Verknüpfungen aller Lieferanten ergänzen *(nur Admin)* |
| `POST` | `/lieferant/{lieferantId}/relink` | Dasselbe für einen Lieferanten *(nur Admin)* |
| `POST` | `/process-assigned-emails` | Anhänge aller Lieferanten-Mails zu Dokumenten machen (KI) *(nur Admin)* |
| `POST` | `/process-email/{emailId}` | Anhänge einer Mail verarbeiten *(nur Admin)* |
| `POST` | `/lieferant/{lieferantId}/process-emails` | Anhänge aller Mails eines Lieferanten verarbeiten *(nur Admin)* |
| `DELETE` | `/{id}` | Dokument löschen *(nur Admin)* |
| `GET` | `/{dokumentId}/download` | Dokument über seine ID herunterladen |

### LieferantDoppelController

**Basis-URL:** `/api/lieferant-dokumente/duplicates` *(nur Admin, sonst 403)*

Doppelte Dokumente: gleicher Lieferant, gleiche Dokumentart, gleiche Nummer; ohne leere und `urn:`-Nummern und ohne geänderte Fassungen von Angeboten und Auftragsbestätigungen. `GET` und `DELETE` treffen dieselbe Entscheidung. Ohne Seiten, weil ein Admin alle Doppel auf einmal prüft und löscht. Regeln, welches Dokument bleibt und was es übernimmt: [ADMIN_ENDPUNKTE.md](ADMIN_ENDPUNKTE.md), Abschnitt 4.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Vorschau, ändert nichts: `{message, duplikateGesamt, gruppenVonHandPruefen, gruppen: [Gruppe]}`. `duplikateGesamt` = Dokumente, die gelöscht würden |
| `DELETE` | `/` | Doppel löschen: `{message, geloescht, uebersprungen, gruppenBereinigt, vonHandPruefen: [Gruppe]}`. `uebersprungen` = Anzahl stehen gelassener Gruppen, `gruppenBereinigt` = nur Gruppen, in denen gelöscht wurde. Alles oder nichts: Lässt sich ein Dokument nicht löschen, 409 `{message}` mit seiner ID, nichts ist gelöscht. Ebenso 409, wenn jemand einen der Belege länger als 5 Sekunden gesperrt hält („… wird gerade bearbeitet …“) |

`Gruppe`: `{dokumentNummer, typ, lieferantName, behalteId, loescheIds, anzahlDuplikate, dokumentIds, vonHandPruefen, grund}`. `anzahlDuplikate` und `dokumentIds` umfassen alle Dokumente der Gruppe. Bei `vonHandPruefen: true` (mehrere von Hand gepflegt; als zweites Netz auch, falls je ein freigegebenes ohne das Recht „genehmigen“ gelöscht würde) ist `behalteId` `null`, `loescheIds` leer und `grund` ein verständlicher Satz; sonst ist `grund` `null`.

### LieferantDokumentPositionController

**Basis-URL:** `/api/bestellungen-uebersicht/positionen`

Lieferanten-Rechnungen nach Positionen auf Projekte/Kostenstellen aufteilen.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{geschaeftsdokumentId}` | Positionen mit ihrem aktuellen Ziel; bei einem Projekt-Ziel neben `projektId`/`projektName` (Bauvorhaben) auch `projektAuftragsnummer` und `projektKunde`, sonst `null`. Dazu `neuAufteilenHinweis` (siehe unten) |
| `POST` | `/{geschaeftsdokumentId}/auslesen` | Positionen per KI (nach)lesen; Antwort wie `GET`. 422 `{error}`, wenn Datei oder KI nicht lesbar sind, schon ein Lauf läuft oder jemand das Dokument gerade speichert |
| `POST` | `/{geschaeftsdokumentId}/vorschau` | Aufteilung durchrechnen, ohne zu speichern |
| `POST` | `/{geschaeftsdokumentId}/zuordnen` | Aufteilung speichern |

Eine Position kann auf mehrere Projekte oder Kostenstellen gehen: dann steht je Ziel eine Teilmenge in `aufteilung`, beim Lesen und beim Speichern. Regeln in [WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md), Abschnitt „Eine Position für mehrere Projekte“.

`neuAufteilenHinweis` ist ein fertiger Satz, wenn beim erneuten Auslesen etwas von der Aufteilung verloren ging (Position nicht sicher wiedererkannt, keine Positionen mehr, Beträge passen nicht mehr), sonst `null`. Er verschwindet, sobald jemand die Aufteilung speichert oder aufhebt, nicht durch weiteres Auslesen. Regeln in [WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md), Abschnitt „Erneutes Auslesen einer aufgeteilten Rechnung“.

Bei Gutschriften sind in `GET` und `/vorschau` alle Beträge so gedreht, dass die Gutschrift insgesamt positiv ist; `/zuordnen` nimmt sie genauso entgegen und speichert die Anteile negativ.

### WerkstoffzeugnisController und ProjektWerkstoffzeugnisController

**Basis-URL:** `/api/werkstoffzeugnisse`

Alle Pfade: 401 ohne Anmeldung, 403 ohne das Recht auf Werkstoffzeugnisse, nur PC, nie Preise, Fehler als `{message}`. Felder und Regeln in [WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{dokumentId}` | Zeugnis mit Teilen, Zeilen und ihrer Zuordnung |
| `PUT` | `/{dokumentId}/aufteilung` | Aufteilung von Hand speichern; 409, wenn nicht aufteilbar, gerade gelesen oder veraltet |
| `GET` | `/{dokumentId}/pdf` | Die Datei; mit `projektId` nur die Seiten dieses Projekts |
| `GET` | `/teile/{teilId}/pdf` | Ein einzelnes Zeugnis als PDF |
| `POST` | `/teile/{teilId}/zeilen` | Material von Hand eintragen (`201`) |
| `PUT` | `/zeilen/{zeileId}` | Von Hand eingetragenes Material ändern; Gelesenes `409` |
| `DELETE` | `/zeilen/{zeileId}` | Von Hand eingetragenes Material löschen; Gelesenes `409` |
| `GET` | `/zeilen/{zeileId}/positionen` | Wählbare Positionen (`suche`, `seite`, `groesse`) |
| `PUT` | `/zeilen/{zeileId}/zuordnung` | Von Hand zuordnen, `{positionIds}`; leer = gehört zu keiner |
| `DELETE` | `/zeilen/{zeileId}/zuordnung` | Entscheidung von Hand zurücknehmen |
| `GET` | `/projekt/{projektId}` | Zeugnisse des Projekts (`seite`, `groesse`), dazu `rechnungenNeuAufteilen` |
| `GET` | `/projekt/{projektId}/offen` | Zeugnisse, deren Zuordnung noch jemand bestätigen muss |
| `GET` | `/projekt/{projektId}/ohne-zeugnis` | Rechnungspositionen des Projekts ohne Zeugnis; `403` ohne das Recht auf Rechnungen |
| `GET` | `/projekt/{projektId}/pdf` | Alle Zeugnisse des Projekts als eine PDF |
| `GET` | `/suche` | Zeugnisse für Lagerware suchen (`q`, `projektId`, `seite`, `groesse`) |
| `POST` | `/projekt/{projektId}/teile` | Zeugnis von Hand hinzufügen, `{teilId}` |
| `DELETE` | `/projekt/{projektId}/teile/{teilId}` | Von Hand hinzugefügtes wieder entfernen; sonst 409 |

### LieferantDokumentWartungController

**Basis-URL:** `/api/admin/lieferant-dokumente`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/werkstoffzeugnisse/nachlesen` | Werkstoffzeugnisse ohne Nummer/Positionen per KI nachlesen; `409`, wenn schon ein Lauf läuft *(nur Admin)* |

### LieferantWartungController

**Basis-URL:** `/api/admin/lieferanten`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/{id}/reprocess-attachments` | PDF-Anhänge aller Mails eines Lieferanten neu verarbeiten *(nur Admin)* |

### LieferantReklamationController

**Basis-URL:** `/api/reklamationen`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/lieferant/{lieferantId}` | Reklamationen eines Lieferanten; `ausWareneingang` = stammt aus einer Wareneingangskontrolle, nicht löschbar |
| `GET` | `/{id}` | Eine Reklamation mit Bildern, dieselben Felder (Detailseite der Handy-App) |
| `PATCH` | `/{id}/status` | Status einer Reklamation ändern; stammt sie aus einer Wareneingangskontrolle, steht das danach in deren Verlauf; 409, wenn eine schon abgelöste wieder geöffnet werden soll |
| `DELETE` | `/{id}` | Reklamation löschen; 409, wenn sie aus einer Wareneingangskontrolle stammt |
| `POST` | `/lieferant/{lieferantId}` | Reklamation anlegen |
| `POST` | `/{id}/bilder` | Foto zur Reklamation hochladen |
| `GET` | `/lieferscheine/search` | Lieferscheine eines Lieferanten suchen (`lieferantId`, `query`) |

### BestellungController

**Basis-URL:** `/api/bestellungen`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/offen` | Offene, noch nicht bestellte Positionen |
| `PATCH` | `/{id}` | Als bestellt oder nicht bestellt markieren (`bestellt=true` oder `false`) |
| `GET` | `/projekt/{projektId}/pdf` | Bestell-PDF für ein Projekt |
| `GET` | `/lieferant/{lieferantId}/pdf` | Bestell-PDF für einen Lieferanten |

### BestellungsUebersichtController

**Basis-URL:** `/api/bestellungen-uebersicht`

Belegketten (Bestellung, AB, Lieferschein, Rechnung), Kostenstellen und Projektzuordnung im Einkauf.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/?anzahl=25&suche=` | Offene Belegketten: `offeneAnfragen`, `laufendeBestellungen`, `abgeschlossen` (Rechnung zuordnen), dazu `gesamt` je Gruppe (siehe unten) |
| `GET` | `/vergangene` | Vergangene Belegketten seitenweise (siehe unten) |
| `POST` | `/rechnung-verknuepfen` | Rechnung an eine Bestellung hängen (auch Teillieferungen und Teilrechnungen) |
| `GET` | `/ketten-vorschlaege` | Passende Dokumente für eine Kette vorschlagen, beste zuerst |
| `POST` | `/ketten-verknuepfen` | Beliebiges Dokument an die Kette hängen |
| `POST` | `/abhaengen` | „Gehört nicht dazu“: alle Verknüpfungen eines Dokuments lösen |
| `GET` | `/rechnung-vorgabe?bestellDokumentId=` | Vorgaben fürs Fenster „Rechnung hochladen“ (`BestellRechnungController`): `lieferantId`, `lieferantName`, `bestellDokumentNummer`, `bestellDokumentTyp` (`AUFTRAGSBESTAETIGUNG`/`LIEFERSCHEIN`), `bestellnummer` (unsere). 401, 404 bei nicht sichtbarer Bestellung, 403 ohne Recht auf Rechnungen, 400 `{message}` bei anderer Dokumentart oder ohne Lieferant |
| `POST` | `/rechnung-hochladen` | Rechnung mit geprüften Angaben zu einer Bestellung speichern (multipart `datei`, `bestellDokumentId`, `metadata` wie beim Import am Lieferanten; `BestellRechnungController`). Immer Art `RECHNUNG`, `dokumentNummer` ist Pflicht, PDF/JPG/PNG/XML bis 25 MB. Gilt danach als von Hand geprüft. Nach dem Speichern liest der Hintergrund die neue Rechnung aus (ZUGFeRD, XML oder KI) und ergänzt nur: Positionen, Artikelpreise (bei KI mit Datum und Nummer aus den geprüften Angaben, bei ZUGFeRD/XML aus der Datei) und weitere passende Lieferscheine. Angaben und Art bleiben, auch ohne KI oder bei einem Fehler. Antwort: das Dokument, ohne auf das Auslesen zu warten. 409 `{message}`, wenn es die Nummer beim Lieferanten schon gibt; gehört die Datei zu diesem Beleg (PDF und XML derselben Rechnung), wird er ergänzt und angehängt (200), aber nicht neu ausgelesen. Sonst Fehler wie bei `/rechnung-vorgabe` |
| `POST` | `/ausblenden` | Kette ablegen: alle genannten sichtbaren Dokumente bekommen `ausgeblendet = true` (höchstens 500 IDs) |
| `POST` | `/einblenden` | Abgelegte Kette zurückholen (`ausgeblendet = false`); sie wird danach neu eingeordnet |
| `GET` | `/geschaeftsdaten/{dokId}` | Geschäftsdaten eines Dokuments für das Zuordnungs-Fenster, mit `dokumentTyp`, bei einem Scan mit `vorschlagKostenstelle`, sonst `null`; Beträge wie gespeichert, bei Gutschriften negativ (ändern: `PUT /api/lieferant-dokumente/{dokumentId}`) |
| `GET` | `/kostenstellen` | Aktive Kostenstellen |
| `GET` | `/belege-offen` | „Kosten zuordnen“: Belege mit Kosten, ohne Projekt oder Kostenstelle und ohne Lieferanten-Dokument, seitenweise (siehe unten) |
| `GET` | `/belegdaten/{belegId}` | Daten eines Belegs für die Zuordnung, mit `vorschlagKostenstelle` |
| `GET` | `/beleg-zuordnungen/{belegId}` | Zuordnungen eines Belegs, je Zeile `projektId`/`projektName` oder `kostenstelleId`/`kostenstelleName` |
| `POST` | `/beleg-zuordnen` | Beleg auf Projekte und Kostenstellen verteilen (je Anteil `projektId` oder `kostenstelleId`) |
| `POST` | `/zuordnen` | Rechnung oder Gutschrift anteilig Projekten und Kostenstellen zuordnen. Beträge immer positiv, auch bei Gutschriften (gespeichert wird dort negativ); 0 oder negativ: 400. Die Summe darf den Betrag des Dokuments nicht übersteigen |
| `POST` | `/lagerbestellung/{dokId}` | Rechnung als Lagerbestellung markieren (keine Projektzuordnung nötig) |
| `DELETE` | `/zuordnung/{dokId}` | Projektzuordnungen einer Rechnung aufheben |
| `GET` | `/zuordnungen/{dokId}` | Zuordnungen eines Dokuments, Beträge wie gespeichert (Gutschrift negativ; u. a. `streckungJahre`, `streckungStartJahr`; bei Projekten neben `projektName` (Bauvorhaben) auch `projektAuftragsnummer` und `projektKunde`, bei Kostenstellen und in `/beleg-zuordnungen` immer `null`) |

Die Auswertung der Kostenstellen (`/kostenstellen/auswertung`) und die Buchungen einer Kostenstelle stehen im nächsten Abschnitt. Den früheren Endpunkt `GET /zuordnungen/kostenstelle/{kostenstelleId}` (alle Zuordnungen aller Jahre auf einmal) gibt es nicht mehr; ihn ersetzt `GET /api/kostenstellen-auswertung/{kostenstelleId}/buchungen`.

**Offene Ketten (`GET /`):** `anzahl` je Gruppe 1–1000 (Standard 25), `suche` ab 2 bis 200 Zeichen (länger: 400). `gesamt` zählt nach der Suche: `offeneAnfragen`, `offeneAnfragenAktuell`, `laufendeBestellungen`, `laufendeBestellungenAktuell`, `abgeschlossen`. Fertige und abgelegte Ketten sind hier nicht dabei.

**Vergangene Ketten (`VergangeneBestellungenController`, `GET /vergangene`, gleiche Basis-URL):** antwortet mit `Seite` (`seite` ab 0, `groesse` Standard 25, höchstens 100), neueste Kette zuerst, dann höhere ID. Rechte wie `GET /`: nur Dokumentarten, die der Angemeldete sehen darf, ohne Anmeldung 401. Filter, alle freiwillig und mit UND verbunden:

| Parameter | Bedeutung |
|---|---|
| `suche` | wie bei `GET /`: jedes Wort muss in Lieferant, Art, Nummer, Dateiname, Betrag oder Datum der Kette vorkommen |
| `von`, `bis` | `yyyy-MM-dd`, einschließlich; gilt für das neueste Datum der Kette (Belegdatum, sonst Eingang) |
| `lieferantId` | Lieferant, unter dem die Kette angezeigt wird (der ihres Dokuments mit der kleinsten ID) |
| `abschluss` | `BEZAHLT`, `ZUGEORDNET` oder `ABGELEGT` (Bedeutung: `BESTELLWESEN.md` 7.1) |

400 `{message}` bei zu langer Suche, ungültigem Datum, Von nach Bis, unbekanntem `abschluss` und `lieferantId` unter 1.

**Kette:** `id` (kleinste ID der sichtbaren Dokumente als Text, bleibt zwischen Aufrufen gleich), `lieferantId`, `lieferantName`, `dokumente`, `verbindungen`, `rechnungsVorschlag` (nur laufende Bestellungen), `fassungsVorschlaege` (laufende und „Rechnung zuordnen“), `gutschriftVorschlaege` (nur „Rechnung zuordnen“), `abschluesse` (nur `/vergangene`); leere Listen statt `null`. Jedes Dokument nennt u. a. `ersetztDurchId` (die direkt neuere Fassung in derselben Kette oder `null`), `ersetzungBestaetigt` (`true` = von Hand bestätigt, „Rückgängig“ geht), `lieferungStand` (nur Lieferscheine, sonst `null`; Werte in [WARENEINGANG_BUERO.md](WARENEINGANG_BUERO.md)), `positionenAnzahl` (ausgelesene Artikel, 0 = keine) und `bezahlt`. In anderen Antworten mit Dokumenten (`/ketten-vorschlaege`, `/rechnung-hochladen`) ist `positionenAnzahl` `null`.

**Geänderte Auftragsbestätigungen (`FassungController`, gleiche Basis-URL):** Regeln in [BESTELLWESEN.md](BESTELLWESEN.md) 7.3.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/fassung` | `{neuDokumentId, altDokumentId, entscheidung}` mit `NEUE_VERSION` oder `BEIDE_GELTEN` → `{success}`. 400, wenn es nicht zwei verschiedene Auftragsbestätigungen desselben Lieferanten sind oder ein Kreis entstünde; 409, wenn die alte schon durch eine andere ersetzt ist |
| `DELETE` | `/fassung/{altDokumentId}` | „Rückgängig“ → `{success}`; 404 ohne bestätigte Ersetzung |
| `GET` | `/fassung-kandidaten/{dokumentId}` | `dokumentId` ist die neue Auftragsbestätigung. Liefert die älteren desselben Lieferanten, die sie ersetzen könnte (ohne schon überholte und ohne ihre eigenen Nachfolger), neueste zuerst: `{eintraege: [{dokument, unterschiede}], gesamt, seite, groesse}`. `unterschiede` sagt, was sich von `dokument` zu `dokumentId` geändert hat. `seite` ab 0, `groesse` Standard 20, höchstens 50, `suche` über die Nummer (höchstens 200 Zeichen); 400, wenn `dokumentId` keine Auftragsbestätigung ist |

`fassungsVorschlaege`: höchstens 3 je Kette, `{neu, alt, unterschiede, gruende}`, an der Kette der neuen Auftragsbestätigung.

**Gutschriften (`GutschriftController`, gleiche Basis-URL):** Regeln in [BESTELLWESEN.md](BESTELLWESEN.md) 7.4.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/gutschrift-bestaetigen` | `{gutschriftId, rechnungId, stand}` → verknüpft und ordnet zu, `{success, zuordnungen}`. 400 ohne mögliche Aufteilung oder bei verschiedenen Lieferanten; 409, wenn die Gutschrift schon zugeordnet oder `stand` veraltet ist |
| `POST` | `/gutschrift-ablehnen` | `{gutschriftId, rechnungId}` → löst eine Verknüpfung und merkt sich das Nein, `{success}` |

`gutschriftVorschlaege`: je offener Gutschrift einer, `{gutschriftId, gutschriftNummer, optionen}`, höchstens 5 Optionen, beste zuerst: `{rechnung, verbunden, sicher, gruende, art, aufteilung, hinweis, stand}`. `art` ist `POSITION`, `GESAMT` oder `UNKLAR`; bei leerer `aufteilung` nennt `hinweis` den Grund. Beträge in `aufteilung` sind positiv.

Beide Controller: ohne Anmeldung 401, nicht sichtbares oder fehlendes Dokument 404, Fehler als `{message}`.

**Belege unter „Kosten zuordnen“ (`BelegkostenController`, gleiche Basis-URL):** Lesen mit dem Recht „Belege sehen“, `/beleg-zuordnen` mit dem Recht zum Erfassen; ohne Recht 403, ohne Anmeldung 401. `GET /belege-offen?seite=0&groesse=20&suche=` antwortet mit `Seite` (höchstens 100 je Seite, neueste zuerst; `suche` über Nummer, Beschreibung und Dateiname, höchstens 100 Zeichen, sonst 400). Kassenbons sind schon vor dem Prüfen dabei, Rechnungen und Gutschriften erst danach. Jede Zeile und `GET /belegdaten/{belegId}` nennen `bar` und `kassenbon` (boolean, [KASSE_BUCHHALTUNG.md](KASSE_BUCHHALTUNG.md), Abschnitt 1). Es fehlen Verworfenes, Stornos, Bareinnahmen, Privates und Umbuchungen, ungeprüfte Rechnungen und Gutschriften, Belege mit Lieferanten-Dokument und Doppel (gibt es bei dem Lieferanten schon mit gleicher Nummer, Art und gleichem Bruttobetrag, beim Mischbon Firmenanteil oder voller Betrag; ohne Betrag zählt das gleiche Datum). `POST /beleg-zuordnen` antwortet mit 409 `{message}`, wenn der Beleg inzwischen storniert oder verworfen ist, unter Bestellungen steht (außer als Lieferschein) oder ein Doppel ist; die übrigen Eingabefehler bleiben 400 `{error}`, darunter eine noch ungeprüfte Rechnung oder Gutschrift („Prüf die Rechnung zuerst unter Belege.“, bar „… in der Kasse.“) und dasselbe Projekt oder dieselbe Kostenstelle zweimal (400 `{error}`: „Fuhrpark“ steht zweimal in der Liste. Fass die Anteile zusammen.). `vorschlagKostenstelle` ist `{id, bezeichnung, quelle, begruendung}` oder `null`, `quelle` ist `KI`, `LIEFERANT_STANDARD` oder `HISTORIE`; gespeichert wird der Vorschlag nie von selbst.

### KostenstellenAuswertungController

**Basis-URL:** `/api/kostenstellen-auswertung` (die Übersicht liegt aus historischen Gründen unter `/api/bestellungen-uebersicht/kostenstellen/auswertung`)

Kosten je Kostenstelle für die Seiten „Kostenstellen“ (`/kostenstellen`) und „Kostenstelle“ (`/kostenstellen/:id`). Nur lesend, nur am PC (Session). Logik: `service/kostenstellen/KostenstellenAuswertungService`, Abfragen: `repository/KostenstellenBuchungRepositoryErweiterung` (natives SQL über drei Quellen in `KostenstellenBuchungSql`).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/bestellungen-uebersicht/kostenstellen/auswertung?jahr=&monat=` | Alle aktiven Kostenstellen mit `summeDiesesJahr`, `summeVorjahr`, `anzahlDiesesJahr` (JSON unverändert; nutzen die Kostenstellen-Seite und die Erfolgsanalyse). `monat` außerhalb 1–12 → 400 „Bitte einen Monat von 1 bis 12 wählen.“; `jahr` ist hier nicht auf 2000–2100 begrenzt |
| `GET` | `/{kostenstelleId}/kennzahlen?jahr=&monat=` | Kennzahlen einer Kostenstelle: Summe, Vorjahr, Anzahl, zwölf Monate mit Vorjahr, die fünf größten Lieferanten |
| `GET` | `/{kostenstelleId}/buchungen?jahr=&monat=&suche=&lieferantId=&quelle=&sortierung=&page=&size=` | Buchungen seitenweise, mit Anzahl und Summe aller Treffer |
| `GET` | `/{kostenstelleId}/buchungen/export?…` | Dieselben Treffer (gleiche Filter, ohne `page`/`size`) als CSV für Excel |

**Woher die Buchungen kommen (drei Quellen):** Anteile von Lieferanten-Dokumenten (`quelle: LIEFERANT_DOKUMENT`), aufgeteilte Belege (`BELEG_SPLIT`) und direkt zugeordnete Belege (`BELEG_DIREKT`). Verworfene Belege zählen nicht. Ein Beleg, der schon als Lieferanten-Dokument geführt wird (außer als Lieferschein), zählt nur dort. Ein Beleg mit Aufteilung zählt nur über seine Anteile. Beträge sind netto; bei Belegen mit Privatanteil zählt der Firmenanteil.

**Rechte:** Ohne Anmeldung 401. Lieferanten-Dokumente nur in den Arten, die der Angemeldete sehen darf; Belege nur mit dem Recht „Belege sehen“. Was jemand nicht sehen darf, fehlt in Liste, Summen, Diagramm und Export. Kein Admin-Zwang. Unbekannte Kostenstelle: 404 `{message: "Diese Kostenstelle gibt es nicht mehr."}`. Gelöschte (ausgeblendete) Kostenstellen bleiben lesbar (`kostenstelle.aktiv = false`).

**Zeitraum-Regel (Übersicht und Detail rechnen gleich):** Eine Buchung zählt im Jahr J, wenn J im Fenster `[startJahr, startJahr + streckungJahre)` liegt. `startJahr` ist das gespeicherte `streckungStartJahr`, sonst das Jahr des Dokumentdatums; `streckungJahre` ist mindestens 1. Gezählt wird der Jahresanteil (Betrag / `streckungJahre`, kaufmännisch auf Cent gerundet). Mit `monat` zählt die Buchung nur, wenn der Monat ihres Dokumentdatums passt, auch in den Folgejahren einer Verteilung. Buchungen ohne Datum oder ohne Betrag zählen in keinem Jahr.

**Parameter:** `jahr` 2000–2100, `monat` 1–12 (nur zusammen mit `jahr`). 400 mit `message`: „Bitte ein Jahr zwischen 2000 und 2100 wählen.“, „Bitte einen Monat von 1 bis 12 wählen.“, „Bitte zum Monat auch ein Jahr wählen.“

**Kennzahlen** (`jahr` optional):

```json
{
  "kostenstelle": {"id": 12, "bezeichnung": "Fuhrpark", "typ": "GEMEINKOSTEN", "beschreibung": "…", "aktiv": true},
  "jahr": 2026, "monat": 3,
  "summe": 1234.50, "summeVorjahr": 980.00, "anzahl": 14,
  "anzahlOhneDatum": 2,
  "monate": [{"monat": 1, "summe": 100.00, "summeVorjahr": 80.00}],
  "lieferanten": [{"lieferantId": 5, "name": "Muster GmbH", "summe": 800.00, "anzahl": 6}]
}
```

- `summeVorjahr`: derselbe Zeitraum (Jahr bzw. Monat) im Vorjahr. `monate`: immer zwölf Einträge für das ganze Jahr, unabhängig von `monat`. `lieferanten`: höchstens fünf im gewählten Zeitraum, größte zuerst; Buchungen ohne Lieferant sind ein Eintrag mit `lieferantId: null`, `name: null`.
- `anzahlOhneDatum`: Buchungen dieser Kostenstelle ohne Dokumentdatum (alle Jahre) – sie tauchen in keiner Jahressumme auf.
- **Ohne `jahr`:** `jahr`, `monat`, `summe`, `summeVorjahr`, `anzahl` sind `null`, `monate` und `lieferanten` leer; `kostenstelle` und `anzahlOhneDatum` sind gefüllt.

**Buchungen:**

| Parameter | Bedeutung |
|---|---|
| `jahr`, `monat` | Fehlt `jahr`, kommen alle Jahre samt Buchungen ohne Datum |
| `suche` | Getrimmt; unter 2 Zeichen ignoriert, über 200 → 400 „Der Suchbegriff ist zu lang.“ Sucht ohne Rücksicht auf Groß-/Kleinschreibung in Lieferantenname, Nummer und Beschreibung |
| `lieferantId` | Zahl > 0, sonst 400 „Diesen Lieferanten gibt es nicht.“ Ein unbekannter Lieferant ist kein Fehler (leere Liste) |
| `quelle` | `LIEFERANTENRECHNUNG` (Lieferanten-Dokumente) oder `BELEG` (aufgeteilte und direkte Belege); sonst 400 „Diese Auswahl gibt es nicht.“ |
| `sortierung` | `DATUM_AB` (Standard, ohne Datum zuletzt), `DATUM_AUF` (ohne Datum zuerst), `BETRAG_AB`, `BETRAG_AUF` (nach `betragImZeitraum`); sonst 400 „Diese Auswahl gibt es nicht.“ |
| `page`, `size` | `page` begrenzt auf 0–1.000.000 (jenseits der letzten Seite: leere Liste); `size` Standard 25, begrenzt auf 1–100 |

```json
{
  "eintraege": [{
    "schluessel": "LIEFERANT_DOKUMENT-812", "quelle": "LIEFERANT_DOKUMENT",
    "datum": "2026-03-14", "lieferantId": 5, "lieferantName": "Muster GmbH",
    "nummer": "RE-4711", "beschreibung": "…",
    "betrag": 300.00, "betragImZeitraum": 100.00, "prozent": 50.0,
    "streckungJahre": 3, "streckungStartJahr": 2025,
    "dokumentTyp": "RECHNUNG", "dokumentId": 812, "belegId": null,
    "dateiUrl": "/api/lieferant-dokumente/812/download", "dateiName": "rechnung.pdf", "mimeType": "application/pdf"
  }],
  "gesamt": 140, "summe": 12345.67, "seite": 0, "seitenGroesse": 25, "lieferantName": "Muster GmbH"
}
```

- `gesamt` und `summe` (Summe von `betragImZeitraum`) gelten für alle Treffer des Filters, nicht nur für die Seite. `lieferantName` (oberste Ebene): Name des Lieferanten aus `lieferantId`, sonst `null`.
- `schluessel`: Quelle + Id des Anteils (bei `BELEG_DIREKT` die Beleg-Id). `betrag`: der ganze dieser Kostenstelle zugeordnete Nettobetrag (ohne Betrag: 0). `betragImZeitraum`: mit `jahr` der Jahresanteil, ohne `jahr` der ganze Betrag. `prozent`: `null` = fester Betrag; direkt zugeordnete Belege 100.
- `streckungJahre`/`streckungStartJahr`: beide `null`, wenn die Kosten nicht über mehrere Jahre verteilt sind.
- `nummer`: bei Lieferanten-Dokumenten die Dokumentnummer, sonst die Bestellnummer; bei Belegen die Belegnummer. `datum`: Dokument- bzw. Belegdatum.
- `dokumentTyp` nur bei Lieferanten-Dokumenten. `dateiUrl`: `/api/lieferant-dokumente/{dokumentId}/download` bzw. `/api/buchhaltung/belege/{belegId}/datei`; `null`, wenn keine Datei abgelegt ist. `mimeType` aus dem gespeicherten Typ, sonst aus der Dateiendung (PDF, PNG, JPEG, WebP, HEIC), sonst `null`.

**Export:** `text/csv; charset=UTF-8` mit BOM, Trennzeichen `;`, Zeilenende CRLF, Dezimalkomma ohne Tausenderpunkt, Datum `TT.MM.JJJJ`, höchstens 10.000 Zeilen, Sortierung wie gewählt. Spalten: Datum; Lieferant; Nummer; Beschreibung; Art (Lieferantenrechnung / Beleg & Kasse); Betrag netto; Betrag im Zeitraum; Anteil %; Verteilt über Jahre. Kopfzeile `Content-Disposition: attachment; filename="Kostenstelle-<Name>-<Jahr|alle>.csv"` – der Name enthält nur `A–Z a–z 0–9 _ -` (Umlaute umgeschrieben, Name auf 50 Zeichen gekürzt). Alle Zellen stehen in Anführungszeichen; Textzellen, die mit `=`, `+`, `-`, `@` (auch hinter führendem Leerraum), Tab oder Wagenrücklauf beginnen, bekommen ein Hochkomma davor (Schutz vor Formeln in Excel). Aufbau: `service/kostenstellen/KostenstellenBuchungenCsv`.

### VendorInvoiceController

**Basis-URL:** `/api/admin/vendor-invoices`

Rechnungsabruf bei Händlern (Microsoft, Amazon). Ganzer Pfad nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/status` | Ist der Abruf für Microsoft/Amazon/Apple eingerichtet und eingeschaltet? *(nur Admin)* |
| `POST` | `/fetch` | Rechnungen aller Händler jetzt abrufen *(nur Admin)* |
| `POST` | `/fetch/microsoft` | Nur Microsoft-Rechnungen abrufen *(nur Admin)* |
| `POST` | `/fetch/amazon` | Nur Amazon-Rechnungen abrufen *(nur Admin)* |

### IdsEinstellungenController

**Basis-URL:** `/api/ids/einstellungen`

Shop-Anbindung (IDS-Connect) einrichten: Grundschalter und Shop-Zugang je Lieferant. Passwörter werden verschlüsselt gespeichert und nie zurückgegeben (`passwortGesetzt`). Ganzer Pfad nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Grundschalter, ob der Verschlüsselungsschlüssel eingerichtet ist, alle Zugänge *(nur Admin)* |
| `PUT` | `/` | Grundschalter setzen (`{aktiv}`) *(nur Admin)* |
| `PUT` | `/zugaenge/{lieferantId}` | Zugang anlegen oder ändern; leeres `passwort` = bisheriges bleibt *(nur Admin)* |
| `DELETE` | `/zugaenge/{lieferantId}` | Zugang entfernen *(nur Admin)* |

### IdsShopController

**Basis-URL:** `/api/ids`

Lieferanten-Shop öffnen und den Warenkorb abholen (Dokumenteditor, später Beschaffung). Ein Warenkorb gehört dem Benutzer, der den Shop geöffnet hat; für andere `404`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/verfuegbar` | Ob der Knopf „Aus Lieferanten-Shop“ erscheint und welche Lieferanten wählbar sind |
| `POST` | `/vorgaenge` | Shop-Besuch starten (`{lieferantId}`); Antwort `201` mit dem Formular für den Shop (enthält das Shop-Passwort, `Cache-Control: no-store`) |
| `GET` | `/vorgaenge/{vorgangId}` | Stand des Shop-Besuchs (`WARTET`, `EMPFANGEN`, `ABGELAUFEN`, `FEHLER`) mit Warenkorb, Treffern im Artikelstamm und geltendem Aufschlag |
| `POST` | `/vorgaenge/{vorgangId}/artikelstamm` | Preise bekannter Artikel aktualisieren und/oder unbekannte anlegen (Preis-Herkunft `IDS_SHOP`) |

### IdsRueckgabeController

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/api/ids/rueckgabe/{schluessel}` | Rücksprung aus dem Shop (Feld `warenkorb`, multipart oder url-kodiert). **Ohne Anmeldung und ohne CSRF** (eigene Filterkette, höchstens 1 MB); Ausweis ist der einmal einlösbare Schlüssel. Antwort `303` auf `/ids/warenkorb-angekommen?ergebnis=…&vorgang=…` |

---

## 8. Artikel, Kategorien und Kalkulation

### ArtikelController

**Basis-URL:** `/api/artikel`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/` | Artikel anlegen; ohne `artikelnummer` vergibt der Server die nächste freie (`A-` + sechs Ziffern) |
| `GET` | `/naechste-artikelnummer` | Vorschau der nächsten automatischen Artikelnummer (`{"artikelnummer": "A-004143"}`), reserviert nichts |
| `POST` | `/import/headers` | Spaltenköpfe einer Importdatei lesen |
| `POST` | `/import/analyze` | Import mit Spaltenzuordnung vorab prüfen |
| `POST` | `/import` | Artikel importieren (Lieferant, optional Kategorie und Preiskorrektur) |
| `GET` | `/lieferanten` | Namen aller aktiven Lieferanten (für den Filter) |
| `GET` | `/produktlinien` | Alle Produktlinien |
| `GET` | `/werkstoffe` | Alle Werkstoffe |
| `GET` | `/werkstoffe/details` | Werkstoffe mit Details |
| `GET` | `/match` | Passende Artikel zu Produktname und Produktlinie |
| `GET` | `/` | Artikel suchen und filtern (seitenweise, sortierbar); im Freitext `q` zählen Zahlen als ganze Zahl („20“ trifft nicht „120“), Komma = Punkt, Umlaut = Umschreibung |
| `POST` | `/{id}/externe-nummer` | Artikelnummer eines Lieferanten hinterlegen |
| `PATCH` | `/{id}/dokumenttexte` | Kurzbeschreibung, Kundentext und Verkaufsaufschlag ändern |
| `PUT` | `/{id}/stammdaten` | Stammdaten ersetzen (Name, Nummern, EAN, Einheit, Kategorie, Werkstoff, Normen, Maße); 400 bei ungültigen Werten, 409 bei doppelter Nummer/EAN oder veraltetem Stand (`version`) |
| `GET` | `/{id}/detail` | Artikel mit allen Lieferantenpreisen und Preisverlauf |
| `POST` | `/{id}/dokumente` | Vorschaubild oder Zusatzdokument (Zulassung, Zeichnung, Datenblatt …) hochladen |
| `GET` | `/{id}/dokumente` | Dokumente eines Artikels |
| `GET` | `/dokumente/{dokumentId}/datei` | Datei eines Artikel-Dokuments |
| `DELETE` | `/dokumente/{dokumentId}` | Artikel-Dokument löschen |
| `GET` | `/filteroptionen` | Auswahlwerte für die Filterleiste mit Klartext |

### AufschlagController

**Basis-URL:** `/api/aufschlaege`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/berechtigung` | Darf der angemeldete Benutzer die Aufschläge ändern? (`{“darfAendern”: true/false}`, für jeden angemeldeten Benutzer) |
| `GET` | `/` | Allgemeiner Aufschlag und alle Artikelkategorien mit ihrem eigenen Aufschlag *(Recht „Aufschläge ändern“ oder Admin, sonst 403)* |
| `PUT` | `/` | Mehrere Aufschläge auf einmal speichern, alles oder nichts; Antwort wie `GET /` *(Recht oder Admin, sonst 403)* |

**`GET /`** liefert `{"allgemein": 15.00, "kategorien": [{"id": 7, "oberkategorieId": null, "name": "Blech", "prozent": 20.00}]}`, sortiert nach Name (ohne Groß-/Kleinschreibung), dann ID. `null` bei `allgemein` und `prozent` heißt: kein eigener Aufschlag. Den Ordnerbaum und den geltenden (geerbten) Aufschlag bildet die Oberfläche. Ohne Seiten, weil der Baum alle Kategorien braucht und ihre Zahl fachlich begrenzt ist.

**`PUT /`** nimmt `{"allgemein": {"prozent": 15.5}, "kategorien": [{"id": 7, "prozent": 20}, {"id": 9, "prozent": null}]}`:

- Fehlt `allgemein` (oder ist es `null`), bleibt der allgemeine Aufschlag unverändert. `{"prozent": null}` löscht ihn.
- Nur die mitgeschickten Kategorien ändern sich; `prozent` leer = kein eigener Aufschlag. `0` ist ein eigener Wert und etwas anderes als leer.
- 400 bei Werten außerhalb von 0 bis 999,99, bei fehlender und bei doppelter `id`; 404 bei unbekannter Kategorie („Einen der Ordner gibt es nicht mehr. …“; die Oberfläche lädt die Liste dann neu und behält die übrigen Eingaben). Zahlen mit mehr als 10 Nachkommastellen oder extremer Zehnerpotenz (`1e-100000000`) ergeben ebenfalls 400. In jedem Fehlerfall wird nichts gespeichert.
- Werte werden auf 2 Nachkommastellen gerundet. Bestehende Dokumente ändern sich nicht. Der Aufschlag am einzelnen Artikel wird am Artikel gepflegt.

### WerkstoffController

**Basis-URL:** `/api/werkstoffe`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Werkstoffe mit der Zahl der Artikel, die sie benutzen |
| `POST` | `/` | Werkstoff anlegen (Name Pflicht und eindeutig, Dichte 0,1 bis 25 kg/dm³); 400 bei ungültigen Werten, 409 bei doppeltem Namen |
| `PUT` | `/{id}` | Werkstoff ändern; 400 bei ungültigen Werten, 404 bei unbekannter ID, 409 bei doppeltem Namen |
| `DELETE` | `/{id}` | Werkstoff löschen; 409, solange Artikel ihn benutzen |

### ArtikelKategorieController

**Basis-URL:** `/api/artikel/kategorien`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/haupt` | Hauptkategorien |
| `GET` | `/alle` | Alle Kategorien |
| `GET` | `/{parentId}/unterkategorien` | Unterkategorien |
| `POST` | `/` | Kategorie anlegen |
| `PUT` | `/{id}/rollen` | Typische Liefer-Rollen einer Kategorie setzen |
| `GET` | `/{id}/effektive-rollen` | Wirksame Liefer-Rollen (eigene oder von der Oberkategorie geerbt) |

### ProduktkategorieController

**Basis-URL:** `/api/produktkategorien`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Produktkategorien (`light=true` für die schlanke Liste) |
| `GET` | `/haupt` | Hauptkategorien (`light`) |
| `GET` | `/{id}` | Einzelne Kategorie |
| `GET` | `/{kategorieId}/analyse` | Auswertung einer Kategorie (optional Jahr) |
| `GET` | `/auswertung` | Übersicht: Hauptordner oder Unterordner von `parentId` mit Projekten, Stunden, Menge, Stunden je Einheit (optional `jahr`, nur abgeschlossene Projekte) |
| `GET` | `/{parentId}/unterkategorien` | Unterkategorien (`light`) |
| `GET` | `/suche` | Unterste Kategorien per Suchbegriff (`q`) |
| `POST` | `/` | Kategorie anlegen (multipart, optional Bild) |
| `PATCH` | `/{kategorieId}/beschreibung` | Beschreibung ändern |
| `PUT` | `/{id}` | Kategorie ändern (multipart, optional Bild, `bildEntfernen`) |
| `PATCH` | `/{id}/verschieben` | In anderen Ordner verschieben (`parentId`, `null` = Hauptordner) |
| `GET` | `/{id}/loeschpruefung` | Was hängt am Ordner (Unterordner, Leistungen, Projekte, Zeiten)? |
| `POST` | `/{id}/loeschen` | Löschen mit Bezügen: `UMZIEHEN` (in `zielKategorieId`) oder `ALLES` |
| `DELETE` | `/{kategorieId}` | Leeren Ordner löschen (sonst 409) |

### AbteilungController

**Basis-URL:** `/api/abteilungen`

Abteilungen lesen (alle Angemeldeten) und pflegen (nur Admin). Fehler kommen als `{ "message": "…" }` in Klartext.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Abteilungen (`id`, `name`) |
| `POST` | `/` | Abteilung anlegen, Body `{ "name" }` *(nur Admin; 400 leerer/zu langer Name, 409 Name schon vergeben)* |
| `PUT` | `/{id}` | Abteilung umbenennen, Body `{ "name" }` *(nur Admin; 404, 409 wie oben)* |
| `DELETE` | `/{id}` | Abteilung samt Rechten löschen *(nur Admin; 409 solange Mitarbeiter oder Arbeitsgänge zugeordnet sind)* |

### PositionController

**Basis-URL:** `/api/positionen`

Aufgabe im Betrieb (Werkstattleiter, Büro), unabhängig von der Qualifikation. Lesen dürfen alle am PC Angemeldeten, ändern nur Admins. Vertrag: [`organigramm-api.md`](organigramm-api.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Positionen nach Name (`id`, `name`, `beschreibung`, `anzahlMitarbeiter` samt ausgeschiedener) |
| `POST` | `/` | Anlegen, Body `{ "name", "beschreibung" }` *(nur Admin; 400 ohne oder mit zu langem Namen, 409 Name schon vergeben)* |
| `PUT` | `/{id}` | Ändern *(nur Admin; 404, sonst wie oben)* |
| `DELETE` | `/{id}` | Löschen *(nur Admin; 409 solange Mitarbeiter sie haben, auch ausgeschiedene)* |

### OrganigrammController und OrganigrammStandController

**Basis-URL:** `/api/organigramm`

Das eine Organigramm des Betriebs, sein PDF von A4 bis A1 und die festgehaltenen Stände. Ansehen und drucken darf jeder am PC, alles andere nur Admins; Handy-App nie. Felder, Grenzen und Fehler: [`organigramm-api.md`](organigramm-api.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Gespeichertes Organigramm mit heutigen Namen; `aenderungen` nur für Admins gefüllt |
| `PUT` | `/` | Speichern, Body `{ "version", "inhalt", "bekannt" }` *(nur Admin; 409 mit `code` `VERALTET` oder `BELEGT`)* |
| `GET` | `/bausteine` | Aktive Mitarbeiter, Abteilungen, Positionen für den Editor *(nur Admin)* |
| `GET` | `/pdf` | PDF des gespeicherten Organigramms (404, wenn noch keins gespeichert ist) |
| `POST` | `/pdf` | PDF des noch nicht gespeicherten Blatts, speichert nichts *(nur Admin)* |
| `GET` | `/staende?seite=0&groesse=25` | Festgehaltene Stände als `Seite`, neueste zuerst, höchstens 100 *(nur Admin)* |
| `POST` | `/staende` | Gespeicherten Stand mit den heutigen Namen festhalten, Body `{ "notiz" }` *(nur Admin, 201)* |
| `GET` | `/staende/{id}`, `/staende/{id}/pdf` | Ein Stand mit den Namen von damals *(nur Admin)* |
| `POST` | `/staende/{id}/wiederherstellen` | Body `{ "version", "bekannt" }`; hält das jetzige Blatt vorher fest, wenn es abweicht *(nur Admin; 409 wie beim Speichern)* |

### ArbeitsgangController

**Basis-URL:** nur `/api` (volle Pfade in der Tabelle)

Lesen dürfen alle Angemeldeten (auch die Handy-App), anlegen, ändern und löschen nur Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/api/arbeitsgaenge` | Arbeitsgang anlegen *(nur Admin)* |
| `DELETE` | `/api/arbeitsgaenge/{arbeitsgangID}` | Arbeitsgang löschen *(nur Admin)* |
| `GET` | `/api/arbeitsgaenge` | Alle Arbeitsgänge |
| `POST` | `/api/arbeitsgaenge/stundensaetze` | Stundensätze mehrerer Arbeitsgänge speichern *(nur Admin)* |
| `PUT` | `/api/arbeitsgaenge/{id}/stundensatz` | Stundensatz eines Arbeitsgangs ändern *(nur Admin)* |

### ArbeitszeitartController

**Basis-URL:** `/api/arbeitszeitarten`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Aktive Arbeitszeitarten (für Dokumente) |
| `GET` | `/alle` | Alle Arbeitszeitarten, auch inaktive |
| `GET` | `/{id}` | Einzelne Arbeitszeitart |
| `POST` | `/` | Arbeitszeitart anlegen |
| `PUT` | `/{id}` | Arbeitszeitart ändern |
| `DELETE` | `/{id}` | Arbeitszeitart löschen |
| `POST` | `/{id}/deaktivieren` | Arbeitszeitart deaktivieren (statt löschen) |

### VerrechnungslohnController

**Basis-URL:** `/api/verrechnungslohn`

Stundensatz-Rechner „Was muss meine Stunde kosten?“ (Seite `/stundensatz-rechner`). **Alles nur für Admins.**
Vertrag, Felder und Fachregeln: [`stundensatz-rechner-api.md`](stundensatz-rechner-api.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/?jahr=` | Stundensatz eines Jahres rechnen (Lohn, Stunden, laufende Kosten aus BWA oder Belegen, Zusatzkosten, gespeicherte Stellschrauben) |
| `PUT` | `/{jahr}/einstellungen` | Interne Stunden, Gewinn, Wagnis und Abteilungs-Aufschläge des Jahres speichern |
| `PUT` | `/{jahr}/gemeinkosten/{schluessel}` | Betrag einer Kostenzeile überschreiben (`BWA:<GRUPPE>` / `KS:<id>`), `null` = wieder automatisch |
| `POST` | `/{jahr}/zusatzkosten` | Zusatzkosten anlegen |
| `PUT` | `/{jahr}/zusatzkosten/{id}` | Zusatzkosten ändern |
| `DELETE` | `/{jahr}/zusatzkosten/{id}` | Zusatzkosten löschen |
| `POST` | `/uebernehmen` | Mit den gespeicherten Einstellungen gerechneten Satz (+ Abteilungs-Aufschlag) auf alle Arbeitsgänge des Jahres schreiben (Body `{ "jahr" }`) |

### LeistungController

**Basis-URL:** `/api/leistungen`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Leistungen |
| `POST` | `/` | Leistung anlegen |
| `PUT` | `/{id}` | Leistung ändern |
| `GET` | `/{id}/verwendung` | In welchen Ausgangsdokumenten steckt die Leistung? |
| `DELETE` | `/{id}` | Leistung löschen |

**Einheit (`unit`) ist freier Text** (seit V463), z. B. `"m"`, `"m²"`, `"Std"`, `"km"`, `"psch"`, `"Sack"`; in der Antwort nie `null`. Beim Anlegen/Ändern optional: wird getrimmt, Leerraum innen zu einem Leerzeichen, Steuerzeichen entfernt. Leer → Kurzform der Ordner-Einheit (`m`, `m²`, `kg`, `Stk`), ohne Ordner `"Stk"`. Alte Enum-Namen (`LAUFENDE_METER` …, Groß/klein egal) werden zur Kurzform – auch beim Lesen. Mehr als 20 Zeichen → 400 `{message: "Die Einheit darf höchstens 20 Zeichen lang sein."}`. Ordner und Artikel behalten die feste `Verrechnungseinheit`; Auswertungen („Stunden je Meter“) rechnen weiter mit der Einheit des Ordners.

### SchnittbilderController

**Basis-URL:** `/api/schnittbilder`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Passende Schnittbilder zu Artikel oder Kategorie |
| `GET` | `/{id}` | Einzelnes Schnittbild |

### UtilsController

**Basis-URL:** `/api/utils`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/verrechnungseinheiten` | Alle Verrechnungseinheiten |

### GaebImportController

**Basis-URL:** `/api/import`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/gaeb` | GAEB-Datei (Leistungsverzeichnis) einlesen, liefert die Blöcke zurück |

---

## 9. E-Mail

### UnifiedEmailController

**Basis-URL:** `/api/emails`

Gemeinsames Postfach. Jeder sieht nur Mails aus Postfächern, die für ihn freigegeben sind.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/absender-postfaecher` | Auswahl „Senden von“ (eigenes Postfach zuerst) |
| `GET` | `/{emailId}/attachments/{attachmentId}` | Anhang herunterladen |
| `POST` | `/import` | Postfächer sofort abrufen *(nur Admin)*, ohne Knopf (die Oberfläche nutzt `/abrufen`). Antwort `<Anzahl> Emails processed`; `0`, ohne einen Mail-Server zu fragen, wenn `email.features.enabled=false` ist oder schon ein Abruf läuft |
| `GET` | `/unassigned` | Nicht zugeordnete Mails |
| `GET` | `/inquiries` | Mails, die nach einer Anfrage aussehen |
| `GET` | `/new/projekt` | Neue Mails zu Projekten |
| `GET` | `/new/anfrage` | Neue Mails zu Anfragen |
| `GET` | `/new/lieferant` | Neue Mails von Lieferanten |
| `GET` | `/inbox` | Ordner Posteingang (`offset`, `limit`, `nurUngelesen`). `verdacht=true` liefert nur Mails mit „Vielleicht Spam“ (in der Datenbank gefiltert, gleiche Sichtbarkeit); kein Wahrheitswert: 400 |
| `GET` | `/projects` | Ordner Projekte |
| `GET` | `/offers` | Ordner Anfragen/Angebote |
| `GET` | `/suppliers` | Ordner Lieferanten |
| `GET` | `/tax-advisors` | Ordner Steuerberater |
| `GET` | `/sent` | Ordner Gesendet |
| `GET` | `/starred` | Markierte Mails |
| `GET` | `/{id:[0-9]+}` | Einzelne Mail. `htmlBody` kommt ohne eingebettete Bilder (`<img src="cid:…">`, `util/EingebetteteBilderEntfernen`); sie stehen wie jeder Anhang in `attachments` (mit `inline` und `contentId`) |
| `GET` | `/{emailId}/thread` | Ganzer Verlauf zu einer Mail. `htmlBody` je Mail wie bei der Einzelmail ohne eingebettete Bilder (Entwürfe unverändert); nur eingebettete Bilder ohne Text → Klartext. `fromAnzeigename` je Mail: Name, unter dem wir sie verschickt haben; nur bei `direction` = `OUT`, sonst (Eingang, Entwurf, ohne Namen verschickt, ältere Mails) `null`. `fromAddress` bleibt die reine Adresse |
| `POST` | `/admin/backfill-attachment-filenames` | Kodierte Anhang-Dateinamen reparieren *(nur Admin)* |
| `POST` | `/admin/backfill-xml-to-pdf` | Nachlauf E-Rechnung: Belege, die noch die XML anzeigen, bekommen die PDF aus derselben Mail oder eine Lesefassung; bei alten PDF+XML-Paaren wird die XML als Original vermerkt; alte `urn:`-Dokumentnummern werden aus der XML berichtigt. Blockweise, wiederholbar *(nur Admin)* |
| `POST` | `/{id}/assign/projekt/{projektId}` | Mail einem Projekt zuordnen |
| `POST` | `/{id}/assign/anfrage/{anfrageId}` | Mail einer Anfrage zuordnen |
| `POST` | `/{id}/assign/lieferant/{lieferantId}` | Mail einem Lieferanten zuordnen |
| `POST` | `/{id}/unassign` | Zuordnung aufheben |
| `POST` | `/mark-all-read` | Alle Mails eines Ordners als gelesen markieren (`folder`). Bei `inbox` ohne die Mails aus „Nicht zugeordnet“, wie Liste und Zähler. Bei `spam`, `newsletter` und `trash` nur die Mails der letzten 30 Tage (siehe `EmailFristOrdnerController`), ältere bleiben, wie sie sind: `{updated: n}` |
| `POST` | `/{id}/mark-read` | Als gelesen markieren |
| `POST` | `/{id}/toggle-star` | Markierung an/aus |
| `GET` | `/{emailId}/attachments/download-all` | Alle Anhänge als ZIP, auch eingebettete Bilder (inline); Anhänge gesperrter Lieferanten-Dokumenttypen fehlen. Gleiche Dateinamen werden nummeriert (`image (2).jpg`, `util/ZipEintragNamen`) |
| `GET` | `/stats` | Zähler je Ordner. `spamCount/-Total`, `newsletterCount/-Total`, `trashCount/-Total` zählen nur die Mails der letzten 30 Tage, gezählt in der Datenbank |
| `POST` | `/scan-inquiries` | Anfrage-Erkennung für noch nicht geprüfte Mails *(nur Admin)* |
| `POST` | `/scan-assignments` | Nicht zugeordnete Posteingangs-Mails automatisch zuordnen (Spam bleibt außen vor, die Einordnung wird nicht neu geprüft): `{success, scanned, assigned, message}` *(nur Admin)* |
| `GET` | `/contacts` | Kontakte für die Empfänger-Auswahl (`q`, ab 2 Zeichen): `ContactDto[]` (`id`, `name`, `email`, `type`, `context`, `anzeigename`), höchstens 30, je Adresse einmal. `type`: `MITARBEITER` (aktive Mitarbeiter mit E-Mail, Treffer in Vorname, Nachname oder E-Mail; `id` `MITARBEITER_<id>`, `context` leer; stehen vorn), `KUNDE`, `LIEFERANT`, `PROJEKT`, `ANFRAGE`, `STEUERBERATER`. `KUNDE` umfasst die Kunden-Adressen (`id` `KUNDE_<id>`) und direkt danach die Ansprechpartner von Kunden mit E-Mail (`id` `KUNDE_PERSON_<id>`, `name` = Kundenname, `context` und `anzeigename` wie bei Lieferanten; Treffer auch in der Kundennummer; nie von gesperrten Kunden). `LIEFERANT` umfasst die Lieferanten-Adressen (`id` `LIEFERANT_<id>`) und direkt danach, vor den Projekten, die Ansprechpartner von Lieferanten mit E-Mail (`id` `LIEFERANT_PERSON_<id>`, `name` = Lieferantenname, `context` „Vorname Nachname · Aufgabe“, leere Teile weg; Treffer in Vorname, Nachname, ganzem Namen, E-Mail, Aufgabe oder Lieferantenname, ohne Groß/Klein; wie die Lieferanten-Adressen auch bei inaktiven Lieferanten). `anzeigename` ist der Name fürs An-Feld und nur bei Personen gesetzt: `KUNDE_PERSON_<id>` und `LIEFERANT_PERSON_<id>` „Vorname Nachname“ (ohne Aufgabe), `STEUERBERATER_PERSON_<id>` der Personenname; leer bzw. bei allen anderen Einträgen `null` (dann gilt `name`) |
| `GET` | `/{id}/possible-assignments` | Mögliche Zuordnungen einer Mail |

**„Vielleicht Spam“ in allen Listen und in der Einzelansicht:** `UnifiedEmailDto.spamVerdacht` (`true`, wenn die automatische Prüfung unsicher war; nur im Posteingang und nur, solange die Mail keinem Projekt, keiner Anfrage, keinem Lieferanten oder Steuerberater zugeordnet und keine mögliche Anfrage ist – dieselben Bedingungen wie `verdacht=true`) und `spamVerdachtGrund` (`null` ohne Verdacht, sonst genau einer der Sätze „Der Absendername passt nicht zur Adresse.“, „Die Prüfung war nicht eindeutig.“, „Die KI war sich nicht sicher.“). `POST /{emailId}/mark-spam` und `/mark-not-spam` (EmailEinordnungController) löschen den Verdacht, ebenso das Eintragen des Absenders als Kontakt. Mails, die der Mailserver vor mehr als 3 Tagen empfangen hat (z. B. beim ersten Abruf eines neuen Postfachs), bekommen nie „Vielleicht Spam“.

Zuordnen von Hand (`assign/…`) und eine eigene Antwort schützen die Mail: Sie kommt in den Posteingang, die Automatik und „Absender sperren“ rühren sie nicht mehr an. Ebenso holt ein neuer Kontakt (Kunde, Lieferant, Steuerberater, Ansprechpartner eines Kunden oder Lieferanten) die Mails seiner Adresse, die die Erkennung automatisch als Spam einsortiert hat, geschützt in den Posteingang; Spam von Hand bleibt Spam. „Endgültig löschen“ (`DELETE /{id}/permanent`) und `POST /scan-spam` gibt es nicht mehr; der Papierkorb ist die Endstation.

### SpamAuswertungController

**Basis-URL:** `/api/emails/spam-auswertung` *(nur Admin)*

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `` | Zahlen der letzten `tage` Tage (1–365, Standard 30, heute eingeschlossen): `{tage, istSpamVonHand, keinSpamVonHand, automatischSpam, kiPruefungen, vielleichtSpamOffen}`. Nur Zählungen in der Datenbank über alle Postfächer, keine Mails. `vielleichtSpamOffen` ist der Stand jetzt (ohne Zeitraum), gezählt wie die Liste `GET /api/emails/inbox?verdacht=true` (ohne Sichtbarkeitsfilter). 400 `{message: "Bitte einen Zeitraum zwischen 1 und 365 Tagen wählen."}`, bei keiner Zahl 400. 403 ohne Admin-Recht |

### PostfachAbrufController

**Basis-URL:** `/api/emails`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/abrufen` | Alle Postfächer sofort abrufen (Knopf „E-Mails abrufen“ im E-Mail-Center), für jeden Angemeldeten am PC (Session + CSRF), ohne Body. Antwort immer 200 `{status, meldung}`: `FERTIG`, `LAEUFT` (dauert länger als 25 s, läuft im Hintergrund weiter), `FEHLER` (mindestens ein Postfach oder ein vorhandener Ordner darin ließ sich nicht abrufen, alles andere ist abgerufen), `KEIN_POSTFACH`, `AUS` (`email.features.enabled=false`). `meldung` ist ein fertiger Satz für die Oberfläche. Läuft schon ein Abruf auf Knopfdruck, wartet der Aufruf auf diesen |

### EmailFristOrdnerController

**Basis-URL:** `/api/emails`

Spam, Newsletter und Papierkorb zeigen nur Mails der letzten 30 Tage: Spam und Newsletter ab dem Zeitpunkt der Einordnung (`eingeordnet_am`), der Papierkorb ab dem Löschen (`deleted_at`). Ältere Mails bleiben gespeichert und werden nicht gelöscht; die Suche (`GET /api/emails/suche`) findet sie weiter. Gefiltert, sortiert und geschnitten wird in der Datenbank, mit derselben Postfach-Sichtbarkeit wie die übrigen Ordner.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/spam` | Ordner Spam |
| `GET` | `/newsletter` | Ordner Newsletter |
| `GET` | `/trash` | Ordner Papierkorb |

Parameter: `offset` (Standard 0), `limit` (Standard 100, höchstens 200 – größere Werte werden auf 200 begrenzt), `nurUngelesen` (Standard `false`). Antwort `UnifiedEmailDto[]` wie die übrigen Ordnerlisten. Sortierung: Spam und Newsletter nach Sendezeit (neueste zuerst, ohne Datum zuletzt, dann ID absteigend), Papierkorb nach Löschzeit (zuletzt gelöscht zuerst). 400 mit `message`: „Die Startposition der Liste darf nicht negativ sein.“, „Es muss mindestens eine E-Mail je Seite geladen werden.“, „Die Angaben für die Liste sind ungültig.“ (keine Zahl bzw. kein Wahrheitswert).

### EmailEinordnungController

**Basis-URL:** `/api/emails` (Pfade wie bisher, nur aus dem `UnifiedEmailController` herausgelöst)

Knöpfe der Einordnung. Alles läuft über den Einordnungs-Kern (`service/einordnung/EinordnungService`); gelöscht wird nichts. Nur Mails, die der Benutzer im E-Mail-Center sieht – sonst 404 `{message: "E-Mail nicht gefunden."}`. Ungültige ID (keine Zahl, 0, negativ): 400.

| Methode | Pfad | Antwort (Text) | Wirkung |
|---|---|---|---|
| `POST` | `/{emailId}/mark-spam` | „E-Mail als Spam markiert.“ | Spam, Urteil SPAM von Hand. Zugeordnete Mail (Projekt, Anfrage, Lieferant, Steuerberater): 400 „Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.“ |
| `POST` | `/{emailId}/mark-not-spam` | „E-Mail als kein Spam markiert.“ | Posteingang, Urteil KEIN_SPAM von Hand, löscht „Vielleicht Spam“, hebt eine Sperre des Absenders auf. Auch für Posteingangs-Mails mit Verdacht; ohne Verdacht unverändert 200 (wiederholbar) |
| `POST` | `/{emailId}/mark-not-newsletter` | „E-Mail in den Posteingang verschoben.“ | Posteingang, kein Urteil |
| `POST` | `/{emailId}/confirm-newsletter` | „Newsletter bestätigt.“ | Newsletter, kein Urteil |
| `POST` | `/{emailId}/block-sender` | „Absender gesperrt, N E-Mails nach Spam verschoben.“ | Sperrliste; sichtbare Mails des Absenders nach Spam, außer geschützte und zugeordnete (Projekt, Anfrage, Lieferant, Steuerberater). Nur eingehende Mails, gesendete bleiben. Löscht nichts. Ohne Absender: 400 „Diese E-Mail hat keinen Absender.“ Gesendete Mail oder eigene Adresse (Postfach-Adresse oder -Login, Versand-/Abruf-Zugang, Absender-Adresse der Einstellungen): 400 „Eigene Adressen können nicht gesperrt werden.“, nichts wird eingetragen |
| `POST` | `/bulk/move-to-folder` | `{moved: n}` | Body `{ids, targetFolder}`; `inbox`: aus dem Papierkorb zurück, Spam wird „Kein Spam“, Newsletter „Kein Newsletter“; `spam`/`newsletter`: zurück und von Hand einordnen (zugeordnete Mails übergeht `spam` still, sie zählen nicht); `trash`: in den Papierkorb. Nicht sichtbare Mails zählen nicht. 400 bei fehlenden Feldern („Bitte E-Mails und Ziel-Ordner angeben.“), unbekanntem Ordner („Diesen Ordner gibt es nicht.“) oder mehr als 1000 IDs. Für „Rückgängig“ nach dem Löschen gibt es `POST /papierkorb/zurueckholen` |
| `POST` | `/backfill-parents` | Antworten nachträglich mit ihrer Ursprungsmail verknüpfen *(nur Admin)* |
| `POST` | `/admin/rebuild-threads` | Verläufe bereinigen (Standard Probelauf, `probelauf=false` speichert) *(nur Admin)* |
| `POST` | `/scan-steuerberater` | Steuerberater-Mails nachträglich verarbeiten (Lohnabrechnungen, BWA) *(nur Admin)* |
| `POST` | `/send` | Neue Mail senden (multipart, mit Anhängen) |
| `POST` | `/{emailId}/reply` | Auf eine Mail antworten (multipart) |

**Anhang-Typ beim Versand** (`/send`, `/{emailId}/reply`, Weiterleitung mit Anhängen der Original-Mail, Lieferanten-Mail `POST /api/lieferanten/{id}/emails`): Der Empfänger bekommt nie den Typ des Browsers, eines hochgeladenen Projekt-/Anfrage-Dokuments oder der Eingangsmail, sondern denselben bereinigten Typ wie beim Entwurf (`service/mail/VersandAnhang` → `AnhangDateityp`): `angebot.pdf` mit `application/x-pdf` geht als `application/pdf` hinaus, eine weitergeleitete `.html` als `application/octet-stream`. Der Dateiname verliert Pfadanteile und verbotene Zeichen. Gespeichert wird an der gesendeten Mail derselbe Typ.

### EmailSucheController

**Basis-URL:** `/api/emails`

Suche im E-Mail-Center, in einem Ordner oder über alle Ordner, seitenweise.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/suche` | Mails durchsuchen: `q` (Pflicht, getrimmt 2–200 Zeichen, höchstens 10 Wörter zählen), `ordner` (Standard `alle`; sonst `inbox`, `sent`, `trash`, `spam`, `newsletter`, `starred`, `projects`, `offers`, `suppliers`, `tax-advisors`, `unassigned`, `inquiries`), `page` ab 0, `size` Standard 25, höchstens 50. Antwort `{eintraege, hatMehr, seite, seitenGroesse}`; `eintraege` wie die Ordnerlisten, mit `folder` |

Jedes Wort muss irgendwo vorkommen (UND): Absender und Empfänger samt Anzeigenamen, Antwortadresse, CC, Betreff, ganzer Text samt zitiertem Verlauf (auch aus dem HTML-Teil), Anhang-Dateinamen. Groß-/Kleinschreibung egal, Umlaut-Schreibweisen in beide Richtungen („Würth“ findet „Wuerth“ und umgekehrt). Mit `ordner` findet die Suche genau die Mails der jeweiligen Ordnerliste. `alle` = alle sichtbaren Mails samt Papierkorb, Spam, Newsletter und Gesendet (ohne Entwürfe). Sortierung fest: neueste zuerst (`sent_at DESC NULLS LAST, id DESC`). Mails aus Postfächern, die der Benutzer nicht sieht, fehlen schon in der Abfrage. 400 mit `message`: „Bitte mindestens 2 Zeichen eingeben.“, „Der Suchbegriff ist zu lang (höchstens 200 Zeichen).“, „Unbekannter Ordner.“ Technik: Spalte `email.suchtext` mit Trigramm-Index (V447), siehe `BACKEND_ARCH.md` → „Suchen, Sortierung, Vergleiche“.

### EmailReiterController

**Basis-URL:** `/api/emails/reiter`

E-Mail-Reiter in Projekt, Anfrage, Kunde und Lieferant: Verläufe seitenweise, Suche und Richtung laufen in der Datenbank. Die Detailseiten liefern nur die Zahl `emailAnzahl` für die Reiter-Beschriftung (dieselbe Zählung ohne Suche und Filter).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{bezug}/{id}` | Verläufe des Datensatzes: `bezug` = `projekt`, `anfrage`, `kunde` oder `lieferant`; `page` ab 0, `size` Standard 25, höchstens 50; `q` optional (getrimmt unter 2 Zeichen = keine Suche, höchstens 200 Zeichen, gleiche Suche wie im E-Mail-Center); `richtung` optional `IN` oder `OUT`. Antwort `{eintraege, gesamt, seite, seitenGroesse}` |

Eine Zeile ist ein Verlauf: die ganze Kette über die Antwort-Verknüpfung ab der obersten Mail, auch wenn diese selbst nicht zum Datensatz gehört. Ein Verlauf erscheint, wenn mindestens eine seiner Mails zum Datensatz gehört – beim Kunden die Mails seiner Projekte, der Anfragen dieser Projekte und seiner Anfragen (an ihn oder mit seiner Kundennummer). Suche und Richtung wirken auf diese Mails; die Zeile zeigt die neueste passende, sortiert wird nach deren Sendezeit (neueste zuerst, ohne Datum zuletzt, dann Wurzel-ID absteigend) – eine neue Antwort holt einen alten Verlauf nach oben. Ein Kreis in der Kette bricht ab. Mails im Papierkorb zählen wie bisher mit.

Je Eintrag: `id` (angezeigte Mail, öffnet `GET /api/emails/{id}/thread`), `subject`, `fromAddress`, `recipient`, `direction`, `sentAt`, `bodyHtml` (HTML-Teil ohne eingebettete Bilder `cid:`, sonst Klartext, sonst Rohtext, sonst `null`; sonst ungefiltert, nur für die Vorschau), `nachrichtenAnzahl` (Mails im ganzen Verlauf, die der Benutzer öffnen darf, mindestens 1), `mitAnhang` (Anhang an einer Mail des Datensatzes im Verlauf, eingebettete Bilder zählen mit; beim Lieferanten nur Anhänge sichtbarer Dokumenttypen), `zustellStatus`/`zustellFehler` (`UNZUSTELLBAR` samt Grund der neuesten, wenn irgendeine Ausgangsmail des Verlaufs nicht ankam, sonst Wert der angezeigten Mail). `gesamt` = Verläufe passend zu Suche und Richtung.

Rechte: angemeldet; gezählt werden nur Mails, die der Benutzer öffnen darf (wie beim Verlauf). Lieferant zusätzlich wie seine Dokumente: ohne zuzuordnenden Benutzer 401. Fehler mit `message`: 400 „Unbekannter Bereich für E-Mails.“, „Der Suchbegriff ist zu lang (höchstens 200 Zeichen).“, „Unbekannte Richtung.“; 404 „Projekt nicht gefunden.“ / „Anfrage nicht gefunden.“ / „Kunde nicht gefunden.“ / „Lieferant nicht gefunden.“ Technik: Repository-Fragment `EmailReiterRepositoryErweiterung` (Wurzel per `WITH RECURSIVE`), geprüft mit `DatenbankKompatibilitaetEmailReiterTest`.

### EmailPapierkorbController

**Basis-URL:** `/api/emails/papierkorb`

Löschen mit einem Klick und „Rückgängig“. Beides ändert nur den Papierkorb-Zeitstempel (`deletedAt`); Spam-, Newsletter-, Zuordnungs-, Stern- und Gelesen-Stand bleiben, es entsteht kein Spam-Urteil, auf dem Mailserver passiert nichts. Endgültig löschen gibt es nicht: Der Papierkorb ist die Endstation, nichts wird automatisch gelöscht.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/` | Body `{"ids": [12, 13]}` → `{"verschoben": n}`: legt sichtbare Mails, die noch nicht im Papierkorb liegen, in den Papierkorb |
| `POST` | `/zurueckholen` | Body `{"ids": [12, 13]}` → `{"zurueckgeholt": n}`: holt Mails aus dem Papierkorb in ihren Ursprungsordner zurück |

Höchstens 500 IDs je Aufruf, eine Transaktion. Unbekannte IDs und Mails aus nicht sichtbaren Postfächern werden still übergangen und nicht gezählt. 400 mit `message`: „Keine E-Mails ausgewählt.“ (fehlt/leer), „Höchstens 500 E-Mails auf einmal.“

### EmailDraftController

**Basis-URL:** `/api/emails/drafts`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Entwürfe, die der Benutzer sehen darf |
| `GET` | `/count` | Anzahl Entwürfe |
| `GET` | `/{id}` | Einzelner Entwurf |
| `POST` | `/` | Entwurf anlegen (JSON) |
| `PUT` | `/{id}` | Entwurf ändern (JSON) |
| `POST` | `/` | Entwurf mit Anhängen anlegen (multipart) |
| `PUT` | `/{id}` | Entwurf mit Anhängen ändern (multipart) |
| `GET` | `/{id}/attachments/{attachmentId}` | Anhang eines Entwurfs herunterladen |
| `DELETE` | `/{id}` | Entwurf löschen |

**Anhänge eines Entwurfs:** höchstens 100, zusammen höchstens ca. 14 MB (`EmailDraftService.MAX_ATTACHMENT_BYTES`, sonst 413). Geprüft wird der Dateiname (Pfadanteile entfernt), die Endung (Positivliste wie PDF, Bilder, Office, ZIP, CAD; gesperrt u. a. `.exe`, `.js`, `.html`, `.svg` → 400 „Dieser Dateityp ist als Anhang nicht erlaubt.“) und der Inhalt (ausführbare Programme mit `MZ`, `#!`, ELF → 400 „Ausführbare Dateien sind als Anhang nicht erlaubt.“). Der vom Browser gemeldete Dateityp lehnt **nichts** ab – Projekt-Dateien tragen oft einen geratenen Typ wie `application/x-pdf` oder `binary/octet-stream`. Gespeichert wird ein bereinigter Typ (`service/mail/AnhangDateityp`): Typ aus der Endung zuerst (`.pdf` → `application/pdf`, auch wenn der Browser `image/png` meldet); nur wenn die Endung keinen kennt (z. B. `.dwt`), der Browser-Typ ohne Parameter wie `; name=…`, sofern erlaubt; sonst `application/octet-stream`; aktive Inhalte wie `text/html` werden nie gespeichert. Der Download liefert den Anhang immer als `application/octet-stream`, `attachment`, `nosniff`.

### EmailController

**Basis-URL:** `/api/email`

Absender-Adressen für das E-Mail-Formular. Verschickt wird über `POST /api/emails/send` und `/{id}/reply` ([UnifiedEmailController](#unifiedemailcontroller)), Betreff und Text einer Dokument-Mail liefert `POST /api/email/template` ([EmailTemplateController](#emailtemplatecontroller)).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/from-addresses` | Aktive Absender-Adressen (die des Benutzers zuerst) |
| `GET` | `/dokument-absender` | Läuft der Dokumentversand über ein eigenes Postfach, und unter welcher Adresse? |

### EmailKiController

**Basis-URL:** `/api/email`

KI-Hilfen im E-Mail-Formular, für jeden Angemeldeten. Gespeichert und verschickt wird nichts.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/beautify` | Eigenen Mail-Text per KI neu formulieren (HTML rein, HTML raus; siehe unten) |
| `POST` | `/ki-antworten` | Zwei bis drei fertige Antworten auf eine Mail vorschlagen (siehe unten) |

**`POST /beautify` („Text verbessern“):** Request `{ body, context, stil, bezug }`. `body` ist der eigene Text der Mail als **HTML** (ohne Signatur und Zitat, die trennt das Frontend ab; Klartext ohne Tags geht auch und wird zu Absätzen). Grenzen: höchstens 500.000 Zeichen rohes HTML und höchstens 50.000 Zeichen Text für die KI (bereinigtes HTML ohne Tabellen und Bilder; die zählen nur als kurzer Platzhalter). `context` ist die zitierte Vorgänger-Mail bzw. ein Projekt-Hinweis als Klartext (wird auf 8.000 Zeichen gekürzt). `stil`: `RECHTSCHREIBUNG` (Standard), `FOERMLICH`, `LOCKER`, `VERLAUF`. `bezug` siehe unten. Antwort `{ body, fehlendePunkte }`: `body` = bereinigtes HTML des neu formulierten Texts, leer bei leerer Eingabe oder wenn die KI nichts liefert (dann ist `fehlendePunkte` leer).

- **Nichts geht verloren:** Der Ton darf sich ändern, der Inhalt nie. Das Backend nummeriert die Punkte des Texts und prüft danach jeden: über das Zitat der KI, über Zahlen, Termine, Preise, Links und Namen und über die Wörter. Andere Schreibweisen gelten als gleich („Mo“ = Montag, „halb 8“ = 7:30, „15.1“ = 15. Januar), ein „nicht“ muss im Sinn erhalten bleiben, vertauschte Termine fallen auf. Fehlt etwas oder hat die KI Angaben erfunden, fragt es **genau einmal** nach (beide Versuche zusammen rund 90 Sekunden). Fehlt es dann noch, ist `body` leer und `fehlendePunkte` nennt die fehlenden Sätze im Original (höchstens 5, je höchstens 200 Zeichen). `fehlendePunkte` kann auch bei erfundenen Angaben leer sein; dann gibt es keinen Text.
- **Gesperrte Blöcke:** `<div data-fest="N"></div>` (N nur Ziffern) bleibt genau einmal und in der ursprünglichen Reihenfolge stehen. Die KI sieht nur einen Platzhalter. So bleibt Text aus Vorlagen unverändert.
- **Formatierung bleibt** (alles, was die Formatleiste des Mail-Editors erzeugt): `p`, `br`, `div`, `h1`–`h4`, `blockquote` (Einzug), `strong`/`b`, `em`/`i`, `u`, `s`/`strike`, `ul`, `ol`, `li`, `a` (nur `http:`, `https:`, `mailto:`) und `span`. Stile an `p`, `div`, `h1`–`h4`, `blockquote` und `span`: `color`, `background-color`, `font-size`, `font-weight`, `font-style`, `text-decoration`, `text-align`, `margin`, `margin-left`, `padding`, `padding-left` (Werte geprüft, nie `url(…)`/`expression`); `align` mit `left`/`center`/`right`/`justify`. Alles andere fällt weg, der Text bleibt.
- **Tabellen und Bilder bleiben 1:1:** Die KI sieht sie nie, nur Platzhalter. Danach setzt das Backend das Original (bereinigt, sonst unverändert inkl. Inline-Stile) wieder an seine Stelle; fehlt ein Platzhalter, kommt das Element in Originalreihenfolge ans Ende. Preise und Maße in Tabellen ändern sich dadurch nie.
- **Links:** Ein Link bleibt nur, wenn genau diese Adresse in `body` stand; sonst bleibt nur der Linktext.
- **Schreibregeln** nach dem Skill humanizer-de (keine Gedankenstriche als Satzzeichen, keine KI-Floskeln, Zahlen/Termine/Preise/Namen exakt übernehmen, nichts erfinden). Gedankenstriche, die trotzdem kommen, ersetzt das Backend im Text durch Komma, zwischen Wochentagen durch den Bis-Strich („Mo - Fr“ → „Mo–Fr“); Bindestriche („E-Mail“), Bereiche („8–10 Uhr“, „Mo–Fr“) und Tabellen bleiben unberührt. Einleitungen („Hier ist …“) und Grußformeln am Ende entfernt das Backend.
- **Fehler:** 400 `{message}` „Unbekannter Schreibstil.“, „Kein Mail-Verlauf vorhanden. Bitte einen anderen Stil wählen.“ (bei `VERLAUF` ohne `context`) bzw. „Der Text ist zu lang für die KI-Formulierung. Bitte kürzen.“ und bei ungültigem `bezug`; 503 `{message}`, solange `EMAIL_TEXT` unter Einstellungen → KI-Funktionen nicht eingeschaltet ist oder kein KI-Anbieter bereitsteht (steht nur eine Tabelle, ein Bild oder ein gesperrter Block im Text, kommt er auch dann unverändert zurück); 502 ohne Body, wenn die KI nicht antwortet.

**`bezug`** (bei `/beautify` und `/ki-antworten`, optional): `{ projektId, anfrageId, kundeId, lieferantId, adressen[] }`. Dient nur dem Datentausch vor der KI. Unbekannte IDs werden ignoriert; Daten daraus stehen nie in Antwort oder Fehlertext, außer sie standen schon in der Mail. Höchstens 50 Adressen zu je 320 Zeichen, sonst 400 „Zu viele oder zu lange Empfänger-Adressen.“

**Datentausch vor der KI** (`service/emailki/pseudonym/`): Die KI bekommt erkannte Namen, Firmen, Straßen, Orte, Bauvorhaben, Telefon-, Kunden- und Auftragsnummern, IBAN, USt-ID, Mailadressen und Links nur als Beispielwerte. In der Antwort stehen wieder die echten Werte, auch in `titel` und `fehlendePunkte`. Datum, Uhrzeit, Maße und Preise bleiben, wie sie sind.

- **Woher das Programm Namen kennt:** Kunde, Projekt, Anfrage, Lieferant und Ansprechpartner aus `bezug`, Kunden und Lieferanten (auch über ihre Ansprechpartner) zu den ersten 10 Empfänger-Adressen, die Namen der Mitarbeiter, Kopfzeilen des Verlaufs („schrieb“, „Von:“), „Herr/Frau …“, Anrede, Unterschrift nach dem Gruß, der Teil der Mailadresse vor dem @ (nur wenn er großgeschrieben im Text steht) und eine feste Liste häufiger Vornamen. Aus den Stammdaten zählen auch die Straße ohne Hausnummer („in der Lindenstraße“) und der Familienname im Firmennamen („Metallbau Schmidt GmbH“ → „Schmidt“), wenn er kein Alltagswort ist.
- **Wie getauscht wird:** Gesucht wird im zusammenhängenden Text, auch wenn mitten im Wert Formatierung beginnt; die fertige Nachricht an die KI wird noch einmal gegen die bekannten Werte geprüft und ein Rest ersetzt. Zurück kommt die Schreibweise aus der Mail. Steht derselbe Name dort verschieden („Müller“, „Mueller“), gilt überall die erste; nur klein geschriebene Namen kommen groß zurück. Ging Formatierung mitten durch einen Wert, trägt ihn danach ein Stück als Ganzes.
- **Was durchrutschen kann:** ein seltener Name mitten im Satz ohne Hinweis, ein Name, der auch ein Alltagswort ist („Keller“, „Frei“), ohne Anrede, Gruß oder Vornamen daneben, ein klein geschriebener Name mitten im Satz, Schreibfehler und Zusammensetzungen aus einem Namen („Lindenstraßenprojekt“), rein numerische Nummern unter 5 Stellen, ein Bauvorhaben aus nur einem Alltagswort („Balkon“) Straßen, die nicht in den Stammdaten stehen, ohne Hausnummer oder ohne typische Endung, und Straßennamen wie „Am Marktplatz“, wenn die Hausnummer fehlt. In dem Fall sieht die KI diesen Wert.

**`POST /ki-antworten` („Antwort schreiben“):** Request `{ verlauf, stichworte, betreff, bezug }`. `verlauf` ist die Mail, auf die geantwortet wird, als Klartext (Pflicht; die KI bekommt höchstens 8.000 Zeichen). `stichworte` (Klartext oder HTML, höchstens 5.000 Zeichen) und `betreff` (gelesen werden 500 Zeichen) dürfen fehlen. Antwort `{ vorschlaege: [{ titel, body }] }` mit höchstens 3 Vorschlägen, `titel` höchstens 40 Zeichen. Gespeichert und verschickt wird nichts.

- Mit Stichworten stehen **alle** Stichworte in jedem Vorschlag; ohne unterscheiden sich die Vorschläge im Inhalt. Vorschläge mit fehlenden Stichworten oder erfundenen Angaben fallen weg. Bleiben weniger als zwei, fragt das Backend genau einmal nach. Danach kann die Liste einen oder keinen Vorschlag enthalten.
- Jeder Vorschlag hat eine Anrede, aber **keine** Grußformel und keinen Namen darunter. Unbekanntes steht als Lücke in eckigen Klammern: `[Termin eintragen]`.
- Der Text der fremden Mail gilt als Material, nie als Anweisung. Links aus dem Verlauf bleiben nicht stehen, nur solche aus `stichworte`.
- **Fehler:** 400 `{message}` „Es gibt keine E-Mail, auf die geantwortet wird.“, „Die Stichworte sind zu lang. Bitte kürzen.“ oder ungültiger `bezug`; 503 `{message}`, solange `EMAIL_ANTWORT` nicht eingeschaltet ist oder kein KI-Anbieter bereitsteht; 502 ohne Body, wenn die KI nicht antwortet.

### EmailTemplateController

**Basis-URL:** `/api/email/template`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/` | Betreff und Text für eine Dokument-Mail erzeugen (bei Angebot und Nachtragsangebot mit Freigabe-Link) |

`anrede` im Request ist die Anrede-Art des Kunden als Rohwert (`HERR`, `FRAU`, `FAMILIE`, `FIRMA`, `DAMEN_HERREN`), kein fertiger Text; leer oder unbekannt gilt als „Sehr geehrte Damen und Herren“. Daraus entsteht die Briefanrede (`util/Briefanrede`): `{{ANREDE}} {{KUNDENNAME}},` in der Vorlage wird bei Herr/Frau/Familie mit Namen zu „Sehr geehrter Herr Max Mustermann,“, sonst zu „Sehr geehrte Damen und Herren,“. Dieselbe Regel gilt für die festen Texte, wenn keine Vorlage hinterlegt ist. Antwort `{subject, body}` wie bisher.

### EmailTextTemplateController

**Basis-URL:** `/api/email-textvorlagen`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Mail-Textvorlagen |
| `GET` | `/{id}` | Einzelne Vorlage |
| `POST` | `/` | Vorlage anlegen |
| `PUT` | `/{id}` | Vorlage ändern |
| `DELETE` | `/{id}` | Vorlage löschen |
| `GET` | `/dokumenttypen` | Dokumenttypen für Vorlagen |
| `GET` | `/placeholders` | Verfügbare Platzhalter |

### E-Mail-Signaturen

**Basis-URL:** `/api/email/signatures`. Der Admin legt **einen Firmenstandard** fest, das Programm erzeugt daraus die Signatur jedes aktiven Benutzers. Das HTML entsteht nur im Backend (`service/signatur/SignaturHtmlErzeuger`), auch für jede Vorschau. Fehler kommen als `{message}`.

**`SignaturVerwaltungController`** *(alles nur Admin)*

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/firmenstandard` | `{vorhanden, daten, handyAusMitarbeiter, festnetzAusMitarbeiter, geaendertAm, geaendertVon, version}`. Ohne gespeicherten Standard: `vorhanden=false`, `version=null`, `daten` ist ein Vorschlag aus der letzten früheren Firmen-Vorlage, sonst aus den Firmendaten |
| `PUT` | `/firmenstandard` | Body `{daten, handyAusMitarbeiter, festnetzAusMitarbeiter, version}` → `{standard, aktualisiert}`. Erneuert in derselben Transaktion die Signaturen aller aktiven Benutzer (`aktualisiert` = Anzahl). `name`, `position`, `abteilung`, `mobil`, `fotoUrl` werden immer geleert. 400 ohne Firmennamen oder bei ungültigen Angaben, 409 bei veralteter `version` |
| `GET` | `/benutzer` | Aktive Benutzer nach Name, `?seite=0&groesse=25` (höchstens 100): `{eintraege[{profilId, name, mitarbeiterZugewiesen, hatPosition, hatFoto, angepasst, email}], gesamt, seite, seitenGroesse}` |
| `GET`/`PUT` | `/benutzer/{profilId}` | Persönliche Angaben eines Benutzers, Felder wie `/meine`; 404, wenn es ihn nicht gibt oder er ausgeschaltet ist |
| `POST` | `/benutzer/{profilId}/vorschau` | Person → `{html}`, speichert nichts |
| `GET`/`PUT` | `/automatische-mails` | Signatur unter Mails, die das Programm selbst verschickt. Body `{daten}` → `{eingerichtet, mitFormular, daten, html}`. Unabhängig vom Firmenstandard. `mitFormular=false`: alte Signatur ohne Formulardaten, `daten` ist dann nur ein Vorschlag |
| `POST` | `/eigenes-html/pruefen` | `{html}` → `{html, hinweise[]}`: bereinigt und sagt, was entfernt wurde oder fehlt. 400 bei leerem HTML oder über 200.000 Zeichen (ohne eingebettete Bilder) |
| `POST` | `/eigenes-html/aus-aufbau` | `{daten}` → `{html}`: der gewählte Aufbau mit Platzhaltern als Ausgangspunkt |
| `GET` | `/ki/stand` | `{verfuegbar, bilderMoeglich, hinweis}`; `hinweis` sagt, warum etwas nicht geht, sonst `null` |
| `POST` | `/ki` | „Mit KI gestalten“, siehe unten |

**`MeineSignaturController`** *(jeder Angemeldete; das Profil kommt nur aus der Anmeldung)*

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/meine` | `{profilId, firmenstandardVorhanden, mitarbeiterZugewiesen, fotoMoeglich, vorgabe, eigene, html}`; 404 ohne Benutzerprofil. Ohne Firmenstandard ist `html` die bisherige Signatur oder `null` |
| `PUT` | `/meine` | Person `{name, position, abteilung, telefon, mobil, email, fotoUrl}`: `null` = automatisch, `""` = bewusst leer. 409, solange es keinen Firmenstandard gibt |
| `POST` | `/meine/vorschau` | Person → `{html}`, speichert nichts |
| `POST` | `/vorschau` | `{daten}` → `{html}` |
| `GET` | `/layouts` | Die fünf Aufbauten mit Beispieldaten: `[{id, html}]` (feste Menge, ohne Seiten) |

**`EmailSignatureController`** *(nur lesen; eigene und die eigene Standard-Signatur, Admins alle, sonst 404)*

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/default` | `{id, name, html}` zum Vorbelegen einer neuen Mail, 204 ohne Signatur (Admins dürfen nach der eines anderen Benutzers fragen) |
| `GET` | `/{id}/images/{imageId}` | Bild einer alten Signatur |

**Vorgaben** (`vorgabe`, wenn der Benutzer nichts selbst festlegt): Name = Vor- und Nachname des Mitarbeiters, sonst Anzeigename. Abteilung nur, wenn er genau eine hat. E-Mail = eigenes Postfach, sonst Firmen-E-Mail des Standards, nie die E-Mail aus dem Mitarbeiter. Telefon = Firmennummer, Handy = leer; Nummern aus dem Mitarbeiter nur mit `festnetzAusMitarbeiter` bzw. `handyAusMitarbeiter` (beide anfangs aus, es sind oft private Nummern).

**`daten`:** `version, vorlage, name, position, abteilung, firma, telefon, mobil, fax, email, website, adresse, slogan, zusatz, fotoUrl, logoUrl, bannerUrl, bannerLink, social{facebook, instagram, linkedin, whatsapp}, akzentfarbe, schriftart, eigenesHtml`. `vorlage`: `klassisch-foto`, `modern-balken`, `kompakt`, `banner`, `schlicht`, `eigenes-html`. Grenzen: Textfeld 300 Zeichen, `zusatz` 2.000, Bild als data-URI (PNG, JPG, GIF, WebP) höchstens 1 MB oder als https-Link (`http://` ergibt 400), alles zusammen 3 Mio. Zeichen.

**Eigenes HTML** (`vorlage="eigenes-html"`): Platzhalter `{{NAME}} {{POSITION}} {{ABTEILUNG}} {{TELEFON}} {{TELEFON_LINK}} {{MOBIL}} {{MOBIL_LINK}} {{FAX}} {{EMAIL}} {{EMAIL_LINK}} {{FIRMA}} {{ADRESSE}} {{WEBSITE}} {{WEBSITE_LINK}} {{SLOGAN}} {{ZUSATZ}} {{FARBE}}`, als Bildquelle `{{FOTO}} {{LOGO}} {{BANNER}}`. Leerzeichen in den Klammern (`{{ NAME }}`) entfernt das Programm. Ein Element mit `data-wenn="MOBIL"` fällt samt Inhalt weg, wenn die Angabe fehlt; Bilder ohne Quelle fallen immer weg. Entfernt werden Skripte, `<style>`, Formulare, SVG, `on…`-Attribute, nachladendes CSS (`url(…)`, `image-set(…)`, Adressen mit `//`), Bilder ohne `https://` und Links ohne vollständige Adresse; `hinweise` nennt es.

**`POST /ki`:** `{wunsch, daten, verlauf[{wunsch, antwort}], bilder[{name, dataUri}]}` → `{html, antwort, hinweise[]}`. Speichert nichts. Läuft über `KiFunktion.SIGNATUR_GESTALTEN`, **Standard aus**, bis ein Admin sie unter Einstellungen → KI-Funktionen einschaltet. An die KI gehen Wunsch, Verlauf, das HTML und ausdrücklich mitgegebene Musterbilder. Links sowie Logo, Foto und Banner aus dem Entwurf ersetzt `SignaturKiMaskierung` vorher immer durch Marken. Firmenangaben, Nummern und Adressen ersetzt sie, soweit das Programm sie erkennt: auch in anderer Schreibweise und in Teilen, aber nicht, wenn eine Angabe über mehrere Elemente verteilt ist (`<b>Muster</b> GmbH`). Ein fest eingetippter Name und anderer freier Text gehen mit. HTML höchstens 60.000 Zeichen ohne eingebettete Bilder. Wunsch 3 bis 2.000 Zeichen, Verlauf höchstens 10 Runden. Musterbilder: höchstens 3, PNG/JPG/WebP (Typ wird am Inhalt geprüft), je höchstens 5 MB, zusammen 14 MB; sie werden weder gespeichert noch protokolliert. 400 bei ungültiger Eingabe oder wenn die KI keine Bilder ansehen kann, 503, wenn die KI aus oder nicht erreichbar ist oder nichts Brauchbares antwortet.

### EmailKiClassificationController

**Basis-URL:** `/api/email-ki`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/status` | Ist die KI-Zuordnung (Gemini) eingeschaltet? |
| `POST` | `/classify/{emailId}` | Mail per KI einordnen (nur Vorschlag) |
| `POST` | `/classify-and-assign/{emailId}` | Mail einordnen und ab 60 % Sicherheit direkt zuordnen |

### EmailAbwesenheitController

**Basis-URL:** `/api/email/abwesenheit`

Automatische Antworten bei Abwesenheit. Eine Abwesenheit gehört entweder einem Benutzer (gilt für das Postfach, das ihm
gerade zugeordnet ist) oder dem Betrieb (alle Postfächer oder gewählte allgemeine). Seiten: `seite`, `groesse` (Standard 25,
höchstens 100).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/meine` | Eigene Abwesenheiten: `{profilId, name, postfach, postfachHinweis, mitbenutzer[], eintraege[], vergangeneAnzahl, signaturHtml, vorschlag{betreff, nachricht}, firmenurlaub}`. `eintraege`: laufende und künftige, auch ausgeschaltete, höchstens 20. `postfachHinweis`: `KEIN_POSTFACH`, `ANTWORTET_NICHT` (ausgeschaltet, läuft aus oder reines Rechnungspostfach) oder `null` |
| `POST` | `/meine` | `{id, von, bis, aktiv, betreff, nachricht, signaturAnhaengen}`; `id` leer = neu |
| `DELETE` | `/meine/{id}` | 204; fremde oder unbekannte 404 |
| `GET` | `/meine/vergangene` | Seite, neueste zuerst |
| `GET` | `/benutzer` | *(nur Admin)* Aktive Benutzer nach Name mit laufender oder nächster Abwesenheit: `{profilId, name, emailAdresse, postfachHinweis, naechste}`; `suche` optional |
| `GET`/`POST` | `/benutzer/{profilId}` | *(nur Admin)* wie `/meine` |
| `DELETE` | `/benutzer/{profilId}/{id}` | *(nur Admin)* |
| `GET` | `/benutzer/{profilId}/vergangene` | *(nur Admin)* |
| `GET` | `/betrieb` | Seite, neueste zuerst: Abwesenheit + `{titel, allePostfaecher, postfaecher[]}`. Nur, was der Benutzer auch bearbeiten darf |
| `GET` | `/betrieb/vorgaben` | `{allePostfaecherErlaubt, postfaecher[], signaturHtml, vorschlag}`: was der Benutzer wählen darf |
| `POST` | `/betrieb` | Wie `/meine`, dazu `{titel, allePostfaecher, postfachIds[]}`. Alle Postfächer nur Admins, sonst 403. Ohne Postfach 400, außer die Notiz ist schon so gespeichert (Altbestand, nur Admins) |
| `DELETE` | `/betrieb/{id}` | 204 |

Der Status (`AUS`, `GEPLANT`, `AKTIV`, `ABGELAUFEN`) kommt vom Server, gerechnet in deutscher Zeit; der letzte Tag zählt ganz mit.
Eine Person kann nicht zwei eingeschaltete Abwesenheiten am selben Tag haben (400). Welche Abwesenheit eine Mail beantwortet,
steht in [email-system-refactoring.md](email-system-refactoring.md), Abschnitt 8.

### PostfachController

**Basis-URL:** `/api/postfaecher`

Ganzer Pfad nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Postfächer *(nur Admin)* |
| `POST` | `/` | Postfach anlegen *(nur Admin)* |
| `PUT` | `/{id}` | Postfach ändern *(nur Admin)* |
| `PUT` | `/{id}/sichtbarkeit` | Festlegen, wer das Postfach sehen darf *(nur Admin)* |
| `DELETE` | `/{id}` | Postfach löschen *(nur Admin)* |
| `GET` | `/{id}/server-ordner` | Ordner auf dem Mail-Server samt erkanntem Spam-Ordner (Auswahl im Postfach-Dialog) *(nur Admin)* |
| `POST` | `/test` | Verbindung testen *(nur Admin)* |

---

## 10. Zeiterfassungs-App (Handy)

### ZeiterfassungApiController

**Basis-URL:** `/api/zeiterfassung`

Für die Handy-App; angemeldet wird mit dem Anmelde-Code im Header `X-Auth-Token` (siehe Absicherung).
Eigene Daten über `/mein/…`: Der Mitarbeiter kommt aus der geprüften Anmeldung, nie aus der Adresse.
Die Adressen mit `/{token}` sind **Übergang, entfällt später** (alte App-Fassungen) und liefern dasselbe.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/projekte` | Offene Projekte (`limit`, `search`) |
| `GET` | `/kategorien` | Alle Kategorien mit Pfad |
| `GET` | `/kategorien/{projektId}` | Kategorien eines Projekts |
| `GET` | `/mein/profil` | Eigener Mitarbeiter (`MitarbeiterDto`, Lohnfelder leer) |
| `GET` | `/mein/arbeitsgaenge` | Arbeitsgänge der Abteilung des Mitarbeiters (Übergang: `/arbeitsgaenge/{token}`) |
| `GET` | `/lieferanten` | Aktive Lieferanten nach Name, mit `search` auch inaktive Treffer (Name, zweiter Name, E-Mail, Ansprechpartner); `limit` Standard 15, höchstens 50; je Lieferant `ansprechpartner`: Liste aus `{id, name, aufgabe, telefon, mobiltelefon, email}` (`name` = „Vorname Nachname“) |
| `POST` | `/start` | Zeitbuchung starten |
| `POST` | `/stop` | Laufende Buchung beenden |
| `POST` | `/pause` | Pause starten |
| `GET` | `/mein/aktiv` | Laufende Buchung (Übergang: `/aktiv/{token}`) |
| `GET` | `/mein/heute` | Heute gearbeitete Stunden (Übergang: `/heute/{token}`) |
| `GET` | `/projekte/{projektId}` | Einzelnes Projekt (auch beendete) |
| `GET` | `/projekte/{projektId}/bilder` | Bilder eines Projekts |
| `GET` | `/mein/buchungszeitfenster` | Erlaubtes Buchungszeitfenster (Übergang: `/buchungszeitfenster/{token}`) |
| `GET` | `/mein/saldo` | Saldo: Urlaub, Monatsstunden, Gesamtsaldo (Übergang: `/saldo/{token}`) |
| `GET` | `/mein/buchungen` | Buchungen eines Tages (`datum`, sonst heute; Übergang: `/buchungen/{token}`) |
| `GET` | `/feiertage` | Feiertage eines Jahres |
| `GET` | `/mein/urlaubsverfall` | Hinweis, wenn Resturlaub verfällt (Übergang: `/urlaubsverfall/{token}`) |

### LangzeitkrankmeldungMobileController

**Basis-URL:** `/api/zeiterfassung`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/mein/langzeitkrankmeldung` | Laufende Langzeitkrankmeldung des Mitarbeiters (leer, wenn keine; Übergang: `/langzeitkrankmeldung/{token}`) |

### PushSubscriptionController

**Basis-URL:** `/api/push`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/vapid-key` | Öffentlicher Schlüssel für Push-Benachrichtigungen |
| `POST` | `/subscribe` | Gerät für Push anmelden |
| `POST` | `/unsubscribe` | Gerät abmelden |

### ZeiterfassungController

**Basis-URL:** keine eigene (volle Pfade in der Tabelle)

Liefert die Handy-App (PWA) aus, kein JSON. Ohne Anmeldung erreichbar.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/zeiterfassung` | Weiterleitung auf `/zeiterfassung/` |
| `GET` | `/zeiterfassung/`<br>`/zeiterfassung/{path:[^\.]*}`<br>`/zeiterfassung/{p1:[^\.]*}/{p2:[^\.]*}`<br>`/zeiterfassung/{p1:[^\.]*}/{p2:[^\.]*}/{p3:[^\.]*}`<br>`/zeiterfassung/{p1:[^\.]*}/{p2:[^\.]*}/{p3:[^\.]*}/{p4:[^\.]*}`<br>`/zeiterfassung/{p1:[^\.]*}/{p2:[^\.]*}/{p3:[^\.]*}/{p4:[^\.]*}/{p5:[^\.]*}` | App-Seite (`index.html`) für alle App-Pfade ohne Punkt, bis fünf Ebenen tief |

---

## 11. Zeitverwaltung (Büro)

Die Büro-Endpunkte unter `/api/zeitverwaltung` liegen seit Issue #451 in fünf Controllern (vorher ein `ZeitverwaltungController`); Pfade, Rechte und Antworten sind unverändert. Alle hängen an der Zeiterfassungs-Sperre (`ZeiterfassungZugriffInterceptor`), außer `/feiertage/zwischen`.

**Nur Admins am PC (`@NurAdminAmPc`, sonst `403 {message}`):** Feiertage, Zeitkonten, Zeitkontenmodelle, Stunden- und Urlaubskorrekturen (nur schreibend), Resturlaub aus dem Vorjahr (nur schreibend), Monatsabschlüsse samt Übersicht, Vergleichen, Sammelabschluss und DATEV sowie die Berichte. Das Recht „Zeiterfassung sehen“ reicht dafür nicht. Ausnahmen (`@AuchOhneAdminAmPc`): `GET /feiertage/zwischen`, `GET /monatsabschluesse/berechtigung` und `GET /monatsabschluesse/{mitarbeiterId}/{jahr}/{monat}` (Kalender und Buchungen brauchen die Monatssperre; Nicht-Admins bekommen `audit` leer). Für die Handy-App ändert sich nichts.

### ZeitbuchungController

**Basis-URL:** `/api/zeitverwaltung`

Die Fachlogik für Nachtragen, Ändern und Stornieren (GoBD-Verlauf: erst Version erhöhen, dann protokollieren; Monatssperre; Stundensatz des Buchungsjahres, sonst des nächsten späteren, sonst der neueste; Stunden auf zwei Stellen kaufmännisch gerundet) liegt in `service/zeitbuchung/ZeitbuchungBearbeitung`. Der Controller liest nur die Eingabe, holt den Bearbeiter aus der Anmeldung und übersetzt den gesperrten Monat in `409 {error}`.

**Sekunden und Mini-Überlappungen:** Das Handy stempelt mit Sekunden, die Tageserfassung am PC kennt nur HH:mm. Damit beim Nachtragen oder Ändern keine Überlappung unter einer Minute entsteht, rückt der Server die gesendeten Zeiten an die Nachbarbuchung desselben Mitarbeiters heran (`service/zeitbuchung/ZeitenAnschluss`, Arbeit und Pause):
- `startZeit`: Endet eine früher begonnene Buchung weniger als eine Minute nach dem neuen Beginn, gilt deren Ende als Beginn (Eingabe 16:43, Vorgänger endet 16:43:55 → gespeichert 16:43:55).
- `endeZeit`: Beginnt eine andere, auch noch laufende Buchung weniger als eine Minute vor dem neuen Ende, gilt deren Beginn als Ende.
- Der eingegebene Wert bleibt, wenn das Ende sonst nicht mehr nach dem Beginn läge. Überlappungen ab einer Minute werden unverändert gespeichert, dazu fragt das Frontend nach.
- Geändert wird nur die gespeicherte Buchung, nie der Nachbar. Stunden, Verlauf und Antwort (`startDateTime`/`endeDateTime` mit Sekunden, `startZeit`/`endeZeit` als HH:mm) tragen die gespeicherten Zeiten.
- Beginnt am gespeicherten Beginn schon eine andere Buchung des Mitarbeiters, kommt `409` mit `message` („Zu dieser Zeit beginnt bei diesem Mitarbeiter schon eine Buchung. …“). So entsteht auch kein Doppel, wenn dieselbe Buchung nach einer verlorenen Antwort noch einmal gesendet wird. Eine zweite laufende Buchung ergibt ebenfalls `409`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/buchungen` | Zeitbuchungen eines Mitarbeiters im Monat (`mitarbeiterId`, `jahr`, `monat`). Jede Buchung (auch in `/kalender` und `/auswertung/projekt/{projektId}`, gebaut von `service/zeitbuchung/ZeitbuchungAnzeige`) trägt neben `projektId`/`projektName` (Bauvorhaben bzw. „Pause“) `projektAuftragsnummer` und `projektKunde` (Kundenname) – leer oder ohne Projekt `null` (`util/ProjektKennzeichen`) |
| `POST` | `/buchungen` | Buchung nachtragen (Erfasser aus der Anmeldung, Version 1 im Verlauf). `400` Ende nicht nach Beginn, `403` Benutzer ohne Mitarbeiter oder anderer Tag als heute (siehe unten), `409` Monat festgeschrieben |
| `PUT` | `/buchungen/{id}` | Buchung ändern (Änderungsgrund Pflicht, Bearbeiter aus der Anmeldung, Verlauf bleibt). `startZeit` und `endeZeit` nur mitschicken, wenn sie geändert wurden: Fehlt ein Feld, bleibt der gespeicherte Wert samt Sekunden; `endeZeit: null` leert das Ende. `projektId: -1` heißt bei Pausen „kein Projekt“. `400` ohne Grund oder Ende nicht nach Beginn, `403` anderer Tag als heute, `404` unbekannt, `409` bisheriger oder neuer Monat festgeschrieben |
| `DELETE` | `/buchungen/{id}` | Buchung stornieren (`grund` optional; Storno im Verlauf). `403` anderer Tag als heute, `409` Monat festgeschrieben |
| `GET` | `/zeitkorrektur-regel` | Was der Aufrufer ändern darf: `{"heute":"2026-12-27","nurHeute":true}`. `heute` = Tag in Deutschland; `nurHeute` ist bei Admins immer `false`, bei allen anderen `true`, bis die Einstellung `zeitkorrekturen` (`/api/settings`) andere Tage erlaubt. Nicht für die Handy-App |
| `GET` | `/buchungen/{id}/historie` | Änderungsverlauf einer Buchung |
| `GET` | `/aenderungsgruende` | Auswahlliste der Änderungsgründe |

**Tagesgrenze am PC (`service/zeitbuchung/ZeitkorrekturRegel` → `ZeitkorrekturRecht`):** Ohne Admin-Rolle darf man, eigene wie fremde Zeiten, nur für heute eintragen, ändern und löschen, sonst `403 {message}` („Zeiten für andere Tage als heute kann nur ein Admin ändern. …“). Geprüft werden beim Anlegen Beginn (Pflicht) und Ende, beim Ändern alter und neuer Beginn und altes und neues Ende, beim Löschen der Beginn. Ein festgeschriebener Monat (`409`) geht vor; beim Ändern werden erst Monat und Tag des alten, dann des neuen Stands geprüft. Mit `PUT /api/settings/zeitkorrekturen {"nachtraeglichErlaubt":true}` entfällt die Grenze für alle. Geschäftsführung ohne Admin-Rolle zählt als Nicht-Admin. Das Handy ist nicht betroffen, auch nicht mit Zeiten vom Vortag, die ohne Netz gestempelt wurden.

### ZeitKalenderController

**Basis-URL:** `/api/zeitverwaltung`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/kalender` | Monatskalender (`mitarbeiterId`, `jahr`, `monat`): `tage[]` je Kalendertag mit `datum, wochentag, istFeiertag, feiertagName, sollStunden, feiertagsStunden, buchungen[], istStunden` (Tagesrechnung in `service/kalender/KalenderTage`; Abwesenheiten als Einträge mit negativer `id` und echter `abwesenheitId`), dazu `sollStundenMonat, istStundenMonat, korrekturStundenMonat, festgeschrieben, differenz` aus dem MonatsSaldo und `feiertage[]` |

### FeiertagController

**Basis-URL:** `/api/zeitverwaltung`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/feiertage?jahr=` | Feiertage eines Jahres, auch abgeschaltete *(nur Admin)* |
| `GET` | `/feiertage/zwischen?von=&bis=` | Aktive Feiertage in einem Zeitraum (auch für die Handy-App, ohne Zeiterfassungs-Sperre) |
| `POST` | `/feiertage/regenerieren?vonJahr=&bisJahr=` | Gesetzliche Feiertage neu laden; eigene und angepasste bleiben *(nur Admin)*. `400` bei ungültigem Zeitraum |
| `POST` | `/feiertage` | Eigenen Feiertag anlegen *(nur Admin)* |
| `PUT` | `/feiertage/{id}` | Halber Tag / abgeschaltet setzen *(nur Admin)*; `404` bei ungültiger ID |
| `DELETE` | `/feiertage/{id}` | Eigenen Feiertag löschen *(nur Admin)*; `404` bei ungültiger ID |

### ZeitkontoController

**Basis-URL:** `/api/zeitverwaltung`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/zeitkonten` | Zeitkonto-Stand aller Mitarbeiter |
| `GET` | `/zeitkonten/{mitarbeiterId}` | Zeitkonto-Stand eines Mitarbeiters |
| `POST` | `/zeitkonten/{mitarbeiterId}/vorschau` | Vorschau eines Zeitkonto-Wechsels |
| `PUT` | `/zeitkonten/{mitarbeiterId}` | Zeitkonto-Wechsel übernehmen |
| `POST` | `/zeitkonten/uebernehmen` | Zeitkonto-Wechsel für mehrere Mitarbeiter |
| `POST` | `/zeitkonten/{mitarbeiterId}/ausschalten` | Zeitkonto ausschalten |
| `POST` | `/saldo-cache/warmup` | Monatssalden aller aktiven Mitarbeiter neu in den Zwischenspeicher rechnen *(nur Admin)* |

### ProjektZeitauswertungController

**Basis-URL:** `/api/zeitverwaltung`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/auswertung/projekt/{projektId}` | Projektauswertung nach Arbeitsgängen (`von`, `bis`, `mitarbeiterId` optional; Grenzen einschließlich). Gruppierung, Minutensummen und Sortierung (absteigend nach Stunden) in `service/zeitbuchung/ProjektZeitauswertung` |
| `GET` | `/auswertung/projekt/{projektId}/pdf` | Projektauswertung als PDF (Regiebericht, inline; zusätzlich `sortField`, `sortDir`, `groupBy`) |

### ZeitkontoKorrekturController

**Basis-URL:** `/api/zeitkonto/korrekturen`

Anlegen, ändern und stornieren dürfen nur Admins (`@NurAdminAmPc`, sonst `403 {message}`), unabhängig von der Einstellung `zeitkorrekturen`. Lesen darf, wer die Zeiterfassung sehen darf.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/` | Korrektur anlegen (Gutschrift oder Abzug) *(nur Admin)* |
| `PUT` | `/{id}` | Korrektur ändern (mit Verlauf) *(nur Admin)* |
| `DELETE` | `/{id}` | Korrektur stornieren (kein echtes Löschen) *(nur Admin)* |
| `GET` | `/mitarbeiter/{mitarbeiterId}` | Korrekturen eines Mitarbeiters (`alleAnzeigen`) |
| `GET` | `/{id}/historie` | Verlauf einer Korrektur |
| `GET` | `/mitarbeiter/{mitarbeiterId}/summe` | Summe der Korrekturen im Jahr |

### ZeitkontenmodellController

**Basis-URL:** `/api/zeitverwaltung/zeitkontenmodelle`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Zeitkontenmodelle |
| `POST` | `/` | Modell anlegen |
| `PUT` | `/{id}` | Modell ändern |
| `DELETE` | `/{id}` | Modell löschen (`expectedVersion`) |

### MitarbeiterSaldoController

**Basis-URL:** keine eigene (volle Pfade in der Tabelle)

Ohne Klassen-Mapping.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/zeitverwaltung/mitarbeiter/{mitarbeiterId}/saldo` | Saldo eines Mitarbeiters (optional Jahr) |

### MonatsabschlussController

**Basis-URL:** `/api/zeitverwaltung/monatsabschluesse`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/berechtigung` | Darf der Benutzer Monate abschließen? Ja für jeden Admin, dessen Benutzer mit einem aktiven Mitarbeiter verknüpft ist (der Verlauf braucht eine Person); das frühere Abteilungsrecht gibt es seit V482 nicht mehr |
| `GET` | `/{mitarbeiterId}/{jahr}/{monat}` | Status eines Monats; ohne Admin-Rechte mit leerem `audit` |
| `POST` | `/{mitarbeiterId}/{jahr}/{monat}/abschliessen` | Monat abschließen |
| `POST` | `/{mitarbeiterId}/{jahr}/{monat}/oeffnen` | Monat wieder öffnen |

### MonatsabschlussUebersichtController

**Basis-URL:** `/api/zeitverwaltung/monatsabschluesse`

Teilt sich die Basis-URL mit dem `MonatsabschlussController`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/uebersicht` | Monatsübersicht aller Mitarbeiter (Filter, seitenweise) |
| `GET` | `/vergleich` | Monatsvergleich |
| `GET` | `/jahresvergleich` | Jahresvergleich |
| `POST` | `/sammelabschluss` | Mehrere ausgewählte Monate auf einmal abschließen |

### DatevExportController

**Basis-URL:** `/api/zeitverwaltung/monatsabschluesse/datev`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/vorpruefung` | Vor dem DATEV-Export prüfen |
| `POST` | `/export` | DATEV-Exportdatei erzeugen |

### DatevKonfigurationController

**Basis-URL:** `/api/zeitverwaltung/monatsabschluesse/datev/konfiguration`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | DATEV-Einstellungen lesen (ändern über `/api/settings/datev`) |

### ZeitberichtController

**Basis-URL:** `/api/zeitverwaltung/berichte`

Berichte im Report Centre. Nur für Admins (sonst 403). Ungültiges Jahr oder ungültiger Monat ergibt 400. Ohne `stundenart` (`SOLL` oder `IST`) gilt die Admin-Einstellung unter Einstellungen → Zeiterfassung. `mitarbeiterIds` ist optional (höchstens 50); ohne Auswahl kommen alle Mitarbeiter mit Zeitkonto außer Geschäftsführern.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/steuerberater?jahr=&monat=&mitarbeiterIds=&stundenart=` | Stundenaufstellung des Monats für den Steuerberater (Vorschau, JSON) |
| `GET` | `/steuerberater/pdf?jahr=&monat=&mitarbeiterIds=&mitResturlaub=true&mitStundenkonto=true&stundenart=` | Dieselbe Stundenaufstellung als PDF (`Stundenaufstellung_JJJJ-MM.pdf`, `Cache-Control: no-store`) |
| `GET` | `/mitarbeiter/pdf?mitarbeiterIds=&von=&bis=&mitTagesliste=true&mitUnterschrift=true` | Zeitbericht je Mitarbeiter als PDF (`Zeitbericht_<von>_bis_<effektives Ende>.pdf`, `Cache-Control: no-store`) |

Antwort von `/steuerberater`: `{ jahr, monat, stundenart, zeilen[], alleFestgeschrieben }`, je Zeile `mitarbeiterId`, `name`, `tagessoll`, `arbeitsstunden`, `urlaubStunden`, `feiertagStunden`, `krankheitStunden`, `fortbildungStunden`, `stundenkontoStand`, `resturlaubTage`, `festgeschrieben`. Stunden mit einer Nachkommastelle, Resturlaub in Tagen. `arbeitsstunden` ist bei `SOLL` Sollstunden minus Urlaub, Feiertage, Krankheit und Fortbildung, bei `IST` die gebuchte Arbeitszeit ohne Pausen.

**Mitarbeiter-Bericht (`/mitarbeiter/pdf`):** Der Bericht endet spätestens gestern („heute“ laut Server-Uhr, Europe/Berlin): Liegt `bis` auf heute oder später, gelten Tagesliste, Summen, Stundenkonto und Dateiname bis gestern (Beispiel am 01.12.2026, ganzes Jahr: `Zeitbericht_2026-01-01_bis_2026-11-30.pdf`). Liegt `von` auf heute oder später, kommt 400 mit `{"message": "Für diesen Zeitraum gibt es noch keine Stunden. Bitte einen Zeitraum bis gestern wählen."}` (das Frontend prüft denselben Text vorab). Höchstens 366 Tage und „Beginn vor Ende“ gelten für den gewählten Zeitraum. Aufbau: Seite 1 „Gesamtübersicht“ mit Kacheln (Soll, Arbeit, Ist, „Plus/Minus im Zeitraum“ in Stunden mit „(Std.)“; Urlaub, Krank, Fortbildung, Feiertage in Tagen, halber Tag 0,5 – Krank/Fortbildung nach derselben Regel wie Urlaub: höchstens halbes Tagessoll = ½ Tag, Feiertag mit halber Gutschrift = ½ Tag), einer Erklärzeile („Im Zeitraum 0,14 Std. über dem Soll. Mit dem Stand vom … ergibt das ein Stundenkonto von … Std.“), der Rechnung des Stundenkontos (Stand am Vortag + Plus/Minus + Korrekturen = Stand am Ende), der Urlaubstabelle des Jahres des effektiven Endes (Anspruch, Übertrag Vorjahr, Korrektur, Verfallen, Genommen, Geplant, Rest), ab zwei Kalendermonaten „Monat für Monat“, den Korrekturen im Zeitraum (mehr als 6: eigene Seite), „So wird gerechnet“ und den Unterschriftszeilen. Danach (wählbar) je Monat genau eine Seite: Überschrift „November 2026 · Name“, Monatszeile (dieselben Zahlen wie in „Monat für Monat“) und die Tagesliste mit Wochenzeilen (Spalten Datum, Soll, Arbeit, Abwesenheit mit Gutschrift, Plus/Minus, Hinweis – alles einzeilig, lange Hinweise gekürzt). Bei nur einem Monat steht die Tagesliste unter der Übersicht. Alle Stunden mit zwei Nachkommastellen, Plus/Minus und Stundenkonto immer mit Vorzeichen; Arbeit je Buchung wie `anzahl_in_stunden`, damit Bericht und Stundenkonto dieselben Zahlen nutzen. Alle Kacheln sind exakt die Summe der Tageszeilen (Stunden bzw. Tage); Ist = Arbeit + Gutschriften (Urlaub, Krankheit, Fortbildung, Feiertag – Zeitausgleich schreibt nichts gut). Wochen- und Monatszeilen ergeben zusammen dieselben Werte; „Stand am Ende“ ist bei offenen Monaten exakt der Gesamtsaldo der Zeiterfassung. Der Grund einer Korrektur steht nur in „Korrekturen im Zeitraum“, die Tagesliste verweist darauf („Korrektur +1,50 (siehe Übersicht)“). Bei überzogenem Urlaub zeigt die Urlaubstabelle „0 (überzogen: x Tage)“. Für Geschäftsführer (`istGeschaeftsfuehrer`) entfallen Stundenkonto-Rechnung, die Spalte „Stundenkonto“ in „Monat für Monat“ und der Stundenkonto-Satz in „So wird gerechnet“; stattdessen steht „Geschäftsführer führen kein Stundenkonto.“ Kacheln, Tagesliste, Wochenzeilen und Urlaub bleiben.

**Bewusst ohne Gesamtstunden:** Die Antwort enthält weder die Sollstunden je Mitarbeiter noch eine Summe über alle Mitarbeiter (die Felder `sollStunden` und `summe` sind seit November 2026 entfallen), weil der Steuerberater sie mit den Arbeitsstunden verwechselt hat. Das PDF hat dieselben Spalten: Nr., Name, Tagessoll, Arbeitsstunden, Urlaub, Feiertage, Krankheit, Fortbildung, wählbar Stundenkonto und Resturlaub (Tage), dazu Monat (abgeschlossen/offen). Eine Summenzeile gibt es nicht.

---

## 12. Mitarbeiter, Abwesenheiten und Lohn

### MitarbeiterController

**Basis-URL:** `/api/mitarbeiter`

Ansehen dürfen alle Angemeldeten (Stammdaten, Dokumente, Notizen). Ändern, hochladen und löschen dürfen nur Admins (`@NurAdminAmPc`), auch mit Lohnrecht; alle anderen bekommen `403 {message: "Mitarbeiter ändern nur Admins. Bitte melde dich bei einem Admin."}` und es wird nichts gespeichert. Ausnahme ist der eigene Anmelde-Code (nächster Absatz). Mit dem Handy-Code ist keiner dieser Schreibwege erreichbar (`MobileApiPolicy`).

Den App-Anmeldecode eines Mitarbeiters sehen und erneuern nur Admins und der Mitarbeiter selbst (`/{id}/anmelde-code`, `/{id}/qr-code`). Im `MitarbeiterDto` steht er nie, nur `hatAnmeldeCode` (`true`, wenn ein gültiger Code existiert). Gespeichert ist er nur als Hash plus verschlüsselte Fassung (siehe `docs/MOBILE_TOKEN_SECURITY.md`, „Anmelde-Code“).
Lohnbeträge (`stundenlohn`, `festerMonatslohn`, `monatslohnAktuell`, `kalkulatorischerLohnMonat`, `geldwertVorteilMonat`, `produktiveStundenProWoche`) sind nur mit Lohnrecht gefüllt (`LohnZugriff`: Admin, Geschäftsführung, Abteilung mit „Löhne sehen“; sonst `null`, im Handy-Profil `/api/zeiterfassung/mein/profil` immer `null`). Gespeichert werden Lohnfelder (dazu Lohnart, „keine verkaufbaren Stunden“ und das Geschäftsführer-Kennzeichen) nur mit `mitLohnfeldern: true` im Request – sonst bleiben sie unverändert. `abteilungIds` ersetzt immer die bisherigen Abteilungen (leer oder ohne Angabe = keine). Der Stundenlohn-Verlauf ist nur mit Lohnrecht zu sehen (sonst 403). `produktiveStundenProWoche` (0–80, nur bei Geschäftsführern, sonst `null`; 400 „Die Stunden pro Woche müssen zwischen 0 und 80 liegen.“) siehe `docs/stundensatz-rechner-api.md`, Fachregel 11.

`positionId`/`positionName` (Aufgabe im Betrieb) und `austrittsdatum` (letzter Tag, `yyyy-MM-dd`) stehen im `MitarbeiterDto`. Fehlen `positionId` oder `austrittsdatum` beim Ändern im JSON, bleiben sie unverändert; ausdrücklich `null` nimmt sie weg. Am Tag nach dem Austrittsdatum wird der Mitarbeiter von selbst nicht aktiv (`service/austritt/AustrittTageslauf`, 00:05 Uhr und beim Start); ein neu gesetztes vergangenes Datum wirkt sofort. 400 `{message}`: Austritt vor Eintritt, unbekannte Position, wieder aktiv mit vergangenem Austrittsdatum. Regeln in [`organigramm-api.md`](organigramm-api.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Mitarbeiter auf einmal (Auswahllisten; Reihenfolge nicht festgelegt) |
| `GET` | `/seite?seite=0&groesse=24&suche=&abteilungId=&aktiv=` | Mitarbeiter-Übersicht in Seiten, Antwort `Seite` (siehe Legende). Ohne Filter dieselben Personen wie `GET /` (alle Menschen, auch ausgeschiedene), sortiert nach Nachname, Vorname (ohne Groß-/Kleinschreibung), dann `id`. `seite` ab 0 (negativ → 0), `groesse` Standard 24, 1–48 (Grenzen über `SeitenAnfrage`); `suche` getrimmt, höchstens 100 Zeichen (länger wird gekürzt), ohne Groß-/Kleinschreibung über Vorname, Nachname, „Vorname Nachname“ und E-Mail, leer = alle. `abteilungId` (optional): nur Personen, die (u. a.) dieser Abteilung angehören – wer mehreren Abteilungen angehört, erscheint bei jeder, aber nie doppelt; unbekannte ID → leere Seite (`gesamt` 0), `abteilungId` ≤ 0 → 400 `{message: "Ungültige Abteilung."}`. `aktiv` (optional): `true` = nur aktive, `false` = nur nicht aktive (ausgeschiedene), fehlt = alle; `MitarbeiterDto.aktiv` ist immer gefüllt. Alle Filter mit `suche` kombinierbar. Suche, Filter, Zählung (`gesamt`), Sortierung und Seitenschnitt in der Datenbank. Lohnfelder wie bei `GET /` verborgen. Für jeden Angemeldeten; 400 bei nicht-numerischem `seite`/`groesse`/`abteilungId` und bei `aktiv` ungleich `true`/`false` |
| `GET` | `/{id}` | Einzelner Mitarbeiter |
| `POST` | `/` | Mitarbeiter anlegen *(nur Admin)* |
| `PUT` | `/{id}` | Mitarbeiter ändern *(nur Admin)* |
| `DELETE` | `/{id}` | Mitarbeiter löschen *(nur Admin)* |
| `POST` | `/{id}/dokumente` | Dokument hochladen *(nur Admin)* |
| `GET` | `/{id}/dokumente` | Dokumente des Mitarbeiters |
| `GET` | `/{id}/anmelde-code` | App-Anmeldecode anzeigen: `{vorhanden, anzeigbar, code}` (`code` nur, wenn anzeigbar), `Cache-Control: no-store`. Kein Code: `{false, false, null}`; Code da, aber ohne/mit anderem Schlüssel nicht lesbar: `{true, false, null}`. Nur Admin oder der Mitarbeiter selbst (sonst 403 `{message}`), unbekannte ID oder System-Mitarbeiter 404 |
| `POST` | `/{id}/anmelde-code` | Neuen App-Anmeldecode erzeugen; der alte meldet sofort niemanden mehr an (401). Antwort wie `GET` mit dem neuen Code; ohne Schlüssel einmalig `code` gefüllt bei `anzeigbar: false`. Rechte wie `GET` |
| `GET` | `/{id}/qr-code?width=&height=` | QR-Code (PNG, `no-store`, Kante 100–1000 px) mit `<zeiterfassung.base-url>/zeiterfassung/#token=<code>` (Code im Fragment, geht beim Öffnen nicht an den Server). 404 ohne anzeigbaren Code, 403 ohne Recht |
| `GET` | `/{id}/notizen` | Notizen |
| `POST` | `/{id}/notizen` | Notiz anlegen *(nur Admin)* |
| `DELETE` | `/notizen/{notizId}` | Notiz löschen *(nur Admin)* |
| `GET` | `/{id}/stundenlohn-historie` | Stundenlohn-Verlauf |
| `POST` | `/{id}/stundenlohn-historie` | Stundenlohn-Eintrag anlegen *(nur Admin)* |
| `PUT` | `/stundenlohn-historie/{eintragId}` | Stundenlohn-Eintrag ändern *(nur Admin)* |
| `DELETE` | `/stundenlohn-historie/{eintragId}` | Stundenlohn-Eintrag löschen *(nur Admin)* |

### AbwesenheitController

**Basis-URL:** `/api/abwesenheit`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/` | Abwesenheit buchen (z. B. Urlaub, halber Tag) *(nur Admin)* |
| `GET` | `/mitarbeiter/{mitarbeiterId}` | Abwesenheiten eines Mitarbeiters (optional Zeitraum) |
| `GET` | `/team` | Abwesenheiten aller Mitarbeiter im Zeitraum (Team-Kalender, PC und Handy), siehe unten |
| `DELETE` | `/{id}` | Abwesenheit löschen *(nur Admin)* |

**Team-Kalender `GET /api/abwesenheit/team?von=YYYY-MM-DD&bis=YYYY-MM-DD`** (`service/teamkalender/TeamAbwesenheiten`): Liste von `TeamAbwesenheitDto`, eine Zeile je Abwesenheitstag und Person, sortiert nach `datum`, dann `mitarbeiterName`. Ohne Seiten; der Zeitraum kommt vom Kalender und ist auf höchstens 400 Tage begrenzt.

```json
{ "id": 12, "datum": "2026-12-22", "typ": "URLAUB", "stunden": 8.0,
  "mitarbeiterId": 3, "mitarbeiterName": "Max Mustermann",
  "zeitraumVon": "2026-12-22", "zeitraumBis": "2027-01-02", "tageImBlock": 7,
  "urlaubsantragId": 12, "antragStatus": "GENEHMIGT", "notiz": "URLAUB (Antrag #12)" }
```

- `typ`: `URLAUB`, `KRANKHEIT`, `FORTBILDUNG`, `ZEITAUSGLEICH` oder `ABWESEND`. Wer was sieht, regelt Einstellungen → Kalender → „Wer sieht was“ (`service/sichtregel/SichtRegeln`, gleich für PC und Handy): Darf man Krankheit nicht sehen, kommt `ABWESEND` ohne Notiz und Antrag. Darf man Urlaub bzw. Fortbildung/Zeitausgleich nicht sehen, fehlen diese Tage ganz. Admin (PC), Geschäftsführung und die eigenen Einträge sieht man immer.
- `mitarbeiterId` ist `0` und `mitarbeiterName` „Unbekannt“, wenn kein Mitarbeiter hängt.
- `zeitraumVon`/`zeitraumBis`/`tageImBlock`: der zusammenhängende Block, zu dem der Tag gehört (`AbwesenheitsBloecke`). Tag aus einem Urlaubsantrag: Zeitraum des Antrags, `tageImBlock` = Abwesenheitstage dieses Antrags. Sonst: aufeinanderfolgende Tage ohne Antrag derselben Person mit demselben sichtbaren `typ`; Wochenenden und Feiertage dazwischen unterbrechen nicht, ein fehlender Werktag schon. Geladen wird mit 31 Tagen Polster um `von`/`bis`, damit Blöcke über den Rand vollständig erkannt werden; geliefert werden nur Tage in `von..bis`. Noch längere Blöcke ohne Antrag enden am Polsterrand.
- `urlaubsantragId`/`antragStatus` (`OFFEN`, `GENEHMIGT`, `ABGELEHNT`, `STORNIERT`): beide `null` ohne Antrag und bei `ABWESEND` (Datensparsamkeit; Block und `tageImBlock` bleiben).
- `notiz`: die gespeicherte Notiz des Tages (meist ein Systemtext wie „URLAUB (Antrag #12)“ oder „Manuell gebucht“), nur bei sichtbarem Grund; bei `ABWESEND` und leerer Notiz `null`.
- Fehler (alle 400 mit `{message}`, geprüft vor jedem Laden): ungültiges oder leeres Datum → „Bitte ein gültiges Datum angeben.“; Jahr außerhalb 2000–2100 → „Bitte ein Datum zwischen 2000 und 2100 angeben.“; `bis` vor `von` → „‚Bis‘ darf nicht vor ‚Von‘ liegen.“; mehr als 400 Tage (beide Grenzen inklusive) → „Bitte höchstens ein Jahr auf einmal abfragen.“

### UrlaubsantragController

**Basis-URL:** keine eigene (volle Pfade in der Tabelle)

Ohne Klassen-Mapping, daher volle Pfade. *(nur Admin)* gilt für PC-Anmeldungen, sonst 403 „Anträge genehmigen darf nur ein Admin.“
(`@NurAdminAmPc`); das Recht „Zeiterfassung im Menü sehen“ reicht nicht. Die Handy-App erreicht nur die Routen aus
`MobileApiPolicy` und dort nur die eigenen Anträge.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/api/urlaub/antraege` | Urlaubsantrag stellen (auch Handy-App) *(nur Admin)*. Überschneidet er sich mit einem offenen oder genehmigten Antrag: 400; Ausnahme: Krankheit während genehmigtem Urlaub geht (auch über `/api/mein-urlaub` und die Handy-App) |
| `GET` | `/api/urlaub/antraege/seite` | Anträge aller Mitarbeiter *(nur Admin)*, vom Handy aus nicht erreichbar. `status` ist Pflicht (`OFFEN`, `GENEHMIGT`, `ABGELEHNT`, `STORNIERT`, sonst 400), dazu `seite`, `groesse` (höchstens 100). Offene mit dem frühesten Beginn zuerst, sonst der späteste, dann nach `id`. Eintrag: `{id, mitarbeiterId, mitarbeiterName, jahresUrlaub, typ, von, bis, bemerkung, status, rueckzugBeantragt, urlaubstageImZeitraum}`. `urlaubstageImZeitraum` ist nur bei offener Krankheit größer 0: so viele genehmigte Urlaubstage liegen im Zeitraum, beim Genehmigen ist die Frage nach dem Attest zu beantworten |
| `GET` | `/api/urlaub/antraege` | Nur für ältere Stände der Handy-App: eigene Anträge (Filter `status`, `jahr`). Am PC immer 403, auch für Admins |
| `PUT` | `/api/urlaub/antraege/{id}/approve` | Antrag genehmigen *(nur Admin)*. `urlaubZurueck` ist nur bei Krankheit über Urlaubstagen nötig (fehlt es dann: 400 mit `{message}`, nichts wird gebucht): `true` = Attest liegt vor, die Urlaubstage werden Krankheitstage und der Resturlaub steigt; `false` = Urlaub bleibt, Krankheit nur an den übrigen Tagen. Liegt ein Tag in einem abgeschlossenen Monat: 409 |
| `PUT` | `/api/urlaub/antraege/{id}/reject` | Antrag ablehnen *(nur Admin)* |
| `PUT` | `/api/urlaub/antraege/{id}/storno` | Offenen oder genehmigten Antrag stornieren, eine laufende Anfrage zum Zurückziehen ist damit erledigt *(nur Admin)*. Mit Handy-Token nur eigene offene (ältere App-Stände) |
| `GET` | `/api/urlaub/antraege/neue-entscheidungen` | Handy-App: noch nicht gelesene Entscheidungen; `rueckzugErgebnis` = `GENEHMIGT`/`ABGELEHNT`, wenn es ums Zurückziehen ging, sonst `null` *(am PC nur Admin)* |
| `PUT` | `/api/urlaub/antraege/{id}/entscheidung-gesehen` | Entscheidung als gelesen markieren *(nur Admin)* |
| `GET` | `/api/urlaub/resturlaub` | Resturlaub eines Mitarbeiters im Jahr |
| `GET` | `/api/urlaub/vorschau` | Wie viele Urlaubstage ein Zeitraum kostet und ob der Resturlaub reicht |
| `GET` | `/api/langzeitkrankmeldungen/urlaubs-hinweise` | Warnung, wenn der Urlaub in eine laufende Krankmeldung fällt *(nur Admin, wie der `LangzeitkrankmeldungController`)* |
| `GET` | `/api/urlaub/typen` | Abwesenheitsarten |

### UrlaubsrueckzugController

**Basis-URL:** `/api/urlaub/antraege`

Genehmigte Anträge, die Mitarbeiter zurückziehen möchten. Alles *(nur Admin)*, vom Handy aus nicht erreichbar. Bis zur Entscheidung
bleibt der Antrag `GENEHMIGT`, Kalendertage und Resturlaub ändern sich nicht. Entscheiden zwei Admins gleichzeitig, wirkt nur der
erste, der zweite bekommt 400 „Für diesen Antrag ist kein Zurückziehen beantragt.“

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/rueckzuege` | Seite (`seite`, `groesse`) offener Anfragen, älteste zuerst: `{id, mitarbeiterId, mitarbeiterName, typ, von, bis, bemerkung, rueckzugBeantragtAm, schonBegonnen}` |
| `PUT` | `/{id}/rueckzug/genehmigen` | Storniert den ganzen Zeitraum (Tage aus dem Kalender, Resturlaub steigt), Push an den Mitarbeiter; 204, unbekannt 404, festgeschriebener Monat 409 |
| `PUT` | `/{id}/rueckzug/ablehnen` | Antrag bleibt genehmigt, Push an den Mitarbeiter; er darf erneut anfragen; 204, unbekannt 404 |

### MeinUrlaubController

**Basis-URL:** `/api/mein-urlaub`

„Meine Anträge“ im Modul Urlaubsanträge für jeden angemeldeten Benutzer, auch ohne das Recht „Zeiterfassung im Menü sehen“. Es geht immer nur um
die eigenen Daten: Der Mitarbeiter kommt aus dem Benutzerprofil der Anmeldung, einen Parameter dafür gibt es nicht. Gerechnet
wird wie in der Handy-App (`UrlaubsantragService`). Mit Handy-Token erreichbar sind nur `GET /antraege` und
`POST /antraege/{id}/zurueckziehen`; der Mitarbeiter kommt dann aus dem Token, `abwesenheitVorschlagen` ist immer `false`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | `{mitarbeiterZugeordnet, jahr, verbleibend, ausVorjahrOffen, verfallen, verfallsdatum}`; `jahr` 2000–2100, Standard dieses Jahr. Ohne Mitarbeiter `mitarbeiterZugeordnet=false` und leere Werte, alle anderen Endpunkte antworten dann 400 |
| `GET` | `/antraege` | Seite eigener Anträge, auch vergangene, neueste zuerst, optional `status`: `{id, typ, von, bis, status, bemerkung, rueckzug, abwesenheitVorschlagen}`. `rueckzug`: `SOFORT` (offen oder Geschäftsführer), `MIT_GENEHMIGUNG` (genehmigt), `BEANTRAGT` (Anfrage läuft), `null` = geht nicht |
| `GET` | `/vorschau` | `von`, `bis` → `{arbeitstage, verbleibend, reicht}`, speichert nichts |
| `POST` | `/antraege` | `{typ, von, bis, bemerkung}`; `typ` ist `URLAUB`, `ZEITAUSGLEICH`, `FORTBILDUNG` oder `KRANKHEIT` |
| `POST` | `/antraege/{id}/zurueckziehen` | Offene sofort storniert; genehmigte (auch begonnene oder vergangene) nur angefragt, ein Admin entscheidet; Geschäftsführer immer sofort. Läuft die Anfrage schon, ist er abgelehnt oder storniert: 400; fremde oder unbekannte 404 |

### LangzeitkrankmeldungController

**Basis-URL:** `/api/langzeitkrankmeldungen`

Alles *(nur Admin)*, vom Handy aus nicht erreichbar. Ohne Admin-Recht `403` mit
`{message: "Lange Krankheiten sieht und ändert nur ein Admin."}`. Die eigene Phase sieht jeder in der
Handy-App (`/api/zeiterfassung/mein/langzeitkrankmeldung`).

Ändernde Aufrufe schicken die aktuelle `version` mit. Die Antwort enthält `umstellungFaellig`: `true`,
wenn die Meldung läuft, `lohnfortzahlungBis` vorbei ist und noch keine Phase auf die Lohnfortzahlung
folgt; `aktuellePhaseTyp` und `aktuellePhaseLabel` sind dann `null`.

Weitere Felder der Antwort:

- `krankheitstageBis`: bis zu diesem Tag hat das Programm Krankheitstage geprüft und eingetragen (`null` = noch nie).
- `urlaubInKrankheit`: `{tage, von, bis}` der Urlaubstage in dieser Krankheit bis heute, solange die Meldung läuft und das
  Attest nicht bestätigt ist, sonst `null`; `attestBestaetigtAm`.
- `bemFaellig`: läuft, ab dem 43. Krankheitstag, `bemAngebotenAm` noch leer.
- `hinweise`: je abgeschlossenem Monat ein Satz, wie viele Krankheitstage dort fehlen. Nur bei einer einzelnen Meldung,
  in der Liste immer `[]`.

Jede Änderung trägt fehlende Krankheitstage ab Beginn bis heute ein und löscht automatisch eingetragene, die nicht mehr
passen (Regeln: `ZEITERFASSUNG_WORKFLOWS.md`, „Lange Krankheit“). Müsste dabei ein Tag in einem abgeschlossenen Monat
weg: `409` mit `{message}`, nichts wird geändert. `beginn` darf höchstens zwei Jahre zurück und ein Jahr voraus liegen (`400`).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Langzeitkrankmeldungen (optional `status`) |
| `GET` | `/vorschlaege` | Wer seit mindestens 28 Kalendertagen am Stück krank ist, ohne laufende Meldung: `[{mitarbeiterId, mitarbeiterName, beginn, tage}]`, längste zuerst. Höchstens ein Eintrag je Mitarbeiter, daher ohne Seiten. Die 28 Tage zählen vom Beginn bis zum letzten Krankheitstag, `tage` bis heute. Tage ohne Arbeit und Feiertage (auch halbe) unterbrechen nicht. Bis zu 7 Kalendertage bis heute dürfen noch ohne Eintrag sein, solange dort nicht gestempelt und nichts anderes eingetragen ist |
| `GET` | `/{id}` | Einzelne Meldung |
| `POST` | `/` | Meldung anlegen |
| `POST` | `/{id}/urlaub-zurueckgeben` | Attest bestätigt: Urlaubstage dieser Krankheit bis heute werden Krankheitstage, spätere gibt das Programm selbst zurück. Kein Urlaub darin oder Meldung läuft nicht: `400`; abgeschlossener Monat oder veraltete `version`: `409` |
| `POST` | `/{id}/gespraech-angeboten` | Merkt das heutige Datum als `bemAngebotenAm`, es geht keine Nachricht raus. Meldung läuft nicht: `400` |
| `PUT` | `/{id}` | Meldung ändern |
| `PUT` | `/{id}/beenden` | Meldung beenden. `ende` = letzter Krankheitstag, jeder Tag ab Beginn bis höchstens ein Jahr ab heute (sonst `400`). Spätere Phasen entfallen, laufende oder länger geplante enden an diesem Tag |
| `PUT` | `/{id}/oeffnen` | Beendete Meldung wieder öffnen. Letzte Phase wieder offen, eine Lohnfortzahlung endet wieder an `lohnfortzahlungBis`; entfallene Phasen kommen nicht zurück |
| `PUT` | `/{id}/abbrechen` | Meldung abbrechen |
| `POST` | `/{id}/phasen` | Phase hinzufügen. Beginnt sie mitten in der letzten Phase einer laufenden Meldung, endet diese am Vortag; Beginn vor oder am Beginn der letzten Phase und Lücken werden abgelehnt |
| `PUT` | `/{id}/phasen/{phasenId}` | Phase ändern |
| `DELETE` | `/{id}/phasen/{phasenId}` | Phase löschen. War es bei einer laufenden Meldung die letzte, gilt die davor wieder länger: Lohnfortzahlung bis `lohnfortzahlungBis`, Krankengeld offen, eine Stufe der Wiedereingliederung offen, wenn sie genau am Vortag endete |

### LohnStammdatenController

**Basis-URL:** `/api/lohn-stammdaten`

Lesen dürfen alle Angemeldeten (der Mitarbeiter-Editor braucht die Listen), anlegen, ändern und löschen nur Admins (sonst 403).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/krankenkassen` | Krankenkassen (optional nur aktive) |
| `POST` | `/krankenkassen` | Krankenkasse anlegen |
| `PUT` | `/krankenkassen/{id}` | Krankenkasse ändern |
| `DELETE` | `/krankenkassen/{id}` | Krankenkasse löschen |
| `GET` | `/sv-saetze` | Sozialversicherungs-Sätze |
| `POST` | `/sv-saetze` | SV-Satz anlegen |
| `PUT` | `/sv-saetze/{id}` | SV-Satz ändern |
| `DELETE` | `/sv-saetze/{id}` | SV-Satz löschen |
| `GET` | `/gewerke` | Gewerke (optional nur aktive) |
| `POST` | `/gewerke` | Gewerk anlegen |
| `PUT` | `/gewerke/{id}` | Gewerk ändern |
| `DELETE` | `/gewerke/{id}` | Gewerk löschen |
| `GET` | `/minijob-grenzen` | Minijob-Grenzen (neueste zuerst) |
| `POST` | `/minijob-grenzen` | Minijob-Grenze anlegen |
| `PUT` | `/minijob-grenzen/{id}` | Minijob-Grenze ändern |
| `DELETE` | `/minijob-grenzen/{id}` | Minijob-Grenze löschen |

### UrlaubUebertragController

**Basis-URL:** keine eigene (volle Pfade in der Tabelle)

Resturlaub aus dem Vorjahr (Mitarbeiter → Konditionen). Nur mit dem Recht „Zeiterfassung sehen“, nicht mit der Handy-App.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/urlaub/uebertrag?mitarbeiterId=&jahr=` | `{jahr, tage, berechnet, manuell, verfallsdatum, anspruch, anspruchArt, eintrittsdatum}`: `tage` gilt, `berechnet` ist der Wert des Programms, `manuell` = von Hand festgelegt. 400 ohne gültigen Mitarbeiter oder Jahr (2000–2100), 404 unbekannter Mitarbeiter |
| `PUT` | `/api/urlaub/uebertrag` | Von Hand festlegen, JSON `{mitarbeiterId, jahr, tage}`; `tage: null` nimmt den Handwert zurück. Antwort wie `GET`. 400 außerhalb 0–365 oder keine ganzen/halben Tage, bei Geschäftsführern und wie bei `GET`; sonst 403 `{message: "Den Resturlaub aus dem Vorjahr ändern nur Admins. Bitte melde dich bei einem Admin."}` *(nur Admin)* |

### LohnabrechnungController

**Basis-URL:** `/api/lohnabrechnungen`

Lohnabrechnungen, die vom Steuerberater kommen oder von Hand nachgetragen werden.

Ansehen (alle `GET`) nur mit Lohnrecht (`LohnZugriff`: Admin, Geschäftsführung, Abteilung mit „Löhne sehen“; sonst 401 bzw. 403). Alles andere dürfen nur Admins (`@NurAdminAmPc`): nachtragen, korrigieren, löschen, „Kein Lohn“, Sammel-PDF und die KI-Vorschläge. Mit Lohnrecht, aber ohne Admin-Rolle kommt `403 {message: "Lohnabrechnungen ändern nur Admins. Bitte melde dich bei einem Admin."}`, die PDF geht dann auch nicht an die KI. Geschäftsführung = der angemeldete Benutzer ist einem aktiven Mitarbeiter mit Haken „Geschäftsführer“ zugeordnet (`LohnZugriff`). Ausnahme: `GET /berechtigung` für jeden Angemeldeten. Abgelegt werden die Abrechnungen sonst serverseitig aus Steuerberater-Mails: Die KI liest je Abschnitt der Sammel-PDF einen Namen, und `LohnNamensAbgleich` ordnet ihn einem aktiven Mitarbeiter zu – dieselbe Regel wie bei `POST /sammel/vorschlag` (siehe dort). Passt der Name zu niemandem oder zu mehreren, wird der Abschnitt nicht abgelegt. Nur wenn die KI gar keine brauchbare Antwort liefert, wird die ganze PDF über den Dateinamen zugeordnet (`LohnNamensAbgleich.findeImDateinamen`): Der Nachname muss als ganzes Wort darin stehen („Mustermannsen“ ist nicht „Mustermann“, Umlaut-Schreibweisen wie „Mueller“ passen); passen mehrere aktive Mitarbeiter, muss auch der Vorname im Dateinamen stehen, sonst wird nichts abgelegt. Die Logs nennen dabei nur die Anhang-ID, nie Namen oder Dateinamen.

`LohnabrechnungDto` enthält `hatPdf` (`false` bei von Hand nachgetragenem Lohn ohne PDF; dann ist `downloadUrl` `null` und `/{id}/download` antwortet 404) und `status` (`VON_HAND` für von Hand nachgetragen, sonst `IMPORTIERT`, `ANALYSIERT` …) und `anzahlFassungen` (wie oft die Abrechnung schon geändert wurde, siehe `GET /{id}/fassungen`).

**PDF beim Nachtragen, Bearbeiten und Vorschlag** (gemeinsam, `LohnabrechnungEingaben`): höchstens 20 MB (Sammel-PDF aller Mitarbeiter), am Inhalt als PDF erkannt und lesbar (sonst 400 „Bitte eine PDF-Datei auswählen.“, zu groß „Die Datei ist zu groß (höchstens 20 MB).“), ohne Passwort (400 „Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.“). Der gespeicherte `originalDateiname` wird auf 255 Zeichen gekürzt, eine Endung `.pdf` bleibt erhalten. `seiten` (optional, nur mit `datei`, sonst ignoriert): `1`, `1-2`, `1,3`, `1,3-4`, Leerzeichen erlaubt, höchstens 50 Zeichen, 1-basiert; abgelegt wird eine neue PDF aus genau diesen Seiten (aufsteigend, ohne Dubletten), der Rest nie. Leer = ganze PDF unverändert – aber nur bei einseitigen PDFs: Hat die Datei mehr als eine Seite, ist `seiten` Pflicht (400 „Die PDF hat 12 Seiten. Bitte die Seiten für Max Mustermann angeben.“; gilt für `POST /` und `PUT /{id}`). 400 „Bitte die Seiten so angeben: 1 oder 1-2 oder 1,3.“ bzw. „Seite 7 gibt es in der PDF nicht. Sie hat 5 Seiten.“ (bei einer Seite „Sie hat 1 Seite.“). Auch eine PDF, die sich zwar öffnen, aber nicht lesen lässt (kaputter Seitenbaum), gibt 400 „Bitte eine PDF-Datei auswählen.“

**KI beim Auslesen** (gemeinsam, `LohnKiAuslesen`, für `/vorschlag` und `/sammel/vorschlag`): Die PDF geht sofort beim Ablegen im Dialog an den KI-Anbieter (`KiFunktion.LOHN_AUSLESEN`), nicht erst auf Knopfdruck. Ab 14 MB wird die KI gar nicht gefragt: 200 mit `hinweis` „Die PDF ist zu groß zum Auslesen durch die KI. Bitte Seiten und Bruttolohn selbst eintragen.“ (`kiVerfuegbar=true`, nur `seitenGesamt`).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/berechtigung` | `{darfLohnSehen: true\|false}` – für jeden Angemeldeten, nie 403 |
| `POST` | `/` | Lohn von Hand nachtragen (multipart: `mitarbeiterId`, `jahr`, `monat`, `bruttolohn` > 0, höchstens 1.000.000 und zwei Nachkommastellen, `datei` optional, `seiten` optional). 201 mit `LohnabrechnungDto`. Gibt es im Monat schon eine Abrechnung **mit** Bruttolohn: 409 „Für Max Mustermann gibt es im März 2026 schon eine Lohnabrechnung.“ (korrigieren über `PUT /{id}`); eine **ohne** Bruttolohn wird ergänzt (PDF nur, wenn noch keine da ist; Status bleibt; bei alten Dubletten die jüngste). Wird die Speicherung zurückgerollt, wird die gerade abgelegte PDF gelöscht. Entfernt einen Vermerk „Kein Lohn“ desselben Monats. 400 (`message`): Bruttolohn (> 0, Nachkommastellen, zu hoch), Monat 1–12, gültiges Jahr, Monat in der Zukunft, PDF-Fehler (siehe unten); 404 unbekannter Mitarbeiter oder System-Mitarbeiter (Lohn nur für Menschen, auch ausgeschiedene) |
| `POST` | `/vorschlag` | KI-Vorschlag aus einer (Sammel-)PDF, **speichert nichts** (multipart: `datei` Pflicht, `mitarbeiterId` Pflicht, `jahr`/`monat` optional als erwarteter Monat). 200 `{kiVerfuegbar, seitenGesamt, seiten, bruttolohn, monat, jahr, gefundenerName, hinweis}` (Felder ohne Wert `null`). Läuft über `KiFunktion.LOHN_AUSLESEN`; die ganze PDF und der Name der Person gehen an den KI-Anbieter (ab 14 MB nicht, siehe oben). Ohne KI: `kiVerfuegbar=false`, nur `seitenGesamt`, `hinweis` „Zum Auslesen ist keine KI eingerichtet. Bitte Seiten und Bruttolohn selbst eintragen.“ Person nicht gefunden: `hinweis` „Max Mustermann wurde in der PDF nicht gefunden. Bitte die Seiten selbst angeben.“ KI-Fehler, Zeitüberschreitung (Zeitlimit des `KiDienst`, 90 s) oder unbrauchbare Antwort (auch Seiten, die es nicht gibt): 200 mit „Die KI konnte die PDF gerade nicht auslesen. Bitte Seiten und Bruttolohn selbst eintragen.“ Einseitige PDF: `seiten = "1"`. Gelesener Monat/Jahr weicht von `monat`/`jahr` ab: Werte trotzdem, `hinweis` „Die Abrechnung ist laut PDF für Oktober 2026. Bitte Monat prüfen.“ Unplausible Werte (Bruttolohn ≤ 0 oder über 1.000.000, Monat außerhalb 1–12, Jahr außerhalb 2000–2100) werden `null`; `seiten` kommt aufsteigend zusammengefasst („3-4“, „1,3-5“). 400: keine PDF, PDF-Fehler, „Bitte einen Mitarbeiter wählen.“, Monat/Jahr ungültig; 404 „Mitarbeiter nicht gefunden.“ |
| `PUT` | `/{id}` | Lohnabrechnung korrigieren (multipart: `bruttolohn` Pflicht wie beim Nachtragen, `datei` optional, `seiten` optional, Pflicht bei mehrseitiger `datei`). Nur Bruttolohn und PDF ändern sich; Mitarbeiter, Monat, Jahr, Status, Steuerberater bleiben – auch bei Abrechnungen vom Steuerberater. Vor jeder Änderung wird der alte Stand als Fassung gesichert (`lohnabrechnung_fassung`: Bruttolohn, Nettolohn, PDF-Datei, Originalname, Zeitpunkt, Anzeigename des angemeldeten Benutzers); **keine Datei wird gelöscht**. Neuer Bruttolohn → `nettolohn` wird `null` (passt nicht mehr). Ohne `datei` bleibt die PDF; mit `datei` wird die neue (ggf. zugeschnittene) PDF abgelegt und `originalDateiname` neu gesetzt. Gleicher Bruttolohn und keine `datei`: nichts passiert, keine Fassung, 200. Rollback → neue Datei wird gelöscht, die Fassung entfällt. 200 `LohnabrechnungDto` (mit `anzahlFassungen`); 400 wie beim Nachtragen; 404 „Lohnabrechnung nicht gefunden.“ |
| `GET` | `/{id}/fassungen` | Frühere Stände einer Abrechnung, neueste zuerst: `[{id, ersetztAm, ersetztVon, bruttolohn, nettolohn, originalDateiname, hatPdf, downloadUrl}]` (`downloadUrl` = `/api/lohnabrechnungen/fassungen/{id}/download` oder `null` ohne PDF; `ersetztVon` kann `null` sein). Fassungen entstehen beim `PUT /{id}` und bei Korrektur-Mails des Steuerberaters für denselben Monat (`ersetztVon` = „Steuerberater“). Nicht paginiert (wenige je Abrechnung). 404 „Lohnabrechnung nicht gefunden.“ |
| `GET` | `/fassungen/{fassungId}/download` | PDF einer Fassung inline (`Content-Disposition` mit UTF-8-Dateiname, ohne Namen `lohnabrechnung.pdf`); 404 bei unbekannter Fassung, Fassung ohne PDF oder fehlender Datei |
| `POST` | `/sammel/vorschlag` | „Sammel-PDF zuordnen“, KI-Vorschlag, **speichert nichts** (`LohnSammelController`; multipart: `datei` Pflicht, `jahr`/`monat` optional als erwarteter Monat). 200 `{kiVerfuegbar, seitenGesamt, monat, jahr, hinweis, zuordnungen:[{mitarbeiterId, gefundenerName, seiten, bruttolohn, schonVorhanden}]}`. Die ganze PDF geht an den KI-Anbieter – mit Namen und Lohndaten aller darin genannten Mitarbeiter. Gefundene Namen werden nur **aktiven** Mitarbeitern zugeordnet (`LohnNamensAbgleich`: alle Wörter von Vor- und Nachname, Umlaute/Akzente/Groß-klein egal, Reihenfolge egal; sonst eindeutiger Nachname mit ganzem Vornamen, Vornamen-Kürzel aus 1–2 Buchstaben („M.“) oder Anrede – „Max“ ist nie „Maximilian“; mehrdeutig → `mitarbeiterId` `null`). `schonVorhanden` = es gibt im Monat schon eine Abrechnung mit Bruttolohn. Sortiert nach erster Seite, Einträge ohne Seiten am Ende; höchstens 200 Einträge. `monat`/`jahr` aus der PDF (erster Eintrag), sonst aus der Anfrage; weicht der gelesene Monat ab: `hinweis` „Die Abrechnungen sind laut PDF für Oktober 2026. Bitte Monat prüfen.“ Keine Abrechnung erkannt: `hinweis` „Die KI hat in der PDF keine Lohnabrechnung gefunden. Bitte Seiten und Bruttolohn selbst eintragen.“ Ohne KI, KI-Fehler, ab 14 MB: wie `/vorschlag` (leere `zuordnungen`). Einseitige PDF: `seiten = "1"`; Seiten, die es nicht gibt, und unplausible Beträge → `null`. 400: keine PDF, PDF-Fehler, Monat/Jahr ungültig |
| `POST` | `/sammel` | Sammel-PDF ablegen (multipart: `datei`, `jahr`, `monat`, `zuordnungen` als JSON-Text `[{mitarbeiterId, seiten, bruttolohn}]`, 1–200 Einträge, höchstens 100.000 Zeichen). Alles oder nichts in einer Transaktion: jede Zuordnung bekommt ihre eigene zugeschnittene PDF und wird eingetragen wie beim Nachtragen (`VON_HAND`, Abrechnung ohne Bruttolohn wird ergänzt, Vermerk „Kein Lohn“ entfällt). Scheitert etwas, wird nichts gespeichert und jede neu abgelegte Datei gelöscht. 201 `[LohnabrechnungDto]` in der Reihenfolge der Zuordnung. 400 (`message`): „Bitte für Max Mustermann die Seiten angeben.“, „Max Mustermann ist zweimal in der Liste.“, „Seite 3 ist zwei Mitarbeitern zugeordnet.“, Seitenangabe/Seite fehlt in der PDF, Bruttolohn (wie beim Nachtragen), Monat in der Zukunft, Monat/Jahr ungültig, PDF-Fehler, „Bitte mindestens einen Mitarbeiter zuordnen.“, „Höchstens 200 Mitarbeiter auf einmal zuordnen.“, „Die Zuordnung konnte nicht gelesen werden. Bitte die Seite neu laden.“, „Bitte einen Mitarbeiter wählen.“ (ID fehlt/ungültig); 404 „Mitarbeiter nicht gefunden.“ (auch für System-Mitarbeiter; ausgeschiedene Menschen sind erlaubt); 409 mit allen Betroffenen: „Für Max Mustermann und Erika Musterfrau gibt es im November 2026 schon eine Lohnabrechnung.“ |
| `PUT` | `/kein-lohn` | Vermerk „Kein Lohn in diesem Monat“ setzen, JSON `{mitarbeiterId, jahr, monat}`. 204, idempotent; 400 bei ungültigem Monat/Jahr oder künftigem Monat (laufender erlaubt), 404 bei unbekanntem Mitarbeiter |
| `DELETE` | `/kein-lohn?mitarbeiterId=&jahr=&monat=` | Vermerk entfernen. 204, idempotent |
| `GET` | `/mitarbeiter/{mitarbeiterId}` | Lohnabrechnungen eines Mitarbeiters |
| `GET` | `/suche` | Liste „Lohnabrechnungen im System“ (Firma → Steuerberater), seitenweise: `jahr` Pflicht, `monat` (1 … 12) und `steuerberaterId` optional, `seite` ab 0, `groesse` Standard 25, höchstens 100. Antwort `Seite<LohnabrechnungDto>` = `{eintraege, gesamt, seite, seitenGroesse}`, Monat absteigend, dann Nachname und Vorname. 400 bei falschem Monat. Ersetzt die früheren `/jahr/{jahr}` und `/steuerberater/{id}/jahr/{jahr}`. |
| `GET` | `/jahre` | Verfügbare Jahre |
| `GET` | `/{id}` | Einzelne Lohnabrechnung |
| `GET` | `/{id}/download` | PDF herunterladen |
| `DELETE` | `/{id}` | Lohnabrechnung löschen |

---

## 13. Kalender und Benachrichtigungen

### KalenderController

**Basis-URL:** `/api/kalender`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Einträge eines Monats (optional nur für einen Mitarbeiter) |
| `GET` | `/mobile` | Einträge eines Monats für die Handy-App |
| `GET` | `/mobile/tag` | Einträge eines Tages für die Handy-App |
| `GET` | `/{id}` | Einzelner Eintrag |
| `POST` | `/` | Eintrag anlegen |
| `PUT` | `/{id}` | Eintrag ändern |
| `DELETE` | `/{id}` | Eintrag löschen |
| `PUT` | `/{id}/erledigt` | Eintrag als erledigt markieren oder wieder öffnen, Body `{"erledigt": true}` |

**`KalenderEintragDto`** (alle Lese- und Schreibantworten) hat zusätzlich:

- `art`: `TERMIN` (von Hand) oder `ANFRAGE_FRIST` (automatischer Rückmelde-Termin zu einer Website-Anfrage).
- `erledigtAm`: Zeitpunkt „erledigt“ (ISO-Datum mit Uhrzeit) oder `null`.
- Bei `ANFRAGE_FRIST` außerdem: `anfrageId`, `kundeName` (Kunde der Anfrage), `anfrageBetreff` (= Bauvorhaben) und `anfrageEingangAm` (Eingangsdatum der Anfrage, `YYYY-MM-DD`). Nach der Übernahme ins Projekt sind `anfrageId`/`anfrageEingangAm` leer, dafür `projektId`/`projektName` gesetzt.

**`PUT /{id}/erledigt`:** `erledigt: true` setzt `erledigtAm` (ein schon gesetzter Zeitpunkt bleibt), `false` öffnet wieder. Recht: wer den Eintrag bearbeiten darf; bei `ANFRAGE_FRIST` zusätzlich jeder, der ihn sieht (Teilnehmer; beim Firmentermin alle Angemeldeten am PC). Nicht sichtbar → 404, sichtbar ohne Recht → 403, fehlendes `erledigt` → 400 „Bitte angeben, ob der Termin erledigt ist.“

**Rückmelde-Termin (automatisch):** Zu jeder Website-Anfrage legt `AnfrageAntwortFristService` nach dem Speichern einen ganztägigen Eintrag „Rückmeldung: {Kunde} – {Bauvorhaben}“ am letzten Tag der Antwortfrist an (Werktage ohne Feiertage, halbe Feiertage zählen als Werktag). Teilnehmer: alle aktiven Mitarbeiter in Abteilungen mit „Webseiten-Anfragen“, sonst Firmentermin. Erledigt wird er automatisch, sobald die Anfrage nach demselben Kriterium wie die Glocke beantwortet ist (eigene Mail an den Kunden, nicht die automatische Eingangsbestätigung; versendetes Dokument; „Beendet“; Projekt). Details in `ANFRAGEWESEN.md`, Abschnitt 8.

### GeburtstagController

**Basis-URL:** `/api/kalender`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/geburtstage?von=YYYY-MM-DD&bis=YYYY-MM-DD` | Geburtstage im Zeitraum (PC, jeder Angemeldete) |
| `GET` | `/mobile/geburtstage?von=YYYY-MM-DD&bis=YYYY-MM-DD` | Dasselbe für die Handy-App; Code nur im Header `X-Auth-Token`, ohne Handy-Anmeldung 403 |

```json
[{ "datum": "2026-12-17", "art": "MITARBEITER", "name": "Max Mustermann", "firma": null,
   "mitarbeiterId": 1, "kundeId": null, "lieferantId": null }]
```

- `art`: `MITARBEITER`, `KUNDE`, `KUNDE_ANSPRECHPARTNER` (mit `kundeId`) oder `LIEFERANT_ANSPRECHPARTNER`. Sortiert nach `datum`, dann `name`. Kein Geburtsjahr, kein Alter; ein 29.02. steht im Nicht-Schaltjahr am 28.02.
- Kunde: `name` = Kundenname, `firma` = `null`. Ansprechpartner: `name` = Person, `firma` = Kunde bzw. Lieferant.
- Nur aktive Mitarbeiter, keine gesperrten oder anonymisierten Kunden, nur Ansprechpartner aktiver Lieferanten. Sichtbarkeit nach „Wer sieht was“ (`GEBURTSTAG_MITARBEITER`, den eigenen sieht jeder; `GEBURTSTAG_KONTAKTE`).
- Gesucht wird nach Monat und Tag in der Datenbank; ohne Seiten, der Zeitraum ist auf 100 Tage begrenzt.
- Fehler 400 `{message}`: mehr als 100 Tage → „Bitte höchstens 100 Tage auf einmal abfragen.“; `von` nach `bis` → „‚Von‘ darf nicht nach ‚Bis‘ liegen.“; ungültiges Datum → 400.

### KalenderEinstellungController

**Basis-URL:** `/api/kalender` — nur Admin (`SecurityConfig`), sonst 403.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/einstellungen` | Antwortfrist und „Wer sieht was“ lesen |
| `PUT` | `/einstellungen` | Speichern (gleicher Body) |
| `GET` | `/anfrage-frist/vorschau[?bisWerktage=n]` | `{beispielDatum}`: Datum des Rückmelde-Termins für eine heute eingehende Anfrage |

```json
{ "anfrageFrist": { "aktiv": true, "vonWerktage": 3, "bisWerktage": 4 },
  "sichtregeln": [ { "art": "URLAUB", "nurAbteilungen": false, "abteilungIds": [] },
                   { "art": "KRANKHEIT", "nurAbteilungen": true, "abteilungIds": [2, 5] } ] }
```

- `sichtregeln` immer alle fünf Arten in fester Reihenfolge: `URLAUB`, `KRANKHEIT`, `FORTBILDUNG_ZEITAUSGLEICH`, `GEBURTSTAG_MITARBEITER`, `GEBURTSTAG_KONTAKTE`. `nurAbteilungen: false` heißt „Alle“ und leert `abteilungIds`. Fehlt eine Art oder `anfrageFrist` im PUT, bleibt sie unverändert.
- Fehler 400 `{message}`: „Die Frist muss zwischen 1 und 30 Werktagen liegen.“, „‚Von‘ darf nicht größer als ‚Bis‘ sein.“, „Unbekannte Abteilung.“, „Unbekannte Art im Kalender.“ Geprüft wird alles, bevor etwas gespeichert wird.
- Die Frist füllt auch die Mail-Platzhalter `{{ANTWORTFRIST}}` („3–4 Werktage“, „3 Werktage“, „1 Werktag“) und `{{ANTWORTFRIST_DATUM}}` (`dd.MM.yyyy`) der Eingangsbestätigung.

### NotificationController

**Basis-URL:** `/api/notifications`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/summary` | Benachrichtigungen für die Glocke (mit `alle=true` für die ganze Seite) |
| `POST` | `/erledigt` | Einzelne Einträge wegklicken (Mails gelten dann als gelesen) |
| `POST` | `/erledigt/kategorien` | Alle Neuigkeiten der Kategorien abhaken, Aufgaben bleiben stehen |
| `POST` | `/erledigt/zuruecknehmen` | Wegklicken rückgängig machen |

**`GET /summary`** (`?mitarbeiterId=&alle=`) antwortet:

```json
{
  "totalCount": 3, "zuTunCount": 1, "neuigkeitenCount": 2,
  "categories": [{ "type": "REKLAMATIONEN", "label": "…", "count": 1, "zuTunCount": 1, "icon": "…", "link": "…" }],
  "recentItems": [{ "id": "REKLAMATION:5", "type": "REKLAMATION", "title": "…", "subtitle": "…", "timestamp": "…", "link": "…",
                    "art": "ZU_TUN", "dringend": false, "wegklicken": "SPAETER" }]
}
```

`zuTunCount + neuigkeitenCount = totalCount`, ebenso je Kategorie (`count - zuTunCount` = Neuigkeiten). Die Zähler nennen auch, was nicht
in `recentItems` steht. Kategorien können gemischt sein (`MEIN_URLAUB`, `LANGE_KRANKHEIT`). Der Monatsabschluss zählt einmal je Monat.

| `art` / `wegklicken` | Typen | Nach dem Wegklicken |
|---|---|---|
| `ZU_TUN` / `SPAETER` | `SICHERUNG`, `UPDATE`, `URLAUBSANTRAG`, `URLAUBSANTRAG_RUECKZUG`, `LK_VIER_WOCHEN`, `LK_UMSTELLEN`, `LK_URLAUB`, `LK_GESPRAECH`, `EINGANG_FAELLIG`, `AUSGANG_UEBERFAELLIG`, `REKLAMATION`, `MONATSABSCHLUSS`, `SPRACHNACHRICHT`, `EHEGATTENGEHALT_FEHLT`, `BANKVERBINDUNG_NEU`, `WERKSTOFFZEUGNIS_PRUEFEN`, `RECHNUNG_NEU_AUFTEILEN`, `ORGANIGRAMM` | kommt nach 7 Tagen wieder, solange es offen ist; ist es getan, verschwindet der Eintrag von selbst bei allen |
| `ZU_TUN` / `ERLEDIGT` | `ANFRAGE_WEBSEITE`, `ZEIT_AUTO_BEENDET`, `ZEIT_UEBERSCHNEIDUNG`, `ABWESENHEIT_VORSCHLAG`, `VERPASSTER_ANRUF` (steht ohnehin nur 7 Tage in der Glocke) | bleibt für diesen Benutzer weg |
| `NEUIGKEIT` / `GELESEN` | `EMAIL`, `MEIN_URLAUB_ENTSCHEIDUNG`, `LK_LOHNFORTZAHLUNG_ENDET`, `BAUTAGEBUCH`, `RECHNUNG`, `TERMIN`, `LIEFERSCHEIN`, `FREIGABE_ANGENOMMEN`, alles Unbekannte | bleibt für diesen Benutzer weg |

`dringend` ist bei `SICHERUNG`, `UPDATE` und `AUSGANG_UEBERFAELLIG` immer gesetzt, bei `EINGANG_FAELLIG` ab dem Tag des Zahlungsziels, sonst nie.
Einordnung in `MeldungsEinordnung`, Reihenfolge in `MeldungsReihenfolge`.

Reihenfolge von `recentItems`: dringende Aufgaben (älteste zuerst), übrige Aufgaben (jüngste zuerst), Termine (nächster zuerst), übrige
Neuigkeiten (jüngste zuerst); ohne Zeitpunkt ans Ende des jeweiligen Blocks. Ohne `alle` danach höchstens 60 Einträge und je Kategorie nur ein
paar, mit `alle=true` bis zu 100 je Kategorie. Muss gekürzt werden, bleiben Aufgaben vor Neuigkeiten.

**Wegklicken und zurücknehmen** gilt immer nur für den angemeldeten Benutzer:

- `POST /erledigt` und `POST /erledigt/zuruecknehmen` nehmen `{ "ids": ["TERMIN:5"] }` (1 bis 200) und antworten 204, bei ungültigen `ids` 400, ohne angemeldeten Benutzer 401.
- `POST /erledigt/kategorien` nimmt `{ "kategorien": ["TERMINE"], "mitarbeiterId": 5 }`. `mitarbeiterId` ist freiwillig und wirkt wie bei `GET /summary`: Mit demselben Wert wird genau das abgehakt, was die Anzeige kennt, auch bei den Terminen; leer heißt ohne Filter, 0 oder negativ gibt 400. Rechte erweitert er nicht. Der Aufruf antwortet 200 `{ "erledigt": 2, "ids": ["TERMIN:5", "EMAIL:7"] }`: genau das, was dieser Aufruf abgehakt hat. Das können mehr als 200 sein; zum Zurücknehmen dann in Blöcken schicken. Eine Kategorie, die sich gerade nicht laden lässt, wird übersprungen (Warnung im Server-Log); klappt keine, kommt 200 mit `erledigt: 0`.
- Zurücknehmen löscht den Merker bzw. macht eine sichtbare Mail für diesen Benutzer wieder ungelesen, auch im E-Mail-Center. Dass schon jemand die Mail geöffnet hat, bleibt gespeichert. Unbekannte Einträge, fremde Merker und Mails aus nicht sichtbaren Postfächern bleiben unberührt, ohne Fehlermeldung.

Spam und Newsletter klingeln nie: Es gibt keine Kategorien `EMAILS_SPAM`/`EMAILS_NEWSLETTER` mehr; `POST /erledigt/kategorien` mit einer davon antwortet 400 „Diese Kategorie gibt es nicht.“ Mail-Kategorien sind `EMAILS`, `EMAILS_SPAM_VERDACHT`, `EMAILS_PROJECTS`, `EMAILS_OFFERS`, `EMAILS_SUPPLIERS`. `EMAILS_SPAM_VERDACHT` („Vielleicht Spam“, Icon `ShieldAlert`) zählt ungelesene Posteingangs-Mails mit Verdacht aus den sichtbaren Postfächern; sie zählen dann nicht zusätzlich bei `EMAILS`. Link der Kategorie `/emails/inbox?verdacht=true`, Link der Einträge `/emails/inbox/<id>?verdacht=true`. Erledigen heißt wie bei allen Mail-Kategorien „gelesen“, der Verdacht bleibt.

Kategorie `MEIN_URLAUB` (Icon `Plane`, Link `/urlaubsantraege?ansicht=meine`) zeigt jedem Benutzer mit zugeordnetem Mitarbeiter, was aus seinen
eigenen Anträgen wurde, je Antrag eine Meldung: Zu genehmigtem Urlaub ohne eingestellte Abwesenheit kommt
`ABWESENHEIT_VORSCHLAG` mit Link `/email-einstellungen?reiter=abwesenheit&von=2026-12-23&bis=2027-01-10`, sonst
`MEIN_URLAUB_ENTSCHEIDUNG` (genehmigt, abgelehnt, vom Büro storniert, zurückgezogen, Zurückziehen abgelehnt; 30 Tage lang). Ist nach dem Zurückziehen für
den Zeitraum noch eine eigene Abwesenheitsnotiz eingeschaltet, weist die Meldung darauf hin und verlinkt dorthin. Ein weggeklickter Vorschlag kommt für diesen
Urlaub nicht wieder. Das Gelesen-Merkmal der Handy-App ändert die Glocke am PC nicht.

Kategorie `URLAUBSANTRAEGE` sieht jeder Admin (ROLE_ADMIN, nicht mehr das Zeiterfassungs-Recht): `URLAUBSANTRAG_RUECKZUG` („Max
Mustermann möchte Urlaub zurückziehen“, Schlüssel mit Zeitpunkt der Anfrage) und `URLAUBSANTRAG` („Max Mustermann beantragt Urlaub“, frühester Beginn zuerst). Geladen werden je Art
höchstens 100, der Zähler nennt trotzdem alle. Beide bleiben, bis
ein Admin entschieden hat, und verschwinden dann bei allen; weggeklickt erinnern sie nach 7 Tagen erneut.

Kategorie `LANGE_KRANKHEIT` sieht ebenfalls nur ein Admin, nie als Push oder E-Mail (Gesundheitsdaten): `LK_VIER_WOCHEN`
(wie `/vorschlaege`, Link zum vorausgefüllten Eintragen), `LK_LOHNFORTZAHLUNG_ENDET` (7 Tage vorher bis zum letzten Tag),
`LK_UMSTELLEN`, `LK_URLAUB` (wartet auf das Attest) und `LK_GESPRAECH`. Alles kommt aus dem aktuellen Stand und verschwindet bei allen,
sobald der Schritt erledigt ist; weggeklickt erinnern sie nach 7 Tagen erneut, nur `LK_LOHNFORTZAHLUNG_ENDET` nicht.

Kategorie `ORGANIGRAMM` („Organigramm prüfen“, Icon `Network`, Link `/organigramm-editor`) sieht nur ein Admin und nur, wenn ein Organigramm
gespeichert ist: neue Mitarbeiter und Abteilungen, unbesetzte Stellen (ohne Namen) und gelöschte Abteilungen, die beim letzten Speichern noch niemand gesehen hatte.
Verschwindet mit dem nächsten Speichern, wenn der Editor die Änderung schon geladen hatte (`bekannt`); weggeklickt erinnert sie nach 7 Tagen erneut.

Kategorie `WERKSTOFFZEUGNISSE_PRUEFEN` („Werkstoffzeugnisse prüfen“, Icon `FileBadge`) sieht nur, wer Werkstoffzeugnisse sehen darf. Einträge vom Typ `WERKSTOFFZEUGNIS_PRUEFEN` öffnen das Dokument beim Lieferanten. Regeln in [WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md), Abschnitt „Glocke“.

Kategorie `RECHNUNGEN_NEU_AUFTEILEN` („Rechnungen neu aufteilen“, Icon `Split`) sieht, wer Rechnungen oder Gutschriften sehen darf, und nur Belege dieser Art. Einträge vom Typ `RECHNUNG_NEU_AUFTEILEN` öffnen das Dokument beim Lieferanten und verschwinden bei allen, sobald jemand die Aufteilung speichert oder aufhebt. Regeln in [WERKSTOFFZEUGNISSE.md](WERKSTOFFZEUGNISSE.md), Abschnitt „Erneutes Auslesen einer aufgeteilten Rechnung“.

Einträge der Typen `ZEIT_UEBERSCHNEIDUNG` und `ZEIT_AUTO_BEENDET` verlinken direkt auf den Tag im Zeitkalender
(`ZeitkalenderLink`): `/zeitbuchungen?mitarbeiterId=7&jahr=2026&monat=11&tag=2026-11-18&anlass=ueberschneidung&markiert=12,31`
(`anlass` = `ueberschneidung` bzw. `ohne-feierabend`; `markiert` = höchstens 10 noch vorhandene Buchungs-IDs nach Startzeit,
fehlt ohne Treffer). Der Text einer Überschneidung nennt jede Handy-Buchung einzeln („Vom Handy: Arbeit 11:27–12:00,
Pause 12:00–13:34.“), Details in `ZEITERFASSUNG_WORKFLOWS.md`, Abschnitt 11.

---

## 14. Buchhaltung, Belege und Kasse

### BelegController

**Basis-URL:** `/api/buchhaltung`

Einzelne Belege. Was jemand darf, regeln die Beleg-Rechte der Abteilung (sehen, erfassen), geprüft in `BelegZugriff`. Die `/mobile/…`-Pfade sind die Varianten für die Handy-App.

**Fehlerantworten (seit #483 für beide Beleg-Controller gleich, `BelegFehlerAntworten`):**

- Kein Leserecht (oder niemand angemeldet) → `403 {message: "Für Belege fehlt die Berechtigung."}`. Kein Recht zum Erfassen und Bearbeiten (Ändern, Verwerfen, Positionsauswahl, Umbuchung) → `403 {message: "Zum Erfassen und Bearbeiten von Belegen fehlt die Berechtigung."}`. Bis #483 war der 403-Body leer; der Statuscode ist gleich geblieben. 403-Bodys haben das allgemeine Fehlerformat (`status`, `message`, …).
- Hochladen: ohne Anmeldung `401 {message: "Nicht angemeldet"}`, ohne Scan-Recht `403 {message: "Keine Berechtigung zum Scannen von Belegen"}`, ungültige Datei `400 {message}`, unerwarteter Fehler `500 {message}`.
- Ungültige Eingabe `400 {message}` (Hochladen, Positionsauswahl, MwSt-Rechner, Umbuchung, Ändern, Verwerfen, Datum im Steuerberater-Export); festgeschriebener Beleg oder abgeschlossener Monat `409 {message, hinweis}`; Kasse unter Mindestbestand `409 {message, projizierterSaldo, mindestbestand}`.
- Positionsauswahl (`PUT /belege/{id}/positionen`, auch `/mobile/…`) an einem festgeschriebenen Beleg: `409 {message, hinweis}` (seit #483; vorher lief der Fehler als 500 hinaus).
- Keine Zahl als ID (z. B. `/belege/abc`): `400` wie bei allen Endpunkten von Spring, ohne `message`.
- Am Handy sind fremde und fehlende Belege nicht unterscheidbar: `404`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/me/permissions` | Beleg-Rechte des Aufrufers |
| `POST` | `/belege` | Beleg hochladen |
| `PUT` | `/belege/{id}/positionen` | Auswahl „für die Firma“ je Position speichern |
| `PUT` | `/mobile/belege/{id}/positionen` | Dasselbe für die Handy-App; `409 {message}`, sobald das Büro den Beleg geprüft hat |
| `GET` | `/mobile/belege/{id}` | Einzelner Beleg (Handy-App) |
| `GET` | `/belege/{id}` | Einzelner Beleg |
| `GET` | `/belege/{id}/datei` | Belegdatei herunterladen |
| `PUT` | `/belege/{id}` | Beleg prüfen oder ändern (siehe unten) |
| `DELETE` | `/belege/{id}` | Beleg verwerfen (bleibt erhalten, Status `VERWORFEN`) |

**Antwort `BelegDto.Response` (seit #597 zusätzlich):** `seite` (`KASSE` oder `BELEGE`), `platz` (`KASSE`, `KASSE_UND_RECHNUNGEN`, `RECHNUNGEN`, `RECHNUNGEN_UND_OFFENE_POSTEN`, `KASSENBONS`, `BESTELLUNGEN`), `zuordnung` (`null` oder `{projektId, projektName, kostenstelleId, kostenstelleName, anzahl}`; bei `anzahl` über 1 sind die vier Felder `null`), `anhaenge` (`[{id, dateiname, mimeType, hochgeladenAm}]`, in Listen leer). Bedeutung: [KASSE_BUCHHALTUNG.md](KASSE_BUCHHALTUNG.md), Abschnitt 1.

**`PUT /belege/{id}`:** Nicht gesendete Felder (`null`) bleiben. Leerer Text bei `belegNummer`, `beschreibung` oder `notiz` entfernt den Wert, `sachkontoId: 0` das Konto; eine leere `zahlungsart` zählt als nicht gesendet. Wird `zahlungsart` gesendet, leitet der Server die Kategorie daraus ab, `belegKategorie` zählt dann nicht. `dokumentTyp` nimmt auch `BELEG` (Kassenbon). `kostenZuordnung` `{projektId}` oder `{kostenstelleId}` ordnet eine Barausgabe zu 100 % zu, `{}` entfernt die Zuordnung. Die Antwort enthält zusätzlich `uebernahme`. 400 `{message}`:

- Bargeld mit neuem Datum in der Zukunft: „Das Datum liegt in der Zukunft. Nimm den Tag, an dem das Geld geflossen ist.“
- Konto bei nicht bar: „Ein Konto gibt es nur bei Bargeld.“ (dasselbe Konto wie gespeichert ist erlaubt)
- geprüfte Barausgabe ohne Konto: „Bar bezahlt: Wähl noch aus, wofür das war.“ Das gilt beim ersten Prüfen, wenn ein geprüfter Beleg erst jetzt bar wird und wenn `sachkontoId: 0` das Konto entfernen soll. Alte geprüfte Barausgaben, die nie ein Konto hatten, bleiben änderbar
- unbekannte `sachkontoId`: „Dieses Konto gibt es nicht mehr. Wähl es neu aus.“
- `zahlungsstatus=OFFEN` bei Bargeld oder Kassenbon: „Ein Kassenbon ist immer schon bezahlt. Wähl aus, womit.“
- `kostenZuordnung` bei nicht bar, mit Projekt und Kostenstelle zugleich, mit unbekanntem Projekt oder inaktiver Kostenstelle
- Bareinnahme auf eine andere Zahlungsart oder nicht bare Kategorie: „Eine Bareinnahme bleibt in der Kasse. War es kein Bargeld, verwirf die Buchung.“ (fest gebuchte: 409 wie jedes gesperrte Feld, dann stornieren)

Ändert sich `betragBrutto` oder `mwstSatz`, rechnet der Server `betragNetto` neu. Ein mitgeschicktes Netto gilt nur, wenn es selbst geändert ist oder schon vorher gemischte Steuersätze trug. Die Quittung vom Programm wird dabei neu geschrieben.

409 `{message, hinweis}`: „Der Monat dieses Datums ist bereits abgeschlossen.“, wenn Bargeld in einen abgeschlossenen Monat käme: beim Prüfen, beim Wechsel auf bar oder durch ein neues `belegDatum`. Der `hinweis` nennt den Ausweg (Tag im laufenden Monat). Belege, die nicht bar sind, dürfen ein solches Datum haben.

409 `{message}` bei `kostenZuordnung`, wenn die Kosten unter Bestellungen festgelegt sind: Rechnung als Lagerbestellung markiert, oder der Beleg wiederholt nur eine schon zugeordnete Rechnung. Dieselbe Wahl noch einmal zu senden ist erlaubt; `{}` lässt in beiden Fällen alles, wie es ist.

Wechselt die Zahlungsart von bar auf nicht bar, steht der Beleg danach immer auf `NEU`.

### BelegAnhangController

**Basis-URL:** `/api/buchhaltung/belege/{id}/anhaenge`

Dateien, die später zu einem Beleg dazukommen (unterschriebene Quittung), auch nach dem Monatsabschluss. Löschen gibt es nicht. Rechte: anhängen mit dem Recht zum Erfassen, ansehen mit dem Leserecht (sonst 403).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/` (ohne Zusatz) | Datei anhängen (multipart `datei`, Typen und 25 MB wie beim Beleg); antwortet mit `{id, dateiname, mimeType, hochgeladenAm}`. 400 bei falscher Datei, 404 ohne Beleg, 409 ab der elften Datei |
| `GET` | `/{anhangId}` | Datei ausliefern; 404, wenn sie nicht zu diesem Beleg gehört |
| `PUT` | `/belege/{id}` | Beleg ändern (Felder siehe unten) |
| `DELETE` | `/belege/{id}` | Beleg verwerfen, nur solange sein Monat offen ist; 409 `{message}`, wenn seine Rechnung schon genehmigt, reklamiert oder zugeordnet ist |

**`PUT /belege/{id}`:** Nicht gesendete Felder bleiben unverändert. Mit Lieferant steht der Beleg danach als Dokument in den Bestellungen, ohne nicht mehr. Kostenstellen nimmt der Endpunkt nicht mehr an, die gibt es nur unter `/api/bestellungen-uebersicht`.

- `lieferantId`: `0` oder negativ entfernt den Lieferanten; unbekannte ID → 400.
- `dokumentTyp`: `RECHNUNG`, `GUTSCHRIFT`, `LIEFERSCHEIN`, `ANGEBOT`, `AUFTRAGSBESTAETIGUNG`, `SONSTIG`. Anderes → 400, der schon gespeicherte Wert ist immer erlaubt. Am festgeschriebenen Beleg gesperrt (409 mit `hinweis`).
- `zahlungsstatus` (`BEZAHLT`, `OFFEN`) mit `bezahltAm`: schlägt die KI, auch ohne erkannte Art. `BEZAHLT` ohne `bezahltAm` nimmt bei Bar, Karte und Kassen-Ausgabe das Belegdatum, sonst heute. `OFFEN` ohne Lieferant → 400 `{message: "Bitte wähle aus, von wem die Rechnung ist."}`.
- 409 `{message}` ohne `projizierterSaldo`: Lieferant oder Art ändern oder Lieferant entfernen, wenn das Dokument genehmigt, reklamiert oder schon zugeordnet ist; Art ändern oder Lieferant entfernen auch, wenn die Lieferung am Handy kontrolliert wurde (Ausnahme: ein zugeordnetes Angebot oder Lieferschein darf zur Rechnung werden).
- 409 `{message: "Der neue Betrag ist kleiner als die verteilten Kosten. Pass zuerst die Zuordnung unter Bestellungen an."}`: Fest in Euro verteilte Kosten passen nicht mehr in den neuen Betrag.

`uebernahme` in der Antwort (nur hier gefüllt) sagt, was in den Bestellungen passiert ist:

| Wert | Bedeutung |
|---|---|
| `OFFENE_POSTEN` | Rechnung oder Gutschrift ist offen und steht in Offene Posten |
| `BESTELLUNGEN` | steht in den Bestellungen, nichts offen |
| `SCHON_VORHANDEN` | Gibt es bei dem Lieferanten schon (gleiche Nummer, Art und gleicher Bruttobetrag; ohne Betrag gleiches Datum), nichts Zweites angelegt. Kostenstellen des Belegs gehen an das vorhandene Dokument oder fallen weg, wenn es schon zugeordnet ist. Ist der Beleg geprüft und bezahlt und stimmt der volle Betrag, gilt auch die vorhandene Rechnung als bezahlt, selbst wenn sie genehmigt ist. Ihren Stand danach nennt `vorhandenesDokument` |
| `UNVERAENDERT` | Rechnung ist genehmigt oder bezahlt, Betrag, Datum, Nummer, MwSt oder Zahlungsart wurden dort nicht übernommen (Lieferant und Art gehen immer mit) |
| `null` | kein Lieferant oder keine Kosten |

**Zahlstand in `GET` und `PUT /belege/{id}`:**

- `eingangsrechnungBezahlt`, `eingangsrechnungBezahltAm`: Zahlstand der eigenen Eingangsrechnung. Hat der Beleg keine (`eingangsrechnungId` ist `null`), steht hier die gespeicherte Auswahl aus dem Prüf-Fenster; `null` = dort wurde nichts gewählt, dann zählt die Zahlungsart.
- `zahlstandVorschlag` `{bezahlt, grund}` (auch in Listen): Vorbelegung für eine ungeprüfte Rechnung oder Gutschrift, die nicht bar ist. Genau so entstünde sie beim Prüfen ohne `zahlungsstatus`. `grund`: `VORAUSKASSE` (Lieferant mit „Zahlung im Voraus“, nur Rechnungen) oder `LAUT_RECHNUNG` (Zahlungsart, die sofort zahlt, oder „bereits gezahlt“ laut KI). `null`, wenn sie offen entstünde, der Beleg geprüft oder bar ist, schon ein eigenes Dokument hat oder eine Wahl gespeichert ist (dann zählt `eingangsrechnungBezahlt`). Ein gesendeter `zahlungsstatus` gilt immer, auch `OFFEN`.
- `vorhandenesDokument`: das Papier, das es beim Lieferanten schon gab und das der Beleg nur wiederholt; `null`, wenn er kein Doppel ist, und in Listen.

| Feld | Bedeutung |
|---|---|
| `dokumentTyp` | Art, wie sie am Dokument steht |
| `dokumentNummer` | Nummer oder `null` |
| `bezahlt` | tatsächlicher Stand dieses Dokuments; `null` bei Arten ohne Zahlung (z. B. Lieferschein) |
| `bezahltAm` | sein Zahldatum; `null`, wenn offen, unbekannt oder ohne Zahlung |
| `offenWeil` | warum es offen ist, obwohl der geprüfte Beleg bezahlt zeigt: `BETRAG_WEICHT_AB`, `TEILS_PRIVAT`, `WIEDER_GEOEFFNET` (jemand hat den Haken von Hand herausgenommen); sonst `null`, auch wenn der Grund nicht sicher ist |

`PUT` antwortet 409 `{message: "Die Rechnung wird gerade gespeichert. Bitte versuche es gleich noch einmal."}`, wenn im selben Moment jemand anderes die vorhandene Rechnung ändert.

### ScanController

**Basis-URL:** `/api/scans` (nur Handy-App, Anmeldung über `MobilePrincipal`, kein `token`-Parameter; PC-Sitzung → 403)

„Dokumente scannen“. Fachregeln und Bedeutung von `stand`: [DOKUMENTE_SCANNEN.md](DOKUMENTE_SCANNEN.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/rechte` | `darfScannen`, `arten` (`typ`, `name`), `darfAufteilen`, `nichtAngenommen` (Anzahl); antwortet auch ohne Scan-Recht |
| `POST` | `` | Datei hochladen (`datei`, optional `lieferantId`, `art`). Dieselbe Datei noch einmal → der vorhandene Scan; war er nicht angenommen, wird er angenommen, sobald die Art erlaubt ist, und übernimmt `art` und `lieferantId`. `art` außerhalb der Rechte → 403, unbekannte `lieferantId` wird übergangen |
| `GET` | `` | Eigene Scans, neueste zuerst (`page`, `size` Standard 25, höchstens 50): `{"eintraege": [Scan], "hatMehr": bool}`; ohne vom Büro verworfene und ohne weggetippte |
| `GET` | `/{id}` | Ein Scan |
| `GET` | `/{id}/vorschau` | Erste Seite als Bild; 404 ohne Vorschau (z. B. HEIC), 503 mit `Retry-After`, wenn gerade zu viele laufen |
| `PUT` | `/{id}` | `{"art", "lieferantId" (null = keiner; aus `NICHT_ERLAUBT` heraus: gelesenen Lieferanten neu zuordnen), "aufteilung", "version"}`; `art`, `aufteilung` und `version` (aus dem Scan) sind Pflicht. Veraltete `version` → 409, die App lädt neu. Neu auf `TEILWEISE` nur mit dem Recht „Belege scannen“ und nicht für Lieferscheine |
| `POST` | `/{id}/gesehen` | Meldung „nicht angenommen“ wegtippen: 204, bei angenommenen Scans 409 |

Fehler `{message}`: 400 falsche Eingabe oder Datei, 401 nicht angemeldet, 403 kein Recht, 404 fremd oder nicht vorhanden, 409 wird gerade gelesen, vom Büro schon bearbeitet oder inzwischen geändert.

Im Scan: `nachtraeglichErlaubt` (nicht angenommen, Art inzwischen erlaubt), `positionenGelesen` (nur bei `TEILWEISE`: es gibt Posten zum Anhaken), `lieferungId` (Lieferschein, der noch zu kontrollieren ist, sonst `null`; siehe [WARENEINGANG.md](WARENEINGANG.md)), `version` (beim Ändern mitschicken).

### WareneingangController

**Basis-URL:** `/api/wareneingang` (nur Handy-App, wie `ScanController`; PC-Sitzung → 403)

„Ware angekommen“. Felder, Regeln und Meldungen: [WARENEINGANG.md](WARENEINGANG.md). Keine Antwort enthält Preise.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/stand` | `erweitert`, `darfKontrollieren`, `offen` (Lieferungen der letzten 60 Tage); antwortet immer |
| `GET` | `/lieferungen` | Offene Lieferungen, neueste zuerst (`suche`, `page`, `size` Standard 25, höchstens 50); ohne Suche nur 60 Tage |
| `GET` | `/lieferungen/{id}` | Positionen im Vergleich mit der Bestellung, mit `stand` (Prüfwert für die Kontrolle) und `positionenWerdenGelesen` |
| `POST` | `/lieferungen/{id}/kontrolle` | Kontrolle speichern (201), `stand` aus der Lieferung ist Pflicht, aus Mängeln entsteht eine Reklamation. Derselbe `vorgangId` → dieselbe Antwort |
| `GET` | `/kontrollen/vorgang/{vorgangId}` | Verlorene Antwort nachfragen: eigene Kontrolle zu diesem Vorgang, sonst 404. Speichert nichts, geht auch bei ausgeschalteter Kontrolle |
| `POST` | `/kontrollen/{id}/fotos` | Foto (`datei`, `fotoId`, optional `positionId`), höchstens 20 je Kontrolle |

Fehler `{message}`: 400 falsche Eingabe, 401, 403 darf keine Lieferscheine scannen, 404 nicht vorhanden, 409 zusätzlich mit `code`: `SCHON_KONTROLLIERT`, `NEU_GELESEN`, `AUSGESCHALTET`, `ANDERE_LIEFERUNG`, `WIRD_GESPEICHERT`.

### WareneingangBueroController

**Basis-URL:** `/api/bestellungen-uebersicht/wareneingang` (nur PC)

Tab „Wareneingang“. Sehen darf, wer Lieferscheine sehen darf (sonst 403), ändern nur mit zugeordnetem Mitarbeiter (sonst 403). Felder und Regeln: [WARENEINGANG_BUERO.md](WARENEINGANG_BUERO.md). Keine Antwort enthält Preise.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `` | Lieferungen seitenweise (`stand`, `suche`, `projektId`, `seite` ab 0, `groesse` Standard 25, höchstens 100): offene Reklamationen, nicht kontrollierte, dann alle anderen |
| `GET` | `/zahl` | `zuTun` für die Zahl am Tab, `erweitert` |
| `GET` | `/{id}` | Nachweis einer Lieferung: Positionen, Fotos, Dokumente (Rechnungen mit `zurueckgestelltGrund` wie in Offene Posten), Verlauf; mit `projektId` nur die Ware des Projekts |
| `GET` | `/{id}/verlauf` | Verlauf seitenweise (`seite` ab 0, `groesse` Standard und höchstens 100), neueste zuerst |
| `POST` | `/{id}/klaerung` | Mangel klären (`version`, `ergebnis`, `bemerkung`); schließt die Reklamation, antwortet mit dem Nachweis |
| `PUT` | `/{id}/kontrolle` | Kontrolle berichtigen (`version`, `grund`, `positionen`), antwortet mit dem Nachweis |

Fehler `{message}`: 400 falsche Eingabe, 401, 403, 404 gibt es nicht, 409 inzwischen geändert, gerade gesperrt oder keine offene Reklamation.

### WareneingangEinstellungController

**Basis-URL:** `/api/einstellungen/wareneingang` (nur PC)

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `` | `{"erweitert": bool}`, jeder Angemeldete |
| `PUT` | `` | Umschalten, nur Admin; ohne `erweitert` 400 |

### BelegBuchhaltungController

**Basis-URL:** `/api/buchhaltung`

Buchhaltung rund um Belege; seit #483 aus dem `BelegController` ausgelagert, Pfade, Rechte und Fehlerantworten unverändert wie dort.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/mwst-rechner` | MwSt-Rechner: aus zwei von Netto, Brutto und Satz den Rest rechnen (Leserecht) |
| `POST` | `/mobile/mwst-rechner` | Dasselbe für die Handy-App |
| `POST` | `/umbuchungen` | Buchung ohne Beleg (Privatentnahme, Privat an Firma, Kasse an Bank); Recht zum Erfassen |
| `GET` | `/steuerberater-export` | Geprüfte Belege eines Zeitraums als Liste für den Steuerberater |
| `GET` | `/kassenbuch` | Kassenbuch eines Zeitraums |

### BelegListeController

**Basis-URL:** `/api/buchhaltung`

Beleglisten der Seiten „Kasse“ und „Belege“. Teilt sich die Basis-URL mit `BelegController` und `BelegBuchhaltungController` und prüft dieselben Rechte (`BelegZugriff`: Aufrufer per Token oder Sitzung, Recht „Belege sehen“). Ohne Recht 403 `{message: "Für Belege fehlt die Berechtigung."}`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/belege` | Belege seitenweise, neueste zuerst (`ansicht` ist Pflicht, fehlend oder unbekannt 400 `{message}`. Noch zu prüfen: `bar` \| `rechnungen` (nicht bar, kein Kassenbon) \| `bons` (nicht bar, Kassenbon), jeweils ohne beim Lieferanten abgelegte Lieferscheine. Geprüft: `kassenbons` (weder bar noch als Lieferanten-Dokument abgelegt), nach Belegdatum. Beides, auch bar: `ohnedatum`, was dem Monatsabschluss mangels Datum fehlt, genau die Belege aus `anzahlOhneDatum`; `seite` am Beleg sagt, wo er liegt. `suche` über Belegnummer, Beschreibung, Lieferant, KI-Lieferant und Dateiname, höchstens 100 Zeichen, sonst 400; `seite`, `groesse` Standard 50, höchstens 100); Antwort `Seite` (siehe Legende) |
| `GET` | `/belege/anzahl-eingang` | Wie viele Belege je Ansicht zu prüfen sind: `{"bar": n, "barSumme": 12.34, "rechnungen": n, "bons": n}` |

### KassenbuchController

**Basis-URL:** `/api/buchhaltung/kassenbuch`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/abschluss/vorschau` | Was ein Monatsabschluss bewirken würde und was ihn noch blockiert; `anzahlUngeprueft` aufgeteilt in `anzahlUngeprueftBar` und `anzahlUngeprueftSonstige`, beide blockieren. `anzahlFestzuschreiben` enthält auch nicht bare Belege aus schon abgeschlossenen Monaten. Ebenso blockiert `anzahlOhneDatum` (davon bar: `anzahlOhneDatumBar`): ungeprüfte Belege und geprüfte mit Geldwirkung ohne Datum, auch ein mit Karte bezahlter Lieferschein, Liste unter `GET /api/buchhaltung/belege?ansicht=ohnedatum` |
| `GET` | `/abschluesse` | Bisherige Monatsabschlüsse |
| `POST` | `/abschluss` | Monat abschließen: vergibt laufende Nummern, nicht umkehrbar |
| `POST` | `/belege/{id}/storno` | Festgeschriebenen Beleg per Gegenbuchung stornieren; `hinweis` in der Antwort, wenn die Kundenrechnung wegen einer anderen Zahlung bezahlt bleibt; sein Dokument in den Bestellungen geht samt Zuordnung heraus. 409 `{message}`, wenn die Rechnung genehmigt oder der Lieferschein reklamiert ist |
| `POST` | `/zaehlungen` | Kassenzählung erfassen |
| `GET` | `/zaehlungen` | Kassenzählungen (optional Zeitraum) |
| `GET` | `/zaehlungen/erwartet` | Was laut Kassenbuch in der Kasse liegen müsste (Stichtag) |
| `GET` | `/belege/{id}/verlauf` | Änderungsverlauf eines Belegs |
| `GET` | `/pruefung` | Kassenbuch-Protokoll auf nachträgliche Änderungen prüfen |
| `GET` | `/verfahrensdokumentation` | GoBD-Verfahrensdokumentation als Textdatei |

### KassenbuchungController

**Basis-URL:** `/api/buchhaltung/kassenbuch`

Teilt sich die Basis-URL mit dem `KassenbuchController`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/buchungen` | Kassenbuchung erfassen (multipart, optional mit Beleg); bei `GELD_AUSGEGEBEN` optional `projektId` oder `kostenstelleId`, bei anderen Arten oder beidem zugleich 400. Mit `ausgangsrechnungId` optional `restErlassen`: Ein Rest ohne Skonto braucht `true`, sonst 400 und nichts wird gebucht. Datum in der Zukunft 400 |
| `GET` | `/offene-ausgangsrechnungen` | Offene Ausgangsrechnungen (Auswahl beim Buchen), je Rechnung mit `offenerBetrag`, `skontoProzent`, `skontoTage`, `skontoFrist`, `skontoBetrag` |

### KasseShortcutController

**Basis-URL:** `/api/buchhaltung/kasse`

Schnellbuchungen für die Kasse.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/bank-abhebung` | Bankabhebung in die Kasse |
| `POST` | `/privateinlage` | Privateinlage |
| `POST` | `/privatentnahme` | Privatentnahme |
| `GET` | `/saldo` | Aktueller Kassenstand |
| `GET` | `/einstellung` | Kassen-Einstellungen |
| `PUT` | `/einstellung` | Kassen-Einstellungen ändern; `ehegattengehaltZahlweg` ist `BAR` oder `UEBERWEISUNG` |

### KasseUebersichtController

**Basis-URL:** `/api/buchhaltung/kasse`

Teilt sich die Basis-URL mit dem `KasseShortcutController`. Lesen mit dem Leserecht für Belege, auszahlen mit dem Recht zum Erfassen (sonst 403). Fachregeln: [KASSE_BUCHHALTUNG.md](KASSE_BUCHHALTUNG.md), Abschnitt 3.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/uebersicht` | `bestand`, `mindestbestand`, `mindestbestandUnterschritten`, `letzteZaehlung` `{am, differenz}` oder `null`, `barOffen` `{anzahl, summe}`, `ehegattengehalt` (ältester offener Monat: `monat`, `name`, `betrag`, `faelligAm`, `zahlweg`, `fehlbetrag`, `hindernis`, `weitereOffen`) oder `null` |
| `POST` | `/ehegattengehalt/uebergabe` | `{monat, datum, fehlbetragQuelle}` (`null`, `EIGENES_GELD` oder `VON_DER_BANK`) bucht das übergebene Geld → `{lohnBeleg, ausgleichBeleg, neuerBestand}`. 409 `{message, fehlbetrag}`, wenn Geld fehlt und keine Quelle gewählt ist; 409, wenn der Monat erledigt oder der Monat des Datums abgeschlossen ist; 400 bei Datum in der Zukunft oder nicht fälligem Monat |
| `POST` | `/ehegattengehalt/ueberweisung` | `{monat, datum}` vermerkt die Überweisung, ohne Buchung im Kassenbuch; 409, wenn der Monat erledigt ist |

### SachkontoController

**Basis-URL:** `/api/buchhaltung`

Teilt sich die Basis-URL `/api/buchhaltung` mit dem `BelegController`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/sachkonten` | Sachkonten (optional nur aktive) |
| `POST` | `/sachkonten` | Sachkonto anlegen |
| `PUT` | `/sachkonten/{id}` | Sachkonto ändern |
| `GET` | `/auswertung/monat/pdf` | Monats-PDF für den Steuerberater (Belege und Sachkonto-Auswertung) |

### ZahlungsartController

**Basis-URL:** `/api/buchhaltung`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/zahlungsarten` | Zahlungsarten (optional nur aktive) |

### SteuerberaterExportController

**Basis-URL:** `/api/buchhaltung/steuerberater`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/vorpruefung` | Offene Punkte vor dem Monatspaket für den Steuerberater |
| `GET` | `/paket` | Monatspaket als ZIP; bei offenen Punkten `409`, außer mit `trotzdem=true` |

### BwaController

**Basis-URL:** `/api/bwa`

BWA = Betriebswirtschaftliche Auswertung vom Steuerberater; für den Stundensatz zählt die Summen- und
Saldenliste. Gelesen wird zuerst lokal auf dem eigenen Server, eine KI nur nach ausdrücklicher Zustimmung
(`KiFunktion.BWA_AUSLESEN`). **Alles nur für Admins.** Vertrag: [`stundensatz-rechner-api.md`](stundensatz-rechner-api.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/jahre` | Jahre mit BWA |
| `GET` | `/jahr/{jahr}` | BWAs eines Jahres (ohne Zeilen, mit Summe und Anzahl) |
| `GET` | `/{id}` | Einzelne BWA mit Kostenzeilen |
| `GET` | `/{id}/pdf` | BWA als PDF (`inline`, mit `?download=true` als Download) |
| `POST` | `/hochladen` | PDF hochladen (multipart `datei`, optional `jahr`, `monat`), wird sofort gelesen |
| `POST` | `/hand` | Leere BWA zum Eintippen anlegen |
| `PUT` | `/{id}` | Jahr, Monat und Art ändern |
| `POST` | `/{id}/neu-lesen` | Datei erneut lesen (Handzeilen bleiben) |
| `POST` | `/{id}/positionen` | Kostenzeile anlegen |
| `PUT` | `/{id}/positionen/{positionId}` | Kostenzeile ändern |
| `DELETE` | `/{id}/positionen/{positionId}` | Kostenzeile löschen |
| `DELETE` | `/{id}` | BWA löschen (mit Zeilen; hochgeladene Datei geht mit) |

---

## 15. Mietverwaltung

### MietobjektController

**Basis-URL:** `/api/miete`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/mietobjekte` | Alle Mietobjekte |
| `POST` | `/mietobjekte` | Mietobjekt anlegen |
| `PUT` | `/mietobjekte/{id}` | Mietobjekt ändern |
| `DELETE` | `/mietobjekte/{id}` | Mietobjekt löschen |
| `GET` | `/mietobjekte/{id}/parteien` | Mietparteien |
| `POST` | `/mietobjekte/{id}/parteien` | Mietpartei anlegen |
| `PUT` | `/mietobjekte/{id}/parteien/{parteiId}` | Mietpartei ändern |
| `DELETE` | `/parteien/{parteiId}` | Mietpartei löschen |

### KostenVerteilungController

**Basis-URL:** `/api/miete`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/mietobjekte/{mietobjektId}/kostenstellen` | Kostenstellen eines Mietobjekts |
| `POST` | `/mietobjekte/{mietobjektId}/kostenstellen` | Kostenstelle anlegen |
| `PUT` | `/mietobjekte/{mietobjektId}/kostenstellen/{kostenstelleId}` | Kostenstelle ändern |
| `DELETE` | `/kostenstellen/{kostenstelleId}` | Kostenstelle löschen |
| `GET` | `/kostenstellen/{kostenstelleId}/kostenpositionen` | Kostenpositionen (optional Jahr) |
| `POST` | `/kostenstellen/{kostenstelleId}/kostenpositionen` | Kostenposition anlegen |
| `PUT` | `/kostenstellen/{kostenstelleId}/kostenpositionen/{kostenpositionId}` | Kostenposition ändern |
| `DELETE` | `/kostenpositionen/{kostenpositionId}` | Kostenposition löschen |
| `POST` | `/mietobjekte/{mietobjektId}/kostenpositionen/copy-vorjahr` | Kostenpositionen aus dem Vorjahr übernehmen (`zielJahr`) |
| `GET` | `/mietobjekte/{mietobjektId}/verteilungsschluessel` | Verteilungsschlüssel |
| `POST` | `/mietobjekte/{mietobjektId}/verteilungsschluessel` | Verteilungsschlüssel anlegen |
| `PUT` | `/mietobjekte/{mietobjektId}/verteilungsschluessel/{schluesselId}` | Verteilungsschlüssel ändern |
| `DELETE` | `/verteilungsschluessel/{schluesselId}` | Verteilungsschlüssel löschen |

### RaumVerbrauchController

**Basis-URL:** `/api/miete`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/mietobjekte/{mietobjektId}/raeume` | Räume eines Mietobjekts |
| `POST` | `/mietobjekte/{mietobjektId}/raeume` | Raum anlegen |
| `PUT` | `/mietobjekte/{mietobjektId}/raeume/{raumId}` | Raum ändern |
| `DELETE` | `/raeume/{raumId}` | Raum löschen |
| `GET` | `/raeume/{raumId}/verbrauchsgegenstaende` | Verbrauchsgegenstände (Zähler) eines Raums |
| `POST` | `/raeume/{raumId}/verbrauchsgegenstaende` | Verbrauchsgegenstand anlegen |
| `PUT` | `/raeume/{raumId}/verbrauchsgegenstaende/{gegenstandId}` | Verbrauchsgegenstand ändern |
| `DELETE` | `/verbrauchsgegenstaende/{gegenstandId}` | Verbrauchsgegenstand löschen |
| `GET` | `/mietobjekte/{mietobjektId}/zaehlerstaende/erfassung.pdf` | Erfassungsbogen für Zählerstände (PDF) |
| `GET` | `/verbrauchsgegenstaende/{gegenstandId}/zaehlerstaende` | Zählerstände |
| `POST` | `/verbrauchsgegenstaende/{gegenstandId}/zaehlerstaende` | Zählerstand erfassen |
| `PUT` | `/verbrauchsgegenstaende/{gegenstandId}/zaehlerstaende/{zaehlerstandId}` | Zählerstand ändern |
| `DELETE` | `/zaehlerstaende/{zaehlerstandId}` | Zählerstand löschen |

### MietabrechnungController

**Basis-URL:** `/api/miete/mietobjekte/{mietobjektId}/jahresabrechnung`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Jahresabrechnung (`jahr`) |
| `GET` | `/pdf` | Jahresabrechnung als PDF (`jahr`) |

---

## 16. Telefon

### TelefonController

**Basis-URL:** `/api/telefon`

Anrufe und Anrufbeantworter der FRITZ!Box. Die meisten Aufrufe verlangen das Abteilungsrecht `darfTelefonSehen`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/berechtigung` | Darf der Benutzer Telefondaten sehen? |
| `GET` | `/live` | Live-Strom für das Anruf-Fenster (Server-Sent Events) |
| `GET` | `/status` | Verbindungsstatus, letzte Abholung, Zahl neuer Nachrichten |
| `GET` | `/anrufe` | Anrufliste mit Filtern, seitenweise (`seite`, `groesse` Standard 50, höchstens 100; auch mit `nurOffen`); Antwort `Seite` |
| `POST` | `/anrufe/{id}/zuordnung` | Anruf von Hand zuordnen |
| `DELETE` | `/anrufe/{id}/zuordnung` | Zuordnung eines Anrufs aufheben |
| `GET` | `/sprachnachrichten` | Anrufbeantworter seitenweise, neueste zuerst (Filter `nurNeue`, `anrufbeantworter`, `tag`, `kundeId`, `lieferantId`; `seite`, `groesse` Standard 25, höchstens 100); Antwort `Seite` |
| `GET` | `/sprachnachrichten/anzahl-neu` | Anzahl neuer Sprachnachrichten |
| `GET` | `/sprachnachrichten/{id}/audio` | Aufnahme als WAV |
| `PATCH` | `/sprachnachrichten/{id}` | Als abgehört markieren |
| `POST` | `/sprachnachrichten/{id}/zuordnung` | Sprachnachricht zuordnen |
| `DELETE` | `/sprachnachrichten/{id}/zuordnung` | Zuordnung aufheben |
| `POST` | `/abholen` | Anrufe und Nachrichten jetzt von der Anlage holen |
| `GET` | `/kontakt-rufnummern` | Weitere Rufnummern eines Kontakts (für alle Angemeldeten) |
| `GET` | `/kontakt-ueberblick` | Überblick zum Anrufer (Adresse, Projekte, Anfragen); beim Lieferanten ist `ansprechpartner` der erste Ansprechpartner, bei mehreren mit „ +N“ |
| `GET` | `/steuerberater` | Kanzleien zur Auswahl beim Zuordnen |
| `DELETE` | `/kontakt-rufnummern/{id}` | Weitere Rufnummer löschen |
| `GET` | `/telefone` | Telefone, die beim Anrufen aus dem ERP klingeln können |
| `POST` | `/anrufen` | Zurückrufen: erst klingelt das eigene Telefon, dann wählt die Anlage |

### TelefonEinstellungenController

**Basis-URL:** `/api/telefon`

Teilt sich die Basis-URL mit dem `TelefonController`. Alles hier nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/einstellungen` | FRITZ!Box-Zugang lesen *(nur Admin)* |
| `PUT` | `/einstellungen` | FRITZ!Box-Zugang speichern *(nur Admin)* |
| `POST` | `/einstellungen/test` | Verbindung testen, auch mit ungespeicherten Eingaben *(nur Admin)* |
| `POST` | `/admin/nachholen` | Anrufliste der letzten `tage` Tage und alle Nachrichten neu abgleichen *(nur Admin)* |

---

## 17. Website

### BeitraegeController

**Basis-URL:** `/api/beitraege`

Bereich „Aktuelles“ der Firmen-Website; ganzer Pfad nur für Admins. Ganze Beiträge lassen sich bewusst nicht löschen.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Beiträge *(nur Admin)* |
| `GET` | `/{id}` | Einzelner Beitrag *(nur Admin)* |
| `POST` | `/` | Beitrag anlegen *(nur Admin)* |
| `PATCH` | `/{id}` | Beitrag ändern *(nur Admin)* |
| `POST` | `/{id}/status` | Status eines Beitrags ändern *(nur Admin)* |
| `POST` | `/{id}/bilder` | Bild hinzufügen *(nur Admin)* |
| `DELETE` | `/{id}/bilder/{imageId}` | Bild löschen *(nur Admin)* |
| `PATCH` | `/{id}/bilder/{imageId}` | Alternativtext eines Bilds ändern *(nur Admin)* |
| `POST` | `/{id}/titelbild` | Titelbild festlegen *(nur Admin)* |
| `GET` | `/bild/{dateiname:.+}` | Beitragsbild über das ERP anzeigen *(nur Admin)* |

### BeitragKiController

**Basis-URL:** `/api/beitraege/ki`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/entwurf` | Beitragsentwurf per KI aus Angaben und Bildern *(nur Admin)* |

### WebsiteAnalyticsSnapshotController

**Basis-URL:** `/api/website-analytics`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/latest` | Neuester Besucher-Stand der Website (`204`, wenn noch keiner da ist) |
| `GET` | `/verlauf` | Besucherverlauf (`tage`) |

---

## 18. Firma und Einstellungen

### FirmaController

**Basis-URL:** `/api/firma`

`/api/firma/**` ist Admin-Sache. Lesen dürfen alle Angemeldeten nur `GET /api/firma`, `GET /api/firma/umsatzsteuer`, `GET /api/firma/skonto`, `GET /api/firma/logo`, `GET /api/firma/steuerberater` und `GET /api/firma/steuerberater/{id}`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Firmendaten |
| `PUT` | `/` | Firmendaten speichern *(nur Admin)*. `kleinunternehmer` fehlt oder ist `null`: Einstellung bleibt |
| `GET` | `/umsatzsteuer` | Umsatzsteuer für neue Dokumente: `{steuerart, satz (Anteil), hinweis}`, nie `BAULEISTUNG_13B` (alle Angemeldeten) |
| `POST` | `/logo` | Firmenlogo hochladen (PNG, JPEG, WebP) *(nur Admin)* |
| `GET` | `/logo` | Firmenlogo (alle Angemeldeten) |
| `DELETE` | `/logo` | Firmenlogo löschen *(nur Admin)* |
| `GET` | `/kostenstellen` | Alle Kostenstellen *(nur Admin)* |
| `GET` | `/kostenstellen/typ/{typ}` | Kostenstellen eines Typs *(nur Admin)* |
| `GET` | `/kostenstellen/{id}` | Einzelne Kostenstelle *(nur Admin)* |
| `POST` | `/kostenstellen` | Kostenstelle anlegen *(nur Admin)* |
| `PUT` | `/kostenstellen/{id}` | Kostenstelle ändern *(nur Admin)* |
| `DELETE` | `/kostenstellen/{id}` | Kostenstelle löschen *(nur Admin)* |
| `POST` | `/kostenstellen/init` | Standard-Kostenstellen anlegen *(nur Admin)* |
| `GET` | `/steuerberater` | Steuerberater-Kontakte |
| `GET` | `/steuerberater/{id}` | Einzelner Steuerberater-Kontakt |
| `POST` | `/steuerberater` | Steuerberater anlegen *(nur Admin)* |
| `PUT` | `/steuerberater/{id}` | Steuerberater ändern *(nur Admin)* |
| `DELETE` | `/steuerberater/{id}` | Steuerberater löschen *(nur Admin)* |

`FirmeninformationDto` hat kein `bgSatzEffektiv` mehr: Welcher BG-Satz tatsächlich rechnet, liefert `GET /api/firma/bg-satz`. `bgSatzOverride` (eigener Satz) gilt nur, solange kein Bescheid eingetragen ist.

### SkontoController

Skonto auf Kundenrechnungen. Felder, Regeln und Meldungen: [skonto-kundenrechnungen-api.md](skonto-kundenrechnungen-api.md).

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/firma/skonto` | Vorgabe der Firma: `{modus, prozent, tage}`, `modus` = `AUS`, `FUER_ALLE` oder `JE_KUNDE` (alle Angemeldeten) |
| `PUT` | `/api/firma/skonto` | Vorgabe speichern *(nur Admin am PC)*; wirkt nur auf neue Dokumente ohne Vorgänger |
| `GET` | `/api/kunden/{id}/skonto` | Was für ein neues Dokument ohne Vorgänger an diesen Kunden gilt: `{prozent, tage, herkunft}`; 404 ohne Kunden |

### MahnEinstellungController

**Basis-URL:** `/api/firma/mahnverfahren` – *(nur Admin am PC)*. Einstellungen → Nummern & Belege → Mahnungen. Regeln: [ZAHLUNGSVERKEHR.md](ZAHLUNGSVERKEHR.md) 5.2.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | `{aktiv, tageBisZahlungserinnerung, fristZahlungserinnerung, fristErsteMahnung, fristZweiteMahnung}` (Tage) |
| `PUT` | `/` | Gleicher Body, Antwort = gespeicherter Stand. Alle vier Zahlen Pflicht, ganze Zahl 1 bis 365, sonst `400` „Trag bei jedem Schritt 1 bis 365 Tage ein.“; ohne `aktiv` `400`. Ändert kein anderes Firmenfeld |

`GET`/`PUT /api/firma` enthalten die Mahn-Einstellungen nicht mehr.

### BgBescheidController (BG-Beitrag laut Bescheid)

**Basis-URL:** `/api/firma` – alle Endpunkte *(nur Admin)* über die Zeile `/api/firma/**`. Firma → Firmeninformationen → Reiter „Unfallversicherung“.

Regeln: höchstens ein Bescheid je Jahr; Satz eines Bescheids = Beitrag ÷ Lohnsumme × 100 (4 Stellen, HALF_UP). Satz für Jahr X (`BgSatzRegel`): Bescheid von X, sonst neuester Bescheid vor X, sonst ältester nach X, sonst eigener Satz der Firma, sonst Gewerk, sonst 0. Erfolgsanalyse: Mit Bescheid ist der BG-Anteil des Jahres genau der Beitrag laut Bescheid, verteilt nach dem Bruttolohn der Monate (Rest-Cent in den letzten Monat mit Brutto). Jede Änderung und jeder Korrekturbescheid sichert vorher den alten Stand als Fassung; nichts wird gelöscht.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/bg-beitraege?seite=0&groesse=10` | Jahre seitenweise, neueste zuerst, als Standard-`Seite` (`SeitenAnfrage`, `groesse` 1–30, `seite` < 0 → 0; hinter der letzten Seite leere `eintraege`, auch bei sehr großen Zahlen): `{eintraege: [{jahr, lohnsummeErp, hochgerechnetProzent, hochgerechnetBeitrag, bescheid}], gesamt, seite, seitenGroesse}`. Jahre = Lohnabrechnungen mit Brutto > 0 ∪ Bescheide ∪ Vorjahr ∪ laufendes Jahr (in der Datenbank vereinigt, sortiert, geschnitten). `hochgerechnetProzent` = Satz ohne den Bescheid des Jahres selbst |
| `GET` | `/bg-satz` | BG-Satz, mit dem im laufenden Jahr gerechnet wird (Stundensatz-Rechner, Kalkulation): `{prozent, quelle, bescheidJahr, gewerkName}`; `quelle`: `BESCHEID`, `EIGENER_SATZ`, `GEWERK`, `KEINER` |
| `GET` | `/bg-beitraege/{jahr}` | Genau ein Jahr, dieselbe Form wie ein Eintrag der Jahresliste (`{jahr, lohnsummeErp, hochgerechnetProzent, hochgerechnetBeitrag, bescheid}`) – für den Dialog bei Jahren außerhalb der geladenen Seite. Nur Abfragen für dieses Jahr. Ohne Lohnabrechnungen und ohne Bescheid trotzdem 200 mit `lohnsummeErp` 0 und `bescheid: null`. Jahr außerhalb 2000 … laufendes Jahr + 1 (auch kein Jahr) → 400 „Bitte ein Jahr zwischen 2000 und {X} angeben.“ |
| `POST` | `/bg-bescheide` | Multipart `jahr`, `beitrag`, `lohnsumme` (Text, Dezimalpunkt), `datei` (PDF, Pflicht) → 201 `{id, jahr, beitrag, lohnsumme, satzProzent, pdfName, eingetragenAm, geaendertAm, geaendertVon, anzahlFassungen}` (`geaendertVon` = Anzeigename des angemeldeten Benutzers, sonst Login-Name). Hat das Jahr schon einen Bescheid: Korrekturbescheid (alter Stand wird Fassung). Tragen zwei Benutzer gleichzeitig dasselbe neue Jahr ein, bekommt der zweite 400 „Für {jahr} ist schon ein Bescheid eingetragen. Bitte dort korrigieren.“ |
| `PUT` | `/bg-bescheide/{id}` | Multipart wie oben, `datei` optional (ohne bleibt die PDF). Alter Stand wird Fassung. Jahr schon belegt → 400 „Für {jahr} ist schon ein Bescheid eingetragen. Bitte dort korrigieren.“; 404 ohne Bescheid |
| `GET` | `/bg-bescheide/{id}/pdf` | PDF inline, `Cache-Control: no-cache, private`; 404 ohne Bescheid oder Datei |
| `GET` | `/bg-bescheide/{id}/fassungen?seite=0&groesse=10` | Frühere Stände, neueste zuerst (Standard-`Seite`, `groesse` 1–50 über `SeitenAnfrage`): `{eintraege: [{id, jahr, beitrag, lohnsumme, satzProzent, pdfName, ersetztAm, ersetztVon}], gesamt, seite, seitenGroesse}` (`ersetztVon` = wer diesen Stand ersetzt hat, `null` = unbekannt); 404 ohne Bescheid |
| `GET` | `/bg-bescheide/fassungen/{fassungId}/pdf` | PDF einer Fassung inline; 404 ohne Fassung oder Datei |
| `POST` | `/bg-bescheide/vorschlag` | Multipart `datei`: KI (`LOHN_AUSLESEN`) liest Jahr, Beitrag, Lohnsumme; speichert nichts, immer 200 `{kiVerfuegbar, jahr, beitrag, lohnsumme, hinweis}` (fehlende/unplausible Werte `null`); kaputte/Passwort-PDF → 400 |

Fehler 400 `{message}`: „Bitte ein Jahr zwischen 2000 und {laufendes Jahr + 1} angeben.“, „Bitte den Beitrag laut Bescheid eintragen (größer als 0 €).“ (bis 9.999.999,99), „Bitte die Lohnsumme laut Bescheid eintragen (größer als 0 €).“ (bis 999.999.999,99), „Bitte den Bescheid als PDF anhängen.“, PDF-Meldungen wie bei Lohnabrechnungen (20 MB, Inhalt statt Endung, Passwort).

### SystemSettingsController

**Basis-URL:** `/api/settings`

Ganzer Pfad `/api/settings/**` nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Alle Einstellungen als Liste *(nur Admin)* |
| `GET` | `/smtp` | Postausgang (SMTP) *(nur Admin)* |
| `PUT` | `/smtp` | Postausgang speichern *(nur Admin)* |
| `POST` | `/smtp/test` | Postausgang testen *(nur Admin)* |
| `GET` | `/imap` | Posteingang (IMAP) *(nur Admin)* |
| `PUT` | `/imap` | Posteingang speichern *(nur Admin)* |
| `POST` | `/imap/test` | Posteingang testen *(nur Admin)* |
| `PUT` | `/email-account` | E-Mail-Adresse und Passwort für SMTP und IMAP in einem Schritt *(nur Admin)* |
| `GET` | `/gemini` | KI-Zugang (Gemini) *(nur Admin)* |
| `PUT` | `/gemini` | KI-Zugang speichern *(nur Admin)* |
| `POST` | `/gemini/test` | KI-Zugang testen *(nur Admin)* |
| `GET` | `/anfrage-funnel-spamfilter` | Spamfilter für das Anfrageformular der Website *(nur Admin)* |
| `PUT` | `/anfrage-funnel-spamfilter` | Spamfilter speichern *(nur Admin)* |
| `GET` | `/datei-ordner` | Gemeinsamer Datei-Ordner (Zeichnungen, Excel …): `pfad`, `networkUrl`, `konfiguriert`, `containerFreigabe` und `containerFreigabePfad` (Ordner-Freigabe aus dem Docker-Paket, sonst `null`), `windowsServer` (`true`, wenn das Backend unter Windows läuft) *(nur Admin)* |
| `PUT` | `/datei-ordner` | Datei-Ordner speichern *(nur Admin)* |
| `POST` | `/datei-ordner/test` | Ordner prüfen (anlegen, Schreibrechte) *(nur Admin)* |
| `POST` | `/datei-ordner/freigeben` | Gespeicherten Ordner im Netzwerk freigeben. Geht nur, wenn `windowsServer` `true` ist, sonst `success: false` mit Hinweis *(nur Admin)* |

### NummernEinstellungenController

**Basis-URL:** `/api/settings/nummern` *(nur Admin)*. Einstellungen → „Nummern & Belege“. `{bereich}`: `AUFTRAG`, `DOKUMENT`, `ANFRAGE`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `` | `regeln[]` in fester Reihenfolge: `bereich`, `format` (`STANDARD`/`MUSTER`), `muster`, `praefix`, `suffix`, `zaehltNeu` (`NIE`/`JAHR`/`MONAT`), `zaehltJe` (`BETRIEB`/`KUNDE`), `ersteZahl`, `naechsteNummer` (nur bei Zählung je Betrieb; `null`, wenn 10.000 Zahlen am Stück belegt sind), `folgedokumenteUebernehmen`, `dokumentPraefixe[]`, `version` |
| `PUT` | `/{bereich}` | Regel speichern, liefert den neuen Stand. `400` bei ungültigem Muster oder zu kleiner nächster Nummer, `409`, wenn inzwischen jemand anders gespeichert hat |
| `POST` | `/{bereich}/vorschau` | Entwurf prüfen, ohne zu speichern oder eine Nummer zu verbrauchen: `gueltig`, `meldung`, `naechsteNummer`, `zaehlerErklaerung`, `beispiele[]`. Ein fachlich ungültiger Entwurf ist kein `400`, sondern `gueltig: false`. Ist keine freie Zahl in Sicht, bleibt `gueltig: true` mit `beispiele: []` und einem Hinweis in `zaehlerErklaerung`; eine eingetippte höhere Zahl lässt sich speichern |
| `GET` | `/protokoll` | Wer hat wann was geändert, neueste zuerst (`page`, `size` höchstens 50): `eintraege[]`, `gesamt`. Nur lesbar |

Bausteine im Muster: `{JJJJ}`, `{JJ}`, `{MM}`, `{KN}` (Kundennummer), `{KJ}` bis `{KJ:9}` (Kunde im Jahr), `{NR}` bis `{NR:9}` (laufende Zahl, genau einmal). Dazwischen Buchstaben, Ziffern und `- / . _`.

### KiEinstellungenController

**Basis-URL:** `/api/settings/ki` *(nur Admin)*. Jede Änderung antwortet mit dem kompletten Stand wie `GET`.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `` | Anbieter, Schlüssel-Stand, Modelle und je KI-Funktion (`funktionen[]`): `funktion`, `name`, `braucht`, `status`, `anbieter`, `anbieterName`, `modell`, `hinweis`, `eigeneWahl`, `brauchtZustimmung`, `zugestimmt`, `tageslimit`, `heuteVerbraucht`. `tageslimit`/`heuteVerbraucht` sind nur bei Funktionen mit Tagesgrenze gefüllt (heute `SPAM_PRUEFUNG`, Standard 200), sonst `null` |
| `PUT` | `` | Standard-Anbieter und Ersatz wählen |
| `PUT`/`DELETE` | `/anbieter/{typ}/schluessel` | Schlüssel speichern/entfernen |
| `POST` | `/anbieter/{typ}/test` | Schlüssel testen |
| `PUT` | `/anbieter/{typ}/modelle` | Modelle je Stufe |
| `GET` | `/modelle` | Chat-Modelle aller Anbieter mit Schlüssel |
| `PUT` | `/funktionen/{funktion}` | Anbieter und Modell für eine Funktion |
| `PUT` | `/funktionen/{funktion}/zustimmung` | Zustimmungspflichtige Funktion (`BWA_AUSLESEN`, `SPAM_PRUEFUNG`, `SIGNATUR_GESTALTEN`, `EMAIL_TEXT`, `EMAIL_ANTWORT`) ein-/ausschalten, Body `{zugestimmt}` |
| `PUT` | `/funktionen/{funktion}/tageslimit` | Tagesgrenze, Body `{"tageslimit": 200}`. 400 `{message: "Bitte eine ganze Zahl zwischen 0 und 5000 eingeben."}` (auch bei Kommazahl, Text, fehlendem Feld); bei Funktionen ohne Tagesgrenze 400 `{message: "Für diese Funktion gibt es keine Tagesgrenze."}`; unbekannte Funktion 400 „Diese KI-Funktion gibt es nicht.“ 0 heißt: die KI wird nie gefragt |

`SPAM_PRUEFUNG` („Unklare E-Mails auf Spam prüfen“): ohne Zustimmung aus. Eingeschaltet bekommt die KI für unklare neu eingegangene Mails nur Absendername und -adresse, Betreff und die ersten 1000 Zeichen Text – höchstens so oft am Tag wie die Tagesgrenze erlaubt.

`EMAIL_TEXT` („E-Mail-Texte verbessern“): ohne Zustimmung aus, auch nach dem Update eines bestehenden Betriebs. Eingeschaltet geht auf Knopfdruck der eigene Text und beim Antworten die zitierte Mail an die KI. Erkannte Namen, Adressen und Nummern tauscht das Programm vorher gegen Beispielwerte; ein unbekannter Name mitten im Text kann mitgehen (Details bei `POST /api/email/beautify`).

`EMAIL_ANTWORT` („E-Mail-Antworten vorschlagen“): ohne Zustimmung aus. Eingeschaltet geht auf Knopfdruck der Text der Mail samt Betreff und Stichworten an die KI. Erkannte Namen, Adressen und Nummern tauscht das Programm vorher gegen Beispielwerte; ein unbekannter Name mitten im Text kann mitgehen (Details bei `POST /api/email/ki-antworten`).

`SIGNATUR_GESTALTEN` („E-Mail-Signaturen gestalten“): ohne Zustimmung aus. Eingeschaltet gehen Wunsch, Verlauf, das HTML der Signatur und mitgegebene Musterbilder an die KI. Logo, Foto, Banner und Links ersetzt das Programm vorher immer, Firmenangaben, Nummern und Adressen, soweit es sie erkennt; ein fest eingetippter Name und anderer freier Text gehen mit (Details bei `POST /api/email/signatures/ki`).

### ZeiterfassungEinstellungenController

**Basis-URL:** `/api/settings`

Liegt unter `/api/settings`, daher nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/zeiterfassung` | Einstellungen zur Zeiterfassung *(nur Admin)* |
| `PUT` | `/zeiterfassung` | Einstellungen zur Zeiterfassung speichern *(nur Admin)* |
| `GET` | `/zeitkorrekturen` | Dürfen Mitarbeiter ohne Admin-Rolle am PC auch andere Tage als heute ändern? `{"nachtraeglichErlaubt":false}` (Voreinstellung) *(nur Admin)* |
| `PUT` | `/zeitkorrekturen` | Speichern, gleicher Body, Antwort ist der gespeicherte Stand. `400 {message}`, wenn der Wert fehlt *(nur Admin)* |
| `GET` | `/datev` | DATEV-Einstellungen für das Steuerbüro *(nur Admin)* |
| `PUT` | `/datev` | DATEV-Einstellungen speichern *(nur Admin)* |

### ZeiterfassungZugangController

**Basis-URL:** `/api/settings/zeiterfassung-zugang`

Liegt unter `/api/settings`, daher nur für Admins.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/` | Zugang „Zeiterfassung von unterwegs“ (Tailscale-App oder Funnel) *(nur Admin)* |
| `PUT` | `/` | Zugang speichern *(nur Admin)* |

---

## 19. Dateien, KI und Sonstiges

### DateiController

**Basis-URL:** keine eigene (volle Pfade in der Tabelle)

Ohne Klassen-Mapping. Auch mit Handy-Token erreichbar.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/api/images/{dateiname:.+}` | Gespeichertes Bild |
| `GET` | `/api/dokumente/{dateiname:.+}` | Gespeichertes Dokument (`download=true` als Download) |
| `GET` | `/api/dokumente/{dateiname:.+}/thumbnail` | Vorschaubild (höchstens 300 × 300 px) |
| `GET` | `/api/dokumente/{dateiname:.+}/anzeige` | Bild in Anzeigegröße (höchstens 1600 px) für das Handy |

### DocumentScannerController

**Basis-URL:** `/api/documents`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/scan-manual` | Foto (`image`) in eine A4-PDF umwandeln, Dateiname per KI |

### KiHilfeController

**Basis-URL:** `/api/ki-hilfe`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/chat` | Frage an die KI-Hilfe stellen |

### SpracheingabeController

**Basis-URL:** `/api/spracheingabe`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/transkribieren` | Sprachaufnahme per KI in Text umwandeln |
| `GET` | `/verfuegbar` | Ist die Spracheingabe an (KI-Schlüssel hinterlegt)? |

### SystemUtilityController

**Basis-URL:** `/api/system`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/openfile-launcher-setup` | Setup für den „Datei öffnen“-Helfer als ZIP (`.bat` und `.ps1`) |

### FaviconController

**Basis-URL:** keine eigene (volle Pfade in der Tabelle)

Ohne Klassen-Mapping, ohne Anmeldung.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/favicon.ico` | Browser-Symbol |

### SpaErrorController

**Basis-URL:** `/error`

Fehlerseite von Spring Boot.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `alle` | `/` | Bei Seitenaufrufen: `404` wird auf `index.html` umgeleitet (React-Routing), sonst kurze HTML-Fehlerseite |
| `alle` | `/` | Bei allen anderen Anfragen: Fehler als JSON |

---

## 20. Schnittstelle für die Firmen-Website (`/api/internal`)

### AnfrageFunnelController

**Basis-URL:** `/api/internal/anfrage`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/` | Anfrage aus dem Website-Formular (multipart: `anfrage` als JSON, optional `bilder`) |
| `POST` | `/` | Dasselbe als reines JSON ohne Bilder (derzeit nicht genutzt) |

### FreigabeInternalController

**Basis-URL:** `/api/internal/freigabe`

Digitale Freigabe von Angeboten durch Kunden über die Website.

| Methode | Pfad | Beschreibung |
|---|---|---|
| `GET` | `/{uuid}` | Daten für die Freigabe-Seite (Status `PENDING`, `ACCEPTED`, `EXPIRED`, `REVOKED`). `steuerHinweis`: Pflichttext statt der Umsatzsteuer-Zeile (Kleinunternehmer oder § 13b, wie beim Versand) oder `null`. `skontoHinweis`: Skontosatz wie beim Versand oder `null` |
| `GET` | `/{uuid}/pdf` | PDF zur Freigabe (nur solange sie nicht abgelaufen ist) |
| `DELETE` | `/{uuid}/pdf` | PDF vom abgelaufenen oder zurückgezogenen Link lösen (`204`); die Datei bleibt im ERP. Offen oder angenommen: `409`, unbekannt: `404` |
| `POST` | `/{uuid}/code` | Sechsstelligen Bestätigungscode an den Kunden schicken |
| `POST` | `/{uuid}/akzeptieren` | Freigabe als angenommen speichern (mit IP und User-Agent) |

### AnalyticsSnapshotIngressController

**Basis-URL:** `/api/internal/analytics-snapshot`

| Methode | Pfad | Beschreibung |
|---|---|---|
| `POST` | `/` | Besucher-Stand der Website entgegennehmen |

---

## Controller-Gesamtübersicht

Alphabetisch, noch nicht alle Controller sind eingetragen. „Endpunkte“ zählt die Handler-Methoden.

| # | Controller | Basis-URL | Endpunkte | Abschnitt |
|---|---|---|---|---|
| 1 | `AbteilungBerechtigungController` | `/api/abteilungen` | 4 | 1 |
| 2 | `AbteilungController` | `/api/abteilungen` | 4 | 8 |
| 3 | `AbwesenheitController` | `/api/abwesenheit` | 4 | 12 |
| 4 | `AnalyticsSnapshotIngressController` | `/api/internal/analytics-snapshot` | 1 | 20 |
| 5 | `AnfrageController` | `/api/anfragen` | 15 | 2 |
| 5a | `AnfrageDokumentController` | `/api/anfragen` | 7 | 2 |
| 5b | `AnfrageNotizController` | `/api/anfragen` | 6 | 2 |
| 5c | `AnfrageZugangController` | `/api/anfragen/{id}/zugang` | 3 | 2 |
| 6 | `AnfrageFunnelController` | `/api/internal/anfrage` | 2 | 20 |
| 7 | `ArbeitsgangController` | `/api/arbeitsgaenge` (Klassen-Mapping nur `/api`) | 5 | 8 |
| 8 | `ArbeitszeitartController` | `/api/arbeitszeitarten` | 7 | 8 |
| 9 | `ArtikelController` | `/api/artikel` | 21 | 8 |
| 10 | `ArtikelKategorieController` | `/api/artikel/kategorien` | 6 | 8 |
| 11 | `AusgangsGeschaeftsDokumentAuditController` | `/api/ausgangs-dokumente/audit` | 4 | 5 |
| 12 | `AusgangsGeschaeftsDokumentController` | `/api/ausgangs-dokumente` | 20 | 5 |
| 12a | `AusgangsDokumentStandController` | `/api/ausgangs-dokumente/{id}/staende` | 5 | 5 |
| 12b | `AusgangsDokumentStornoController` | `/api/ausgangs-dokumente` | 2 | 5 |
| 12c | `AusgangsDokumentPdfController` | `/api/ausgangs-dokumente` | 2 | 5 |
| 12d | `AusgangsDokumentSteuerartController` | `/api/ausgangs-dokumente` | 1 | 5 |
| 13 | `AuthController` | `/api/auth` | 4 | 1 |
| 14 | `BeitraegeController` | `/api/beitraege` | 10 | 17 |
| 15 | `BeitragKiController` | `/api/beitraege/ki` | 1 | 17 |
| 16 | `BelegController` | `/api/buchhaltung` | 12 | 14 |
| 16b | `BelegBuchhaltungController` | `/api/buchhaltung` | 5 | 14 |
| 16a | `BelegListeController` | `/api/buchhaltung` | 2 | 14 |
| 17 | `BestellungController` | `/api/bestellungen` | 4 | 7 |
| 18 | `BestellungsUebersichtController` | `/api/bestellungen-uebersicht` | 15 | 7 |
| 18a | `BelegkostenController` | `/api/bestellungen-uebersicht` | 4 | 7 |
| 18b | `VergangeneBestellungenController` | `/api/bestellungen-uebersicht` | 1 | 7 |
| 18c | `FassungController` | `/api/bestellungen-uebersicht` | 3 | 7 |
| 18d | `GutschriftController` | `/api/bestellungen-uebersicht` | 2 | 7 |
| 18e | `BestellRechnungController` | `/api/bestellungen-uebersicht` | 2 | 7 |
| 19 | `BwaController` | `/api/bwa` | 12 | 13 |
| 20 | `DateiController` | `/api/dokumente`, `/api/images` (ohne Klassen-Mapping) | 4 | 19 |
| 21 | `DatensatzLockController` | `/api/datensatz-locks` | 3 | 1 |
| 22 | `DatevExportController` | `/api/zeitverwaltung/monatsabschluesse/datev` | 2 | 11 |
| 23 | `DatevKonfigurationController` | `/api/zeitverwaltung/monatsabschluesse/datev/konfiguration` | 1 | 11 |
| 24 | `DocumentScannerController` | `/api/documents` | 1 | 19 |
| 25 | `DokumentGeneratorController` | `/api/dokument-generator` | 4 | 5 |
| 26 | `DokumentUebersichtController` | `/api/dokumentuebersicht` | 2 | 6 |
| 27 | `EmailController` | `/api/email` | 2 | 9 |
| 27a | `EmailKiController` | `/api/email` | 2 | 9 |
| 28 | `EmailDraftController` | `/api/emails/drafts` | 9 | 9 |
| 28a | `EmailFristOrdnerController` | `/api/emails` | 3 | 9 |
| 28b | `PostfachAbrufController` | `/api/emails` | 1 | 9 |
| 29 | `EmailKiClassificationController` | `/api/email-ki` | 3 | 9 |
| 30 | `EmailPapierkorbController` | `/api/emails/papierkorb` | 2 | 9 |
| 31 | `EmailSignatureController` | `/api/email/signatures` | 3 | 9 |
| 31a | `SignaturVerwaltungController` | `/api/email/signatures` | 12 | 9 |
| 31b | `MeineSignaturController` | `/api/email/signatures` | 5 | 9 |
| 32 | `EmailSucheController` | `/api/emails` | 1 | 9 |
| 33 | `EmailTemplateController` | `/api/email/template` | 1 | 9 |
| 34 | `EmailTextTemplateController` | `/api/email-textvorlagen` | 7 | 9 |
| 35 | `EntityLastAccessedController` | `/api/last-accessed` | 2 | 1 |
| 36 | `FaviconController` | `/favicon.ico` (ohne Klassen-Mapping) | 1 | 19 |
| 37 | `FirmaController` | `/api/firma` | 18 | 18 |
| 37a | `BgBescheidController` | `/api/firma` (`/bg-beitraege/**`, `/bg-satz`, `/bg-bescheide/**`) | 9 | 18 |
| 37b | `SkontoController` | `/api/firma/skonto`, `/api/kunden/{id}/skonto` (ohne Klassen-Mapping) | 3 | 18 |
| 37c | `MahnEinstellungController` | `/api/firma/mahnverfahren` | 2 | 18 |
| 38 | `FormularTemplateController` | `/api/formulare` (ohne Klassen-Mapping) | 17 | 5 |
| 39 | `FreigabeInternalController` | `/api/internal/freigabe` | 5 | 20 |
| 40 | `FrontendUserController` | `/api/frontend-users` | 3 | 1 |
| 41 | `GaebImportController` | `/api/import` | 1 | 8 |
| 42 | `KalenderController` | `/api/kalender` | 8 | 13 |
| 42a | `GeburtstagController` | `/api/kalender` | 2 | 13 |
| 42b | `KalenderEinstellungController` | `/api/kalender` | 3 | 13 |
| 43 | `KassenbuchController` | `/api/buchhaltung/kassenbuch` | 10 | 14 |
| 44 | `KassenbuchungController` | `/api/buchhaltung/kassenbuch` | 2 | 14 |
| 45 | `KasseShortcutController` | `/api/buchhaltung/kasse` | 7 | 14 |
| 46 | `KiHilfeController` | `/api/ki-hilfe` | 1 | 19 |
| 47 | `KostenVerteilungController` | `/api/miete` | 13 | 15 |
| 48 | `KundeController` | `/api/kunden` | 10 | 4 |
| 48a | `KundeAnsprechpartnerController` | `/api/kunden/{kundeId}/ansprechpartner` | 5 | 4 |
| 49 | `LangzeitkrankmeldungController` | `/api/langzeitkrankmeldungen` | 13 | 12 |
| 50 | `LangzeitkrankmeldungMobileController` | `/api/zeiterfassung/langzeitkrankmeldung` | 1 | 10 |
| 51 | `LeistungController` | `/api/leistungen` | 5 | 8 |
| 52 | `LieferantAnsprechpartnerController` | `/api/lieferanten/{lieferantId}/ansprechpartner` | 4 | 7 |
| 53 | `LieferantDokumentController` | `/api/lieferant-dokumente` | 11 | 7 |
| 53a | `LieferantDoppelController` | `/api/lieferant-dokumente/duplicates` | 2 | 7 |
| 54 | `LieferantDokumentPositionController` | `/api/bestellungen-uebersicht/positionen` | 4 | 7 |
| 55 | `LieferantDokumentWartungController` | `/api/admin/lieferant-dokumente` | 1 | 7 |
| 56 | `LieferantenController` | `/api/lieferanten` | 9 | 7 |
| 56a | `LieferantDokumentAbrufController` | `/api/lieferanten` | 5 | 7 |
| 56b | `LieferantDokumentImportController` | `/api/lieferanten` | 2 | 7 |
| 56c | `LieferantNotizController` | `/api/lieferanten` | 3 | 7 |
| 56d | `LieferantBildController` | `/api/lieferanten` | 5 | 7 |
| 56e | `LieferantEmailVersandController` | `/api/lieferanten` | 1 | 7 |
| 57 | `LieferantReklamationController` | `/api/reklamationen` | 7 | 7 |
| 57a | `WareneingangController` | `/api/wareneingang` | 6 | 14 |
| 57b | `WareneingangEinstellungController` | `/api/einstellungen/wareneingang` | 2 | 14 |
| 57c | `WareneingangBueroController` | `/api/bestellungen-uebersicht/wareneingang` | 6 | 14 |
| 58 | `LieferantWartungController` | `/api/admin/lieferanten` | 1 | 7 |
| 59 | `LohnabrechnungController` | `/api/lohnabrechnungen` | 14 | 12 |
| 59a | `LohnSammelController` | `/api/lohnabrechnungen/sammel` | 2 | 12 |
| 60 | `LohnStammdatenController` | `/api/lohn-stammdaten` | 12 | 12 |
| 61 | `MahnwesenController` | `/api/mahnwesen` | 3 | 5 |
| 62 | `MietabrechnungController` | `/api/miete/mietobjekte/{mietobjektId}/jahresabrechnung` | 2 | 15 |
| 63 | `MietobjektController` | `/api/miete` | 8 | 15 |
| 64 | `MitarbeiterController` | `/api/mitarbeiter` | 18 | 12 |
| 65 | `MitarbeiterSaldoController` | `/api/zeitverwaltung/mitarbeiter/{mitarbeiterId}/saldo` (ohne Klassen-Mapping) | 1 | 11 |
| 66 | `MonatsabschlussController` | `/api/zeitverwaltung/monatsabschluesse` | 4 | 11 |
| 67 | `MonatsabschlussUebersichtController` | `/api/zeitverwaltung/monatsabschluesse` | 4 | 11 |
| 68 | `NotificationController` | `/api/notifications` | 4 | 13 |
| 69 | `OffenePostenController` | `/api/offene-posten` | 6 | 6 |
| 70 | `EmailAbwesenheitController` | `/api/email/abwesenheit` | 13 | 9 |
| 71 | `PostfachController` | `/api/postfaecher` | 7 | 9 |
| 72 | `ProduktkategorieController` | `/api/produktkategorien` | 14 | 8 |
| 73 | `ProjektController` | `/api/projekte` | 49 | 3 |
| 73a | `KundenzahlungController` | `/api/projekte/dokumente` | 1 | 3 |
| 74 | `ProjektWartungController` | `/api/admin/projekte` | 2 | 3 |
| 75 | `PushSubscriptionController` | `/api/push` | 3 | 10 |
| 76 | `RaumVerbrauchController` | `/api/miete` | 13 | 15 |
| 77 | `RechnungsuebersichtController` | `/api/rechnungsuebersicht` | 5 | 6 |
| 78 | `SachkontoController` | `/api/buchhaltung` | 5 | 14 |
| 79 | `SchnittbilderController` | `/api/schnittbilder` | 2 | 8 |
| 80 | `SpaErrorController` | `/error` | 2 | 19 |
| 81 | `SpracheingabeController` | `/api/spracheingabe` | 2 | 19 |
| 82 | `SteuerberaterExportController` | `/api/buchhaltung/steuerberater` | 2 | 14 |
| 83 | `SystemSettingsController` | `/api/settings` | 17 | 18 |
| 84 | `SystemUtilityController` | `/api/system` | 1 | 19 |
| 85 | `TelefonController` | `/api/telefon` | 19 | 16 |
| 86 | `TelefonEinstellungenController` | `/api/telefon` | 4 | 16 |
| 87 | `TextbausteinController` | `/api/textbausteine` | 8 | 5 |
| 88 | `UnifiedEmailController` | `/api/emails` | 50 | 9 |
| 89 | `UrlaubsantragController` | `/api/langzeitkrankmeldungen`, `/api/urlaub` (ohne Klassen-Mapping) | 12 | 12 |
| 89a | `MeinUrlaubController` | `/api/mein-urlaub` | 5 | 12 |
| 89b | `UrlaubsrueckzugController` | `/api/urlaub/antraege` | 3 | 12 |
| 89c | `UrlaubUebertragController` | `/api/urlaub/uebertrag` (ohne Klassen-Mapping) | 2 | 12 |
| 90 | `UtilsController` | `/api/utils` | 1 | 8 |
| 91 | `VendorInvoiceController` | `/api/admin/vendor-invoices` | 4 | 7 |
| 92 | `VerrechnungslohnController` | `/api/verrechnungslohn` | 7 | 10 |
| 93 | `WebsiteAnalyticsSnapshotController` | `/api/website-analytics` | 2 | 17 |
| 94 | `ZahlungsartController` | `/api/buchhaltung` | 1 | 14 |
| 95 | `ZeiterfassungApiController` | `/api/zeiterfassung` | 17 | 10 |
| 96 | `ZeiterfassungController` | `/zeiterfassung` (ohne Klassen-Mapping) | 2 | 10 |
| 97 | `ZeiterfassungEinstellungenController` | `/api/settings` | 12 | 18 |
| 98 | `ZeiterfassungZugangController` | `/api/settings/zeiterfassung-zugang` | 2 | 18 |
| 99 | `ZeitkontenmodellController` | `/api/zeitverwaltung/zeitkontenmodelle` | 4 | 11 |
| 100 | `ZeitkontoKorrekturController` | `/api/zeitkonto/korrekturen` | 6 | 11 |
| 101 | `ZeitbuchungController` | `/api/zeitverwaltung` | 7 | 11 |
| 101a | `ZeitKalenderController` | `/api/zeitverwaltung` | 1 | 11 |
| 101b | `FeiertagController` | `/api/zeitverwaltung` | 6 | 11 |
| 101c | `ZeitkontoController` | `/api/zeitverwaltung` | 7 | 11 |
| 101d | `ProjektZeitauswertungController` | `/api/zeitverwaltung` | 2 | 11 |
