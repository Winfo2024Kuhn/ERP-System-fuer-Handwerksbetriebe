import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { DUMMY_NACHKALKULATION, PROJEKT_ID, json, stubProjektApi } from './hilfen/projektStub';

/**
 * Arbeitskosten, Material und Ergebnis im Projektkopf kommen fertig gerechnet vom Server,
 * damit Projekt, Kundenakte und Erfolgsanalyse dieselbe Zahl zeigen. Kein Backend, nur
 * Fantasienamen (DSGVO). Neu laden nach einer Änderung prüft projekt-materialkosten-projektart.
 */

const kennzahl = (page: Page, titel: string) => page.getByText(titel, { exact: true }).locator('xpath=..');

test('Projektkopf: Platzhalter beim Laden, dann genau die Zahlen vom Server, Ergebnis mit Erklärung', async ({ page }, info) => {
    await stubProjektApi(page);
    let freigeben = () => {};
    const freigabe = new Promise<void>((loesen) => { freigeben = loesen; });
    await page.route(`**/api/projekte/${PROJEKT_ID}/nachkalkulation`, async (route) => {
        await freigabe;
        return json(route, DUMMY_NACHKALKULATION);
    });
    await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=geschaeftsdokumente`);

    await expect(kennzahl(page, 'Netto')).toContainText(/105\.042,02\s€/);
    for (const titel of ['Arbeitskosten', 'Material', 'Ergebnis']) {
        await expect(kennzahl(page, titel)).toContainText('wird geladen');
        await expect(kennzahl(page, titel)).not.toContainText('€');
    }
    await page.screenshot({ path: `test-results/design/projekt-nachkalkulation-laden--${info.project.name}.png` });
    const knopf = page.getByRole('button', { name: 'Bearbeiten' }).first();
    const vorher = (await knopf.boundingBox())!.y;

    freigeben();
    await expect(kennzahl(page, 'Arbeitskosten')).toContainText(/61\.000,00\s€/);
    await expect(kennzahl(page, 'Material')).toContainText(/40\.042,02\s€/);
    await expect(kennzahl(page, 'Ergebnis')).toContainText(/4\.000,00\s€/);
    await expect(page.getByText('Skonto & Nachlässe', { exact: true })).toHaveCount(0);
    // Kein Sprung im Kopf, wenn die Beträge den Platzhalter ersetzen.
    expect(Math.abs((await knopf.boundingBox())!.y - vorher)).toBeLessThanOrEqual(1);
    // Der Info-Knopf darf den Betrag nicht unter die Nachbarn schieben.
    const hoehen = await Promise.all(['Material', 'Ergebnis'].map(async (titel) =>
        (await kennzahl(page, titel).getByText('€').boundingBox())!.y));
    expect(Math.abs(hoehen[0] - hoehen[1])).toBeLessThanOrEqual(1);
    await designPruefung(page, info, 'projekt-nachkalkulation', {
        primaerAktion: page.getByRole('button', { name: 'Bearbeiten' }).first(),
    });

    await page.getByRole('button', { name: 'Mehr zu: Ergebnis' }).click();
    const erklaerung = page.getByRole('dialog', { name: 'Ergebnis' });
    await expect(erklaerung).toContainText('Steuern sind nicht abgezogen.');
    await expect(erklaerung).toBeInViewport({ ratio: 1 });
    await page.screenshot({ path: `test-results/design/projekt-nachkalkulation-info--${info.project.name}.png` });
});

test('Projektkopf: hat der Kunde Skonto abgezogen, steht der Abzug vor dem Ergebnis', async ({ page }, info) => {
    await stubProjektApi(page);
    await page.route(`**/api/projekte/${PROJEKT_ID}/nachkalkulation`, (route) =>
        json(route, { ...DUMMY_NACHKALKULATION, kundenabzuege: 2_000, ergebnis: 2_000 }));
    await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=geschaeftsdokumente`);

    await expect(kennzahl(page, 'Skonto & Nachlässe')).toContainText(/2\.000,00\s€/);
    await expect(kennzahl(page, 'Ergebnis')).toContainText(/2\.000,00\s€/);
    await designPruefung(page, info, 'projekt-nachkalkulation-skonto', {
        primaerAktion: page.getByRole('button', { name: 'Bearbeiten' }).first(),
    });
});

test('Projektkopf ohne Recht auf Rechnungen: „nicht sichtbar“ statt 0 €', async ({ page }, info) => {
    await stubProjektApi(page);
    await page.route(`**/api/projekte/${PROJEKT_ID}/nachkalkulation`, (route) =>
        json(route, { ...DUMMY_NACHKALKULATION, material: null, ergebnis: null }));
    await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=geschaeftsdokumente`);

    await expect(kennzahl(page, 'Arbeitskosten')).toContainText(/61\.000,00\s€/);
    await expect(kennzahl(page, 'Material')).toContainText('nicht sichtbar');
    await expect(kennzahl(page, 'Ergebnis')).toContainText('nicht sichtbar');
    await designPruefung(page, info, 'projekt-nachkalkulation-ohne-recht', {
        primaerAktion: page.getByRole('button', { name: 'Bearbeiten' }).first(),
    });
});
