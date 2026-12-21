import { test, expect } from './hilfen/test';
import { stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Offene Posten → Eingangsrechnungen: Rechnungen, bei denen beim Auslesen etwas
 * gefehlt hat, sind gelb markiert („Bitte prüfen“ + Gründe), über der Tabelle
 * steht der Zähler mit Info-Knopf. Geprüft wird vor allem das Layout der
 * zusätzlichen Schilder in der schmalen Spalte „Rechnungsnr.“ auf 14 Zoll.
 *
 * Alle Namen sind Dummy-Daten (DSGVO).
 */
const basis = {
    lieferantId: 31, lieferantName: 'Musterstahl GmbH', dokumentDatum: '2026-10-01', zahlungsziel: '2026-10-31',
    betragNetto: 100, betragBrutto: 119, bezahlt: false, bezahltAm: null, bereitsGezahlt: false,
    zahlungsart: null, dateiname: 'er.pdf', pdfUrl: '/api/dokumente/er.pdf',
    ueberfaellig: false, genehmigt: false, darfGenehmigen: true,
    skontoTage: null, skontoProzent: null, nettoTage: null, skontoFrist: null,
    skontoVerbleibendeTage: null, skontoAbgelaufen: false, tatsaechlichGezahlt: null, mitSkonto: false,
    fehlendeAngaben: [] as string[],
};
const rechnungen = [
    { ...basis, id: 11, dokumentId: 21, dokumentNummer: 'ER-2026-011', zahlungsziel: null, fehlendeAngaben: ['Zahlungsziel fehlt'] },
    {
        ...basis, id: 12, dokumentId: 22, dokumentNummer: 'ER-2026-012', ueberfaellig: true,
        lieferantName: 'Max Mustermann Metallhandel und Werkzeuge GmbH & Co. KG',
        fehlendeAngaben: ['Zahlungsziel liegt nicht nach dem Rechnungsdatum', 'Automatisch gelesene Werte unsicher'],
    },
    { ...basis, id: 13, dokumentId: 23, dokumentNummer: 'ER-2026-013' },
];

test('markiert zu prüfende Rechnungen gelb und erklärt die Markierung', async ({ page }, testInfo) => {
    await page.route('**/api/**', route => {
        const pfad = new URL(route.request().url()).pathname;
        const json = (body: unknown) => route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
        if (pfad === '/api/auth/me') return json({ id: 1, username: 'test', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json({ totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma') return json({});
        if (pfad === '/api/offene-posten/eingang') return json(rechnungen);
        return json([]);
    });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/offeneposten?tab=eingang');

    const gelb = page.locator('tr', { hasText: 'ER-2026-011' });
    await expect(gelb.getByText('Bitte prüfen')).toBeVisible();
    await expect(gelb.getByText('Zahlungsziel fehlt')).toBeVisible();
    await expect(gelb).toHaveAttribute('data-zu-pruefen', 'true');

    const rot = page.locator('tr', { hasText: 'ER-2026-012' });
    await expect(rot.getByText('Überfällig')).toBeVisible();
    await expect(rot.getByText('Bitte prüfen')).toBeVisible();
    await expect(rot.getByText('Automatisch gelesene Werte unsicher')).toBeVisible();

    const normal = page.locator('tr', { hasText: 'ER-2026-013' });
    await expect(normal.getByText('Bitte prüfen')).toHaveCount(0);

    // Gründe bleiben innerhalb ihrer Zelle (kein Lauf in die Nachbarspalte).
    // Die Zelle über ihren Inhalt finden, nicht über die Spaltennummer: mit Recht auf
    // Überweisungen steht vorn eine Auswahlspalte, dann wäre nth(1) die Lieferantenspalte.
    const zelle = rot.locator('td').filter({ has: page.locator('li') });
    await expect(zelle).toHaveCount(1);
    const zellRand = await zelle.evaluate(el => el.getBoundingClientRect().right);
    for (const text of await rot.locator('li').all()) {
        expect(await text.evaluate(el => el.getBoundingClientRect().right)).toBeLessThanOrEqual(zellRand);
    }

    await expect(page.getByText('2 Rechnungen bitte prüfen')).toBeVisible();
    await designPruefung(page, testInfo, 'eingangsrechnungen-bitte-pruefen');

    await page.getByRole('button', { name: 'Mehr zu: Bitte prüfen' }).click();
    await expect(page.getByRole('dialog', { name: 'Bitte prüfen' })).toContainText('Bezahlte Rechnungen werden nicht markiert.');
    await designPruefung(page, testInfo, 'eingangsrechnungen-bitte-pruefen-info');
});
