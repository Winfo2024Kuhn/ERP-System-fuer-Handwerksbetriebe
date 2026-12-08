import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { listenSeite, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Mitarbeiter-Detailansicht: Lohn unter „Konditionen“ und „Stundenlohn-Verlauf“ sieht nur ein Admin,
 * den Reiter „Lohnabrechnungen“ jeder mit Lohnrecht (Admin, Geschäftsführer; laut /api/lohnabrechnungen/berechtigung).
 * Kein Backend: alle /api-Routen gestubbt. Nur Dummy-Daten (Max Mustermann).
 */

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const MAX = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', strasse: 'Musterstraße 1', plz: '12345', ort: 'Musterstadt',
    email: 'max@example.invalid', telefon: null, festnetz: null, qualifikation: 'Facharbeiter', stundenlohn: 21.5,
    geburtstag: null, eintrittsdatum: '2024-01-01', aktiv: true, fuehrtZeitkonto: false, abteilungIds: [], abteilungNames: 'Werkstatt',
    hatAnmeldeCode: false, jahresUrlaub: 30, lohnart: 'STUNDENLOHN', keineVerkaufbarenStunden: false,
};
const ABRECHNUNG = {
    id: 1, mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', steuerberaterId: null, steuerberaterName: null, jahr: 2026, monat: 3,
    originalDateiname: 'Lohn_2026_03.pdf', downloadUrl: '#', bruttolohn: 3000, nettolohn: 2000, importDatum: '2026-04-01', status: 'IMPORTIERT', hatPdf: true,
};

/** Von Hand nachgetragen: ohne PDF und ohne Nettolohn. */
const NACHGETRAGEN = { ...ABRECHNUNG, id: 2, monat: 2, bruttolohn: 2879.8, nettolohn: null, originalDateiname: null, downloadUrl: null,
    hatPdf: false, status: 'VON_HAND' };

async function stubbe(page: Page, admin: boolean, darfLohnSehen = admin) {
    const geladen: string[] = [];
    const abrechnungen: object[] = [ABRECHNUNG];
    await page.route('**/api/**', async (route) => {
        const pfad = new URL(route.request().url()).pathname;
        geladen.push(pfad);
        if (pfad === '/api/lohnabrechnungen/berechtigung') return json(route, { darfLohnSehen });
        if (pfad === '/api/lohnabrechnungen' && route.request().method() === 'POST') {
            abrechnungen.unshift(NACHGETRAGEN);
            return json(route, { id: 2 }, 201);
        }
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: [admin ? 'ADMIN' : 'USER'], admin, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/mitarbeiter/seite') return json(route, listenSeite([admin ? MAX : { ...MAX, stundenlohn: null, lohnart: null }], route.request().url()));
        if (pfad === '/api/mitarbeiter') return json(route, [admin ? MAX : { ...MAX, stundenlohn: null, lohnart: null }]);
        if (pfad === '/api/lohnabrechnungen/mitarbeiter/4') return darfLohnSehen ? json(route, abrechnungen) : json(route, {}, 403);
        return json(route, []);
    });
    await stubbeZeiterfassungSichtbarkeit(page, false);
    return geladen;
}

async function oeffneMax(page: Page) {
    await page.goto('/mitarbeiter');
    await page.getByText('Mustermann', { exact: true }).click();
    await expect(page.getByRole('heading', { level: 1, name: /Mustermann, Max/i })).toBeVisible();
}

test('Admin sieht Lohn, Lohnabrechnungen und Stundenlohn-Verlauf', async ({ page }, info) => {
    await stubbe(page, true);
    await oeffneMax(page);
    const leiste = page.getByTestId('mitarbeiter-reiterleiste');
    await expect(leiste.getByRole('button')).toHaveText(['Dokumente', 'Notizen', 'Lohnabrechnungen', 'Stundenlohn-Verlauf']);
    await expect(page.getByText('Stundenlohn', { exact: true })).toBeVisible();

    await leiste.getByRole('button', { name: 'Lohnabrechnungen' }).click();
    await expect(page.getByText('März 2026')).toBeVisible();
    await expect(page.getByText(/Brutto: 3\.000,00\s€/)).toBeVisible();
    await designPruefung(page, info, 'mitarbeiter-lohnabrechnungen-admin', { primaerAktion: page.getByRole('button', { name: 'Bearbeiten', exact: true }) });
});

test('Nicht-Admin sieht weder Lohn noch Lohn-Reiter und lädt keine Lohnabrechnungen', async ({ page }, info) => {
    const geladen = await stubbe(page, false);
    await oeffneMax(page);
    const leiste = page.getByTestId('mitarbeiter-reiterleiste');
    await expect(leiste.getByRole('button')).toHaveText(['Dokumente', 'Notizen']);
    await expect(page.getByText('Jahresurlaub')).toBeVisible();
    await expect(page.getByText('Stundenlohn', { exact: true })).toHaveCount(0);
    await expect(page.getByText('Keine Dokumente vorhanden')).toBeVisible();
    expect(geladen.filter(p => p !== '/api/lohnabrechnungen/berechtigung')
        .some(p => p.includes('lohnabrechnungen') || p.includes('stundenlohn-historie'))).toBe(false);
    await designPruefung(page, info, 'mitarbeiter-detail-ohne-lohn', { primaerAktion: page.getByRole('button', { name: 'Bearbeiten', exact: true }) });
});

test('Geschäftsführer oder Abteilung mit Lohn-Recht sieht Lohnabrechnungen und den Stundenlohn-Verlauf', async ({ page }) => {
    await stubbe(page, false, true);
    await oeffneMax(page);
    const leiste = page.getByTestId('mitarbeiter-reiterleiste');
    await expect(leiste.getByRole('button')).toHaveText(['Dokumente', 'Notizen', 'Lohnabrechnungen', 'Stundenlohn-Verlauf']);
    await leiste.getByRole('button', { name: 'Lohnabrechnungen' }).click();
    await expect(page.getByText(/Brutto: 3\.000,00\s€/)).toBeVisible();
});

test('Lohnabrechnung am Mitarbeiter von Hand nachtragen, Zeile ohne PDF', async ({ page }, info) => {
    await stubbe(page, true);
    await oeffneMax(page);
    await page.getByTestId('mitarbeiter-reiterleiste').getByRole('button', { name: 'Lohnabrechnungen' }).click();

    await page.getByRole('button', { name: 'Lohnabrechnung nachtragen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Lohnabrechnung nachtragen' });
    await expect(dialog.getByRole('combobox', { name: 'Mitarbeiter' })).toHaveText(/Max Mustermann/);
    await expect(dialog.getByRole('combobox', { name: 'Mitarbeiter' })).toBeDisabled();
    await expect(dialog.getByRole('combobox', { name: 'Monat' })).toBeEnabled();
    await dialog.getByRole('combobox', { name: 'Monat' }).click();
    await page.getByRole('option', { name: 'Februar' }).click();
    await dialog.getByRole('combobox', { name: 'Jahr' }).click();
    await page.getByRole('option', { name: '2026' }).click();
    await dialog.getByRole('textbox', { name: 'Bruttolohn in €' }).fill('2.879,80');
    await dialog.getByRole('button', { name: 'Lohnabrechnung speichern' }).click();

    await expect(page.getByText('Lohnabrechnung für Max Mustermann, Februar 2026 gespeichert.')).toBeVisible();
    await expect(page.getByText(/Brutto: 2\.879,80\s€/)).toBeVisible();
    await expect(page.getByText('Von Hand nachgetragen')).toHaveCount(1);
    await designPruefung(page, info, 'mitarbeiter-lohnabrechnung-nachgetragen', {
        primaerAktion: page.getByRole('button', { name: 'Bearbeiten', exact: true }),
    });
});
