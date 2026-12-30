import type { Page, Route } from '@playwright/test';
import { listenSeite, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { expect, test } from './hilfen/test';

// Austrittsdatum und Position am Mitarbeiter, Weg zum Organigramm. Ohne Backend, nur Dummy-Daten.

const json = (route: Route, body: unknown) => route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
const ADMIN = { id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false };
const ERIKA = {
    id: 7, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true, abteilungIds: [], abteilungNames: '', jahresUrlaub: 30, stundenlohn: 20,
    hatAnmeldeCode: false, istGeschaeftsfuehrer: false, beschaeftigungsart: 'VOLLZEIT', eintrittsdatum: '2020-03-01', austrittsdatum: '2027-01-31',
    lohnart: 'STUNDENLOHN', festerMonatslohn: null, keineVerkaufbarenStunden: false, monatslohnAktuell: null, positionId: 2, positionName: 'Werkstattleiter',
};

async function stubbe(page: Page) {
    const gespeichert: Record<string, unknown>[] = [];
    let erika: Record<string, unknown> = { ...ERIKA };
    await page.clock.setFixedTime(new Date('2026-12-30T10:00:00'));
    await page.route('**/api/**', (route) => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') return json(route, ADMIN);
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/lohnabrechnungen/berechtigung') return json(route, { darfLohnSehen: true });
        if (pfad === '/api/mitarbeiter/seite') return json(route, listenSeite([erika], route.request().url()));
        if (pfad === '/api/positionen') return json(route, [{ id: 1, name: 'Bauleiter', beschreibung: null, anzahlMitarbeiter: 0 }, { id: 2, name: 'Werkstattleiter', beschreibung: null, anzahlMitarbeiter: 1 }]);
        if (pfad === '/api/mitarbeiter/7' && route.request().method() === 'PUT') {
            const body = route.request().postDataJSON() as Record<string, unknown>;
            gespeichert.push(body);
            erika = { ...erika, ...body };
            return json(route, erika);
        }
        if (pfad === '/api/zeitverwaltung/zeitkonten/7') {
            return json(route, { mitarbeiterId: 7, mitarbeiterVersion: 1, mitarbeiterName: 'Erika Musterfrau', fuehrtZeitkonto: true, eingerichtet: false, hinweis: 'Bitte zuerst die Arbeitszeit einrichten.', aktuell: null, letzteVersion: null, historie: [] });
        }
        return json(route, []);
    });
    await stubbeZeiterfassungSichtbarkeit(page, false);
    return gespeichert;
}

test('Austritt und Position auf Karte, Seite und im Formular', async ({ page }, info) => {
    const gespeichert = await stubbe(page);
    await page.goto('/mitarbeiter');
    await expect(page.getByText('bis 31.01.2027')).toBeVisible();
    await expect(page.getByRole('link', { name: /Organigramm/ })).toHaveAttribute('href', /organigramm-editor/);
    await designPruefung(page, info, 'mitarbeiter-uebersicht-austritt', { primaerAktion: page.getByRole('button', { name: /Neuer Mitarbeiter/ }) });

    await page.getByText('Musterfrau', { exact: true }).click();
    await expect(page.getByText('31.01.2027')).toBeVisible();
    await expect(page.getByText('Werkstattleiter')).toBeVisible();
    await designPruefung(page, info, 'mitarbeiter-seiteninfo-austritt', { strengePruefungen: false });

    await page.getByRole('button', { name: 'Bearbeiten' }).click();
    const dialog = page.getByRole('dialog');
    const austritt = dialog.locator('#austrittsdatum');
    await austritt.scrollIntoViewIfNeeded();
    await expect(austritt).toBeVisible();
    await designPruefung(page, info, 'mitarbeiter-dialog-austritt', { strengePruefungen: false });
    await dialog.getByRole('button', { name: 'Mehr zu: Austrittsdatum' }).click();
    await expect(page.getByText(/Trag den letzten Arbeitstag ein/)).toBeVisible();
    await page.keyboard.press('Escape');
    await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText('Mitarbeiter gespeichert.')).toBeVisible();
    expect(gespeichert[0]).toMatchObject({ austrittsdatum: '2027-01-31', positionId: 2, aktiv: true });
});
