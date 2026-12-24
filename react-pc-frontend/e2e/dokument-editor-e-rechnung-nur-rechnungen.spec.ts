import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { stubbeDokumentEditorApi, oeffneDokumentEditor } from './hilfen/dokument-editor';
import { kopfAktion } from './hilfen/kopfleiste';
import { isoDatum } from '../src/lib/datum';

/**
 * E-Rechnung (ZUGFeRD) gibt es nur für Rechnungen, Gutschriften und Stornos.
 * Alles andere geht als normales PDF raus; gibt es nichts zu fragen, entfällt
 * das Formatfenster. Dummy-Daten (DSGVO), `/api` ist gestubbt, kein Backend.
 */

const ANGEBOT = { typ: 'ANGEBOT', dokumentNummer: 'AG-2026-0002' };
const VOR_ZWEI_WOCHEN = (() => {
    const d = new Date();
    d.setDate(d.getDate() - 14);
    return isoDatum(d);
})();

/** Auf den Namen gefiltert: Ohne PDF-Anzeige lädt Chromium auch die Live-Vorschau als Datei. */
const wartetAufDownload = (page: Page) =>
    page.waitForEvent('download', d => d.suggestedFilename() === 'angebot_AG-2026-0002.pdf');

/** Stubbt beide PDF-Wege und zählt mit. `warteAuf` hält das PDF zurück. */
async function stubbePdf(page: Page, warteAuf: Promise<void> = Promise.resolve()) {
    const aufrufe = { pdf: 0, zugferd: 0 };
    await page.route('**/api/dokument-generator/pdf', async route => {
        aufrufe.pdf += 1;
        await warteAuf;
        await route.fulfill({ status: 200, contentType: 'application/pdf', body: Buffer.from('%PDF-1.4\n%%EOF') });
    });
    await page.route('**/api/dokument-generator/zugferd-pdf', route => {
        aufrufe.zugferd += 1;
        return route.fulfill({ status: 500, body: 'darf nicht passieren' });
    });
    await page.route('**/api/email/template', route => route.fulfill({
        status: 200, contentType: 'application/json', body: JSON.stringify({ subject: 'Rechnung', body: '<p>Guten Tag</p>' }),
    }));
    return aufrufe;
}

test.describe('Dokument-Editor – E-Rechnung nur bei Rechnungen', () => {
    test('Rechnung: das Fenster bietet beide Formate an', async ({ page }, testInfo) => {
        await stubbeDokumentEditorApi(page, { dokument: { leistungsdatum: '2026-09-01' } });
        await oeffneDokumentEditor(page);

        await kopfAktion(page, 'Versenden', /PDF herunterladen/);
        const fenster = page.getByRole('dialog', { name: 'PDF exportieren' });
        await expect(fenster.getByRole('button', { name: /ZUGFeRD PDF/ })).toBeEnabled();
        await designPruefung(page, testInfo, 'e-rechnung-rechnung-beide-formate', {
            primaerAktion: fenster.getByRole('button', { name: /Standard PDF/ }),
        });
    });

    test('Angebot ohne Datumsfrage: lädt gleich herunter und zeigt, dass das PDF entsteht', async ({ page }, testInfo) => {
        let pdfFertig = () => { };
        const mitschrift = await stubbeDokumentEditorApi(page, { dokument: ANGEBOT });
        const aufrufe = await stubbePdf(page, new Promise<void>(fertig => { pdfFertig = fertig; }));
        await oeffneDokumentEditor(page);

        const download = wartetAufDownload(page);
        await kopfAktion(page, 'Versenden', /PDF herunterladen/);
        const knopf = page.getByRole('button', { name: 'Wird vorbereitet…' });
        await expect(knopf).toBeVisible();
        await expect(page.getByRole('dialog')).toHaveCount(0);
        await expect.poll(() => aufrufe.pdf).toBe(1);
        // Solange ist der Inhalt gesperrt: kein Tippen, kein Speichern, kein Verlassen.
        await expect(page.getByRole('button', { name: 'Editor schließen' })).toBeDisabled();
        await expect(page.getByRole('button', { name: 'Fertig' })).toBeDisabled();
        const adresse = page.getByTitle('Rechnungsadresse für dieses Dokument bearbeiten');
        await adresse.click({ force: true });
        await expect(page.getByRole('textbox', { name: /Rechnungsadresse bearbeiten/ })).toHaveCount(0);
        const gespeichert = mitschrift.speicherAufrufe.length;
        await page.keyboard.press('ControlOrMeta+s');
        await designPruefung(page, testInfo, 'e-rechnung-angebot-pdf-entsteht');
        await knopf.click();
        await expect(page.getByRole('menuitem', { name: /PDF herunterladen/ })).toBeDisabled();
        await designPruefung(page, testInfo, 'e-rechnung-angebot-menue-gesperrt');
        await page.keyboard.press('Escape');

        pdfFertig();
        await download;
        await expect(page.getByText('PDF heruntergeladen.')).toBeVisible();
        await expect(page.getByRole('button', { name: 'Versenden', exact: true })).toBeVisible();
        await designPruefung(page, testInfo, 'e-rechnung-angebot-heruntergeladen');
        expect(aufrufe).toEqual({ pdf: 1, zugferd: 0 });
        expect(mitschrift.speicherAufrufe).toHaveLength(gespeichert);

        // Danach geht es weiter wie vorher.
        await expect(page.getByRole('button', { name: 'Editor schließen' })).toBeEnabled();
        await adresse.click();
        await expect(page.getByRole('textbox', { name: /Rechnungsadresse bearbeiten/ })).toBeVisible();
    });

    test('Angebot mit altem Datum: das Fenster fragt nur nach dem Datum', async ({ page }, testInfo) => {
        await stubbeDokumentEditorApi(page, { dokument: { ...ANGEBOT, datum: VOR_ZWEI_WOCHEN } });
        const aufrufe = await stubbePdf(page);
        await oeffneDokumentEditor(page);

        await kopfAktion(page, 'Versenden', /PDF herunterladen/);
        const fenster = page.getByRole('dialog', { name: 'PDF exportieren' });
        await expect(fenster.getByRole('radiogroup', { name: 'Datum oben auf dem Dokument' })).toBeVisible();
        await expect(fenster.getByText(/ZUGFeRD|Standard PDF|Format/)).toHaveCount(0);
        const weiter = fenster.getByRole('button', { name: 'PDF herunterladen' });
        await designPruefung(page, testInfo, 'e-rechnung-angebot-datumsfrage', { primaerAktion: weiter });

        const download = wartetAufDownload(page);
        await weiter.click();
        await download;
        await expect(fenster).toHaveCount(0);
        expect(aufrufe).toEqual({ pdf: 1, zugferd: 0 });
    });

    test('Entwurf einer Rechnung: öffnet gleich das Mailfenster mit normalem PDF', async ({ page }, testInfo) => {
        await stubbeDokumentEditorApi(page);
        const aufrufe = await stubbePdf(page);
        await oeffneDokumentEditor(page);

        await kopfAktion(page, 'Weitere Aktionen', /Entwurf senden/);
        await expect(page.getByPlaceholder('Name, Firma oder E-Mail eingeben')).toBeVisible();
        await expect(page.getByText(/Das PDF trägt das Wasserzeichen „ENTWURF“/)).toBeVisible();
        // Keine designPruefung: Das Mailfenster ist (noch) kein aria-modal-Dialog.
        await page.screenshot({ path: testInfo.outputPath('e-rechnung-entwurf-mailfenster.png') });
        expect(aufrufe).toEqual({ pdf: 1, zugferd: 0 });
    });
});
