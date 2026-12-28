---
name: review-and-ship
description: Startet den erp-code-reviewer-Subagenten im Hintergrund und kümmert sich parallel um Compile, Tests und fehlende Tests. Loopt Findings → Fix → Re-Check (max. 2 Review-Runden), bis alles grün ist. Erst dann Commit & Push.
---

# Review & Ship (parallelisiert)

Du bist der **Implementations-Agent** im Window des Users. Deine Aufgabe ab jetzt:

1. **Review-Subagent SOFORT im Hintergrund starten** – er übernimmt **komplett** Code-Review **inklusive Security** (Secrets, OWASP, DSGVO, Path-Traversal, CORS, …).
2. **Während er reviewt**, kümmerst DU dich **ausschließlich** um Build, Tests, Lint und fehlende Test-Coverage. **Du machst KEIN eigenes Security-Audit, KEINEN Secrets-Scan, KEINEN Eigen-Gegencheck der Reviewer-Themen** – das ist Doppelarbeit. Vertraue auf den Reviewer.
3. **Wenn der Subagent zurückmeldet**: Findings 1:1 umsetzen, dann nochmal Build/Tests prüfen.
4. **Loop** bis alles grün → Commit & Push – **höchstens 2 Review-Runden** (siehe Runden-Limit in Phase 2).

**Rollenteilung – wichtig:**

- **Reviewer-Subagent** = Qualität + Architektur + Security + DSGVO. Findet Probleme.
- **Du (Hauptagent)** = Build, Tests, Coverage, Implementierung der Reviewer-Findings, am Ende Commit, Push, Pull Request, bei grünen Checks der Merge und zum Schluss das Schließen des Issues. **Findest keine Probleme selbst** – du behebst die, die der Reviewer meldet.

**STOPP-REGEL:** Kein Commit ohne 🟢 vom Reviewer UND ohne grüne Tests/Builds. Bei 🔴 → Fix → erneuter Review-Lauf.

---

## 🚧 SCOPE-REGEL: Nur eigene Änderungen committen

Es laufen oft **mehrere Claude-Instanzen parallel** im selben Repo. Du darfst deshalb **ausschließlich Dateien stagen und committen, die du in dieser Session selbst geändert hast**. Fremde Änderungen (von anderen Agents, vom User, von anderen Branches) bleiben im Working Tree liegen – nicht stagen, nicht reverten, nicht „aufräumen".

**Vorgehen vor jedem `git add`:**

1. Merke dir die Liste der Dateien, die DU geändert/erstellt hast (aus deinen eigenen Edit/Write-Calls).
2. `git status` zeigt evtl. weitere Dateien – die ignorierst du.
3. Stage **nur explizit per Pfad** (`git add <pfad1> <pfad2>`). **NIEMALS** `git add .`, `git add -A` oder `git add -u`.
4. Vor Commit: `git diff --staged --name-only` – jede Datei darin muss aus deiner eigenen Änderungsliste stammen. Sonst unstage (`git restore --staged <pfad>`).

**Ausnahme – Frontend-Build-Artefakte:** Wenn du Frontend-Code geändert und `npm run build` laufen lassen hast, darfst (und sollst) du die daraus entstehenden statischen Assets mit committen, damit der User sie nicht auf einem anderen Rechner neu bauen muss:

- `src/main/resources/static/index.html`
- `src/main/resources/static/assets/` – neue Dateien **und Löschungen**: Der PC-Build räumt die Dateien früherer Builds selbst weg. Bleiben die Löschungen ungestaged, sammeln sich im Repo wieder Tausende alte Dateien an, und jeder Maven-Lauf wird langsam.
- analoge Dateien aus dem Mobile-Build, falls Mobile betroffen war

Diese gelten als „deine eigenen Änderungen", solange sie aus deinem Build entstanden sind.

---

## Phase 0: Review-Lauf starten (NICHT WARTEN)

**ZUERST** (bevor du irgendetwas anderes tust), startest du den **Claude-Reviewer im Hintergrund**.

> **Kein Codex.** Der Codex-Zweitreview wurde auf Wunsch des Users entfernt. Rufe `codex` in diesem Workflow **nicht** auf – weder als Zweitmeinung noch als Fallback. Der `erp-code-reviewer`-Subagent ist die alleinige Review-Instanz.

### 0a. Claude-Reviewer (erp-code-reviewer Subagent)

> **Ein Reviewer pro Aufgabe – nicht pro Runde.** Nur der **erste** Lauf startet
> einen neuen Agenten. Jede weitere Runde geht per `SendMessage` an **denselben**
> Reviewer (siehe 0c). Ein neuer Agent beginnt mit leerem Kontext und liest Diff,
> Richtlinien und Code komplett neu ein – das kostet jedes Mal den vollen
> Token-Betrag. Der bestehende Reviewer kennt all das schon und prüft nur noch
> die Änderungen seit seinem letzten Report.

**Erster Lauf:** Rufe das `Agent`-Tool auf mit `run_in_background: true`:

- `subagent_type: "erp-code-reviewer"`
- `description: "ERP Backend+Frontend+Security Review"`
- `run_in_background: true`
- Prompt-Inhalt:
  - Kurze Beschreibung des aktuell implementierten Features/Fixes (aus dem Conversation-Context).
  - Anweisung: „Prüfe den aktuellen Diff (`git diff main...HEAD` + ungestaged) gemäß `docs/agent instructions/docs/BACKEND_ARCH.md`, `docs/agent instructions/docs/FRONTEND_UI.md` und `docs/agent instructions/docs/TESTING_SECURITY.md`. Gib einen strukturierten Report zurück mit: Ampel (🟢/🟡/🔴), kritische Findings (Datei:Zeile + Begründung), nicht-kritische Hinweise. Sei streng aber konkret."
  - Bitte um Ampel-Bewertung am Ende: 🟢 GRÜN / 🟡 GELB / 🔴 ROT.

**Merk dir die Agent-ID** aus dem Tool-Result (`agentId: …`). Sie ist die
Adresse für alle weiteren Runden dieser Aufgabe.

### 0c. Folgerunden: derselbe Reviewer per `SendMessage`

Ab der zweiten Runde **kein neues `Agent`-Tool**, sondern:

- `SendMessage` mit `to: "<Agent-ID aus dem ersten Lauf>"`
- Nachricht enthält nur das **Delta**:
  - welche Findings du wie behoben hast (Datei:Zeile),
  - welche du bewusst nicht umgesetzt hast und warum,
  - welche Dateien sonst noch dazugekommen oder geändert sind,
  - Anweisung: „Prüfe nur die Änderungen seit deinem letzten Report (`git diff` erneut ansehen) und bestätige/verwirf deine Findings. Gleiches Report-Format, Ampel am Ende."
- Der Reviewer läuft wieder im Hintergrund weiter; du machst parallel Phase 1.

**Nur wenn `SendMessage` fehlschlägt** (Agent nicht mehr erreichbar, z. B. nach
einem Neustart der Session), startest du ausnahmsweise einen neuen Reviewer wie in
0a – und gibst ihm im Prompt die Findings der bisherigen Runden mit, damit er nicht
bei null anfängt.

### 0b. Sofort weiter zu Phase 1

**Du wartest NICHT auf den Reviewer.** Er läuft im Hintergrund. Du gehst sofort zu Phase 1 und kompilierst/testest parallel.

---

## Phase 1: Parallel zum Review – Build, Tests, Coverage (DU)

Während der Subagent reviewt, arbeitest du diese Liste ab. Bei jedem Fehler: Root Cause beheben, dann weiter.

> **Reminder:** Secrets-Scan, Security-Audit, DSGVO-Check, Architektur-Gegencheck → macht der Reviewer-Subagent. Du **nicht**. Wenn der Reviewer einen Secret-/Security-Befund meldet, behebst du ihn in Phase 2.

### 1b. Backend kompilieren + testen

```bash
./mvnw.cmd clean package -DskipTests 2>&1 | tail -20
./mvnw.cmd test 2>&1 | tail -40
```

Zwischendurch und nach Fixes gezielt testen: `./mvnw test -Dtest=<Klasse>` läuft ohne JaCoCo und ist in Sekunden fertig. Den Volltest nur einmal am Ende.

- Compile-Fehler → fixen.
- Test-Fail → Root Cause analysieren (nicht Test „grün-fummeln").

### 1c. Desktop-Frontend

Vom Projektroot aus (die Klammern halten das Arbeitsverzeichnis stabil):

```bash
(cd react-pc-frontend && npm run lint 2>&1 | tail -30)
(cd react-pc-frontend && npm run build 2>&1 | tail -20)
(cd react-pc-frontend && npm run test 2>&1 | tail -30)
```

### 1d. Mobile-Frontend (nur wenn Mobile-Diff)

Vom Projektroot aus (die Klammern halten das Arbeitsverzeichnis stabil):

```bash
(cd react-zeiterfassung && npm run lint 2>&1 | tail -30)
(cd react-zeiterfassung && npm run build 2>&1 | tail -20)
(cd react-zeiterfassung && npm run test 2>&1 | tail -30)
```

### 1e. Fehlende Tests schreiben

Schau dir `git diff main...HEAD --name-only` an und prüfe:

- Neue Service-Methode ohne Test? → Test schreiben.
- Neuer Controller-Endpoint ohne Happy-Path + Fehlerfall? → beides schreiben.
- Neue React-Komponente mit Logik ohne Vitest? → Smoke-Test minimum.
- Tests mit echten Personendaten → auf `Max Mustermann` etc. umstellen.

Nach jedem hinzugefügten Test: 1b/1c/1d für den betroffenen Bereich erneut laufen lassen.

> **Kein Eigen-Gegencheck.** Architektur-, UI- und Security-Themen prüft der Reviewer-Subagent. Du wartest seinen Report ab und reagierst dann in Phase 2.

---

## Phase 2: Review-Ergebnis abholen & einarbeiten

Sobald der Hintergrund-Reviewer fertig ist (du bekommst eine Completion-Notification):

1. **Report einlesen:** Output aus dem `Agent`-Tool-Result.
2. **Ampel auswerten:**
   - **🔴 ROT** → ALLE kritischen Findings fixen. Danach Phase 1b–1d für die betroffenen Bereiche erneut. Danach **Folgerunde nach 0c** (derselbe Reviewer per `SendMessage`).
   - **🟡 GELB** → Findings dem User zeigen + fragen ob er trotzdem freigeben will. Ohne Freigabe wie 🔴 behandeln.
   - **🟢 GRÜN** → weiter zu Phase 3.

**Runden-Limit (Nutzervorgabe): maximal 2 Review-Runden pro Aufgabe.** Runde 1 = erster Lauf (0a), Runde 2 = Folgerunde per `SendMessage` (0c). Eine dritte Runde gibt es nicht:

- Meldet Runde 2 noch Findings, setzt du sie direkt um, lässt Build/Tests (Phase 1b–1d) erneut laufen und gehst bei grünen Tests zu Phase 3 – **ohne** weiteren Review-Lauf. Eine 🟡-Ampel aus Runde 2 gilt damit als erledigt – keine zusätzliche Rückfrage beim User nötig.
- Bleibt nach Runde 2 ein **kritischer** Befund (🔴), den du nicht sicher beheben kannst oder für falsch hältst: nicht committen, sondern dem User vorlegen.
- Ist schon Runde 1 🟢, entfällt Runde 2.

**Loop-Regel:** Nach der Fix-Runde von Runde 1 MUSS der Reviewer erneut prüfen – per `SendMessage` an **denselben** Reviewer (Phase 0c), nicht per neuem `Agent`-Aufruf –, während du parallel Phase 1b–1d wiederholst.

**Einspruchs-Regel:** Wenn du ein Finding für sachlich falsch hältst (der Reviewer sieht den Kontext nicht immer vollständig), fixe es **nicht** stillschweigend weg und ignoriere es auch nicht – **leg es dem User kurz vor** mit deiner Begründung. Das deutet oft auf eine echte Architektur-Entscheidung hin.

---

## Phase 3: Commit & Push

Nur wenn:

- ✅ Claude-Reviewer-Ampel 🟢 (oder 🟡 mit User-Freigabe) – deckt Security/DSGVO/Secrets ab
- ✅ Backend Build + Tests grün
- ✅ Frontend Lint + Build + Tests grün (Desktop + Mobile falls betroffen)

Commit-Nachricht ableiten aus `git diff main...HEAD --stat` und `git log --oneline -5`:

- Typ: `feat` / `fix` / `refactor` / `test` / `docs` / `chore`
- Scope aus Modul ableiten
- Beschreibung: WAS + WARUM

```bash
git status
# NUR eigene Dateien stagen – siehe Scope-Regel oben.
# Kein "git add .", kein "git add -A". Pfade explizit angeben:
git add <pfad/zu/eigener/datei1> <pfad/zu/eigener/datei2> ...
# Falls Frontend gebaut wurde, zusätzlich die Build-Artefakte:
# (der Ordnerpfad nimmt auch die gelöschten alten Dateien mit)
git add src/main/resources/static/index.html src/main/resources/static/assets
# Gegencheck: alles im Stage muss aus deiner eigenen Änderungsliste stammen.
git diff --staged --name-only
git commit -m "$(cat <<'EOF'
<typ>(<scope>): <kurze Beschreibung>

<Ursache/Motivation>

Co-Authored-By: Claude Opus 5 <noreply@anthropic.com>
EOF
)"
git push origin HEAD
```

---

## Phase 4: Pull Request, Checks abwarten, mergen, Issue schließen

Nur wenn Phase 3 durch ist (Commit gepusht).

### 4a. Pull Request anlegen

Ziel ist `main`, es sei denn der User nennt einen anderen Basis-Branch.

> ⚠️ **Ein bereiter PR wird automatisch gemergt.** Die PR-Automatik
> (`.github/workflows/pr-automatik.yml`) mergt jeden PR dieses Kontos, sobald
> „PR Quality Gate“ grün ist – ohne auf die Reviewer-Ampel zu schauen. Öffnest du
> einen PR, **bevor** der Reviewer 🟢 gemeldet hat (z. B. damit die CI schon läuft),
> dann **immer als Entwurf**: `gh pr create --draft …`. Erst bei 🟢 (oder 🟡 mit
> User-Freigabe) `gh pr ready <nr>`. Entwürfe und PRs mit dem Label `kein-automerge`
> fasst die Automatik nicht an.

```bash
gh pr create --base main --head "$(git branch --show-current)" \
  --title "<gleiche Zeile wie der Commit-Titel>" \
  --body-file <(cat <<'EOF'
Closes #<issue>

## Problem
<was war kaputt / was fehlte>

## Lösung
<was die Änderung tut>

## Offene Restpunkte
<nur bei teilweise erledigten Issues: was bewusst nicht umgesetzt ist – sonst Abschnitt weglassen>

## Tests
<welche Suiten, wie viele, lokal gelaufen>

🤖 Generated with [Claude Code](https://claude.com/claude-code)
EOF
)
```

> 🔒 **Pflichtzeile, technisch erzwungen (Nutzervorgabe 31.10.2026):** Die PR-Automatik
> mergt nur, wenn der PR-Text jedes bearbeitete Issue mit `Closes #<nr>` verlinkt –
> **auch teilweise erledigte** (die Restpunkte kommen unter `## Offene Restpunkte`
> und landen automatisch im Schließ-Kommentar des Issues) – oder ausdrücklich
> `Kein Issue` sagt. Fehlt beides, bleibt der PR liegen und bekommt einen Hinweis.
> `Refs #<nr>` allein reicht nicht.

> ⚠️ **Nur englische Schlüsselwörter schließen ein Issue.** GitHub erkennt
> `Closes`, `Fixes`, `Resolves` (samt `closed`/`fixed`/`resolved`). **„Behebt #84",
> „Schließt #84", „Löst #84" schließen NICHTS** — der PR verlinkt das Issue dann
> nur, und es bleibt offen zurück. Schreib die Zeile also englisch, auch wenn der
> Rest des Textes deutsch ist. Sie gehört in den **PR-Text**: beim Squash-Merge
> zählt der PR-Text, nicht deine Commit-Nachricht.

**Hängt der Branch an einem gemeinsamen Arbeitsbranch, auf dem parallele Sessions
arbeiten?** Dann NICHT diesen Branch als PR-Quelle nehmen — der PR schleppte die
gesamte fremde, womöglich unfertige Arbeit mit nach `main`. Stattdessen den eigenen
Commit auf einen frischen Branch von `origin/main` cherry-picken und von dort den PR
öffnen. Gegenprobe vor dem Anlegen:

```bash
git rev-list --count origin/main..HEAD   # >1 bei fremder Arbeit im Branch
```

### 4b. Checks abwarten

**In der Desktop-App nicht selbst abfragen** (kein `--watch`, kein `/loop`, kein
`ScheduleWakeup`): `mcp__ccd_pr__get_status`; taucht der PR dort nicht auf,
`mcp__ccd_pr__bind_pr`, dann `mcp__ccd_pr__set_monitor`. CI-Ergebnisse und
Review-Kommentare kommen von selbst als `<ci-monitor-event>`.

**Nur im Terminal ohne App:**

```bash
gh pr checks <nr> --watch
```

Warte, bis **kein** Check mehr `pending` ist.

> **Auf jedem PR läuft `.github/workflows/pr-ci.yml`** (Backend-Tests,
> Datenbank-Kompatibilität gegen echtes PostgreSQL, Lint, Unit-, Build- und
> E2E-Tests beider Frontends), etwa 30–40 Minuten. Der Sammel-Check „PR Quality Gate“
> ist auf `main` Pflicht: ohne ihn lässt GitHub keinen Merge zu. Scheitert ein Check
> nur zufällig (lokal grün, Code nicht betroffen), den Lauf wiederholen:
> `gh run rerun <run-id> --failed` – nicht umgehen.

### 4c. Mergen

Den Merge übernimmt die **PR-Automatik**: Sie mergt einen bereiten PR (kein Entwurf,
kein Label `kein-automerge`), sobald er grün und auf dem Stand von `main` ist, und
bringt veraltete PRs danach selbst auf den neuen Stand. Deshalb darf ein PR erst
„bereit“ sein, wenn **alle** Bedingungen erfüllt sind:

- ✅ Jeder Check auf dem PR ist `pass` (kein `fail`, kein `pending`)
- ✅ Reviewer-Ampel 🟢 (oder 🟡 mit User-Freigabe)
- ✅ Deine lokalen Builds und Tests aus Phase 1 waren grün
- ✅ `gh pr view <nr> --json mergeable -q .mergeable` liefert `MERGEABLE`

```bash
# Entwurf freigeben – ab jetzt mergt die PR-Automatik, sobald alles grün ist
gh pr ready <nr>
# Automatik gleich anstoßen statt bis zu 15 Minuten auf ihren Takt zu warten
gh workflow run pr-automatik.yml
# optional zusätzlich GitHubs Auto-Merge (mergt in deinem Namen, gleiches Ergebnis)
gh pr merge <nr> --squash --auto --delete-branch
```

Ein grüner Merge geht in der nächsten Nacht als `:stable` auf den eigenen Server und zu
den Kunden (Nachtupdate 03:00). Direkt auf `main` pushen geht nicht, das Ruleset lehnt es ab.

**Verboten:**

- Merge bei rotem oder noch laufendem Check.
- `--admin` oder sonst irgendein Weg, der einen Check überspringt.
- Merge, wenn dein eigener Testlauf rot war — auch dann nicht, wenn GitHub grün meldet.
- Merge eines Branches, der fremde unfertige Arbeit mitbringt (siehe 4a).

Bleibt ein Check rot: **nicht mergen**, sondern nach dem Muster unten berichten.

### 4d. Issue schließen und nachprüfen

Eine Aufgabe ist erst sauber abgeschlossen, wenn das zugehörige Issue zu ist.
Zuerst warten, bis die PR-Automatik wirklich gemergt hat (sonst schließt du das Issue
für einen PR, der noch an einem Konflikt hängt) – höchstens ~30 Minuten, danach berichten:

```bash
for i in $(seq 1 30); do
  [ "$(gh pr view <nr> --json state -q .state)" = MERGED ] && break
  sleep 60
done
gh pr view <nr> --json state -q .state   # muss MERGED sein, sonst nicht schließen
```

Die PR-Automatik schließt verlinkte Issues nach ihrem Merge selbst (mit den
Restpunkten im Kommentar). Verlass dich trotzdem **nicht** darauf — beim Merge über
GitHubs eigenes Auto-Merge fehlt z. B. der Restpunkte-Kommentar. Prüf es nach:

```bash
gh issue view <nr> --json state -q .state
```

Steht dort `OPEN`, schließ es selbst und sag im Kommentar, was passiert ist:

```bash
gh issue close <nr> --comment "Gelöst mit #<pr> (<commit-hash> auf main)."
```

Ist das Issue schon zu, aber der PR hatte `## Offene Restpunkte` und der
Schließ-Kommentar nennt sie nicht, die Restpunkte als Kommentar nachtragen:

```bash
gh issue comment <nr> --body "Offene Restpunkte aus #<pr>: …"
```

Häufigste Ursachen für ein offen gebliebenes Issue:

- Die Schlüsselwortzeile war deutsch formuliert (siehe Warnung in 4a).
- Sie stand nur in der Commit-Nachricht, und der Squash-Merge hat den PR-Text
  genommen.
- Der PR ging gegen einen anderen Branch als den Default-Branch — GitHub schließt
  Issues nur beim Merge in den Default-Branch.

Gibt es zu der Aufgabe kein Issue, entfällt der Schritt. Gab es mehrere, prüf jedes
einzeln.

---

## Wenn ein Check FEHLGESCHLAGEN bleibt

**KEIN Commit, KEIN Push.**

```text
❌ REVIEW FEHLGESCHLAGEN – Kein Commit erstellt

Phase: [0/1b/1c/1d/1e/2/3]
Problem: [Genaue Beschreibung]
Datei(en): [Betroffene Dateien mit Zeilennummern]
Reviewer-Ampel: [🟢/🟡/🔴]

Bitte beheben und /review-and-ship erneut ausführen.
```

---

## Abschlussbericht (nach erfolgreichem Push)

```text
✅ SHIPPED

Commit: <hash>
Branch: <branch>
Review-Runden: <Anzahl Phase-0-Aufrufe>
Lokal geprüft:
  - erp-code-reviewer Subagent (Claude, inkl. Security/DSGVO/Secrets): 🟢
  - Backend Build + Tests: ✅
  - Frontend Lint + Build + Tests: ✅
Push: origin/<branch>
Pull Request: #<nr>
GitHub-Checks: <Liste mit Ergebnis> — ACHTUNG: nur CodeQL, keine Tests
Merge: <gemergt / offen, weil ...>
Issue #<nr>: <geschlossen / kein Issue>
```

---

## Merksätze

- **Kein Codex.** Einzige Review-Instanz ist der `erp-code-reviewer`-Subagent. Kein `codex exec`, keine Zweitmeinung über ein Fremdmodell.
- **Phase 0 IMMER mit `run_in_background: true`.** Sonst blockiert der Review die Tests.
- **Du wartest nicht** – während der Reviewer arbeitet, kompilierst und testest du.
- **Höchstens 2 Review-Runden.** Runde 1 neu starten, Runde 2 per `SendMessage` – danach Findings direkt fixen, Tests grün, ship. Keine dritte Runde.
- **Immer derselbe Reviewer.** Folgerunden per `SendMessage` an die Agent-ID aus dem ersten Lauf, mit dem Delta. Ein frischer Agent liest alles neu ein und verbrennt Tokens – nur als Notlösung, wenn `SendMessage` scheitert.
- **Tests grün-fummeln ist verboten.** Root Cause finden, dann fixen.
- **Nach dem Push kommt der PR** (Phase 4), und bei grünen Checks wird **automatisch gemergt** – ohne Rückfrage. Rot oder pending: nicht mergen, berichten.
- **Erst zu, wenn das Issue zu ist.** Nach dem Merge `gh issue view` prüfen und notfalls von Hand `gh issue close`. Und: nur `Closes`/`Fixes`/`Resolves` schließen ein Issue — „Behebt #84" tut gar nichts.
- **Grüne GitHub-Checks sind hier kein Testnachweis.** Auf PRs läuft nur CodeQL. Was zählt, sind deine lokalen Läufe aus Phase 1.
- **PR nie von einem geteilten Arbeitsbranch öffnen** – sonst wandert fremde, unfertige Arbeit nach `main`. Eigenen Commit auf einen frischen Branch von `origin/main` cherry-picken.
- **Nur eigene Dateien stagen** (parallele Sessions!) – Frontend-Build-Artefakte (`static/index.html`, `static/assets/` samt Löschungen) dürfen mit, damit der User auf anderem Rechner kein `npm run build` mehr braucht.
