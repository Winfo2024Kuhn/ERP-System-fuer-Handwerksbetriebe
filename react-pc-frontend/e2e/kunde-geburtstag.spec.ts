import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { KEIN_SKONTO } from './hilfen/skonto';

/**
 * Kalender PR B: Geburtstag des Kunden selbst.
 * Ein Ablauf: Akte öffnen -> Bearbeiten -> Geburtstag eintippen -> Aktualisieren ->
 * die Akte zeigt „Geburtstag 17.12.“ ohne Jahr. /api komplett gestubbt, nur Dummy-Daten.
 */

const KUNDE_ID = 7;

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

function akte(geburtstag: string | null) {
    return {
        id: KUNDE_ID,
        kundennummer: '1007',
        name: 'Muster GmbH',
        ansprechspartner: null,
        ansprechpartnerAnzahl: 0,
        geburtstag,
        zahlungsziel: 8,
        kundenEmails: ['max@example.com'],
        statistik: { projektAnzahl: 0, anfrageAnzahl: 0, emailAdresseAnzahl: 1, gesamtUmsatz: 0, gesamtErgebnis: 0 },
        emailAnzahl: 0,
        projekte: [],
        anfragen: [],
        geschaeftsdokumente: [],
        notizen: [],
    };
}

async function stubbeKundenApi(page: Page, gespeichert: Record<string, unknown>[]) {
    let geburtstag: string | null = null;
    await page.route('**/api/**', (route) => {
        const pfad = new URL(route.request().url()).pathname;
        const methode = route.request().method();
        if (pfad === '/api/firma/skonto') return json(route, KEIN_SKONTO);
        if (pfad === '/api/auth/me') {
            return json(route, {
                id: 1, username: 'anna.buero', displayName: 'Anna Büro',
                active: true, roles: ['USER'], admin: false, requiresInitialSetup: false,
            });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/kunden' && methode === 'GET') return json(route, { kunden: [], gesamt: 0 });
        if (pfad === `/api/kunden/${KUNDE_ID}` && methode === 'PUT') {
            const body = route.request().postDataJSON() as Record<string, unknown>;
            gespeichert.push(body);
            geburtstag = (body.geburtstag as string | null) ?? null;
            // Wie der Server: Die Antwort aufs Speichern (KundeListItemDto) enthält keinen Geburtstag.
            return json(route, { id: KUNDE_ID, kundennummer: '1007', name: 'Muster GmbH' });
        }
        if (pfad === `/api/kunden/${KUNDE_ID}`) return json(route, akte(geburtstag));
        return json(route, []);
    });
}

test.describe('Kunde: eigener Geburtstag', () => {
    test('Geburtstag eintragen, speichern und in der Akte ohne Jahr sehen', async ({ page }, testInfo) => {
        const gespeichert: Record<string, unknown>[] = [];
        await stubbeKundenApi(page, gespeichert);
        await page.goto(`/kunden?kundeId=${KUNDE_ID}`);
        await expect(page.getByText('8 Tage')).toBeVisible();

        await page.getByRole('button', { name: /Bearbeiten/ }).click();
        const feld = page.getByLabel('Geburtstag', { exact: true });
        await expect(page.getByText(/Anrede und Geburtstag gehören zum Kunden selbst/)).toBeVisible();
        await designPruefung(page, testInfo, 'kunde-geburtstag-formular', {
            primaerAktion: page.getByRole('button', { name: 'Speichern' }),
        });

        await feld.click();
        await page.getByLabel('Datum eingeben').fill('17.12.1980');
        await page.getByRole('button', { name: 'Übernehmen' }).click();
        await expect(feld).toHaveText(/17\.12\.1980/);
        await page.getByRole('button', { name: 'Speichern' }).click();

        await expect(page.getByText('17.12.', { exact: true })).toBeVisible();
        expect(gespeichert).toHaveLength(1);
        expect(gespeichert[0].geburtstag).toBe('1980-12-17');
        await expect(page.getByText(/1980/)).toHaveCount(0);
        await designPruefung(page, testInfo, 'kunde-geburtstag-akte', {
            primaerAktion: page.getByRole('button', { name: /Bearbeiten/ }),
        });

        // Direkt nochmal bearbeiten: Der Geburtstag steht im Formular und bleibt beim Speichern erhalten.
        await page.getByRole('button', { name: /Bearbeiten/ }).click();
        await expect(page.getByLabel('Geburtstag', { exact: true })).toHaveText(/17\.12\.1980/);
        await page.getByRole('button', { name: 'Speichern' }).click();
        await expect(page.getByText('17.12.', { exact: true })).toBeVisible();
        expect(gespeichert).toHaveLength(2);
        expect(gespeichert[1].geburtstag).toBe('1980-12-17');
    });
});
