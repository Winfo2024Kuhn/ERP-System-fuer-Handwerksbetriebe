# Zeiterfassung Workflows - Online & Offline

> **Zuletzt aktualisiert:** 12.10.2026 (Stand Oktober 2026)  
> **Anwendung:** react-zeiterfassung (Mobile App / PWA)  
> **Backend:** `ZeiterfassungApiController` (`/api/zeiterfassung/*`) mit den Diensten in `service/zeiterfassung/`: `StempelService` (Start, Stop, Pause; dahinter `HandyAnstechen`, `PlatzFuerHandyBuchung`, `HandyBuchungBeenden`, `HandyFeierabend`), `ZeiterfassungSaldoService` (Saldo, Urlaubsverfall; Gesamtsaldo in `HandyGesamtsaldo`), `HandyBuchungenAnzeige` (aktive Buchung, heute gearbeitet, Buchungen eines Tages), `ZeiterfassungAuswahlService` (Projekte, Arbeitsgänge, Kategorien) und `Buchungszeitfenster`. Bis Issue #452 war das alles ein `ZeiterfassungApiService`.

Diese Dokumentation beschreibt alle Workflows der Zeiterfassung-App für die Fehleranalyse.

---

## Übersicht der Aktionen

| Aktion | Knopf in der App | Seite / Funktion | Online-API | Offline-Handling |
|--------|------------------|------------------|------------|------------------|
| **Neue Buchung starten** | „Zeit erfassen“ → „Zeiterfassung starten“ | `ZeiterfassungPage` → `handleStartTracking` | `POST /api/zeiterfassung/start` | `addPendingEntryWithOperationId('start', ...)` |
| **Buchung stoppen** | „Gehen (Feierabend)“ | `DashboardPage` → `handleStopSession` | `POST /api/zeiterfassung/stop` | `addPendingEntryWithOperationId('stop', ...)` |
| **Pause starten** | „Pause“ | `DashboardPage` → `handlePause` | `POST /api/zeiterfassung/pause` | `addPendingEntryWithOperationId('pause', ...)` |
| **Pause beenden** | „Arbeit fortsetzen“ | `DashboardPage` → `handleResumeFromPause` | Stop, dann neue Buchung | Stop (pending), dann neue Buchung |
| **Tätigkeit wechseln** | „Tätigkeit“ | `DashboardPage` → `handleSwitchArbeitsgang` | Stop + Start | Stop + Start (pending) |
| **Kategorie wechseln** | „Kategorie“ | `DashboardPage` → `handleSwitchKategorie` | Stop + Start | Stop + Start (pending) |
| **Auftrag wechseln** | „Auftrag“ → „Auftrag wechseln“ | `DashboardPage` → `ZeiterfassungPage?switching=true` | Stop, dann Start (erst beim Bestätigen) | Stop (pending), dann Start |

Alle Schreib-Aufrufe schicken zusätzlich `originalZeit` (Zeitpunkt der Aktion am Handy) und `idempotencyKey` (UUID der Aktion) mit – siehe `buildBookingRequestPayload()` in `src/services/OfflineService.ts`.

---

## 0. Voraussetzungen: Anmeldung und eingerichtete Arbeitszeit

### Anmeldung per Token
- Anmeldung über QR-Code bzw. Link mit dem Anmelde-Code (neue QR-Codes: `…/zeiterfassung/#token=…`, alte `?token=…` gelten weiter), geprüft über `GET /api/zeiterfassung/mein/profil` mit Header `X-Auth-Token` (Übergang: `GET /api/mitarbeiter/by-token/{token}`).
- Der Server speichert den Code nur als Hash plus verschlüsselte Fassung; „Neuen Code erstellen“ im Büro macht den alten sofort ungültig (Details: `docs/MOBILE_TOKEN_SECURITY.md`, „Anmelde-Code“).
- Token und Mitarbeiter liegen in `localStorage` (`zeiterfassung_token`, `zeiterfassung_mitarbeiter`) und zusätzlich als Cookies `ze_token` / `ze_mitarbeiter` (Fallback, weil iOS-PWAs den `localStorage` leeren können).
- `src/auth/mobileTransport.ts` (`createMobileFetch`, in `main.tsx` global eingehängt) setzt bei jedem Aufruf auf `/api/…` den Header `X-Auth-Token`. Im Backend prüft `MobileTokenAuthenticationFilter`, dass Header-, Pfad-, Query- und Body-Token (`token` im JSON) übereinstimmen; erlaubte Routen stehen abschließend in `MobileApiPolicy`. Zu viele Fehlversuche → `429` mit `Retry-After`.
- Beim App-Start prüft `syncData()`, ob der Mitarbeiter noch aktiv ist. `401/403/404` oder `aktiv=false` → automatische Abmeldung; `429` → angemeldet bleiben und später erneut abgleichen.

### Arbeitszeit eingerichtet?
- Dashboard und `ZeiterfassungPage` laden `GET /api/zeiterfassung/mein/buchungszeitfenster` (Übergang: `…/buchungszeitfenster/{token}`). Antwort: `fuehrtZeitkonto`, `eingerichtet`, `istGeschaeftsfuehrer`, `kontenGefuehrt`, `hinweis`, `buchungStartZeit`, `buchungEndeZeit`.
- Buchen geht nur, wenn `fuehrtZeitkonto = true` **und** (`eingerichtet = true` oder Geschäftsführer) – siehe `hatEingerichtetesZeitkonto()` in `src/types/zeitkonto.ts`.
- Sonst zeigt das Dashboard „Zeiterfassung derzeit nicht verfügbar“, die Buchungsseite „Keine neue Zeitbuchung möglich“ (mit Knopf „Erneut prüfen“). Die Knöpfe Pause/Tätigkeit/Auftrag/Kategorie und die Kacheln „Abwesenheit beantragen“, „Saldenauswertung“, „Heute gearbeitet“ werden ausgeblendet.
- Das Backend prüft dasselbe bei jedem Start und jeder Pause (`pruefeNeuenStart`): Zeiterfassung ausgeschaltet oder keine gültige Zeitkonto-Version für heute bzw. den Buchungstag → `409 CONFLICT`. Geschäftsführer brauchen keine Zeitkonto-Version.

---

## 1. Neue Buchung starten

**Datei:** `src/pages/ZeiterfassungPage.tsx` – Funktion `handleStartTracking`

### Flow
```
„Zeit erfassen“ → Projekt wählen → Kategorie wählen (oder „Ohne Kategorie fortfahren →“) → Tätigkeit wählen → „Zeiterfassung starten“
```
- Projektliste: `OfflineService.getProjekte()` (`/api/zeiterfassung/projekte?limit=100`, gecacht), abgeschlossene Projekte werden ausgefiltert. Suche über Name, Projektnummer und Kunde.
- Kategorien: `OfflineService.getKategorien(projektId)` (`/api/zeiterfassung/kategorien/{projektId}`).
- Tätigkeiten: `OfflineService.getArbeitsgaenge(token)` (`/api/zeiterfassung/arbeitsgaenge/{token}`, persönliche Liste).

### Online-Modus
```typescript
POST /api/zeiterfassung/start   // Timeout 5 s
Body: {
    token,
    projektId,
    arbeitsgangId,
    produktkategorieId,  // null bei "Ohne Kategorie"
    originalZeit,        // ISO-Zeitpunkt des Tippens
    idempotencyKey       // UUID (createOperationId)
}
```

- **Erfolg:** Session in `localStorage` (`zeiterfassung_active_session`) speichern → Dashboard (`/`)
- **Fehler (Server antwortet mit Fehlerstatus):** Toast mit Server-Fehlertext, **NICHT** offline queuen, auf der Seite bleiben (z. B. „Es läuft bereits eine Buchung. Bitte erst stoppen.“)
- **Netzwerkfehler:** Jeder Fehler, bei dem `fetch` selbst scheitert (Timeout, Funkloch, WLAN ohne Internet), wird offline gespeichert – unabhängig von `navigator.onLine`, das oft „online“ meldet, obwohl kein Server erreichbar ist. Hat der Server dagegen schon geantwortet, wird nichts eingereiht (sonst doppelte Buchung beim Sync).

### Offline-Modus
Wenn `fetch` selbst scheitert (Timeout/`AbortError`, Funkloch, Server nicht erreichbar) – unabhängig von `navigator.onLine`:
```typescript
OfflineService.addPendingEntryWithOperationId('start', {
    token,
    projektId,
    arbeitsgangId,
    produktkategorieId
}, startTime, startOperationId)
```
→ Lokale Session mit `id: 'offline-' + Date.now()` erstellen → Dashboard

### Backend (`StempelService.startZeiterfassung` → `HandyAnstechen`)
- Idempotenz: gleicher `idempotencyKey` → vorhandene Buchung wird zurückgegeben, keine zweite angelegt.
- Pessimistische Sperre auf den Mitarbeiter (`findByLoginTokenAndAktivTrueForUpdate`), danach Prüfung „läuft schon eine Buchung?“.
- Startzeit = `originalZeit` (falls mitgeschickt), sonst jetzt.
- Stundensatz: `ArbeitsgangStundensatz` des aktuellen Jahres, sonst der neueste vorhandene; ohne Stundensatz → Fehler.
- Audit-Eintrag (`ErfassungsQuelle.MOBILE_APP`) und Invalidierung des MonatsSaldo-Caches.

### ⚠️ Potenzielle Probleme
1. Offline-Session hat keine echte ID – wird beim nächsten Abgleich mit `/aktiv` überschrieben.
2. ~~Ein Netzwerkfehler ohne Timeout bei `navigator.onLine = true` wurde nicht gequeued~~ → behoben (12.10.2026).
3. Die Online-Session speichert `kundenName`/`auftragsnummer` nicht lokal; sie erscheinen erst nach dem nächsten Laden von `/aktiv`.

---

## 2. Buchung stoppen (Feierabend)

**Datei:** `src/pages/DashboardPage.tsx` – Funktion `handleStopSession` (Knopf „Gehen (Feierabend)“)

### Online-Modus
```typescript
POST /api/zeiterfassung/stop   // Timeout 3 s
Body: { token, originalZeit, idempotencyKey }
```

### Offline-Modus (Netzfehler, Timeout **oder** Fehlerstatus vom Server)
```typescript
// Dauer der beendeten Arbeit mitspeichern (nur Arbeit, nicht Pause/Abwesenheit)
const stopDuration = isWorkSession && elapsedMinutes > 0 ? elapsedMinutes : undefined
OfflineService.addPendingEntryWithOperationId('stop', { token }, stopTime, stopOperationId, stopDuration)
```
Die App zeigt dann den Hinweis „Feierabend um HH:MM gespeichert, aber noch kein Empfang. Er wird automatisch nachgetragen, sobald du wieder online bist.“

**Danach (immer):** `zeiterfassung_stopped_at` setzen (Stop-Cooldown, siehe Abschnitt 8), `zeiterfassung_active_session` löschen, „Heute gearbeitet“ neu laden.

### Backend (`stopZeiterfassung`)
- Idempotenz über `stopIdempotencyKey`.
- Liegt die Endezeit nicht nach der Startzeit (alter Offline-Stop trifft auf neuere Buchung), wird sie auf Start + 1 Minute korrigiert.
- Keine offene Buchung, aber die Buchung wurde am selben Tag vom Auto-Stop geschlossen (`automatischBeendet = true`)? Dann wird der verspätete Stop **nachgetragen** – nur wenn die echte Endezeit vor der geschätzten liegt (Buchung wird nur verkürzt, nie verlängert). Status in der Antwort: `nachgetragen`.
- Sonst Fehler „Keine aktive Buchung gefunden“ (`400`).

### ⚠️ Potenzielle Probleme
1. Stop ohne aktive Session auf dem Server → `400` beim Sync → Eintrag landet in der Reparatur-Liste (Abschnitt 7).

---

## 3. Pause starten

**Datei:** `src/pages/DashboardPage.tsx` – Funktion `handlePause` (Knopf „Pause“, nur bei Arbeitsbuchungen sichtbar)

### Online-Modus
```typescript
POST /api/zeiterfassung/pause   // Timeout 3 s
Body: { token, originalZeit, idempotencyKey }
```

- **Erfolg:** Server beendet **alle** offenen Buchungen des Mitarbeiters und legt eine `PAUSE`-Buchung ohne Projekt an. Die App zeigt „☕ Pause“.

### Offline-Modus (Netzfehler, Timeout **oder** Fehlerstatus vom Server)
```typescript
OfflineService.addPendingEntryWithOperationId('pause', { token }, pauseTime, pauseOperationId, workDurationMinutes)
```
→ Optimistische Pause-Session; zusätzlich wird `zeiterfassung_start_synced_at` gesetzt, damit die lokale Pause 15 s lang nicht durch die Server-Antwort von `/aktiv` überschrieben wird.

### Doppeltes Tippen
`beginAction()` / `actionLockRef` sperrt Pause, Stop und „Arbeit fortsetzen“, solange eine Aktion läuft. Die Knöpfe sind währenddessen deaktiviert.

---

## 3a. Pause beenden („Arbeit fortsetzen“)

**Datei:** `src/pages/DashboardPage.tsx` – Funktion `handleResumeFromPause`

1. `POST /api/zeiterfassung/stop` beendet die Pause-Buchung (bei Fehler oder offline → `stop` in die Warteschlange).
2. `zeiterfassung_stopped_at` setzen, lokale Session löschen.
3. Weiter zu `/zeiterfassung` – der Mitarbeiter wählt Projekt, Kategorie und Tätigkeit neu.

---

## 4. Tätigkeit wechseln (Quick Switch)

**Datei:** `src/pages/DashboardPage.tsx` – Funktion `handleSwitchArbeitsgang` (Knopf „Tätigkeit“ → Auswahlfenster „Tätigkeit wählen“)

Im Fenster „Tätigkeit wählen“ kann der Handwerker über **„Ändern“** zusätzlich ein anderes Projekt wählen. Dann läuft die neue Buchung auf diesem Projekt; die Kategorie fällt weg, weil Kategorien am Projekt hängen (`projektFuerTaetigkeitswechsel`). Ohne Projektwechsel bleiben Projekt und Kategorie.

### Online-Modus
1. `POST /api/zeiterfassung/stop` (alte Buchung)
2. `POST /api/zeiterfassung/start` (neue Buchung mit neuer Tätigkeit)

```typescript
// Start-Request:
{
    token,
    projektId: ziel.projektId,               // gewähltes Projekt oder das bisherige
    arbeitsgangId: newArbeitsgang.id,
    produktkategorieId: ziel.produktkategorieId  // bleibt nur ohne Projektwechsel
}
```
Schlägt der Start nach erfolgreichem Stop fehl, versucht die App, die alte Buchung neu zu starten, und zeigt die alte Session weiter an.

### Offline-Modus (Netzfehler/Timeout)
```typescript
// Stop nur, wenn der Online-Stop nicht schon geklappt hat (Race-Condition-Fix)
if (!stopRes || !stopRes.ok) {
    OfflineService.addPendingEntryWithOperationId('stop', { token }, stopOperationTime, stopOperationId, stopDuration)
}
OfflineService.addPendingEntryWithOperationId('start', {
    token,
    projektId: ziel.projektId,
    arbeitsgangId,
    produktkategorieId: ziel.produktkategorieId
}, startOperationTime, startOperationId)
```

### ✅ Behobene Probleme
1. ~~`produktkategorieId` war `undefined`~~ → Behoben durch `??` Operator (15.01.2026)
2. ~~„Ändern“ (Projekt) hatte keine Wirkung, die Buchung lief immer auf dem alten Projekt~~ → behoben (12.10.2026)

---

## 5. Kategorie wechseln (Quick Switch)

**Datei:** `src/pages/DashboardPage.tsx` – Funktion `handleSwitchKategorie` (Knopf „Kategorie“ → Auswahlfenster „Kategorie wählen“ mit den Kategorien des aktuellen Projekts; ohne Projekt öffnet sich nichts)

### Online-Modus
1. `POST /api/zeiterfassung/stop`
2. `POST /api/zeiterfassung/start` (gleiche Tätigkeit, neue Kategorie)

```typescript
{
    token,
    projektId: activeSession.projektId,        // ← Projekt bleibt gleich!
    arbeitsgangId: activeSession.arbeitsgangId, // ← Tätigkeit bleibt gleich!
    produktkategorieId: newKategorie.id        // ← Nur Kategorie ändert sich
}
```
Schlägt der Start fehl, versucht die App (wie beim Tätigkeitswechsel) die alte Buchung wiederherzustellen.

### Offline-Modus
Gleich wie beim Tätigkeitswechsel: `stop` (nur wenn der Online-Stop nicht geklappt hat) + `start` in die Warteschlange, optimistische Session mit `id: 'offline-…'`.

---

## 6. Auftrag wechseln

**Datei:** `src/pages/DashboardPage.tsx` – Funktion `handleSwitchProjekt`, danach `src/pages/ZeiterfassungPage.tsx` (`?switching=true`)

### Flow
1. Knopf „Auftrag“ → Navigation zu `/zeiterfassung?switching=true`. Die laufende Buchung wird **noch nicht** gestoppt (Hinweis: „Laufende Buchung bleibt aktiv bis zur neuen Auswahl. Bei Abbruch läuft sie weiter.“).
2. User wählt **alles** neu: Projekt, Kategorie, Tätigkeit.
3. Knopf „Auftrag wechseln“: erst jetzt wird die alte Buchung gestoppt, dann die neue gestartet.

### Online/Offline-Modus
```typescript
POST /api/zeiterfassung/stop   // Timeout 3 s
// Bei Fehler/Timeout:
OfflineService.addPendingEntryWithOperationId('stop', { token }, stopTime, stopOperationId, stopDuration)
// danach Start wie in Abschnitt 1
```
Klappt der neue Start online, ist bewiesen, dass der Server keine aktive Buchung mehr hat – verwaiste Offline-Stops werden mit `OfflineService.removePendingEntriesByType('stop')` entfernt, damit sie später nicht die **neue** Buchung beenden.

---

## 7. Sync-Prozess

**Datei:** `src/services/OfflineService.ts` – Funktionen `syncAll`, `syncPending`, `_syncPendingInternal`

### Auslöser (`App.tsx`)
- App-Start / Anmeldung (`syncData` bzw. `validateAndStoreToken`)
- Browser-Ereignis `online`
- App kommt aus dem Hintergrund (`visibilitychange`) und es gibt wartende Einträge
- Heartbeat alle 30 s, wenn wartende Einträge existieren
- Manuell: Sync-Anzeige im Kopf der Startseite (`NetworkStatusBadge` rechts neben dem Datum; zeigt „Abgleich…“, „Online“, „Offline“ oder „Sync-Fehler“, antippbar bei „Online“ und „Sync-Fehler“) bzw. Knopf „Neu laden“ (Pfeilsymbol) auf der Buchungsseite

### Ablauf
1. Sync-Sperre (`acquireSyncLock`) – es läuft nie mehr als ein Sync gleichzeitig.
2. Erreichbarkeit prüfen: `HEAD /api/zeiterfassung/kategorien` mit 2 s Timeout (`navigator.onLine` allein ist unzuverlässig).
3. Hängengebliebene `inflight`-Einträge wieder auf `pending` setzen.
4. Alle Einträge aus dem IndexedDB-Store `pending` holen und **nach `originalTime` sortieren** (chronologisch!).
5. Für jeden Eintrag:
   - Status `inflight`, `attemptCount + 1`
   - `POST /api/zeiterfassung/{type}` mit `{ ...data, originalZeit, idempotencyKey: entry.id }`
   - Erfolg → aus `pending` löschen
   - 4xx → **in die Reparatur-Liste verschieben** (Store `failed`, mit `httpStatus`, `serverError`, `failedAt`) und aus `pending` löschen
   - 5xx → in `pending` behalten (`lastError`) für den nächsten Versuch
   - Netzwerkfehler → Sync abbrechen, alle restlichen Einträge bleiben für später
6. Danach (nur bei `syncAll`) Stammdaten-Cache auffrischen: Projekte, Kategorien (auch je Projekt), Tätigkeiten (global und persönlich), Kunden, Lieferanten; Zeitpunkt `last_sync` speichern.

### Reparatur-Liste
- Banner auf dem Dashboard: „1 Buchung konnte nicht gespeichert werden“ bzw. „N Buchungen konnten nicht gespeichert werden“ → „Tippe hier, um sie zu prüfen“.
- Fenster „Reparatur“ (`src/components/FailedEntriesModal.tsx`): Der Mitarbeiter soll den Chef ansprechen, damit die Buchung am PC nachgetragen wird. „Verwerfen“ entfernt den Eintrag – dann zählt seine Zeit auch nicht mehr in „Heute gearbeitet“.
- Grundsatz: Der Sync fasst die lokale Session (`zeiterfassung_active_session`) **nie** an – nur Aktionen des Mitarbeiters dürfen sie löschen.

### ⚠️ Potenzielle Probleme
1. **Reihenfolge kritisch!** Stop vor Start muss sein – deshalb Sortierung nach `originalTime`.
2. **Abgelehnter Stop:** Wird ein Stop abgelehnt (Reparatur-Liste), läuft der nachfolgende Start trotzdem; er kann dann mit „Es läuft bereits eine Buchung“ ebenfalls in der Reparatur-Liste landen.
3. **Keine Transaktions-Logik** – ein Stop kann erfolgreich sein, aber der folgende Start scheitern.

---

## 8. Session laden

**Datei:** `src/pages/DashboardPage.tsx` – Funktion `loadActiveSession`

### Ablauf
1. Session sofort aus `localStorage` anzeigen.
2. **Stop-Cooldown:** Wurde in den letzten 15 s gestoppt (`zeiterfassung_stopped_at`), wird die Server-Session ignoriert. Ausnahme: Die lokale Session wurde *nach* dem Stop gestartet (neue Buchung) – dann bleibt sie.
3. **Wenn `pending` Einträge existieren:** lokale Session behalten, KEIN Abgleich mit dem Server.
4. **Start-Cooldown:** Wurde in den letzten 15 s ein Start synchronisiert (`zeiterfassung_start_synced_at`), lokale Session behalten.
5. Sonst: `GET /api/zeiterfassung/aktiv/{token}` (Timeout 2 s).
   - Server hat eine aktive Buchung → `localStorage` und Anzeige übernehmen (inkl. `produktkategorieId/Name`, `kundenName`, `auftragsnummer`, `typ`).
   - Server hat keine → lokale Session löschen, **außer** sie ist jünger als 15 s (Frisch-Guard gegen verzögerte Server-Antworten).
   - Server nicht erreichbar → lokale Session behalten.

### ⚠️ Potenzielle Probleme
1. Sync-Zustand kann veraltet sein – die lokale Session weicht vom Server ab, solange Einträge warten.

---

## 9. „Heute gearbeitet“

**Datei:** `src/pages/DashboardPage.tsx` – Funktion `loadHeuteGearbeitet`

```
Heute gearbeitet = Server-Minuten (abgeschlossene Buchungen, GET /api/zeiterfassung/heute/{token}, gecacht)
                 + ungesyncte Stop/Pause-Minuten (pending + Reparatur-Liste, nur heutiger Tag in Geräte-Zeitzone)
                 + laufende Arbeits-Session (live)
```
- Der Server zählt die laufende Buchung **nicht** mit, sondern liefert `aktiveBuchungStartZeit` – so gibt es keine Doppelzählung.
- Pausen und Abwesenheiten zählen nicht.
- Antippen der Kachel öffnet „Tagesbuchungen“ (`/tagesbuchungen`), die Server-Buchungen und noch wartende Offline-Buchungen zusammen zeigt.

---

## 10. Automatisches Beenden (Server)

**Datei:** `src/main/java/.../service/ZeitbuchungAutoStopService.java` (läuft alle 5 Minuten)

- Buchungszeitfenster der am Buchungstag gültigen Zeitkonto-Version überschritten (`buchungEndeZeit`) → Buchung endet zu dieser Uhrzeit.
- Ohne Zeitfenster: Buchung läuft über Mitternacht → Ende 23:59 des Starttags.
- Solche Buchungen bekommen `automatischBeendet = true` (Audit-Quelle `SYSTEM`), erscheinen in der Benachrichtigungs-Glocke am PC als Prüffall und dürfen durch einen verspäteten Feierabend-Stop vom Handy noch verkürzt werden (Abschnitt 2).
- Der Auto-Stop verdrängt bewusst keine anderen Einträge. Überlappt die geschätzte Endezeit andere Buchungen, zählen Stunden doppelt; die Glocke sagt das dazu („Kein Feierabend gestempelt, automatisch auf 20:00 Uhr gesetzt. Überschneidet sich mit einem anderen Eintrag.“) und markiert im Zeitkalender die Buchung samt allen, die ihren Zeitraum überlappen (`ZeitenBenachrichtigungen`).

---

## 11. Handy gewinnt: Überschneidungen mit Büro-Einträgen (Server)

**Dateien:** `service/ZeitbuchungUeberschneidungService.java`, Texte in `service/ueberschneidung/UeberschneidungAnzeige.java`, festgehaltene Handy-Zeiten in `service/ueberschneidung/UeberschneidungHandyZeiten.java`, Glocke in `service/benachrichtigung/ZeitenBenachrichtigungen.java`.

- Kommt eine (oft offline gestempelte) Handy-Buchung an, weichen Büro-Einträge, die ihre Zeit überlappen: kürzen, teilen oder stornieren, jeweils mit GoBD-Protokoll. Dazu entsteht je Büro-Eintrag eine Meldung (`zeitbuchung_ueberschneidung`) für die Glocke am PC, die Nachrichten der Handy-App und einen Push.
- Je Meldung hält der Server jede Handy-Buchung fest, die Vorrang hatte (`zeitbuchung_ueberschneidung_handy_zeit`, V449): Art (Arbeit/Pause), von, bis – Stand beim Auflösen, nicht live. Ändert das Büro die Handy-Buchung später, zeigt die Meldung weiter, was das Handy damals geschickt hat. Beim Anstechen steht sie mit offenem Ende drin („Arbeit ab 07:00“), das Ende kommt mit dem Stop/Wechsel. Der vorläufige Ein-Minuten-Zeitraum beim Anstechen wird nie festgehalten.
- Text am PC: „Vom Handy: Arbeit 11:27–12:00, Pause 12:00–13:34. Büro-Eintrag „Pause“ 12:00–13:00 wurde deshalb entfernt.“ bzw. „… → jetzt 10:30–11:27.“; am Handy „Deine Handy-Zeiten: …“. Höchstens drei Handy-Zeiten, danach „und 2 weitere“. Altmeldungen ohne festgehaltene Zeiten nennen die gemerkte Spanne („Vom Handy: 11:27–13:34.“).
- „Zeiten prüfen“ an der Meldung (Seite „Benachrichtigungen“) und ein Klick auf sie in der Glocke führen zum Tag im Zeitkalender und markieren Büro-Eintrag, abgeteilten Rest und die Handy-Buchungen, soweit es sie noch gibt (`ZeitkalenderLink`, siehe `API_REFERENZ.md` → NotificationController).
- **Tageswechsel:** Beim Anstechen weichen auch im Büro gestartete, noch laufende Einträge, die nach der Handy-Zeit begonnen haben – aber nur vom selben Kalendertag. Kommt ein Offline-Stempel vom Vortag erst heute an, bleibt ein heute im Büro gestarteter Eintrag stehen; der Server lehnt die Handy-Buchung mit `409` ab („Diese Buchung vom 18.11.2026 kam verspätet an. Im Büro läuft gerade schon ein Eintrag. Bitte im Büro nachtragen lassen.“), das Handy legt sie in die Reparatur-Liste (Abschnitt 7).
- **Sekunden vom Handy, HH:mm am PC:** Trägt das Büro in der Tageserfassung etwas nach oder ändert Zeiten, schließt der Server Überlappungen unter einer Minute zur Nachbarbuchung beim Speichern (`service/zeitbuchung/ZeitenAnschluss`, Regeln in `API_REFERENZ.md` → ZeitbuchungController). Handy-Buchungen daneben ändern sich dadurch nie, eine Meldung in der Glocke entsteht nicht. Alte Überlappungen bleiben, bis jemand die Zeit der Buchung am PC neu speichert.

---

## Weitere Zeiterfassungs-Seiten der App

| Kachel / Knopf | Route | Inhalt |
|----------------|-------|--------|
| „Abwesenheit beantragen“ | `/urlaub` (auch `/abwesenheit`, `/zeitausgleich` → `/urlaub?typ=ZEITAUSGLEICH`) | Antrag für Urlaub, Krankheit, Fortbildung oder Zeitausgleich (`POST /api/urlaub/antraege`; am PC dasselbe unter „Urlaubsanträge“ → „Meine Anträge“, `/api/mein-urlaub`, mit denselben Regeln). Eigene Anträge zeigt `GET /api/mein-urlaub/antraege` (alle Stände, auch vergangene, Filter `status`); zurückgezogen wird über `POST /api/mein-urlaub/antraege/{id}/zurueckziehen`: offene sofort, genehmigte nur als Anfrage an die Admins, bis dahin bleiben Tage und Resturlaub unverändert. Wie die Anfrage ausging, steht in `…/neue-entscheidungen` (`rueckzugErgebnis`) und kommt als Push; Zeitausgleich ist für Geschäftsführer nicht wählbar. Ein genehmigter Zeitausgleich schreibt keine Stunden gut: Der Tag zählt mit dem Soll als Minus und baut so Überstunden ab (Stundenkonto, Kalender, Mitarbeiter-Bericht; Details `MONATS_SALDO_CACHING.md` 3.3). Bemerkung kann per Mikrofon diktiert werden (Spracheingabe). |
| „Saldenauswertung“ | `/salden` | Urlaubstage, Monatssaldo, Gesamtsaldo, Feiertage (`GET /api/zeiterfassung/saldo/{token}`) |
| „Heute gearbeitet“ | `/tagesbuchungen` | Buchungen eines Tages (online + offline) |
| Zahnrad oben rechts | `/einstellungen` | Erlaubnisse für Benachrichtigungen, Mikrofon (Diktieren) und Kamera |

Auf dem Dashboard erscheinen außerdem nur lesend:
- **Langzeitkrankmeldung** (`GET /api/zeiterfassung/langzeitkrankmeldung/{token}`): Karte „{Phase} — seit TT.MM.JJJJ“ bzw. bei Wiedereingliederung „… — heute X Stunden geplant“. Angelegt, gesehen und geändert wird die Meldung nur am PC und nur von Admins (Zeiterfassung → Lange Krankheit); in der App sieht jeder nur seine eigene Phase. Wer während einer langen Krankheit einen Tag krank gebucht bekommt (Antrag genehmigt oder direkt eingetragen), dessen Tag zählt sofort zur Phase dieses Tages; ändert, beendet oder nimmt ein Admin die Meldung zurück, werden die gebuchten Tage neu zugeordnet.
- **Lange Krankheit: Krankheitstage und Urlaub** (`service/langzeitkrankmeldung/`)
  - **Krankheitstage trägt das Programm selbst ein** (`KrankheitstageEintragen`): beim Speichern ab dem ersten Krankheitstag, danach stündlich (`KrankheitstagePlaner`) jeden Arbeitstag bis einschließlich heute, nie im Voraus. Stunden = Tagessoll minus schon gearbeitete Stunden; am halben Feiertag (z. B. Heiligabend) zählt nur die Hälfte, die zu arbeiten wäre, der Tag geht also auf 0 auf. Voll gearbeitete Tage, freie Tage und ganze Feiertage bekommen keinen Eintrag, ebenso Tage mit einer anderen Abwesenheit, Tage der Wiedereingliederung und abgeschlossene Monate. Endet die Wiedereingliederung an einem festen Tag, trägt das Programm danach nichts mehr ein, bis das Büro die nächste Phase anlegt. Ohne hinterlegte Arbeitszeit (z. B. Geschäftsführer) passiert nichts. Wer am letzten bearbeiteten Tag noch gestempelt hat, dessen Stunden rechnet der nächste Lauf nach. Am Tag steht als Notiz nur „Automatisch eingetragen“ bzw. „Krankheit statt Urlaub“, denn Kollegen ohne Admin-Rechte sehen sie auch.
  - **Bekannte Grenze:** Nachgerechnet wird nur der zuletzt bearbeitete Tag. Trägt jemand später, etwa eine Woche danach, Arbeitszeit an einem automatischen Krankheitstag nach, stehen Arbeit und volle Krankheit am selben Tag, bis die Meldung wieder gespeichert wird. Bei von Hand gebuchten Krankheitstagen rechnet das Programm nie nach, dort muss das Büro den Tag löschen und neu buchen.
  - **Passt ein Tag nicht mehr** (früheres Ende, zurückgenommen, Wiedereingliederung), löscht das Programm ihn wieder, aber nur, was es selbst eingetragen hat. Liegt er in einem abgeschlossenen Monat, kommt eine Meldung und nichts wird geändert. Löscht das Büro einen automatischen Tag, trägt der stündliche Lauf ihn nicht erneut ein, erst das nächste Speichern der Meldung.
  - **Fällt ein anderer Eintrag in der langen Krankheit weg** (Antrag storniert, Rückzug genehmigt, Urlaubstag von Hand gelöscht), wird der Tag sofort Krankheitstag (`KrankheitstageEintragen.nachStorno`/`fuelleFreie`). Das gilt nur für die Tage dieses Eintrags, nur soweit die Meldung schon eingetragen ist und nie in abgeschlossenen Monaten. Kommt durch das Storno eines Krankheitsantrags Urlaub zurück, bleibt der Tag krank, wenn auch für die lange Krankheit das Attest bestätigt ist.
  - **Meldungen von vor der Einführung** (V481, `krankheitstage_ab`): erst ab dem Tag der Einführung, vergangene Stundenkonten bleiben.
  - **Urlaub in der Krankheit** (`UrlaubBeiKrankheit`): bleibt Urlaub, bis ein Admin das Attest bestätigt. Dann werden die Tage bis heute Krankheitstage und der Resturlaub steigt; späterer Urlaub in derselben Krankheit folgt von selbst am jeweiligen Tag. Der Urlaubsantrag bleibt genehmigt. Endet die Krankheit doch früher oder wird sie zurückgenommen, stehen die Tage wieder genau so da wie vorher (Stunden, Notiz, halber Urlaubstag; auch ein halber Krankheitstag daneben), außer der Urlaubsantrag wurde inzwischen storniert, dann kommt der Urlaub nicht zurück. Dasselbe gilt für einen Krankheitsantrag im genehmigten Urlaub, wenn der Admin beim Genehmigen das Attest bestätigt. Jeder Tag merkt sich, wer den Urlaub ersetzt hat: Nur das Storno dieses Antrags bzw. nur die lange Krankheit gibt ihn zurück.
  - **Vorschlag nach vier Wochen** (`KrankheitVorschlaege`, auch Glocke): 28 Kalendertage vom Beginn bis zum letzten Krankheitstag. Ein Arbeitstag ohne Krankheit mittendrin unterbricht, freie Tage und Feiertage (auch halbe) nicht. Die letzten bis zu 7 Kalendertage bis heute dürfen noch fehlen, solange dort weder gestempelt noch eine andere Abwesenheit eingetragen ist.
- **Urlaubsverfall** (`GET /api/zeiterfassung/urlaubsverfall/{token}`): Warnung „Urlaubsverfall beachten!“, wenn Resturlaub aus dem Vorjahr am 01.02. verfällt.

---

## Datenfluss-Diagramm

```
┌──────────────────┐      ┌─────────────────┐      ┌──────────────────┐
│ ZeiterfassungPage│ ────▶│   DashboardPage │ ────▶│  OfflineService  │
│                  │      │                 │      │                  │
│ - Projekt        │      │ - Stop          │      │ - IndexedDB      │
│ - Kategorie      │      │ - Pause         │      │   zeiterfassung-db│
│ - Tätigkeit      │      │ - Fortsetzen    │      │ - pending        │
│ - Start          │      │ - Tätigkeit ▵   │      │ - failed (Repar.)│
│ - Auftrag wechs. │      │ - Kategorie ▵   │      │ - master_data    │
└──────────────────┘      │ - Auftrag ▵     │      │ - Sync           │
                          └─────────────────┘      └──────────────────┘
                                  │
                                  ▼
                          ┌──────────────────────────┐
                          │ localStorage             │
                          │                          │
                          │ - zeiterfassung_token    │
                          │ - zeiterfassung_mitarbeiter│
                          │ - …_active_session       │
                          │ - …_stopped_at           │
                          │ - …_start_synced_at      │
                          └──────────────────────────┘
```

---

## Changelog

| Datum | Änderung |
|-------|----------|
| 15.01.2026 | Fix Backend: `produktkategorieId` + `produktkategorieName` fehlen in `/api/zeiterfassung/aktiv/{token}` Response. Hinzugefügt in `ZeiterfassungApiService.getAktiveBuchung()`. |
| 15.01.2026 | Fix Frontend: `produktkategorieId` bei Tätigkeitswechsel - `??` statt `\|\|` für undefined-Handling. |
| 12.10.2026 | Doku an den Code angeglichen: `originalZeit` + `idempotencyKey`, Reparatur-Liste statt stillem Löschen bei 4xx, Erreichbarkeitsprüfung, Stop-/Start-Cooldown und Frisch-Guard, „Arbeit fortsetzen“, Auftragswechsel erst beim Bestätigen, Zeitkonto-Prüfung, `X-Auth-Token`, Auto-Stop mit Nachtrag, weitere Seiten. |
| 12.10.2026 | Fix Frontend: Tätigkeitswechsel nutzt das über „Ändern“ gewählte Projekt (Online und Offline), Kategorie fällt beim Projektwechsel weg. |
| 12.10.2026 | Fix Frontend: Neue Buchung wird bei jedem Netzwerkfehler von `fetch` offline gespeichert, nicht nur bei Timeout oder `navigator.onLine = false`. |
| 08.12.2026 | Umbau ohne Verhaltensänderung (Issue #452): `ZeiterfassungApiService` aufgeteilt in `StempelService`, `ZeiterfassungSaldoService`, `HandyBuchungenAnzeige`, `ZeiterfassungAuswahlService`, `Buchungszeitfenster` und Helfer (siehe Kopf). Idempotenz, Zeilensperre, Transaktionen und Audit unverändert. Ältere Einträge nennen noch den alten Klassennamen. |
| 22.11.2026 | Handy gewinnt (Abschnitt 11): Meldungen nennen jede Handy-Buchung einzeln, Glocke verlinkt auf den Tag mit markierten Buchungen, verspätete Buchung vom Vortag storniert keinen heute laufenden Büro-Eintrag mehr (409). Auto-Stop-Meldung nennt Überschneidungen (Abschnitt 10). |
| 27.12.2026 | Nachtragen und Ändern am PC schließen Überlappungen unter einer Minute, die durch Handy-Sekunden und HH:mm am PC entstanden (Abschnitt 11). |
