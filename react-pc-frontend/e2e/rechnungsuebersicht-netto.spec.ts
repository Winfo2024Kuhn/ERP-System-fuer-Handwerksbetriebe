import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Issue #504: Die Rechnungsübersicht zeigt Beträge netto groß und brutto klein darunter,
 * die Gesamtsumme rechnet netto. Kein Backend, alle /api-Aufrufe gestubbt, nur Dummy-Daten.
 */
const AUSGANG = [
    { id: 1, dokumentid: 'RE-2025/03/00012', geschaeftsdokumentart: 'Rechnung', rechnungsdatum: '2025-03-12', nettoBetrag: 1_000, bruttoBetrag: 1_190, bezahlt: false, projektAuftragsnummer: 'P-2025-007', projektKunde: 'Max Mustermann', pdfUrl: null },
    { id: 2, dokumentid: 'GU-2025/03/00001', geschaeftsdokumentart: 'Gutschrift', rechnungsdatum: '2025-03-20', nettoBetrag: -100, bruttoBetrag: -119, bezahlt: true, projektAuftragsnummer: 'P-2025-007', projektKunde: 'Max Mustermann', pdfUrl: null },
    { id: 3, dokumentid: 'RE-2025/03/00013', geschaeftsdokumentart: 'Rechnung', rechnungsdatum: '2025-03-25', nettoBetrag: 12_345.67, bruttoBetrag: 14_691.35, bezahlt: true, projektAuftragsnummer: 'P-2025-008', projektKunde: 'Mustermann Metallbau und Schlosserei GmbH & Co. KG', pdfUrl: null },
];

const EINGANG = [
    { id: 11, dokumentId: 11, lieferantId: 7, lieferantName: 'Musterlieferant GmbH', dokumentNummer: 'ER-11', dokumentDatum: '2025-03-05', betragNetto: 200, betragBrutto: 238, bezahlt: false, zahlungsart: null, originalDateiname: null, pdfUrl: null },
    { id: 12, dokumentId: 12, lieferantId: 7, lieferantName: 'Musterlieferant GmbH', dokumentNummer: 'ER-12', dokumentDatum: '2025-03-08', betragNetto: null, betragBrutto: 59.5, bezahlt: true, zahlungsart: null, originalDateiname: null, pdfUrl: null },
];

async function stubbeRechnungen(page: Page) {
    await page.route('**/api/**', async route => {
        const pfad = new URL(route.request().url()).pathname;
        const json = (body: unknown) => route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
        if (pfad === '/api/auth/me') return json({ id: 1, username: 'test', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json({ totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/rechnungsuebersicht/ausgang') return json(AUSGANG);
        if (pfad === '/api/rechnungsuebersicht/eingang') return json(EINGANG);
        return json([]);
    });
    await stubbeFinanzenSichtbarkeit(page);
}

test('Rechnungsübersicht: netto groß, brutto klein, Gesamtsumme netto mit Erklärung', async ({ page }, info) => {
    await stubbeRechnungen(page);
    await page.goto('/rechnungsuebersicht');

    const zeile = page.getByRole('row').filter({ hasText: 'RE-2025/03/00012' });
    await expect(zeile).toContainText(/1\.000,00\s€1\.190,00\s€ brutto/);
    const netto = zeile.getByText(/^1\.000,00\s€$/);
    const brutto = zeile.getByText(/1\.190,00\s€ brutto/);
    // Netto steht über brutto und ist größer geschrieben.
    const [nb, bb] = [await netto.boundingBox(), await brutto.boundingBox()];
    expect(nb!.y).toBeLessThan(bb!.y);
    expect(Number.parseFloat(await netto.evaluate(e => getComputedStyle(e).fontSize)))
        .toBeGreaterThan(Number.parseFloat(await brutto.evaluate(e => getComputedStyle(e).fontSize)));
    await expect(page.getByRole('row').filter({ hasText: 'GU-2025/03/00001' })).toContainText(/-100,00\s€-119,00\s€ brutto/);
    await expect(page.getByRole('columnheader', { name: 'Betrag (netto)' })).toBeVisible();

    const gesamt = page.getByRole('group', { name: 'Gesamtsumme' });
    await expect(gesamt).toContainText(/13\.245,67\s€15\.762,35\s€ brutto/);
    await expect(page.getByRole('group', { name: 'Offen' })).toContainText(/1\.000,00\s€ netto/);

    await designPruefung(page, info, 'rechnungsuebersicht-netto', {
        primaerAktion: page.getByRole('button', { name: 'Aktualisieren' }),
    });

    await gesamt.getByRole('button', { name: 'Mehr zu: Gesamtsumme' }).click();
    const erklaerung = page.getByRole('dialog', { name: 'Gesamtsumme' });
    await expect(erklaerung).toContainText('Gutschriften und Stornorechnungen sind negativ und ziehen ab.');
    await expect(erklaerung).toContainText('dieselbe wie der Umsatz in der Erfolgsanalyse');
    await expect(erklaerung).toBeInViewport({ ratio: 1 });
    await page.screenshot({ path: info.outputPath('gesamtsumme-info-offen.png') });
    await page.keyboard.press('Escape');

    // Lieferantenrechnungen: eine Spalte „Betrag (netto)“; ohne Nettobetrag steht brutto mit Kennzeichnung.
    await page.getByRole('button', { name: 'Eingangsrechnungen', exact: true }).click();
    await expect(page.getByRole('row').filter({ hasText: 'ER-11' })).toContainText(/200,00\s€238,00\s€ brutto/);
    await expect(page.getByRole('row').filter({ hasText: 'ER-12' })).toContainText(/59,50\s€ brutto/);
    await expect(page.getByRole('columnheader', { name: 'Betrag (netto)' })).toBeVisible();
    await expect(page.getByRole('columnheader', { name: 'Brutto' })).toHaveCount(0);
    await expect(page.getByRole('group', { name: 'Gesamtsumme' })).toContainText(/200,00\s€297,50\s€ brutto.*1 Rechnung ohne Nettobetrag fehlt darin/);
    await designPruefung(page, info, 'rechnungsuebersicht-netto-eingang', {
        primaerAktion: page.getByRole('button', { name: 'Aktualisieren' }),
    });
});
