import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { KEIN_SKONTO } from './hilfen/skonto';

/**
 * Kundenart, USt-IdNr. und Leitweg-ID: Ein öffentlicher Auftraggeber wird angelegt.
 * Ablauf: Kundenübersicht -> „Neuer Kunde“ -> Kachel „Öffentlicher Auftraggeber“ ->
 * falsche Leitweg-ID wird am Feld abgelehnt -> richtige eintragen -> Speichern ->
 * POST enthält Kundenart und Leitweg-ID, die Liste zeigt den neuen Kunden mit Schild.
 * /api komplett gestubbt, nur Dummy-Daten.
 */

const LEITWEG_FEHLER = 'Die Leitweg-ID stimmt nicht. Sie steht im Auftrag der Behörde, z. B. 04011000-1234512345-06.';

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const BESTAND = [
    { id: 1, kundennummer: '1001', name: 'Max Mustermann', ort: 'Musterstadt', plz: '12345', kundenart: 'PRIVAT', ustIdNr: null, leitwegId: null, hatProjekte: true },
    { id: 2, kundennummer: '1002', name: 'Mustermann Hausverwaltung GmbH', ort: 'Musterstadt', plz: '12345', kundenart: 'FIRMA', ustIdNr: null, leitwegId: null, hatProjekte: true },
];

async function stubbeKundenApi(page: Page, angelegt: Record<string, unknown>[], listenAbfragen: URLSearchParams[]) {
    const kunden: Record<string, unknown>[] = [...BESTAND];
    await page.route('**/api/**', (route) => {
        const url = new URL(route.request().url());
        const pfad = url.pathname;
        const methode = route.request().method();
        if (pfad === '/api/firma/skonto') return json(route, KEIN_SKONTO);
        if (pfad === '/api/auth/me') {
            return json(route, {
                id: 1, username: 'anna.buero', displayName: 'Anna Büro',
                active: true, roles: ['USER'], admin: false, requiresInitialSetup: false,
            });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/kunden/next-kundennummer') return json(route, { kundennummer: '1003' });
        if (pfad === '/api/kunden/duplikat-check') return json(route, { duplikate: [], harterTreffer: false });
        if (pfad === '/api/kunden' && methode === 'GET') {
            listenAbfragen.push(url.searchParams);
            return json(route, { kunden, gesamt: kunden.length });
        }
        if (pfad === '/api/kunden' && methode === 'POST') {
            const body = route.request().postDataJSON() as Record<string, unknown>;
            angelegt.push(body);
            const neu = { ...body, id: 3, kundennummer: '1003', hatProjekte: false };
            kunden.push(neu);
            return json(route, neu, 201);
        }
        return json(route, []);
    });
}

test.describe('Kunde: Kundenart und Leitweg-ID', () => {
    test('öffentlichen Auftraggeber mit Leitweg-ID anlegen', async ({ page }, testInfo) => {
        const angelegt: Record<string, unknown>[] = [];
        const listenAbfragen: URLSearchParams[] = [];
        await stubbeKundenApi(page, angelegt, listenAbfragen);
        await page.goto('/kunden');

        // Übersicht: Schilder und Hinweis an der Firma ohne USt-IdNr.
        await expect(page.getByText('Mustermann Hausverwaltung GmbH')).toBeVisible();
        await expect(page.getByText('USt-IdNr. fehlt')).toBeVisible();
        await expect(page.getByRole('checkbox', { name: 'Angaben für E-Rechnung fehlen' })).toBeVisible();
        await designPruefung(page, testInfo, 'kundenart-liste', {
            primaerAktion: page.getByRole('button', { name: 'Neuer Kunde' }),
        });

        await page.getByRole('button', { name: 'Neuer Kunde' }).click();
        const dialog = page.getByRole('dialog', { name: 'Neuer Kunde' });
        await expect(dialog.getByRole('radio', { name: /Privatkunde/ })).toHaveAttribute('aria-checked', 'true');
        await expect(dialog.getByRole('textbox', { name: 'Leitweg-ID' })).toHaveCount(0);

        await dialog.getByRole('radio', { name: /Öffentlicher Auftraggeber/ }).click();
        await dialog.getByLabel('Name der Behörde / Einrichtung *').fill('Stadt Musterstadt, Bauamt');
        const leitweg = dialog.getByRole('textbox', { name: 'Leitweg-ID' });
        await leitweg.fill('04011000-1234512345-07');
        await leitweg.blur();
        await expect(dialog.getByText(LEITWEG_FEHLER)).toBeVisible();
        await expect(leitweg).toHaveAttribute('aria-invalid', 'true');

        await dialog.getByRole('button', { name: 'Mehr zu: Leitweg-ID' }).click();
        await expect(page.getByText(/Käuferreferenz/)).toBeVisible();
        await designPruefung(page, testInfo, 'kundenart-formular-behoerde', {
            primaerAktion: dialog.getByRole('button', { name: 'Speichern' }),
        });
        await page.keyboard.press('Escape');

        await leitweg.fill('04011000-1234512345-06');
        await expect(dialog.getByText(LEITWEG_FEHLER)).toHaveCount(0);
        await dialog.getByRole('button', { name: 'Speichern' }).click();

        await expect(dialog).toHaveCount(0);
        expect(angelegt).toHaveLength(1);
        expect(angelegt[0]).toMatchObject({
            name: 'Stadt Musterstadt, Bauamt',
            kundenart: 'OEFFENTLICH',
            leitwegId: '04011000-1234512345-06',
            ustIdNr: null,
            anrede: 'FIRMA',
        });

        const karte = page.locator('h3', { hasText: 'Stadt Musterstadt, Bauamt' });
        await expect(karte).toBeVisible();
        await expect(page.getByText('Öffentlich', { exact: true })).toBeVisible();

        // Filter „Angaben für E-Rechnung fehlen“ fragt den Server, nicht den Browser.
        await page.getByRole('checkbox', { name: 'Angaben für E-Rechnung fehlen' }).check();
        await expect.poll(() => listenAbfragen.at(-1)?.get('angabenFehlen')).toBe('true');
    });
});
