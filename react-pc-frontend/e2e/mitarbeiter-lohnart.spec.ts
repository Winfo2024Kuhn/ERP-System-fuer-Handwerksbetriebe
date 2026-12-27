import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { listenSeite, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { firmaThema } from './hilfen/firma';

/**
 * Lohn am Mitarbeiter (Lohnart) und Minijob-Grenze unter Firma → Lohn-Stammdaten.
 * Kein Backend: alle /api-Routen gestubbt. Nur Dummy-Daten (Erika Musterfrau).
 */

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const ADMIN = { id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false };
const ERIKA = {
    id: 7, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true, abteilungIds: [], abteilungNames: '', jahresUrlaub: 20,
    stundenlohn: 12, hatAnmeldeCode: false, istGeschaeftsfuehrer: false, beschaeftigungsart: 'MINIJOB', eintrittsdatum: '2026-01-01',
    lohnart: 'STUNDENLOHN', festerMonatslohn: null, keineVerkaufbarenStunden: false, monatslohnAktuell: null,
};
const ZEITKONTO = {
    mitarbeiterId: 7, mitarbeiterVersion: 1, mitarbeiterName: 'Erika Musterfrau', fuehrtZeitkonto: true,
    eingerichtet: false, hinweis: 'Bitte zuerst die Arbeitszeit einrichten.', aktuell: null, letzteVersion: null, historie: [],
};

async function stubbe(page: Page) {
    const schreibvorgaenge: { methode: string; pfad: string; body: Record<string, unknown> }[] = [];
    let erika: Record<string, unknown> = { ...ERIKA };
    let grenzen = [{ id: 1, gueltigAb: '2026-01-01', betragMonat: 603 }];
    await page.route('**/api/**', async (route) => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        const methode = anfrage.method();
        if (methode !== 'GET') schreibvorgaenge.push({ methode, pfad, body: (anfrage.postDataJSON() ?? {}) as Record<string, unknown> });
        if (pfad === '/api/auth/me') return json(route, ADMIN);
        if (pfad === '/api/lohnabrechnungen/berechtigung') return json(route, { darfLohnSehen: true });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/mitarbeiter/seite') return json(route, listenSeite([erika], anfrage.url()));
        if (pfad === '/api/mitarbeiter') return json(route, [erika]);
        if (pfad === '/api/mitarbeiter/7' && methode === 'PUT') {
            const body = anfrage.postDataJSON() as Record<string, unknown>;
            erika = { ...erika, ...body, monatslohnAktuell: body.lohnart === 'MINIJOB_GRENZE' ? 603 : null };
            return json(route, erika);
        }
        if (pfad === '/api/lohn-stammdaten/minijob-grenzen') {
            if (methode === 'POST') {
                const neu = { id: 2, ...(anfrage.postDataJSON() as { gueltigAb: string; betragMonat: number }) };
                grenzen = [neu, ...grenzen];
                return json(route, neu, 201);
            }
            return json(route, grenzen);
        }
        // Der Bearbeiten-Dialog lädt für Admins immer das Zeitkonto mit.
        if (pfad === '/api/zeitverwaltung/zeitkonten/7') return json(route, ZEITKONTO);
        return json(route, []);
    });
    // Resturlaub spielt hier keine Rolle.
    await stubbeZeiterfassungSichtbarkeit(page, false);
    return schreibvorgaenge;
}

test('Minijobberin auf Minijob-Grenze stellen, als Büro markieren und speichern', async ({ page }, info) => {
    const schreibvorgaenge = await stubbe(page);
    await page.goto('/mitarbeiter');
    await page.getByText('Musterfrau', { exact: true }).click();
    await expect(page.getByText('Stundenlohn', { exact: true })).toBeVisible();
    await page.getByRole('button', { name: 'Bearbeiten' }).click();

    const dialog = page.getByRole('dialog');
    const minijob = dialog.getByRole('radio', { name: 'Minijob-Grenze' });
    await minijob.click();
    await expect(dialog.getByText(/Zurzeit 603,00\s€\s*im Monat, laut Firma/)).toBeVisible();
    await expect(dialog.getByRole('textbox', { name: /Stundenlohn/ })).toHaveCount(0);
    await dialog.getByRole('switch', { name: 'Keine verkaufbaren Stunden (z. B. Büro)' }).click();

    await dialog.getByRole('button', { name: 'Mehr zu: Lohn' }).click();
    await expect(page.getByRole('dialog', { name: 'Lohn' })).toContainText('Minijob-Grenze');
    await designPruefung(page, info, 'mitarbeiter-lohnart-info', { primaerAktion: minijob });
    await page.keyboard.press('Escape');
    await designPruefung(page, info, 'mitarbeiter-lohnart-minijob', { primaerAktion: minijob });

    await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText('Mitarbeiter gespeichert.')).toBeVisible();
    expect(schreibvorgaenge.find(s => s.methode === 'PUT')?.body).toMatchObject({ lohnart: 'MINIJOB_GRENZE', festerMonatslohn: null, keineVerkaufbarenStunden: true });
    await expect(page.getByText('Lohn: Minijob-Grenze')).toBeVisible();
    await expect(page.getByText(/^603,00\s€ im Monat$/)).toBeVisible();
    await expect(page.getByText('Büro, keine verkaufbaren Stunden')).toBeVisible();
});

test('Neue Minijob-Grenze unter Firma → Lohn-Stammdaten eintragen', async ({ page }, info) => {
    const schreibvorgaenge = await stubbe(page);
    await page.goto('/firma?reiter=lohn-stammdaten');
    await firmaThema(page, 'Minijob-Grenze').click();
    await expect(page.getByRole('row', { name: /01\.01\.2026/ })).toContainText('603,00');
    await page.getByRole('button', { name: 'Mehr zu: Minijob-Grenze' }).click();
    await expect(page.getByRole('dialog', { name: 'Minijob-Grenze' })).toContainText('meist zum 1. Januar');
    await designPruefung(page, info, 'lohn-stammdaten-minijob-info');
    await page.keyboard.press('Escape');

    await page.getByRole('button', { name: 'Grenze eintragen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Minijob-Grenze eintragen' });
    await dialog.getByRole('textbox', { name: 'Betrag im Monat (€)' }).fill('633');
    await designPruefung(page, info, 'lohn-stammdaten-minijob-dialog', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('Minijob-Grenze gespeichert.')).toBeVisible();
    const jahr = new Date().getFullYear() + 1;
    await expect(page.getByRole('row', { name: new RegExp(`01\\.01\\.${jahr}`) })).toContainText('633,00');
    expect(schreibvorgaenge.find(s => s.methode === 'POST')?.body).toEqual({ gueltigAb: `${jahr}-01-01`, betragMonat: 633 });
    await designPruefung(page, info, 'lohn-stammdaten-minijob-liste', { primaerAktion: page.getByRole('button', { name: 'Grenze eintragen' }) });
});
