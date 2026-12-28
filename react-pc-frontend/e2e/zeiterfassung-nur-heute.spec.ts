import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { blockiereFremdeNetzwerkzugriffe, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { stubbeEinstellungen } from './hilfen/einstellungen';

/**
 * Zeitkalender ohne Admin-Recht: Zeiten nur für heute ändern, andere Tage und
 * Korrekturen nur ansehen. Ein Admin darf alles und kann die Regel lockern.
 * „Heute“ liefert der Server. Alles gestubbt, nur Dummy-Daten (Max Mustermann).
 */

const HEUTE = '2026-08-11';
const GRUND = 'Dieser Tag ist nicht heute. Zeiten ändern kann hier nur ein Admin. Bitte melde dich bei einem Admin.';

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

const tag = (nr: number, wochentag: number) => ({
    datum: `2026-08-${nr}`, wochentag, istFeiertag: false, feiertagName: null, sollStunden: 8, istStunden: 8,
    buchungen: [{
        id: nr, projektId: 1, arbeitsgangId: 1, projektName: 'Testprojekt Geländer', arbeitsgangName: 'Montage', typ: 'ARBEIT',
        startZeit: '07:00:00', endeZeit: '15:00:00', dauerMinuten: 480, dauerFormatiert: '8:00', notiz: '',
    }],
});

async function stubbeKalender(page: Page, optionen: { admin?: boolean; regelFehlt?: boolean } = {}) {
    const admin = optionen.admin ?? false;
    const geschrieben: { methode: string; pfad: string; body: unknown }[] = [];
    const stand = { regelFehlt: optionen.regelFehlt ?? false, regelAbrufe: 0 };
    await blockiereFremdeNetzwerkzugriffe(page);
    await page.route('**/api/**', (route) => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        if (anfrage.method() !== 'GET') {
            geschrieben.push({ methode: anfrage.method(), pfad, body: anfrage.postDataJSON() });
            return json(route, {});
        }
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.mustermann', vorname: 'Max', nachname: 'Mustermann', admin, roles: [admin ? 'ADMIN' : 'USER'], requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/mitarbeiter') return json(route, [{ id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true }]);
        if (pfad.endsWith('/berechtigung')) return json(route, { darfMonatAbschliessen: admin });
        if (pfad === '/api/zeitverwaltung/zeitkorrektur-regel') {
            stand.regelAbrufe++;
            return stand.regelFehlt ? json(route, {}, 500) : json(route, { heute: HEUTE, nurHeute: true });
        }
        if (pfad === '/api/zeitverwaltung/monatsabschluesse/1/2026/8') {
            return json(route, { mitarbeiterId: 1, jahr: 2026, monat: 8, festgeschrieben: false, version: 1, sollStunden: 168, gesamtIst: 24, differenz: -144, audit: [] });
        }
        if (pfad === '/api/zeitverwaltung/kalender') {
            return json(route, { jahr: 2026, monat: 8, sollStundenMonat: 168, istStundenMonat: 24, differenz: -144, tage: [tag(10, 1), tag(11, 2), tag(12, 3)] });
        }
        if (pfad === '/api/zeitkonto/korrekturen/mitarbeiter/1') {
            return json(route, [{ id: 7, mitarbeiterId: 1, mitarbeiterName: 'Max Mustermann', datum: '2026-08-03', stunden: 2, grund: 'Nachtrag Baustelle Mustermann', version: 1, erstelltAm: '2026-08-04', erstelltVon: 'Erika Musterfrau', storniert: false, typ: 'STUNDEN' }]);
        }
        return json(route, []);
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/zeitbuchungen?mitarbeiterId=1&jahr=2026&monat=8');
    return { geschrieben, stand };
}

const zelle = (page: Page, nr: string) => page.locator('[class*="min-h-32"]').filter({ has: page.getByText(nr, { exact: true }) }).first();
const tagesansicht = (page: Page) => page.getByRole('dialog', { name: 'Tageserfassung' });

test('Mitarbeiter: gestern und morgen nur ansehen, heute ändern und speichern', async ({ page }, info) => {
    const { geschrieben } = await stubbeKalender(page);
    await expect(page.getByText('Ändern kannst du nur Zeiten von heute.')).toBeVisible();
    await designPruefung(page, info, 'nur-heute-kalender');

    for (const nr of ['12', '10']) {
        await zelle(page, nr).dblclick();
        await expect(tagesansicht(page).getByText(GRUND)).toBeVisible();
        await expect(tagesansicht(page).getByRole('textbox', { name: 'Von Buchung 1' })).toBeDisabled();
        await expect(tagesansicht(page).getByRole('button', { name: 'Alle Speichern' })).toHaveCount(0);
        if (nr === '12') await tagesansicht(page).getByRole('button', { name: 'Schließen', exact: true }).click();
    }
    await designPruefung(page, info, 'nur-heute-tag-gesperrt', { primaerAktion: tagesansicht(page).getByRole('button', { name: 'Schließen', exact: true }) });
    await tagesansicht(page).getByRole('button', { name: 'Mehr zu: Zeiten nachträglich ändern' }).click();
    await expect(page.getByRole('dialog', { name: 'Zeiten nachträglich ändern' })).toContainText('Einstellungen → Zeiterfassung');
    await designPruefung(page, info, 'nur-heute-tag-gesperrt-info');
    await page.keyboard.press('Escape');
    await tagesansicht(page).getByRole('button', { name: 'Schließen', exact: true }).click();

    await zelle(page, '11').dblclick();
    await tagesansicht(page).getByRole('textbox', { name: 'Bis Buchung 1' }).fill('16:00');
    await expect(tagesansicht(page).getByText(GRUND)).toHaveCount(0);
    await designPruefung(page, info, 'nur-heute-tag-offen');
    await tagesansicht(page).getByRole('button', { name: 'Alle Speichern' }).click();
    await expect.poll(() => geschrieben.map(g => `${g.methode} ${g.pfad}`)).toEqual(['PUT /api/zeitverwaltung/buchungen/11']);
});

test('Mitarbeiter: Korrekturen nur ansehen', async ({ page }, info) => {
    await stubbeKalender(page);
    await zelle(page, '10').click({ button: 'right' });
    await expect(page.getByRole('button', { name: 'Korrekturen ansehen' })).toHaveCount(2);
    await designPruefung(page, info, 'nur-heute-rechtsklick');
    await page.getByRole('button', { name: 'Korrekturen ansehen' }).last().click();

    const dialog = page.getByRole('dialog', { name: 'Korrekturen ansehen' });
    await expect(dialog.getByText('Nachtrag Baustelle Mustermann')).toBeVisible();
    await expect(dialog.getByText(/Stunden und Urlaubstage korrigiert nur ein Admin/)).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'Neue Korrektur' })).toHaveCount(0);
    await expect(dialog.getByTitle('Stornieren')).toHaveCount(0);
    await designPruefung(page, info, 'nur-heute-korrekturen-ansehen');
});

test('Prüfung fehlgeschlagen: auch heute gesperrt, „Neu laden“ gibt den Tag frei', async ({ page }, info) => {
    const { stand } = await stubbeKalender(page, { regelFehlt: true });
    await expect(page.getByText('Ob du Zeiten ändern darfst, konnte nicht geprüft werden.')).toBeVisible();
    await zelle(page, '11').dblclick();
    await expect(tagesansicht(page).getByText(/konnte nicht geprüft werden/)).toBeVisible();
    await expect(tagesansicht(page).getByRole('button', { name: 'Alle Speichern' })).toHaveCount(0);
    await designPruefung(page, info, 'nur-heute-pruefung-fehlgeschlagen');

    stand.regelFehlt = false;
    await tagesansicht(page).getByRole('button', { name: 'Neu laden' }).click();
    await expect(tagesansicht(page).getByRole('button', { name: 'Alle Speichern' })).toBeEnabled();
});

test('Admin: jeder Tag und Korrekturen bearbeitbar, ohne Abfrage der Regel', async ({ page }) => {
    const { stand } = await stubbeKalender(page, { admin: true });
    await zelle(page, '10').dblclick();
    await expect(tagesansicht(page).getByRole('button', { name: 'Alle Speichern' })).toBeEnabled();
    await expect(tagesansicht(page).getByText(GRUND)).toHaveCount(0);
    await tagesansicht(page).getByRole('button', { name: 'Schließen', exact: true }).click();
    await page.getByRole('button', { name: 'Korrekturen', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Neue Korrektur' })).toBeVisible();
    await expect(page.getByTitle('Stornieren')).toBeVisible();
    expect(stand.regelAbrufe).toBe(0);
});

test('Einstellung: Admin erlaubt nachträgliches Ändern', async ({ page }, info) => {
    const stub = await stubbeEinstellungen(page);
    await page.goto('/einstellungen#zeiterfassung/zeitkorrekturen');
    const eintrag = page.getByRole('navigation', { name: 'Themen der Zeiterfassung' }).getByRole('link', { name: /Zeiten nachträglich ändern/ });
    await expect(eintrag).toContainText('nur am selben Tag');
    await expect(page.getByRole('radio', { name: /Nur am selben Tag/ })).toBeChecked();
    const speichern = page.getByRole('button', { name: 'Speichern', exact: true });
    await expect(speichern).toBeDisabled();
    await designPruefung(page, info, 'einstellungen-zeitkorrekturen', { primaerAktion: speichern });

    await page.getByRole('button', { name: 'Mehr zu: Zeiten nachträglich ändern' }).click();
    await expect(page.getByRole('dialog', { name: 'Zeiten nachträglich ändern' })).toContainText('Stempeln am Handy läuft weiter wie bisher');
    await designPruefung(page, info, 'einstellungen-zeitkorrekturen-info');
    await page.keyboard.press('Escape');

    await page.getByRole('radio', { name: /Auch nachträglich/ }).check();
    await speichern.click();
    await expect(page.getByText('Regel für nachträgliche Zeiten gespeichert.')).toBeVisible();
    await expect(eintrag).toContainText('auch nachträglich');
    expect(stub.geschrieben).toEqual([{ pfad: '/api/settings/zeitkorrekturen', body: { nachtraeglichErlaubt: true } }]);
});
