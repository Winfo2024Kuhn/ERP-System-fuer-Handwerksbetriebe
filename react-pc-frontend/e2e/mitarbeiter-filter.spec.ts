import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { listenSeite, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Issue #495: Mitarbeiter-Übersicht nach Abteilung und Aktiv/Nicht aktiv filtern.
 * Ein Ablauf: Filter wählen → Anfrage mit Parametern → gefilterte Liste und Adresse → leer → zurücksetzen.
 * /api gestubbt, nur erfundene Dummy-Personen.
 */

const WERKSTATT = { id: 1, name: 'Werkstatt' };
const BUERO = { id: 2, name: 'Büro' };

const MITARBEITER = [
    { id: 11, vorname: 'Max', nachname: 'Mustermann', aktiv: true, abteilungIds: [1], abteilungNames: 'Werkstatt', jahresUrlaub: 30 },
    { id: 12, vorname: 'Erika', nachname: 'Musterfrau', aktiv: false, abteilungIds: [1], abteilungNames: 'Werkstatt', jahresUrlaub: 28 },
    { id: 13, vorname: 'Moritz', nachname: 'Beispiel', aktiv: true, abteilungIds: [2], abteilungNames: 'Büro', jahresUrlaub: 30 },
];

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

/** Filtert wie der Server: Abteilung, aktiv (true/false/fehlt) und Suche im Namen. */
function seiteFuer(url: URL) {
    const abteilungId = url.searchParams.get('abteilungId');
    const aktiv = url.searchParams.get('aktiv');
    const suche = (url.searchParams.get('suche') ?? '').toLowerCase();
    const treffer = MITARBEITER.filter(m =>
        (!abteilungId || m.abteilungIds.includes(Number(abteilungId)))
        && (aktiv === null || String(m.aktiv) === aktiv)
        && (!suche || `${m.vorname} ${m.nachname}`.toLowerCase().includes(suche)));
    return listenSeite(treffer, url);
}

async function stubbeApi(page: Page, anfragen: URL[]) {
    await page.route('**/api/**', route => {
        const url = new URL(route.request().url());
        if (url.pathname === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.buero', displayName: 'Max Büro', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        }
        if (url.pathname === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname === '/api/mitarbeiter/seite') {
            anfragen.push(url);
            return json(route, seiteFuer(url));
        }
        if (url.pathname === '/api/abteilungen') return json(route, [WERKSTATT, BUERO]);
        return json(route, []);
    });
    await stubbeZeiterfassungSichtbarkeit(page);
}

test('Mitarbeiter nach Abteilung und Status filtern, leer und zurücksetzen', async ({ page }, testInfo) => {
    const anfragen: URL[] = [];
    await stubbeApi(page, anfragen);
    await page.goto('/mitarbeiter');

    // Standard: nur aktive, alle Abteilungen.
    const karten = page.getByRole('button', { name: /Mustermann|Musterfrau|Beispiel/ });
    await expect(karten).toHaveCount(2);
    await expect(page.getByText('Seite 1 von 1 · 2 Mitarbeiter')).toBeVisible();
    expect(anfragen.at(-1)?.searchParams.get('aktiv')).toBe('true');

    // Abteilung Werkstatt wählen.
    await page.getByRole('combobox', { name: 'Abteilung' }).click();
    await page.getByRole('option', { name: 'Werkstatt' }).click();
    await expect(page).toHaveURL(/\/mitarbeiter\?abteilung=1$/);
    await expect(karten).toHaveCount(1);
    await expect(page.getByText('Seite 1 von 1 · 1 Mitarbeiter')).toBeVisible();
    expect(anfragen.at(-1)?.search).toBe('?abteilungId=1&aktiv=true&seite=0&groesse=24');

    // Status „Alle“: die ausgeschiedene Erika erscheint mit Kennzeichen.
    await page.getByRole('combobox', { name: 'Status' }).click();
    await page.getByRole('option', { name: 'Alle' }).click();
    await expect(page).toHaveURL(/\/mitarbeiter\?abteilung=1&status=alle$/);
    await expect(karten).toHaveCount(2);
    expect(anfragen.at(-1)?.search).toBe('?abteilungId=1&seite=0&groesse=24');
    const erika = page.getByRole('button', { name: /Musterfrau/ });
    await expect(erika.getByText('Nicht aktiv')).toBeVisible();
    await expect(page.getByRole('button', { name: /Mustermann/ }).getByText('Nicht aktiv')).toHaveCount(0);
    await designPruefung(page, testInfo, 'mitarbeiter-filter-liste', {
        primaerAktion: page.getByRole('combobox', { name: 'Status' }),
    });

    // Info am Status-Feld.
    await page.getByRole('button', { name: /Aktiv und nicht aktiv/ }).click();
    await expect(page.getByText(/Ausgeschiedene Mitarbeiter werden nicht gelöscht/)).toBeVisible();
    await page.keyboard.press('Escape');

    // Suche ohne Treffer → Filter-Leerzustand, dann zurücksetzen.
    await page.getByRole('searchbox', { name: 'Mitarbeiter suchen' }).fill('zzz');
    await expect(page.getByText('Keine Mitarbeiter gefunden')).toBeVisible();
    await expect(page.getByText('Gefiltert nach: Abteilung „Werkstatt“, Suche „zzz“.')).toBeVisible();
    await designPruefung(page, testInfo, 'mitarbeiter-filter-leer', {
        primaerAktion: page.getByRole('button', { name: 'Filter zurücksetzen' }),
    });
    await page.getByRole('button', { name: 'Filter zurücksetzen' }).click();
    await expect(page).toHaveURL(/\/mitarbeiter$/);
    await expect(karten).toHaveCount(2);
    await expect(page.getByRole('searchbox', { name: 'Mitarbeiter suchen' })).toHaveValue('');
    await expect(page.getByRole('combobox', { name: 'Abteilung' })).toHaveText('Alle Abteilungen');
    await expect(page.getByRole('combobox', { name: 'Status' })).toHaveText('Aktiv');
});
