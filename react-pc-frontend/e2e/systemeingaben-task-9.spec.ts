import { type Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { listenSeite, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { firmaThema } from './hilfen/firma';

const ARBEITSZEIT = {
    montagStunden: 8, dienstagStunden: 8, mittwochStunden: 8, donnerstagStunden: 8,
    freitagStunden: 8, samstagStunden: 0, sonntagStunden: 0, buchungStartZeit: null, buchungEndeZeit: null,
};

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

test('Systemeingaben Task9: Arbeitszeit mit Kommawerten und eigener Zeitauswahl', async ({ page }, testInfo) => {
    const previews: Record<string, unknown>[] = [];
    const nativeDialogs: string[] = [];
    page.on('dialog', dialog => { nativeDialogs.push(dialog.type()); void dialog.dismiss(); });
    await page.route('**/api/**', (route) => {
        const pfad = new URL(route.request().url()).pathname;
        const methode = route.request().method();
        const mitarbeiter = {
            id: 42, vorname: 'Max', nachname: 'Mustermann', strasse: null, plz: null, ort: null,
            email: 'max.mustermann@example.invalid', telefon: null, festnetz: null, qualifikation: null,
            stundenlohn: null, geburtstag: null, eintrittsdatum: '2026-01-01', aktiv: true,
            fuehrtZeitkonto: true, abteilungIds: [], abteilungNames: null, hatAnmeldeCode: false, jahresUrlaub: 30,
        };
        const zeitkonto = {
            mitarbeiterId: 42, mitarbeiterVersion: 7, mitarbeiterName: 'Max Mustermann', fuehrtZeitkonto: true,
            eingerichtet: false, hinweis: 'Bitte zuerst die Arbeitszeit einrichten.', aktuell: null, letzteVersion: null, historie: [],
        };
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/mitarbeiter/seite') return json(route, listenSeite([mitarbeiter], route.request().url()));
        if (pfad === '/api/mitarbeiter') return json(route, [mitarbeiter]);
        if (pfad === '/api/abteilungen') return json(route, []);
        if (pfad === '/api/zeitverwaltung/zeitkonten/42') return json(route, zeitkonto);
        if (pfad === '/api/zeitverwaltung/zeitkontenmodelle') return json(route, [{ id: 3, version: 2, bezeichnung: 'Vollzeit Werkstatt', arbeitszeit: ARBEITSZEIT }]);
        if (pfad === '/api/zeitverwaltung/zeitkonten/42/vorschau' && methode === 'POST') {
            previews.push(route.request().postDataJSON());

            return json(route, { zeitkonto, gueltigVon: '2026-09-09', gespeichert: false, bestehendeAbwesenheiten: 1, hinweis: 'Offene Monate werden neu gerechnet.', monate: [{ jahr: 2026, monat: 9, abgeschlossen: false, saldoVorher: 2, saldoNachher: null, geaendert: false }] });
        }
        return json(route, []);
    });

    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/mitarbeiter');
    await page.getByText('Mustermann', { exact: true }).click();
    await page.getByRole('button', { name: 'Bearbeiten' }).click();
    await expect(page.getByText('Bitte zuerst die Arbeitszeit einrichten.')).toBeVisible();
    await page.getByRole('button', { name: 'Arbeitszeit einrichten' }).click();
    const dialog = page.getByRole('dialog').filter({ has: page.getByRole('heading', { name: 'Arbeitszeit einrichten' }) });
    await dialog.getByRole('combobox').click();
    await page.getByRole('option', { name: 'Vollzeit Werkstatt' }).click();
    await dialog.getByLabel('Diese Vorlage für diese Person individuell anpassen').check();
    const monday = dialog.getByRole('textbox', { name: 'Montag Stunden' });
    await monday.click(); await expect(monday).toHaveValue('8');
    const saturday = dialog.getByRole('textbox', { name: 'Samstag Stunden' });
    await expect(saturday).toHaveValue('0'); await saturday.click(); await expect(saturday).toHaveValue('');
    await dialog.getByRole('button', { name: 'Vorschau anzeigen' }).click();
    expect(previews).toHaveLength(0);
    await saturday.fill('8,');
    await dialog.getByRole('button', { name: 'Vorschau anzeigen' }).click();
    expect(previews).toHaveLength(0);
    await saturday.fill('8,5'); await saturday.press('Tab');
    const sunday = dialog.getByRole('textbox', { name: 'Sonntag Stunden' });
    await expect(sunday).toBeFocused(); await expect(sunday).toHaveValue(''); await sunday.fill('0');
    await expect(dialog.getByRole('textbox', { name: 'Früheste Buchung – optional' })).toHaveCount(0);
    const start = dialog.getByRole('textbox', { name: 'Späteste Buchung – optional' });
    await start.fill('25:99'); await dialog.getByRole('button', { name: 'Vorschau anzeigen' }).click();
    expect(previews).toHaveLength(0);
    await start.fill('17:30');
    await expect(dialog.locator('input[type="time"],input[type="number"],select')).toHaveCount(0);
    for (const close of await page.getByRole('button', { name: 'Benachrichtigung schließen' }).all()) await close.click();
    await designPruefung(page, testInfo, 'systemeingaben-task9-arbeitszeit', { primaerAktion: dialog.getByRole('button', { name: 'Vorschau anzeigen' }) });
    await dialog.getByRole('button', { name: 'Vorschau anzeigen' }).click();
    await expect.poll(() => previews.length).toBe(1);
    expect(previews[0]).toMatchObject({ arbeitszeit: { samstagStunden: 8.5, sonntagStunden: 0, buchungEndeZeit: '17:30' } });
    expect(nativeDialogs).toEqual([]);
});

test('Systemeingaben Task9: Firmenfarbe und ganze Mahntage', async ({ page }, testInfo) => {
    const saves: Record<string, unknown>[] = [];
    const firma = { id: 1, firmenname: 'Testbetrieb', firmenfarbe: '#500010', mahnverfahrenAktiv: true, tageBisZahlungserinnerung: 7, tageBisErsteMahnung: 7, tageBisZweiteMahnung: 7, mahnverfahrenNeuesZahlungszielTage: 7, bgSatzOverride: 0 };
    await page.route('**/api/**', route => {
        const path = new URL(route.request().url()).pathname;
        if (path === '/api/auth/me') return json(route, { id: 1, username: 'test', displayName: 'Test Büro', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        if (path === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (path === '/api/firma') {
            if (route.request().method() === 'PUT') { saves.push(route.request().postDataJSON()); return json(route, saves.at(-1)); }
            return json(route, firma);
        }
        if (path === '/api/firma/bg-satz') return json(route, { prozent: 0, quelle: 'KEINER', bescheidJahr: null, gewerkName: null });
        if (path === '/api/firma/bg-beitraege') return json(route, { eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 10 });
        return json(route, []);
    });
    await page.goto('/firma?reiter=firma&unterreiter=mahnverfahren');
    const days = page.getByRole('textbox', { name: 'Tage nach Fälligkeit' });
    await days.fill(''); await page.getByRole('button', { name: 'Speichern', exact: true }).click(); expect(saves).toHaveLength(0);
    await days.fill('8,5'); await page.getByRole('button', { name: 'Speichern', exact: true }).click(); expect(saves).toHaveLength(0);
    await days.fill('8'); await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect.poll(() => saves.length).toBe(1); expect(saves[0]).toMatchObject({ tageBisZahlungserinnerung: 8, firmenfarbe: '#500010' });
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    await firmaThema(page, /^Logo und Firmenfarbe/).click();
    await page.getByRole('button', { name: 'Firmenfarbe wählen', exact: true }).click();
    const palette = page.getByRole('dialog', { name: 'Firmenfarbe wählen auswählen' });
    await expect(palette).toBeVisible();
    await expect(palette.getByRole('textbox', { name: 'Hex-Farbwert' })).toBeFocused();
    await page.screenshot({ path: testInfo.outputPath('firmenfarbe.png') });
    await palette.getByRole('button', { name: 'Rose (#e11d48)' }).click();
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect.poll(() => saves.length).toBe(2); expect(saves[1]).toMatchObject({ tageBisZahlungserinnerung: 8, firmenfarbe: '#e11d48' });
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    await page.getByRole('tab', { name: /Unfallversicherung/ }).click();
    const percent = page.getByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' });
    await percent.click(); await expect(percent).toHaveValue(''); await percent.fill('8,5');
    await expect(page.locator('input[type="number"],input[type="color"],select')).toHaveCount(0);
    await page.screenshot({ path: testInfo.outputPath('unfallversicherung.png') });
});
