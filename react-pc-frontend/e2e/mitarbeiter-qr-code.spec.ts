import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { PIXEL_PNG, listenSeite, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * QR-Code-Dialog der Mitarbeiter-Detailseite: Der Code kommt nicht mit der Liste,
 * sondern erst beim Öffnen (`GET …/anmelde-code`). „Neuen Code erstellen“ fragt nach,
 * ersetzt den Code (`POST …/anmelde-code`) und zeigt den neuen an.
 * DSGVO: erfundener Mitarbeiter, erfundene Codes.
 */

const MITARBEITER_ID = 42;
const ALTER_CODE = '0f8e2c1a-9b7d-4e3f-a6c5-1d2b3c4e5f60';
const NEUER_CODE = '7a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d';

function json(route: Route, body: unknown) {
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
}

/** Adressen aller angefragten QR-Bilder; nach „Neuen Code erstellen“ muss das Bild neu geladen werden. */
const bildAnfragen: string[] = [];

async function stubMitarbeiterApi(page: Page) {
    bildAnfragen.length = 0;
    const pixel = Buffer.from(PIXEL_PNG.split(',')[1], 'base64');
    let code = ALTER_CODE;
    await page.route('**/api/**', (route) => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') {
            return json(route, {
                id: 1, username: 'anna.buero', displayName: 'Anna Büro',
                active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false, mitarbeiter: { id: 1 },
            });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/mitarbeiter/seite') {
            return json(route, listenSeite([{
                id: MITARBEITER_ID, vorname: 'Max', nachname: 'Mustermann', strasse: null, plz: null, ort: null,
                email: null, telefon: null, festnetz: null, qualifikation: null, stundenlohn: null,
                geburtstag: null, eintrittsdatum: null, aktiv: true, abteilungIds: [], abteilungNames: null,
                hatAnmeldeCode: true, jahresUrlaub: 30,
            }], route.request().url()));
        }
        if (pfad === `/api/mitarbeiter/${MITARBEITER_ID}/anmelde-code`) {
            if (route.request().method() === 'POST') code = NEUER_CODE;
            return json(route, { vorhanden: true, anzeigbar: true, code });
        }
        if (pfad === `/api/mitarbeiter/${MITARBEITER_ID}/qr-code`) {
            bildAnfragen.push(route.request().url());
            return route.fulfill({ status: 200, contentType: 'image/png', body: pixel });
        }
        if (pfad === '/api/urlaub/uebertrag') {
            return json(route, { jahr: 2026, tage: 0, berechnet: 0, manuell: false, verfallsdatum: '2026-03-31' });
        }
        return json(route, []);
    });
}

test('QR-Code-Dialog: Code beim Öffnen laden, kopieren und bei verlorenem Handy ersetzen', async ({ page, context }, testInfo) => {
    await context.grantPermissions(['clipboard-read', 'clipboard-write']);
    await stubMitarbeiterApi(page);
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/mitarbeiter');

    await page.getByText('Mustermann', { exact: true }).click();
    await page.getByRole('button', { name: 'QR-Code', exact: true }).click();

    const dialog = page.getByRole('dialog', { name: 'QR-Code für die Handy-App' });
    await expect(dialog.getByText(ALTER_CODE, { exact: true })).toBeVisible();
    await expect(dialog.getByText('Code von Hand eingeben', { exact: false })).toBeVisible();
    await expect(dialog.getByText('Mit diesem QR-Code meldet sich Max in der Handy-App an. Der Code läuft nicht ab.')).toBeVisible();

    await dialog.getByRole('button', { name: 'Code kopieren' }).click();
    expect(await page.evaluate(() => navigator.clipboard.readText())).toBe(ALTER_CODE);

    await designPruefung(page, testInfo, 'mitarbeiter-qr-code-dialog', {
        primaerAktion: dialog.getByRole('button', { name: 'Herunterladen' }),
    });

    // Info am Titel: geöffnet nichts abgeschnitten.
    await dialog.getByRole('button', { name: 'Mehr zu: Anmelde-Code' }).click();
    await expect(page.getByText('Das Programm speichert ihn verschlüsselt.', { exact: false })).toBeInViewport();
    await designPruefung(page, testInfo, 'mitarbeiter-qr-code-info');
    await page.keyboard.press('Escape');

    await dialog.getByRole('button', { name: 'Neuen Code erstellen', exact: true }).click();
    const rueckfrage = page.getByRole('dialog', { name: 'Neuen Code erstellen?' });
    await expect(rueckfrage.getByText('Jedes Handy, das damit angemeldet ist, wird abgemeldet.', { exact: false })).toBeVisible();
    await designPruefung(page, testInfo, 'mitarbeiter-qr-code-rueckfrage');
    await rueckfrage.getByRole('button', { name: 'Neuen Code erstellen', exact: true }).click();

    await expect(dialog.getByText(NEUER_CODE, { exact: true })).toBeVisible();
    await expect(page.getByText('Neuer Code erstellt. Der alte gilt nicht mehr.')).toBeVisible();
    // Das Bild zeigt den neuen QR-Code: eine zweite, andere Bildanfrage, nie mit dem Code in der Adresse.
    await expect.poll(() => new Set(bildAnfragen).size).toBe(2);
    expect(bildAnfragen.some(a => a.includes(NEUER_CODE) || a.includes(ALTER_CODE))).toBe(false);
});
