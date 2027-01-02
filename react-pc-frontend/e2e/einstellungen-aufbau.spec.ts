import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { abstandFusszeileUnten, scrollweg, stubbeEinstellungen } from './hilfen/einstellungen';
import { einheitlicheSchrift, inhalt } from './hilfen/seite';

/**
 * Aufbau der System-Einstellungen: Reiter oben, Verzeichnis links, rechts genau
 * ein Thema. Was die einzelnen Themen tun, prüfen ihre eigenen Specs.
 * Kein Backend: alle /api-Routen sind gestubbt, nur Dummy-Daten (DSGVO).
 */

/** Themen, die bei üblichen Daten ohne Scrollen auf 14 Zoll passen. Lange Listen (Rechte, KI-Funktionen, …) fehlen bewusst. */
const PASST_AUF_EINEN_SCHIRM = [
    'email', 'ki/anbieter', 'ki/webseite', 'zeiterfassung/start', 'zeiterfassung/resturlaub', 'zeiterfassung/eintrittsjahr', 'zeiterfassung/zeitkorrekturen',
    'zeiterfassung/steuerberater', 'zeiterfassung/datev', 'zeiterfassung/handy', 'zeiterfassung/unterwegs', 'zeiterfassung/wareneingang', 'kalender/anfragen', 'kalender/sichtbarkeit', 'telefon/fritzbox',
    'telefon/rechner', 'telefon/telefonbuch', 'telefon/abrufen', 'ids', 'nummern/auftraege', 'nummern/dokumente', 'nummern/anfragen',
    'nummern/protokoll', 'nummern/mahnungen', 'dateien/ablageort', 'dateien/oeffnen', 'berechtigungen/abteilungen',
];

test('Themenwechsel: rechts steht nur das gewählte Thema, die Adresse zieht mit', async ({ page }, info) => {
    await stubbeEinstellungen(page);
    await page.goto('/einstellungen#zeiterfassung');
    const verzeichnis = page.getByRole('navigation', { name: 'Themen der Zeiterfassung' });
    await expect(page.getByRole('region', { name: 'Start der Zeiterfassung' })).toBeVisible();
    await expect(verzeichnis.getByRole('link', { name: /Resturlaub/ })).toContainText('verfällt nach dem 31. März');
    await designPruefung(page, info, 'einstellungen-aufbau');

    await verzeichnis.getByRole('link', { name: /Resturlaub/ }).click();
    await expect(page.getByRole('region', { name: 'Resturlaub ins neue Jahr' })).toBeVisible();
    await expect(page.getByRole('region', { name: 'Start der Zeiterfassung' })).toHaveCount(0);
    await expect(verzeichnis.locator('[aria-current]')).toHaveText(/Resturlaub/);
    await expect(page).toHaveURL(/#zeiterfassung\/resturlaub$/);

    await page.getByRole('radio', { name: /Resturlaub verfällt nicht/ }).check();
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(verzeichnis.getByRole('link', { name: /Resturlaub/ })).toContainText('verfällt nicht');
});

test('Direktlink öffnet das Thema, ein unbekanntes Thema das erste im Reiter', async ({ page }) => {
    await stubbeEinstellungen(page);
    await page.goto('/einstellungen#zeiterfassung/datev');
    await expect(page.getByRole('tab', { name: 'Zeiterfassung' })).toHaveAttribute('aria-selected', 'true');
    await expect(page.getByRole('textbox', { name: 'Beraternummer' })).toHaveValue('001234');

    await page.goto('/einstellungen#kalender/gibt-es-nicht');
    await expect(page.getByRole('region', { name: 'Website-Anfragen' })).toBeVisible();
});

test('Ungespeichertes: Reiterwechsel fragt nach, Abbrechen behält Eingabe und Fokus', async ({ page }, info) => {
    await stubbeEinstellungen(page);
    await page.goto('/einstellungen#zeiterfassung/datev');
    const berater = page.getByRole('textbox', { name: 'Beraternummer' });
    await expect(berater).toHaveValue('001234');
    await berater.fill('009999');

    const frage = page.getByRole('dialog', { name: 'Änderungen verwerfen?' });
    await page.getByRole('tab', { name: /Kalender/ }).click();
    await expect(frage).toBeVisible();
    await designPruefung(page, info, 'einstellungen-rueckfrage');
    await frage.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(berater).toHaveValue('009999');
    await expect(page.getByRole('tab', { name: 'Zeiterfassung' })).toHaveAttribute('aria-selected', 'true');

    await page.getByRole('link', { name: /Resturlaub/ }).click();
    await frage.getByRole('button', { name: 'Verwerfen' }).click();
    await expect(page.getByRole('region', { name: 'Resturlaub ins neue Jahr' })).toBeVisible();
    await expect(frage).toHaveCount(0);
});

test('Schmales Fenster: statt des Verzeichnisses eine Auswahl über dem Thema', async ({ page }, info) => {
    await page.setViewportSize({ width: 900, height: 800 });
    await stubbeEinstellungen(page);
    await page.goto('/einstellungen#zeiterfassung');
    await expect(page.getByRole('region', { name: 'Start der Zeiterfassung' })).toBeVisible();
    await expect(page.getByRole('navigation', { name: 'Themen der Zeiterfassung' })).toBeHidden();

    await page.getByRole('combobox', { name: 'Themen der Zeiterfassung' }).click();
    await designPruefung(page, info, 'einstellungen-schmal');
    await page.getByRole('option', { name: 'Urlaub im Eintrittsjahr' }).click();
    await expect(page.getByRole('region', { name: 'Urlaub im Eintrittsjahr' })).toBeVisible();
    await expect(page).toHaveURL(/#zeiterfassung\/eintrittsjahr$/);
});

test('Viele Abteilungen mit langen Namen: das Verzeichnis scrollt in sich', async ({ page }, info) => {
    const namen = Array.from({ length: 20 }, (_, i) => (i === 19 ? 'Instandhaltungsabteilung Außendienst Region Süddeutschland' : `Abteilung ${i + 1}`));
    await stubbeEinstellungen(page, { abteilungen: namen });
    await page.goto('/einstellungen#berechtigungen/abteilung-20');
    const verzeichnis = page.getByRole('navigation', { name: 'Themen der Abteilungen und Rechte' });
    await expect(page.getByRole('region', { name: namen[19] })).toBeVisible();
    expect(await verzeichnis.evaluate((el) => el.scrollHeight > el.clientHeight)).toBe(true);
    await expect(verzeichnis.locator('[aria-current]')).toBeInViewport();
    await designPruefung(page, info, 'einstellungen-viele-abteilungen');
});

/** Lange Karte: hier wächst sie über den Schirm, weil das Fenster niedrig ist. */
for (const { name, breite, adresse, ersteinrichtung } of [
    { name: 'PC', breite: 1440, adresse: '/einstellungen#zeiterfassung/datev', ersteinrichtung: false },
    { name: 'schmales Fenster', breite: 700, adresse: '/einstellungen#zeiterfassung/datev', ersteinrichtung: false },
    { name: 'Ersteinrichtung', breite: 1440, adresse: '/onboarding#zeiterfassung/datev', ersteinrichtung: true },
]) {
    test(`Speichern-Leiste klebt bündig am unteren Rand (${name})`, async ({ page }) => {
        await page.setViewportSize({ width: breite, height: 620 });
        await stubbeEinstellungen(page, { ersteinrichtung });
        await page.goto(adresse);
        await expect(page.getByRole('textbox', { name: 'Beraternummer' })).toHaveValue('001234');
        await expect.poll(() => abstandFusszeileUnten(page)).toBe(0);

        // Ganz unten steht die Leiste am Ende der Karte und verdeckt nichts.
        const karte = page.getByRole('region', { name: 'Stunden ans Steuerbüro & DATEV' });
        await page.evaluate(() => (document.querySelector('main') ?? document.documentElement).scrollTo(0, 1e6));
        await expect.poll(() => karte.evaluate((el) =>
            Math.round(el.getBoundingClientRect().bottom - el.lastElementChild!.getBoundingClientRect().bottom))).toBeLessThanOrEqual(1);
        await expect(page.getByRole('button', { name: 'Speichern', exact: true })).toBeInViewport({ ratio: 1 });
    });
}

test('Übliche Themen passen auf 14 Zoll ohne Scrollen', async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await stubbeEinstellungen(page);
    const zuHoch: string[] = [];
    for (const thema of PASST_AUF_EINEN_SCHIRM) {
        await page.goto('about:blank');
        await page.goto(`/einstellungen#${thema}`);
        await einheitlicheSchrift(page);
        await expect(inhalt(page).getByRole('heading', { level: 3 }).first()).toBeVisible();
        await expect(inhalt(page).locator('.animate-spin, [class*="animate-pulse"]')).toHaveCount(0);
        const weg = await scrollweg(page);
        if (weg > 0) zuHoch.push(`${thema}: ${weg} px`);
    }
    expect(zuHoch).toEqual([]);
});
