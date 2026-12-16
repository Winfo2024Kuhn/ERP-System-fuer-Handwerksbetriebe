import type { Download, Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { PROJEKT_ID, json, stubProjektApi } from './hilfen/projektStub';
import { ANFRAGE_ID, stubAnfrageApi } from './hilfen/anfrageStub';

/**
 * Baustellenblatt (Kopfdaten + Karo zum Ausdrucken) im Kopf von Projekt und Anfrage:
 * Der Knopf steht direkt hinter "Bearbeiten". Ein Fehler kommt als Toast mit der
 * Meldung des Servers und der leere Tab schliesst sich wieder; ein zweiter Klick
 * oeffnet das PDF in einem neuen Tab.
 */

/** Stubbt das PDF: zuerst 404 mit Meldung, nach `fehlerAus()` ein gueltiges PDF. */
async function stubbeBaustellenblatt(page: Page, pfad: string, meldung: string) {
    let mitFehler = true;
    await page.route(`**${pfad}`, (route) => {
        if (mitFehler) return json(route, { message: meldung }, 404);
        return route.fulfill({ status: 200, contentType: 'application/pdf', body: '%PDF-1.4\n%%EOF\n' });
    });
    return { fehlerAus: () => { mitFehler = false; } };
}

/** Fehler-Klick, dann Erfolgs-Klick; gemeinsam fuer Projekt und Anfrage. */
async function fehlerDannPdf(page: Page, meldung: string, fehlerAus: () => void) {
    const knopf = page.getByRole('button', { name: 'Baustellenblatt' });

    const ersterTab = page.waitForEvent('popup');
    await knopf.click();
    const leererTab = await ersterTab;
    await expect(page.getByText(meldung)).toBeVisible();
    await expect.poll(() => leererTab.isClosed(), 'der leere Tab wird beim Fehler wieder geschlossen').toBe(true);
    await expect(knopf).toBeEnabled();

    fehlerAus();
    // Headless-Chromium hat keinen PDF-Betrachter und laedt die Blob-Adresse
    // herunter; im echten Browser zeigt der Tab das PDF an. Der Lauscher
    // haengt schon am neuen Tab, bevor der Server antwortet.
    const pdfImTab = new Promise<Download>((fertig) => {
        page.context().once('page', (tab) => { void tab.waitForEvent('download').then(fertig); });
    });
    await knopf.click();
    const pdf = await pdfImTab;
    expect(pdf.url()).toMatch(/^blob:http:\/\/localhost/);
    await expect(knopf).toBeEnabled();
}

test.describe('Baustellenblatt', () => {
    test('im Projekt: neben Bearbeiten, Fehler als Toast, danach PDF im neuen Tab', async ({ page }, testInfo) => {
        await stubProjektApi(page);
        const pdf = await stubbeBaustellenblatt(page, `/api/projekte/${PROJEKT_ID}/baustellenblatt.pdf`, 'Projekt nicht gefunden.');
        await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=geschaeftsdokumente`);

        const knopf = page.getByRole('button', { name: 'Baustellenblatt' });
        await expect(knopf).toBeVisible();
        const knopfblock = page.getByRole('button', { name: 'Bearbeiten' }).first().locator('xpath=..');
        await expect(knopfblock.getByRole('button')).toHaveText(['Bearbeiten', 'Baustellenblatt', 'mit Anfrage zusammenführen']);
        // Der Knopf ist sekundaer (Outline); hier zaehlt nur, dass er ohne Scrollen zu sehen ist.
        await expect(knopf, 'Baustellenblatt muss auf 14 Zoll ohne Scrollen sichtbar sein').toBeInViewport();
        await designPruefung(page, testInfo, 'projekt-kopf-baustellenblatt');

        await fehlerDannPdf(page, 'Projekt nicht gefunden.', pdf.fehlerAus);
    });

    test('in der Anfrage: neben Bearbeiten, Fehler als Toast, danach PDF im neuen Tab', async ({ page }) => {
        await stubAnfrageApi(page);
        const pdf = await stubbeBaustellenblatt(page, `/api/anfragen/${ANFRAGE_ID}/baustellenblatt.pdf`, 'Anfrage nicht gefunden.');
        await page.goto(`/anfragen?anfrageId=${ANFRAGE_ID}&tab=geschaeftsdokumente`);

        const knopf = page.getByRole('button', { name: 'Baustellenblatt' });
        await expect(knopf).toBeVisible();
        const knopfblock = page.getByRole('button', { name: 'Bearbeiten' }).locator('xpath=..');
        await expect(knopfblock.getByRole('button')).toHaveText(['Bearbeiten', 'Baustellenblatt', 'Löschen']);
        await expect(knopf, 'Baustellenblatt muss auf 14 Zoll ohne Scrollen sichtbar sein').toBeInViewport();

        await fehlerDannPdf(page, 'Anfrage nicht gefunden.', pdf.fehlerAus);
    });
});
