// Nimmt den Handy-Rundgang (assets/video/rundgang-mobil.mp4) aus der laufenden Demo auf.
//
// Voraussetzungen: Demo läuft (scripts/demo/demo-starten.sh), Playwright-Chromium ist
// installiert (cd react-zeiterfassung && npx playwright install chromium), ffmpeg im PATH.
// Aufruf aus dem Projektordner: node scripts/demo/rundgang-mobil-aufnehmen.mjs [ausgabe.mp4]
// Schreibt daneben ein kleines GIF für die README (gleicher Name, .gif).
//
// Wie es aufnimmt: iPhone-Viewport 390 × 844 bei 3-facher Pixeldichte mit Touch, also ohne
// Mauszeiger. Das Skript filmt nicht in Echtzeit, sondern geht Schritt für Schritt durch die
// App, wartet jeweils, bis die Ansicht steht, und macht dann Bildschirmfotos in voller Größe
// (1170 × 2532). Jedes Foto bekommt eine feste Stelle im Video; Tipp-Kreis und Scrollen werden
// Bild für Bild mit 30 fps gerechnet, die Stoppuhr bekommt ein Bild pro Sekunde. So hängt das
// Ergebnis nicht davon ab, wie schnell der Rechner gerade ist.
//
// Die Buchung, die der Rundgang startet, wird am Ende wieder gelöscht, damit die Demo beim
// nächsten Lauf gleich aussieht.
import { execFileSync } from 'node:child_process';
import { linkSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';

const root = resolve(import.meta.dirname, '../..');
const require = createRequire(join(root, 'react-zeiterfassung/package.json'));
const { chromium } = require('playwright');

const ziel = resolve(process.argv[2] ?? join(root, 'assets/video/rundgang-mobil.mp4'));
const basis = process.env.DEMO_URL ?? 'http://localhost:8080';
const projekt = process.env.DEMO_PROJEKT ?? 'erp-demo';
const fps = 30;

const psql = (sql) =>
    execFileSync('docker', ['compose', '-p', projekt, 'exec', '-T', 'postgres', 'sh', '-c',
        'psql -At -U "$POSTGRES_USER" -d "$POSTGRES_DB"'], { cwd: root, input: sql }).toString().trim();

// Nur Demo-Daten: der feste Anmelde-Code von Jonas Beispiel aus scripts/demo/demo-daten.sql
// (die Datenbank kennt ihn nur als Hash)
const token = 'de300000-0000-4000-8000-000000000001';
const jonas = "SELECT id FROM mitarbeiter WHERE vorname = 'Jonas' AND nachname = 'Beispiel'";
if (!psql(`${jonas};`)) throw new Error('Kein Demo-Mitarbeiter "Jonas Beispiel" gefunden. Läuft die Demo?');
// Offene Buchungen von Jonas (etwa aus einem abgebrochenen Lauf) entfernen, sonst startet der
// Rundgang nicht auf der leeren Startseite
const offeneLoeschen = () => psql(`DELETE FROM zeitbuchung WHERE ende_zeit IS NULL
    AND mitarbeiter_id = (${jonas});`);
offeneLoeschen();

// CHROMIUM=/pfad/zu/chrome nimmt einen schon installierten Chromium statt des Playwright-eigenen
const browser = await chromium.launch({
    executablePath: process.env.CHROMIUM || undefined,
    args: ['--disable-renderer-backgrounding', '--disable-background-timer-throttling'],
});
const context = await browser.newContext({
    viewport: { width: 390, height: 844 },
    deviceScaleFactor: 3,
    isMobile: true,
    hasTouch: true,
    locale: 'de-DE',
    timezoneId: 'Europe/Berlin',
    serviceWorkers: 'block',
});
const page = await context.newPage();
page.setDefaultTimeout(180_000); // ein ausgelasteter Rechner darf langsam sein
const pause = (ms) => page.waitForTimeout(ms);

// Anmelden und einmal komplett laden, bevor die Aufnahme beginnt
await page.goto(`${basis}/zeiterfassung/#token=${encodeURIComponent(token)}`);
await page.getByText('Zeit erfassen', { exact: true }).waitFor();
await page.reload();
await page.getByText('Zeit erfassen', { exact: true }).waitFor();
await pause(1500);

// Aufnahme
const tmp = mkdtempSync(join(tmpdir(), 'rundgang-mobil-'));
const bilder = []; // { data, dauer } in Video-Sekunden
const cdp = await context.newCDPSession(page);
// Diese CDP-Sitzung sieht Playwrights Emulation nicht; ohne eigene Angabe kämen die Bilder
// nur in CSS-Pixeln (390 breit) und Tippen ginge ins Leere.
await cdp.send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 3, mobile: true });
await cdp.send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 5 });

const zeige = async (dauer) => {
    const { data } = await cdp.send('Page.captureScreenshot', { format: 'png', optimizeForSpeed: true });
    bilder.push({ data, dauer });
};

// Warten, bis die Ansicht steht: keine Lade-Kreisel mehr, Übergänge (max. 300 ms) vorbei
const ruhig = async () => {
    await page.waitForFunction(() => !document.querySelector('.animate-spin'), null, { timeout: 60_000 }).catch(() => {});
    await page.evaluate(() => new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))));
    await pause(400);
};

// Grauer Kreis wie "Berührungen anzeigen" auf dem Handy: erscheint auf der alten Ansicht,
// verblasst auf der neuen
const kreis = (x, y, p) => page.evaluate(({ x, y, p }) => {
    let d = document.getElementById('__tipp');
    if (!d) {
        d = document.createElement('div');
        d.id = '__tipp';
        Object.assign(d.style, {
            position: 'fixed', left: `${x - 22}px`, top: `${y - 22}px`, width: '44px', height: '44px',
            borderRadius: '50%', pointerEvents: 'none', zIndex: 2147483647,
            background: 'rgba(15, 23, 42, 0.18)', border: '2px solid rgba(255, 255, 255, 0.9)',
            boxShadow: '0 0 0 1px rgba(15, 23, 42, 0.25)',
        });
        document.documentElement.appendChild(d);
    }
    if (p === null) { d.remove(); return; }
    d.style.transform = `scale(${0.7 + 0.8 * p})`;
    d.style.opacity = String(p < 0.35 ? 1 : 1 - (p - 0.35) / 0.65);
}, { x, y, p });

const tippe = async (locator, danach) => {
    await locator.waitFor();
    await ruhig();
    const box = await locator.boundingBox();
    const x = box.x + box.width / 2;
    const y = box.y + box.height / 2;
    const n = Math.round(0.45 * fps);
    const vorher = 4;
    for (let k = 0; k < vorher; k++) { await kreis(x, y, k / (n - 1)); await zeige(1 / fps); }
    await kreis(x, y, null);
    await locator.tap();
    await danach();
    await ruhig();
    for (let k = vorher; k < n; k++) { await kreis(x, y, k / (n - 1)); await zeige(1 / fps); }
    await kreis(x, y, null);
};

// Scrollen wie mit dem Finger, Bild für Bild. ziel: Element, das am Ende bei y (CSS-Pixel) steht.
const scrolle = async (ziel, y, dauer = 0.8) => {
    await ruhig();
    const { start, strecke } = await ziel.evaluate((el, y) => {
        const istScroller = (e) => e.scrollHeight > e.clientHeight + 5
            && (e === document.scrollingElement || /(auto|scroll)/.test(getComputedStyle(e).overflowY));
        let s = el.parentElement;
        while (s && !istScroller(s)) s = s.parentElement;
        window.__scroller = s ?? document.scrollingElement;
        return { start: window.__scroller.scrollTop, strecke: el.getBoundingClientRect().top - y };
    }, y);
    const n = Math.round(dauer * fps);
    for (let k = 1; k <= n; k++) {
        const x = k / n;
        const weg = x < 0.5 ? 4 * x ** 3 : 1 - (-2 * x + 2) ** 3 / 2; // sanft an, sanft aus
        await page.evaluate((top) => { window.__scroller.scrollTop = top; }, Math.round(start + strecke * weg));
        await zeige(1 / fps);
    }
};

// Stoppuhr laufen lassen: je Sekunde ein Bild, aufgenommen gleich nach dem Umspringen
const uhr = () => page.evaluate(() => document.body.innerText.match(/\d\d:\d\d:\d\d/)?.[0] ?? null);
const zeigeMitUhr = async (sekunden) => {
    for (let i = 0; i < sekunden; i++) {
        const alt = await uhr();
        await page.waitForFunction((a) => document.body.innerText.match(/\d\d:\d\d:\d\d/)?.[0] !== a, alt);
        await zeige(1);
    }
};

const text = (t) => page.getByText(t, { exact: true });
try {
    await ruhig();
    await zeige(2.0);
    await tippe(text('Zeit erfassen'), () => text('Projekt auswählen').waitFor());
    await zeige(1.5);
    await tippe(page.getByText('Neubau Wohnanlage Hafen, Haus B').first(), () => text('Balkongeländer').waitFor());
    await zeige(1.2);
    await tippe(text('Balkongeländer'), () => text('Montage').waitFor());
    await zeige(1.2);
    await tippe(text('Montage'), () => page.getByText('Zeiterfassung starten').waitFor());
    await zeige(0.8);
    await tippe(page.getByText('Zeiterfassung starten'), () => page.getByText('Aktive Buchung').waitFor());
    await zeigeMitUhr(3);
    const salden = text('Saldenauswertung');
    await scrolle(salden, 844 - 105);
    await zeige(0.7);
    await tippe(salden, () => text('Gesamtsaldo').waitFor());
    await zeige(2.2);
    await scrolle(text('Gesamtsaldo'), 150, 1.0);
    await zeige(3.5);
} finally {
    offeneLoeschen(); // die eben gestartete Buchung
    await browser.close();
}

// Feste 30-fps-Bildfolge bauen: jedes Foto so oft, wie seine Dauer verlangt (als Hardlink)
let nr = 0;
let zeit = 0;
bilder.forEach((b, i) => {
    const original = join(tmp, `bild-${String(i).padStart(4, '0')}.png`);
    writeFileSync(original, Buffer.from(b.data, 'base64'));
    const bis = Math.round((zeit += b.dauer) * fps);
    while (nr < bis) linkSync(original, join(tmp, `${String(nr++).padStart(5, '0')}.png`));
});
mkdirSync(resolve(ziel, '..'), { recursive: true });
execFileSync('ffmpeg', ['-v', 'error', '-y', '-framerate', String(fps), '-i', join(tmp, '%05d.png'),
    '-vf', `scale=out_color_matrix=bt709:out_range=tv,format=yuv420p`, '-c:v', 'libx264', '-profile:v', 'high', '-level:v', '5.1', '-preset', 'veryslow',
    '-crf', process.env.CRF ?? '18', '-tune', 'animation', '-movflags', '+faststart', '-an',
    '-color_primaries', 'bt709', '-color_trc', 'bt709', '-colorspace', 'bt709', '-color_range', 'tv', ziel], { stdio: 'inherit' });

// Kleines GIF für die README daneben (320 breit, 10 fps)
execFileSync('ffmpeg', ['-v', 'error', '-y', '-i', ziel, '-vf',
    'fps=10,scale=320:-1:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=5:diff_mode=rectangle',
    ziel.replace(/\.mp4$/, '.gif')], { stdio: 'inherit' });

if (process.env.BILDER_BEHALTEN) console.log(`Einzelbilder: ${tmp}`);
else rmSync(tmp, { recursive: true, force: true });
const laenge = bilder.reduce((s, b) => s + b.dauer, 0);
console.log(`${bilder.length} Bilder, ${laenge.toFixed(1)} s -> ${ziel}`);
