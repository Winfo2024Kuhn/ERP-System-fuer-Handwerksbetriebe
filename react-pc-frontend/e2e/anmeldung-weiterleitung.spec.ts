import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';

/**
 * Rücksprung nach dem Anmelden: Wer nicht angemeldet ist und eine Seite per
 * Lesezeichen öffnet, schickt der Server auf `/login?weiter=<Pfad>`. Nach dem
 * Anmelden landet man genau dort, ein fremdes Ziel wird verworfen.
 * Ohne Backend, alle Daten Dummy (DSGVO).
 */

const BENUTZER = { id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false };

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

async function stubbeAnmeldung(page: Page) {
    let angemeldet = false;
    await page.route('**/api/**', async route => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') return angemeldet ? json(route, BENUTZER) : json(route, { message: 'Nicht angemeldet.' }, 401);
        if (pfad === '/api/auth/bootstrap-status') return json(route, { hasLoginUsers: true, setupRequired: false });
        if (pfad === '/api/auth/login') {
            angemeldet = true;
            return json(route, { message: 'Angemeldet.' });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        return json(route, []);
    });
}

async function anmelden(page: Page) {
    await page.getByPlaceholder('z.B. max.mustermann').fill('max');
    await page.locator('input[type="password"]').fill('geheim-genug');
    await page.getByRole('button', { name: 'Anmelden' }).click();
}

test('Anmelden per Lesezeichen: landet auf der Seite aus „weiter“', async ({ page }) => {
    await stubbeAnmeldung(page);

    // Lesezeichen auf den Kalender: nach dem Anmelden genau dort.
    await page.goto('/login?weiter=%2Fkalender%3Fdate%3D2026-09-30');
    await expect(page.getByRole('button', { name: 'Anmelden' })).toBeVisible();
    await expect(page.locator('body')).not.toContainText('kalender');
    await anmelden(page);
    await expect(page).toHaveURL(/\/kalender\?date=2026-09-30$/);
    await expect(page.getByText('Mittwoch, 30. September 2026')).toBeVisible();
});

test('Anmelden mit fremdem Ziel: landet auf den Projekten', async ({ page }) => {
    await stubbeAnmeldung(page);
    await page.goto('/login?weiter=%2F%2Fevil.example');
    await anmelden(page);
    await expect(page).toHaveURL(/\/projekte$/);
});
