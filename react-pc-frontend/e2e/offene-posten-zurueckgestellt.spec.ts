import type { Page, Route } from '@playwright/test';
import { stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { test, expect } from './hilfen/test';

/** Offene Posten: Eine Rechnung wartet, weil Ware fehlt. Sie sagt es, und „Bezahlt“ fragt nach. Nur Dummy-Daten. */

const basis = {
    dokumentId: 21, lieferantId: 31, dokumentDatum: '2026-12-01', zahlungsziel: '2099-12-31', bezahlt: false, bezahltAm: null, bereitsGezahlt: false, zahlungsart: null,
    dateiname: 'rechnung.pdf', pdfUrl: '/api/test-pdf/21', ueberfaellig: false, genehmigt: true, darfGenehmigen: true, fehlendeAngaben: [], betragNetto: 1000, betragBrutto: 1190,
    skontoTage: null, skontoProzent: null, nettoTage: null, skontoFrist: null, skontoVerbleibendeTage: null, skontoAbgelaufen: false, tatsaechlichGezahlt: null, mitSkonto: false,
    gezahltBestaetigen: false, vorschlagGezahltBrutto: 1190, ueberweisungSperrgrund: null, zurueckgestellt: null,
};
const RECHNUNGEN = [
    { ...basis, id: 11, lieferantName: 'Muster Stahlhandel GmbH', dokumentNummer: 'RE-4711', ueberweisungSperrgrund: 'Zurückgestellt – Ware noch klären',
        zurueckgestellt: { grund: 'REKLAMATION_OFFEN', text: '2 Stk Rohr 60,3 fehlen (Lieferschein 4711).', lieferungId: 71 } },
    { ...basis, id: 12, lieferantName: 'Beispiel Schrauben AG', dokumentNummer: 'RE-5000' },
];
const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

async function oeffne(page: Page) {
    const bezahlt: string[] = [];
    await page.route('**/api/**', route => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'max.buero', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma') return json(route, {});
        if (pfad === '/api/offene-posten/eingang') return json(route, RECHNUNGEN.filter(r => !bezahlt.some(p => p.includes(`/${r.id}/`))));
        if (pfad.endsWith('/bezahlt') && route.request().method() === 'PUT') { bezahlt.push(pfad); return json(route, {}); }
        return json(route, []);
    });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/offeneposten?tab=eingang');
    return bezahlt;
}

test('zurückgestellte Rechnung: Grund steht da, „Bezahlt“ fragt nach, trotzdem bezahlen geht', async ({ page }, testInfo) => {
    const bezahlt = await oeffne(page);
    const zeile = page.getByRole('row').filter({ hasText: 'RE-4711' });
    await expect(zeile.getByText('Zurückgestellt', { exact: true })).toBeVisible();
    await expect(zeile.getByText('2 Stk Rohr 60,3 fehlen (Lieferschein 4711).')).toBeVisible();
    await expect(zeile.getByRole('checkbox', { name: 'RE-4711 für Überweisung auswählen' })).toBeDisabled();
    await designPruefung(page, testInfo, 'offene-posten-zurueckgestellt');

    await zeile.getByRole('checkbox', { name: 'Offen' }).click();
    const frage = page.getByRole('dialog', { name: 'Rechnung RE-4711 ist zurückgestellt' });
    await expect(frage.getByRole('link', { name: 'Lieferung ansehen' })).toBeVisible();
    await designPruefung(page, testInfo, 'offene-posten-trotzdem-bezahlen', { primaerAktion: frage.getByRole('link', { name: 'Lieferung ansehen' }) });
    await frage.getByRole('button', { name: 'Trotzdem bezahlen' }).click();
    const betrag = page.getByRole('dialog', { name: 'Wie viel hast du bezahlt?' });
    await expect(betrag).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(zeile.getByRole('checkbox', { name: 'Offen' })).toBeFocused();
    expect(bezahlt).toEqual([]);
});

test('der Link in der Zeile führt zur Lieferung', async ({ page }) => {
    await oeffne(page);
    await page.getByRole('link', { name: 'Lieferung ansehen (Rechnung RE-4711)' }).click();
    await expect(page).toHaveURL(/\/bestellungen\?tab=wareneingang&lieferung=71$/);
});
