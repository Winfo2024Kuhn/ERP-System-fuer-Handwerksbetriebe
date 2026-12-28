import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { listenSeite, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Mitarbeiter ändern nur Admins: Alle anderen sehen Stammdaten, Dokumente und Notizen (mit Lohnrecht auch
 * Löhne und Lohnabrechnungen), aber keinen Knopf zum Ändern. Jeder schreibende Aufruf fiele hier auf.
 * Kein Backend: alle /api-Routen gestubbt. Nur Dummy-Daten (Max Mustermann).
 */

const HINWEIS = 'Du kannst hier nur ansehen. Ändern können das nur Admins.';

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const MAX = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', strasse: 'Musterstraße 1', plz: '12345', ort: 'Musterstadt',
    email: 'max@example.invalid', telefon: null, festnetz: null, qualifikation: 'Facharbeiter', stundenlohn: 21.5,
    geburtstag: null, eintrittsdatum: '2024-01-01', aktiv: true, fuehrtZeitkonto: false, abteilungIds: [], abteilungNames: 'Werkstatt',
    hatAnmeldeCode: true, jahresUrlaub: 30, lohnart: 'STUNDENLOHN', keineVerkaufbarenStunden: false,
};
const DOKUMENT = { id: 7, originalDateiname: 'Arbeitsvertrag_Max_Mustermann.pdf', dateityp: 'application/pdf', dateigroesse: 20480,
    uploadDatum: '2026-03-02T10:00:00', dokumentGruppe: 'DIVERSE_DOKUMENTE', url: '/api/dateien/7' };
const NOTIZ = { id: 9, inhalt: 'Schlüssel für Halle 2 bekommen', erstelltAm: '2026-03-05T08:30:00', mitarbeiterId: 4 };
const ABRECHNUNG = {
    id: 1, mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', steuerberaterId: null, steuerberaterName: null, jahr: 2026, monat: 3,
    originalDateiname: 'Lohn_2026_03.pdf', downloadUrl: '/api/lohnabrechnungen/1/download', bruttolohn: 3000, nettolohn: 2000,
    importDatum: '2026-04-01', status: 'IMPORTIERT', hatPdf: true, anzahlFassungen: 1,
};

/** Liefert die Liste aller schreibenden Aufrufe; sie muss leer bleiben. */
async function stubbe(page: Page, { darfLohnSehen = false, leer = false } = {}) {
    const schreibend: string[] = [];
    const max = darfLohnSehen ? MAX : { ...MAX, stundenlohn: null, lohnart: null };
    await page.route('**/api/**', route => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        if (anfrage.method() !== 'GET') {
            schreibend.push(`${anfrage.method()} ${pfad}`);
            return json(route, { message: 'Das können nur Admins.' }, 403);
        }
        switch (pfad) {
            case '/api/auth/me': return json(route, { id: 1, displayName: 'Erika Musterfrau', username: 'erika', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
            case '/api/notifications/summary': return json(route, { totalCount: 0, categories: [], recentItems: [] });
            case '/api/mitarbeiter/seite': return json(route, listenSeite(leer ? [] : [max], anfrage.url()));
            case '/api/mitarbeiter/4': return json(route, max);
            case '/api/mitarbeiter/4/dokumente': return json(route, [DOKUMENT]);
            case '/api/mitarbeiter/4/notizen': return json(route, [NOTIZ]);
            case '/api/mitarbeiter/4/stundenlohn-historie': return json(route, [{ id: 3, mitarbeiterId: 4, stundenlohn: 21.5, gueltigAb: '2024-01-01' }]);
            case '/api/lohnabrechnungen/berechtigung': return json(route, { darfLohnSehen });
            case '/api/lohnabrechnungen/mitarbeiter/4': return json(route, [ABRECHNUNG]);
            default: return json(route, []);
        }
    });
    await stubbeZeiterfassungSichtbarkeit(page, false);
    return schreibend;
}

const reiter = (page: Page, name: string) => page.getByTestId('mitarbeiter-reiterleiste').getByRole('button', { name });
const zurueck = (page: Page) => page.getByRole('button', { name: 'Zurück', exact: true });

async function keineKnoepfe(page: Page, namen: string[]) {
    for (const name of namen) await expect(page.getByRole('button', { name, exact: true })).toHaveCount(0);
}

test('Nicht-Admin sieht Mitarbeiter, kann nichts ändern', async ({ page }, info) => {
    const schreibend = await stubbe(page);
    await page.goto('/mitarbeiter');
    await expect(page.getByText('Mustermann', { exact: true })).toBeVisible();
    await keineKnoepfe(page, ['Neuer Mitarbeiter']);
    await designPruefung(page, info, 'mitarbeiter-uebersicht-nur-ansehen');

    await page.getByText('Mustermann', { exact: true }).click();
    await expect(page.getByText(HINWEIS)).toBeVisible();
    await expect(page.getByText(DOKUMENT.originalDateiname)).toBeVisible();
    await expect(page.getByTitle('Vorschau')).toBeVisible();
    await expect(page.getByText('Datei hochladen')).toHaveCount(0);
    await keineKnoepfe(page, ['Bearbeiten', 'Mitarbeiter löschen', 'QR-Code']);
    await designPruefung(page, info, 'mitarbeiter-detail-nur-ansehen', { primaerAktion: zurueck(page) });

    await reiter(page, 'Notizen').click();
    await expect(page.getByText(NOTIZ.inhalt)).toBeVisible();
    await keineKnoepfe(page, ['Neue Notiz', 'Notiz löschen']);
    await designPruefung(page, info, 'mitarbeiter-notizen-nur-ansehen', { primaerAktion: zurueck(page) });
    expect(schreibend).toEqual([]);
});

test('Mit Lohnrecht, aber ohne Admin: Lohnabrechnungen und Stundenlohn nur ansehen', async ({ page }, info) => {
    const schreibend = await stubbe(page, { darfLohnSehen: true });
    await page.goto('/mitarbeiter');
    await page.getByText('Mustermann', { exact: true }).click();

    await reiter(page, 'Lohnabrechnungen').click();
    await expect(page.getByText(/Brutto: 3\.000,00\s€/)).toBeVisible();
    await expect(page.getByRole('button', { name: 'PDF ansehen' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'PDF herunterladen' })).toBeVisible();
    await keineKnoepfe(page, ['Lohnabrechnung nachtragen', 'Lohnabrechnung bearbeiten']);
    await designPruefung(page, info, 'mitarbeiter-lohnabrechnungen-nur-ansehen', { primaerAktion: zurueck(page) });

    await reiter(page, 'Stundenlohn-Verlauf').click();
    await expect(page.getByRole('cell', { name: '2024-01-01' })).toBeVisible();
    await keineKnoepfe(page, ['Neuer Eintrag']);
    await designPruefung(page, info, 'mitarbeiter-stundenlohn-nur-ansehen', { primaerAktion: zurueck(page) });
    expect(schreibend).toEqual([]);
});

test('Link aus dem Stundensatz-Rechner öffnet ohne Admin nur die Person', async ({ page }) => {
    await stubbe(page);
    await page.goto('/mitarbeiter?mitarbeiterId=4&feld=produktive-stunden');
    await expect(page.getByRole('heading', { level: 1, name: /Mustermann, Max/i })).toBeVisible();
    await expect(page.getByText(HINWEIS)).toBeVisible();
    await expect(page).toHaveURL(/\/mitarbeiter$/);
    await expect(page.getByRole('dialog')).toHaveCount(0);
});

test('Noch keine Mitarbeiter: ohne Admin steht da, wer sie anlegt', async ({ page }, info) => {
    await stubbe(page, { leer: true });
    await page.goto('/mitarbeiter');
    await expect(page.getByText('Neue Mitarbeiter legt ein Admin an.')).toBeVisible();
    await keineKnoepfe(page, ['Neuer Mitarbeiter']);
    await designPruefung(page, info, 'mitarbeiter-leer-nur-ansehen');
});
