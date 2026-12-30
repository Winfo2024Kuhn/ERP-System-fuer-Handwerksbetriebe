import type { Page, Route } from '@playwright/test';
import { stubbeOffeneArtikelnummern } from './hilfen/api';
import { test, expect } from './hilfen/test';

/**
 * Lieferant → „Reklamationen“: Lehnt der Server eine Änderung ab, steht der Grund im Klartext da und die
 * Reklamation bleibt stehen. /api ist gestubbt, nur Fantasienamen (DSGVO).
 */

const NACHWEIS = 'Diese Reklamation gehört zu einer Wareneingangskontrolle und bleibt als Nachweis stehen.';
const ERSETZT = 'Diese Reklamation wurde durch eine neue ersetzt.';
const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

async function oeffne(page: Page, extra: object = {}) {
    await page.route('**/api/**', route => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/lieferanten/7') return json(route, { id: 7, lieferantenname: 'Muster Stahlhandel GmbH', rollen: [], kundenEmails: [], dokumenteAnzahl: 0 });
        if (pfad === '/api/lieferanten/7/statistik') return json(route, { gesamtKosten: 0, bestellungAnzahl: 0, artikelAnzahl: 0, lieferzeit: 0 });
        if (pfad === '/api/reklamationen/lieferant/7') return json(route, [{
            id: 4, lieferantId: 7, lieferantName: 'Muster Stahlhandel GmbH', erstellerName: 'Max Mustermann', erstelltAm: '2026-12-01T10:15:00',
            beschreibung: 'Rohr 60,3: 2 von 10 Stk fehlen.', status: 'OFFEN', bilder: [], lieferscheinNummer: '4711', ...extra,
        }]);
        if (pfad === '/api/reklamationen/4/status') return json(route, { message: ERSETZT }, 409);
        if (pfad === '/api/reklamationen/4') return json(route, { message: NACHWEIS }, 409);
        return json(route, []);
    });
    await stubbeOffeneArtikelnummern(page);
    await page.goto('/lieferanten?lieferantId=7&tab=reklamationen');
}

test('Löschen und Abschließen abgelehnt: Der Grund steht da, die Reklamation bleibt', async ({ page }, info) => {
    await oeffne(page);
    const beschreibung = page.getByText('Rohr 60,3: 2 von 10 Stk fehlen.');
    await expect(beschreibung).toBeVisible();
    const meldungen = page.getByRole('region', { name: 'Meldungen' });

    await beschreibung.hover();
    await page.getByTitle('Reklamation löschen').click();
    await page.getByRole('dialog').getByRole('button', { name: 'Löschen' }).click();
    await expect(meldungen.getByText(NACHWEIS)).toBeVisible();
    await expect(beschreibung).toBeVisible();
    await page.screenshot({ path: `test-results/design/reklamation-abgelehnt-${info.project.name}.png` });

    await page.getByRole('button', { name: 'Abschließen' }).click();
    await page.getByRole('dialog').getByRole('button', { name: 'Abschließen' }).click();
    await expect(meldungen.getByText(ERSETZT)).toBeVisible();
    await expect(beschreibung).toBeVisible();
});

test('aus dem Wareneingang: kein Löschknopf, sondern der Hinweis, wie es weitergeht', async ({ page }, info) => {
    await oeffne(page, { ausWareneingang: true });
    const hinweis = page.getByText('Gehört zum Wareneingang und bleibt als Nachweis stehen. Ist die Sache erledigt, schließ sie ab.');
    await expect(hinweis).toBeVisible();
    await hinweis.hover();
    await expect(page.getByTitle('Reklamation löschen')).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Abschließen' })).toBeVisible();
    await page.screenshot({ path: `test-results/design/reklamation-aus-wareneingang-${info.project.name}.png`, fullPage: true });
});
