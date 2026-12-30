import type { Page } from '@playwright/test';
import { designPruefung } from './hilfen/design';
import { BAUSTEINE, karte, stubbeOrganigramm } from './hilfen/organigramm';
import { aufBlatt, mitte, oeffne, speichern } from './hilfen/organigrammFlaeche';
import { expect, test } from './hilfen/test';

// Während am Organigramm gearbeitet wird, ändert sich der Betrieb oder jemand anderes speichert.

const feld = (page: Page, name: string) => page.getByRole('complementary', { name: 'Eigenschaften' }).getByRole('textbox', { name, exact: true });
/** Anderes Programm und zurück: Im Testbrowser bleibt das Fenster vorn, deshalb melden wir beides selbst. */
const kommeZurueck = (page: Page) => page.evaluate(() => { window.dispatchEvent(new Event('blur')); window.dispatchEvent(new Event('focus')); });

async function aendereTitel(page: Page, text: string) {
    await feld(page, 'Titel').fill(text);
    await page.keyboard.press('Enter');
}

test('Zurück im Tab: Neues erscheint, die offene Eingabe bleibt stehen', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('a', 100, 60), karte('m', 220, 60, { art: 'MITARBEITER', titel: null, mitarbeiterId: 13, stammName: 'Ludwig Beispiel', stammRolle: 'Schweißer' })] });
    await oeffne(page);
    const { x, y } = await mitte(page, 'Feld a');
    await page.mouse.click(x, y);
    await feld(page, 'Name').fill('Verwalt');
    server.bausteine = { ...BAUSTEINE, mitarbeiter: [...BAUSTEINE.mitarbeiter.filter(m => m.id !== 13), { ...BAUSTEINE.mitarbeiter[1], id: 15, name: 'Nora Neumuster' }] };
    server.organigramm = { ...server.organigramm, aenderungen: { neueMitarbeiter: [{ id: 15, name: 'Nora Neumuster' }], ausgeschieden: 1, neueAbteilungen: [], entfallen: 0 } };
    await kommeZurueck(page);
    await expect(page.getByRole('button', { name: /^Nora Neumuster/ })).toContainText('Neu');
    await expect(aufBlatt(page, 'Position offen')).toContainText('Schweißer');
    await expect(feld(page, 'Name')).toHaveValue('Verwalt');
    await expect(feld(page, 'Name')).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(page.getByRole('status').filter({ hasText: 'Noch zu bestätigen' })).toBeVisible();
    await designPruefung(page, testInfo, 'organigramm-zu-bestaetigen', { primaerAktion: speichern(page) });
    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    expect(server.gespeichert[0].bekannt.mitarbeiterIds).toContain(15);
    expect(server.gespeichert[0].bekannt.mitarbeiterIds).not.toContain(13);
});

test('Jemand anderes hat gespeichert: meinen Stand speichern', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('a', 180, 60)] });
    await oeffne(page);
    await aendereTitel(page, 'Unser Betrieb');
    server.konflikt = 'VERALTET';
    server.organigramm = { ...server.organigramm, version: 6 };
    await speichern(page).click();
    const dialog = page.getByRole('dialog', { name: 'Inzwischen geändert' });
    await expect(dialog.getByRole('button', { name: 'Weiter bearbeiten' })).toBeFocused();
    await designPruefung(page, testInfo, 'organigramm-konflikt', { strengePruefungen: false });
    server.aufrufe.length = 0;
    await dialog.getByRole('button', { name: 'Meinen Stand speichern' }).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    expect(server.aufrufe.filter(a => a.includes('/api/organigramm'))).toEqual(['GET /api/organigramm', 'POST /api/organigramm/staende', 'PUT /api/organigramm']);
    expect(server.gespeichert[0]).toMatchObject({ version: 6, inhalt: { titel: 'Unser Betrieb' } });
    await page.getByRole('button', { name: 'Stände' }).click();
    await expect(page.getByText('Vor dem Überschreiben')).toBeVisible();
});

test('Kurz belegt: nur eine Meldung, noch einmal speichern reicht', async ({ page }) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('a', 180, 60)] });
    await oeffne(page);
    await aendereTitel(page, 'Unser Betrieb');
    server.konflikt = 'BELEGT';
    await speichern(page).click();
    await expect(page.getByText(/Versuch es gleich noch einmal/)).toBeVisible();
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
});

test('Konflikt beim Wiederherstellen: Neu laden ist mit der Tastatur erreichbar', async ({ page }) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('a', 180, 60)] });
    await oeffne(page);
    await page.getByRole('button', { name: 'Stände' }).click();
    await page.getByRole('button', { name: 'Festhalten', exact: true }).click();
    server.konflikt = 'VERALTET';
    await page.getByRole('button', { name: 'Wiederherstellen' }).click();
    await page.getByRole('dialog', { name: 'Stand 1 wiederherstellen' }).getByRole('button', { name: 'Wiederherstellen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Inzwischen geändert' });
    await expect(dialog.getByRole('button', { name: 'Weiter bearbeiten' })).toBeFocused();
    await expect(page.getByRole('dialog')).toHaveCount(1);
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');
    await expect(page.getByText('Organigramm neu geladen.')).toBeVisible();
});
