# Playwright-Design-Prüfung

Teil des Skills `handwerkerprogramm-design`. Pflicht bei jeder Änderung unter `react-pc-frontend/src` oder `react-zeiterfassung/src`.

Vorgabe des Nutzers vom 04.09.2026, gilt dauerhaft: **Jede Frontend-Änderung wird mit
Playwright end-to-end geprüft — funktional und gestalterisch.** Unit-Tests prüfen
Bausteine. Der Nutzer bedient Abläufe, auf einem echten Bildschirm, in einer echten
Größe. Der Anlass: ein Hook mit 24 grünen Unit-Tests ergab zusammen mit seiner Komponente
einen toten Knopf. Kein Unit-Test konnte das sehen.

## Zwei Ebenen, beide Pflicht

1. **Funktion.** Eine Spec unter `e2e/` für genau den geänderten Ablauf, so wie der
   Nutzer ihn klickt. `/api` wird gestubbt (`e2e/hilfen/api.ts`), kein Backend, keine
   echten Personendaten.
2. **Design und UX.** Dieselbe Spec macht je Bildschirmgröße Screenshots des
   Endzustands (und der wichtigen Zwischenzustände: Laden, Fehler, gesperrt), prüft
   automatisch, was sich automatisch prüfen lässt (Überlauf, Überschneidungen,
   Sichtbarkeit), und der Agent **schaut die Screenshots an** und beantwortet die
   Checkliste unten — schriftlich, im Kontext-Log.

## Bildschirmgrößen — fest, nicht verhandelbar

| App | Projekt in `playwright.config.ts` | Größe | Warum |
| --- | --- | --- | --- |
| `react-pc-frontend` | `pc-14zoll` | 1440 × 900 | 14-Zoll-MacBook. **Das Kleinste, was es geben soll.** Was hier nicht passt, ist ein Fehler. |
| `react-pc-frontend` | `pc-monitor` | 1920 × 1080 | Großer Monitor am Arbeitsplatz. Hier darf nichts verloren oder verwaist wirken. |
| `react-zeiterfassung` | `handy` | iPhone 15 (393 × 852, Touch) | Die Zeiterfassung ist eine Handy-App und wird **immer** auf Handygröße geprüft. |

Die PC-App ist **nicht** für Handy oder Tablet gedacht — dort nicht prüfen, dort nichts
optimieren. Die Zeiterfassung wird **nicht** auf Desktop-Größen geprüft.

Beide Desktop-Projekte laufen für jede PC-Spec automatisch mit. Eine Spec, die nur in
einer Größe grün ist, ist rot.

## Checkliste — die sechs Fragen des Nutzers

Für jeden Screenshot, jede Größe. Antworten gehören ins Kontext-Log, nicht in den Kopf.

**1. Unterscheiden sich die Farben schön?**
Zustände (aktiv / inaktiv / Fehler / gesperrt / Hinweis) müssen sich auf einen Blick
trennen lassen — nicht nur per Text. Text auf Fläche hat mindestens 4,5 : 1 Kontrast
(Fließtext) bzw. 3 : 1 (große Überschriften, Icons). Rose ist Akzent, nicht Tapete: ein
Screen mit mehr als einer rosafarbenen Primäraktion ist falsch.

**2. Wird das Design-System eingehalten?**
Maßstab ist `SKILL.md` in diesem Ordner, sonst nichts. Farben nur rose/slate
(kein blue/indigo/violet aus Skill- oder MCP-Defaults), Icons nur Lucide, kein Emoji,
Systemschrift, `rounded-lg` als Standard, `shadow-sm` für Karten, PageHeader-Muster
(Eyebrow + Titel + Untertitel + Aktionen), drei Chip-Arten und nicht mehr, Ladezustand
als Skeleton statt leerem Kasten.

**3. Ist es ein gutes Look-and-Feel?**
Ruhig, aufgeräumt, ausgerichtet. Abstände folgen der Skala, nichts klebt am Rand,
nichts schwebt verloren in der Mitte eines 1920er-Bildschirms. Ein Handwerker, der das
zum ersten Mal sieht, soll denken „aha, klar" — nicht „wo bin ich".

**4. Ist die UX gut?**
Gulf of Execution: sieht man sofort, *wie* man ans Ziel kommt — genau eine
Primäraktion, klickbare Dinge sehen klickbar aus, deaktivierte Knöpfe erklären per
Tooltip *warum*. Gulf of Evaluation: sieht man sofort, *was passiert ist* — Ladezustand,
Toast bei Fehler, sichtbare Änderung nach dem Speichern. Handwerker-Sprache, kein
Buchhalter-Deutsch.

**5. Findet man es gut?**
Die Aktion, um die es im Task geht, ist auf 14 Zoll **ohne Scrollen** sichtbar und da,
wo man sie erwartet (Aktionen im PageHeader, Hinweise direkt über dem, worauf sie sich
beziehen, Bearbeiten-Leiste am Kopf des Datensatzes). Nicht in einem Menü versteckt,
nicht unter dem Fold.

**6. Überschneidet sich etwas?**
Kein horizontaler Scrollbalken. Keine zwei interaktiven Elemente, deren Rahmen sich
überlappen. Kein abgeschnittener Text, keine Ellipse an einer Stelle, die auf 14 Zoll
lesbar sein muss. Sticky-Leisten und Modale verdecken nichts, was man gerade braucht.

## Echte Mengen, nicht Spielzeugdaten (Pflicht seit 14.12.2026)

Ein Screenshot mit zwei Einträgen und kurzen Namen beweist nichts. Beim Termin-Dialog des
Kalenders (PR #534) lief jede Prüfung grün, weil die Mocks nur zwei Mitarbeiter hatten –
auf dem Testserver mit echten Daten ließ sich der Dialog dann nicht scrollen, und
„Speichern“ war nicht erreichbar.

- **Mengen:** Jede Liste, Auswahl und Tabelle im Mock hat mindestens **10 Einträge**
  (Mitarbeiter, Projekte, Teilnehmer, Positionen), mindestens einer davon mit einem
  **langen Namen** (z. B. `Maximilian Mustermann-Schmidtbauer`, Firmenname über 40 Zeichen).
  Leerzustand und ein einzelner Eintrag kommen zusätzlich dazu, nicht stattdessen.
- **Dialoge und Seitenpanels auf dem kleinsten Fenster:** Jeder Dialog wird mindestens
  einmal mit `page.setViewportSize({ width: 860, height: 600 })` und vollen Daten geöffnet.
  Zu prüfen, in der Spec, nicht nur per Auge:
  1. Der **Fuß mit der Hauptaktion** (Speichern, Senden) ist `toBeInViewport()`.
  2. Das **letzte Element** des Inhalts (letzte Checkbox, letztes Feld) lässt sich per
     `scrollIntoViewIfNeeded()` erreichen und ist danach `toBeInViewport()` – und der Fuß
     ist es immer noch.
  3. Ist der Inhalt höher als sein Kasten, muss genau dieser Kasten scrollen
     (`scrollHeight > clientHeight` am Scrollbereich, nicht am ganzen Dialog).
  Muster: `e2e/termin-kalender.spec.ts`, Test „Termin-Dialog scrollt auf kleinem Fenster“.
- **Stolperstein `<fieldset>`:** Ein `fieldset` als Scrollbereich (`overflow-auto`,
  `min-h-0`) scrollt in Chromium nicht zuverlässig, weil es seine Mindesthöhe aus dem
  Inhalt nimmt. Scrollbereich immer ein `div`; `fieldset` nur zum Gruppieren darin.
  jsdom (Vitest) sieht das nicht – nur der echte Browser.
- **Screenshots wirklich ansehen:** Der Bericht nennt pro Dialog den Screenshot vom
  kleinen Fenster und ob die Hauptaktion darauf zu sehen ist.

## So wird es gebaut

Hilfen liegen in `react-pc-frontend/e2e/hilfen/design.ts`:

```ts
import { test, expect } from '@playwright/test';
import { designPruefung } from './hilfen/design';

test('Bearbeiten-Leiste: Fertig gibt frei und Bearbeiten holt neu', async ({ page }, testInfo) => {
    // ... Ablauf klicken, mit gestubbtem /api ...

    // Ebene 2: Screenshot + automatische Checks für diese Größe
    await designPruefung(page, testInfo, 'bearbeiten-leiste-lesen', {
        primaerAktion: page.getByRole('button', { name: 'Bearbeiten' }),
    });
});
```

`designPruefung` macht einen Screenshot nach `test-results/design/<name>--<projekt>.png`,
prüft „kein horizontaler Überlauf", „keine überlappenden interaktiven Elemente" und
„Primäraktion im sichtbaren Bereich" — und schlägt fehl, wenn eines davon nicht stimmt.
Was sie **nicht** prüfen kann (Fragen 1–4), prüfst du: öffne die PNGs mit dem
Read-Tool und geh die Checkliste durch. Ein Screenshot, den niemand angeschaut hat, ist
kein Nachweis.

**Ausführen.** Aus `react-pc-frontend/`:

```bash
E2E_PORT=5174 npm run test:e2e                 # eigener Port, wenn andere Agenten parallel laufen
npx playwright test e2e/meine.spec.ts          # nur eine Spec, beide Desktop-Größen
npx playwright test --project=pc-14zoll        # nur die kleine Größe
```

Die Konfiguration liest `E2E_PORT` (Standard 4173), baut die App bei **jedem** Lauf
frisch (`vite build` in einen Temp-Ordner je Checkout und Port, ein paar Sekunden vor
dem ersten Test – kein Hänger) und liefert den Build mit `vite preview` auf genau
diesem Port aus (`--strictPort`). Das ist knapp dreimal so schnell wie der
Dev-Server, weil eine Seite eine Handvoll gebündelter Dateien statt rund 400
Einzelmodulen lädt. Zwei Agenten auf demselben Port würden sich gegenseitig den
falschen Code testen — deshalb je Agent ein eigener Port. `npm run test:e2e:ui` nimmt
automatisch den Dev-Server (Hot-Reload), sonst schaltet `E2E_DEVSERVER=1` dorthin um.
Unter PowerShell setzt man Variablen mit `$env:E2E_PORT=5174; npx playwright test …`.

**Zeiterfassung.** Hat `playwright.config.ts` mit dem Projekt `handy` (`devices['iPhone 15']`,
https per `@vitejs/plugin-basic-ssl`, `ignoreHTTPSErrors: true`) und `e2e/hilfen/test.ts`
(riegelt fremde Hosts ab); seit dem 17.09.2026 liegt auch `e2e/hilfen/design.ts` daneben
(Kopie der PC-Hilfe, `designPruefung` funktioniert unverändert).
Muster: `e2e/kalender-design.spec.ts`. Zwei Stolpersteine, die dort Zeit gekostet haben:

- Die App läuft unter dem Basispfad `/zeiterfassung/`. `page.goto('/kalender')` landet
  auf der Vite-Hinweisseite „did you mean to visit /zeiterfassung/kalender“, weil der
  führende Schrägstrich die `baseURL` verwirft. Immer **relativ** navigieren:
  `page.goto('kalender')`, `page.goto('kalender/termin/…')`.
- Ein frisches `npm ci` in einem Worktree zieht eine andere Playwright-Version als der
  Haupt-Checkout; die Browser im Cache passen dann nicht (`Executable doesn't exist
  … chromium_headless_shell-<n>`). Vor dem ersten Lauf `npx playwright install chromium`.

## Wer prüft was

- **Frontend-Agent:** schreibt die Spec für seinen Ablauf und fährt **nur diese
  Spec** auf eigenem Port (`E2E_PORT=<port> npx playwright test e2e/<spec>`).
  Nie die ganze E2E-Suite, nie die ganze Unit-Suite — Vorgabe des Nutzers,
  es dauert zu lang. Er schaut seine eigenen Screenshots an, beantwortet die
  sechs Fragen schriftlich im Bericht und meldet Auffälligkeiten.
- **Reviewer** (`erp-code-reviewer`, im gemeinsamen `review-and-ship`): prüft den
  Frontend-Code gegen `FRONTEND_UI.md` und diesen Skill. Wo ein Screenshot nicht
  reicht, klickt er mit dem Playwright-MCP (`browser_navigate`, `browser_resize`,
  `browser_take_screenshot`) selbst durch die laufende App.
  Ampel: 🔴 bei Frage 5 oder 6 verletzt (nicht auffindbar, Überschneidung,
  Abschneiden auf 14 Zoll) oder Bruch des Design-Systems (fremde Farbe, Emoji,
  handgemaltes SVG); Geschmacksfragen zu 3 sind 🟡. Ebenfalls 🔴: ein neuer oder
  umgebauter Dialog ohne die Prüfung „Echte Mengen“ (10+ Einträge, langes Wort,
  860 × 600, Hauptaktion und letztes Element erreichbar).
- **Hauptagent:** fährt die komplette E2E-Suite nur, wenn der Nutzer es verlangt.

## Was NICHT hierher gehört

Pixelgenaue Screenshot-Vergleiche (`toHaveScreenshot`) — die brechen bei jeder
Schriftglättung und erzeugen Rauschen statt Befunde. Es geht um die sechs Fragen, nicht
um Byte-Gleichheit.

## Beobachtungen aus echten Läufen

**04.09.2026, Layout-Prüfung 14 Zoll:** Die automatischen Checks in
`e2e/hilfen/design.ts` haben drei echte Abschneide-Fehler nicht gesehen, die
im Browser sofort ins Auge fielen:

- Der Inhaltsbereich `<main>` hat `overflow-x-hidden`. Was rechts übersteht,
  ist weg, ohne dass `document.documentElement.scrollWidth` wächst. Immer
  auch `main.scrollWidth <= main.clientWidth` messen — und jedes Element mit
  `overflow-x: hidden`, dessen `scrollWidth` größer ist als es selbst.
- Zusammengequetschte Kennzahl-Kästen: Text läuft sichtbar über seinen Kasten
  (`scrollWidth > clientWidth` auf einem Blatt-Element mit Text). Elemente mit
  Breite 0 dabei nicht überspringen, genau die sind der Fall.
- `truncate`-Titel mit tatsächlich gekürztem Text („…") sind auf 14 Zoll ein
  Fehler, außer die Kürzung ist ausdrücklich gewollt.

Ein Screenshot allein reicht nicht: Die abgeschnittene rechte Spalte im
Projekt-Editor sah auf 1920 perfekt aus und war bei 1440 zu 170 px außerhalb
des Fensters. Beide Größen sind Pflicht, und die Zahl zählt, nicht der
Eindruck. Spec dazu: `docs/superpowers/specs/2026-09-04-layout-14-zoll.md`
(im Haupt-Checkout).

**E2E-Specs telefonieren ins Internet (06.09.2026).** `page.route('**/api/**')`
stubbt nur die eigene Schnittstelle. Alles andere geht **echt** raus: eine
Lieferanten-Detailseite mit gefüllter Adresse lädt eine Google-Maps-Einbettung
(`google.com/maps`, `maps.gstatic.com`, `maps.googleapis.com`), und `index.html`
zieht `pdf.js` von `cdnjs` bei **jeder** Navigation. Folgen: Screenshots hängen
von der Internetverbindung ab, die Spec fällt offline um, und die Adresse aus der
Fixture verlässt den Rechner. Es war außerdem die Ursache einer sporadisch leeren
weißen Seite unter parallelen Workern — nach dem Riegel war der Fehler weg.

Regel: **Jede Spec riegelt fremde Hosts ab**, nicht nur `/api`.
`blockiereFremdeNetzwerkzugriffe(page)` in `e2e/hilfen/api.ts` bricht alles ab,
was nicht auf `localhost`/`127.0.0.1` zeigt. Vor der ersten Navigation setzen.
Zur Kontrolle einmal `page.on('request', …)` mitschreiben und zusichern, dass
keine fremde **Antwort** ankommt.

**Was die automatischen Checks nicht sehen (Stand 06.09.2026).** Drei echte
Layoutfehler des 14-Zoll-Vorhabens sind durch alle Zusicherungen gerutscht und
erst beim Hinsehen aufgefallen:

- Eine Überschrift, die quer über die Nachbarspalte läuft. Der Seitenüberlauf
  bleibt 0, `scrollWidth == clientWidth` — sie ist ja breit genug für sich selbst.
  Prüfung dagegen: rechte Kante des Elements ≤ rechte Kante seines Containers.
- Ein Knopfblock, der beim Umbruch nach links unten fällt statt nach rechts.
  „Innerhalb der Karte" war zugesichert, „rechts" nicht.
- Eine Klasse, die im Quelltext steht und wirkungslos ist, weil eine andere
  Tailwind-Regel spezifischer ist. Sichtbar nur am gebauten CSS oder an den
  y-Positionen im Bild.

Deshalb: Screenshots wirklich anschauen, und bei jedem Befund die Zusicherung
nachtragen, die ihn beim nächsten Mal gefunden hätte.
