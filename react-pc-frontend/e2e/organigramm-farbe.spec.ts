import type { Page } from '@playwright/test';
import { designPruefung } from './hilfen/design';
import { karte, stubbeOrganigramm } from './hilfen/organigramm';
import { aufBlatt, flaeche, mitte, oeffne, speichern, ziehe } from './hilfen/organigrammFlaeche';
import { expect, test } from './hilfen/test';

// Die Farbe einer Karte wechselt nur, wenn der Nutzer sie rechts auswählt, nie durch Einrasten oder Verbinden.

const KARTEN = [
    karte('abt', 180, 60, { art: 'ABTEILUNG', titel: null, abteilungId: 1, stammName: 'Büro', stil: 'KRAEFTIG' }),
    karte('m', 100, 160, { art: 'MITARBEITER', titel: null, mitarbeiterId: 2, stammName: 'Erika Musterfrau' }),
    karte('frei', 270, 160),
];
const WEISS = 'rgb(255, 255, 255)';
const FIRMENFARBE = 'rgb(80, 0, 16)';
const fuellung = (page: Page, text: string) => aufBlatt(page, text).locator('svg rect').first().evaluate(r => getComputedStyle(r).fill);
const farbwahl = (page: Page, name: string) => page.getByRole('radiogroup', { name, exact: true });

async function waehle(page: Page, text: string) {
    const { x, y } = await mitte(page, text);
    await page.mouse.click(x, y);
    await page.mouse.move(x, y - 200);
}

test('Mitarbeiter unter Abteilung einrasten und verbinden: Die Farbe bleibt', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page, { karten: KARTEN });
    await oeffne(page);
    const abteilung = await mitte(page, 'Büro');
    const mensch = await mitte(page, 'Erika Musterfrau');
    await ziehe(page, mensch, { x: abteilung.x + 3, y: mensch.y }, async () => {
        await expect(page.getByTestId('hilfslinien').locator('line').first()).toBeAttached();
    });
    const eingerastet = await mitte(page, 'Erika Musterfrau');
    expect(eingerastet.x).toBeCloseTo(abteilung.x, 0);
    expect(await fuellung(page, 'Erika Musterfrau')).toBe(WEISS);

    await page.mouse.move(abteilung.x, abteilung.y);
    await ziehe(page, { x: abteilung.x, y: abteilung.kasten.y + abteilung.kasten.height }, { x: eingerastet.x + 8, y: eingerastet.kasten.y - 8 });
    await expect(flaeche(page).locator('.react-flow__edge')).toHaveCount(1);
    expect(await fuellung(page, 'Erika Musterfrau')).toBe(WEISS);
    expect(await fuellung(page, 'Büro')).toBe(FIRMENFARBE);

    await waehle(page, 'Erika Musterfrau');
    // Ohne Maus auf der Karte stehen am Rahmen nur die Griffe, keine Punkte zum Verbinden.
    await expect(aufBlatt(page, 'Erika Musterfrau').locator('.org-anfasspunkt').first()).toHaveCSS('opacity', '0');
    await designPruefung(page, testInfo, 'organigramm-mitarbeiter-gewaehlt', { primaerAktion: speichern(page) });
    await aufBlatt(page, 'Erika Musterfrau').hover();
    await expect(aufBlatt(page, 'Erika Musterfrau').locator('.org-anfasspunkt').first()).toHaveCSS('opacity', '1');

    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    expect(server.gespeichert[0].inhalt.karten.map(k => [k.id, (k as unknown as { stil: string }).stil])).toEqual([['abt', 'KRAEFTIG'], ['m', 'SCHLICHT'], ['frei', 'SCHLICHT']]);
});

test('Farbe einmal wählen und für alle übernehmen', async ({ page }, testInfo) => {
    await stubbeOrganigramm(page, { karten: KARTEN });
    await oeffne(page);
    await expect(farbwahl(page, 'Farbe der Mitarbeiter').getByRole('radio', { name: 'Weiß' })).toBeChecked();
    await designPruefung(page, testInfo, 'organigramm-farbe-blatt', { primaerAktion: speichern(page) });

    await waehle(page, 'Erika Musterfrau');
    await farbwahl(page, 'Farbe').getByRole('radio', { name: 'Hell' }).click();
    await expect.poll(() => fuellung(page, 'Erika Musterfrau')).not.toBe(WEISS);
    expect(await fuellung(page, 'Feld frei')).toBe(WEISS);
    await designPruefung(page, testInfo, 'organigramm-farbe-karte', { primaerAktion: speichern(page) });
    await page.getByRole('button', { name: 'Für alle Mitarbeiter' }).click();
    await expect.poll(() => fuellung(page, 'Feld frei')).toBe(await fuellung(page, 'Erika Musterfrau'));
    expect(await fuellung(page, 'Büro')).toBe(FIRMENFARBE);
    await page.getByRole('button', { name: /^Rückgängig/ }).click();
    await expect.poll(() => fuellung(page, 'Feld frei')).toBe(WEISS);

    // Mit den Pfeiltasten geht es ohne Maus.
    await farbwahl(page, 'Farbe').getByRole('radio', { name: 'Hell' }).focus();
    await page.keyboard.press('ArrowLeft');
    await expect.poll(() => fuellung(page, 'Erika Musterfrau')).toBe(FIRMENFARBE);

    await page.keyboard.press('ArrowRight');
    await flaeche(page).click({ position: { x: 5, y: 5 } });
    await page.keyboard.press('ControlOrMeta+a');
    await expect(farbwahl(page, 'Farbe').getByRole('radio', { checked: true })).toHaveCount(0);
    await designPruefung(page, testInfo, 'organigramm-farbe-mehrere', { primaerAktion: speichern(page) });
});

test('Offene Stelle bleibt weiß und sagt, wann die Farbe zu sehen ist', async ({ page }, testInfo) => {
    await stubbeOrganigramm(page, { karten: [...KARTEN, karte('s', 180, 220, { art: 'POSITION', titel: null, rolle: 'Bauleiter', offen: true, stil: 'KRAEFTIG' })] });
    await oeffne(page);
    expect(await fuellung(page, 'Position offen')).toBe(WEISS);
    await waehle(page, 'Position offen');
    await expect(page.getByText('Die Farbe siehst du, sobald die Stelle besetzt ist.')).toBeVisible();
    await designPruefung(page, testInfo, 'organigramm-farbe-offene-stelle', { primaerAktion: speichern(page) });
});
