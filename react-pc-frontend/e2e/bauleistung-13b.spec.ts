import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { oeffneDokumentEditor, stubbeDokumentEditorApi, type AusgangsDokumentStand } from './hilfen/dokument-editor';

/**
 * Bauleistung an Baubetrieb (§ 13b UStG, Issue #566): im Abschluss einschalten, ein Betrag
 * mit Pflichtsatz, wieder ausschalten, gesperrt mit Grund.
 *
 * Fehlerfälle, neues Dokument und Leseansicht prüfen die Vitest-Tests (index.steuer,
 * document-editor/steuer). Hier zählen der echte Ablauf und das Layout.
 * Nur Dummy-Daten, /api ist gestubbt.
 */

const PFLICHTSATZ = 'Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).';
const NAME = 'Bauleistung an Baubetrieb (§ 13b)';
const MIT_LEISTUNG: Partial<AusgangsDokumentStand> = {
    kundenName: 'Mustermann Bau GmbH',
    positionenJson: JSON.stringify({ blocks: [{ id: 's1', type: 'SERVICE', title: 'Geländer Stahl verzinkt', quantity: 1, unit: 'psch', price: 1000, fontSize: 10 }], globalRabatt: 0 }),
};
const FREI = { aktiv: false, sperrgrund: null };

const schalter = (page: Page) => page.getByRole('switch', { name: NAME });

/** Beantwortet das Umschalten wie der Server und schreibt mit, was gesendet wurde. */
async function stubbeUmschalten(page: Page): Promise<unknown[]> {
    const gesendet: unknown[] = [];
    await page.route('**/api/ausgangs-dokumente/1/steuerart', async route => {
        const { steuerart } = route.request().postDataJSON() as { steuerart: string };
        gesendet.push(steuerart);
        const stand = await page.evaluate(() => fetch('/api/ausgangs-dokumente/1').then(r => r.json() as Promise<AusgangsDokumentStand>));
        const an = steuerart === 'BAULEISTUNG_13B';
        return route.fulfill({
            status: 200, contentType: 'application/json',
            body: JSON.stringify({ ...stand, steuerart, mwstSatz: an ? 0 : 0.19, steuerHinweis: an ? PFLICHTSATZ : null, bauleistung: { aktiv: an, sperrgrund: null } }),
        });
    });
    return gesendet;
}

test('Rechnung an Baubetrieb: einschalten, nachlesen, wieder ausschalten', async ({ page }, testInfo) => {
    await stubbeDokumentEditorApi(page, { dokument: { ...MIT_LEISTUNG, bauleistung: FREI } });
    const gesendet = await stubbeUmschalten(page);
    await oeffneDokumentEditor(page);

    await expect(page.getByText('1.190,00 €')).toBeVisible();
    await expect(schalter(page)).not.toBeChecked();
    await schalter(page).scrollIntoViewIfNeeded();
    await designPruefung(page, testInfo, 'bauleistung-13b-aus', { primaerAktion: schalter(page) });

    await page.getByRole('button', { name: `Mehr zu: ${NAME}` }).click();
    await expect(page.getByText(/Bescheinigung USt 1 TG/)).toBeInViewport();
    await designPruefung(page, testInfo, 'bauleistung-13b-info');
    await page.keyboard.press('Escape');

    const vorschau = page.waitForRequest(anfrage => anfrage.url().endsWith('/api/dokument-generator/preview')
        && (anfrage.postDataJSON() as { steuerart?: string }).steuerart === 'BAULEISTUNG_13B');
    await schalter(page).click();

    await expect(page.getByText('Umsatzsteuer umgestellt. Das Dokument rechnet jetzt ohne Umsatzsteuer.')).toBeVisible();
    await expect(schalter(page)).toBeChecked();
    await expect(page.getByText(PFLICHTSATZ)).toBeVisible();
    await expect(page.getByText('ohne Umsatzsteuer (§ 13b UStG)')).toBeVisible();
    await expect(page.getByText(/^MwSt/)).toHaveCount(0);
    await expect(page.getByText('1.190,00 €')).toHaveCount(0);
    await vorschau;
    await designPruefung(page, testInfo, 'bauleistung-13b-an', { primaerAktion: schalter(page) });

    await schalter(page).click();
    await expect(page.getByText('1.190,00 €')).toBeVisible();
    await expect(schalter(page)).not.toBeChecked();
    await expect(page.getByText(PFLICHTSATZ)).toHaveCount(0);
    expect(gesendet).toEqual(['BAULEISTUNG_13B', 'REGEL']);
});

test('Gesperrt mit Grund, frei nach dem Nachtragen beim Kunden', async ({ page }, testInfo) => {
    const grund = 'Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.';
    await stubbeDokumentEditorApi(page, { dokument: { ...MIT_LEISTUNG, bauleistung: { aktiv: false, sperrgrund: grund } } });
    await oeffneDokumentEditor(page);

    await expect(page.getByText(grund)).toBeVisible();
    await expect(schalter(page)).toBeDisabled();
    await expect(schalter(page)).toHaveAccessibleDescription(grund);
    await schalter(page).scrollIntoViewIfNeeded();
    await designPruefung(page, testInfo, 'bauleistung-13b-gesperrt');

    // Die USt-IdNr. wurde in einem anderen Tab eingetragen, der Nutzer kommt zurück.
    await stubbeDokumentEditorApi(page, { dokument: { ...MIT_LEISTUNG, bauleistung: FREI } });
    await page.evaluate(() => window.dispatchEvent(new Event('focus')));
    await expect(schalter(page)).toBeEnabled();
    await expect(page.getByText(grund)).toHaveCount(0);
});
