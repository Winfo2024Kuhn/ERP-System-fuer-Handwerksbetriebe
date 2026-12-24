import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Kalender PR B: Reiter „Kalender“ in den Einstellungen (Frist für
 * Website-Anfragen, wer sieht was) und der pinke Rückmelde-Termin im Kalender
 * mit „Als erledigt markieren“. Kein Backend, alle Daten Dummy (DSGVO).
 */

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const ADMIN = { id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false, mitarbeiter: { id: 1 } };

const EINSTELLUNGEN = {
    anfrageFrist: { aktiv: true, vonWerktage: 3, bisWerktage: 4 },
    sichtregeln: [
        { art: 'URLAUB', nurAbteilungen: false, abteilungIds: [] },
        { art: 'KRANKHEIT', nurAbteilungen: true, abteilungIds: [2] },
        { art: 'FORTBILDUNG_ZEITAUSGLEICH', nurAbteilungen: false, abteilungIds: [] },
        { art: 'GEBURTSTAG_MITARBEITER', nurAbteilungen: false, abteilungIds: [] },
        { art: 'GEBURTSTAG_KONTAKTE', nurAbteilungen: false, abteilungIds: [] },
    ],
};
const ABTEILUNGEN = [{ id: 1, name: 'Werkstatt' }, { id: 2, name: 'Büro' }, { id: 3, name: 'Montage' }, { id: 4, name: 'Geschäftsführung' }];

async function stubbeEinstellungen(page: Page) {
    const puts: unknown[] = [];
    let stand: unknown = EINSTELLUNGEN;
    await page.route('**/api/**', async route => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        if (url.pathname === '/api/auth/me') return json(route, ADMIN);
        if (url.pathname === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname === '/api/kalender/einstellungen') {
            if (anfrage.method() === 'PUT') {
                stand = anfrage.postDataJSON();
                puts.push(stand);
            }
            return json(route, stand);
        }
        if (url.pathname === '/api/kalender/anfrage-frist/vorschau') {
            return json(route, { beispielDatum: url.searchParams.get('bisWerktage') === '5' ? '2026-12-21' : '2026-12-18' });
        }
        if (url.pathname === '/api/abteilungen') return json(route, ABTEILUNGEN);
        return json(route, {});
    });
    return puts;
}

test('Einstellungen → Kalender: Frist einstellen und festlegen, wer Urlaub sieht', async ({ page }, testInfo) => {
    const puts = await stubbeEinstellungen(page);
    await page.goto('/einstellungen#kalender');

    await expect(page.getByRole('tab', { name: /Kalender/ })).toHaveAttribute('aria-selected', 'true');
    await expect(page.getByText('Kommt heute eine Anfrage, steht der Termin am Freitag, 18.12.')).toBeVisible();
    await designPruefung(page, testInfo, 'einstellungen-kalender', { primaerAktion: page.getByLabel('Frist bis (Werktage)') });

    // Ungültige Frist: Grund am Feld, Speichern gesperrt.
    const von = page.getByLabel('Frist von (Werktage)');
    await von.fill('9');
    await expect(page.getByRole('alert')).toHaveText('‚Von‘ darf nicht größer als ‚Bis‘ sein.');
    await expect(page.getByRole('button', { name: 'Speichern', exact: true })).toBeDisabled();
    await von.fill('3');

    // Bis auf 5: Beispiel rechnet neu, Speichern schickt Frist und unveränderte Regeln.
    await page.getByLabel('Frist bis (Werktage)').fill('5');
    await expect(page.getByText('Kommt heute eine Anfrage, steht der Termin am Montag, 21.12.')).toBeVisible();
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText('Frist für Website-Anfragen gespeichert.')).toBeVisible();
    expect(puts).toEqual([{ ...EINSTELLUNGEN, anfrageFrist: { aktiv: true, vonWerktage: 3, bisWerktage: 5 } }]);

    // Info-Knopf erklärt Hintergrund und Wirkung.
    await page.getByRole('button', { name: 'Mehr zu: Website-Anfragen' }).click();
    await expect(page.getByRole('dialog', { name: 'Website-Anfragen' })).toContainText('Werktage sind Montag bis Freitag ohne Feiertage.');
    await designPruefung(page, testInfo, 'einstellungen-kalender-info');
    await page.keyboard.press('Escape');

    // Urlaub nur für die Werkstatt: eigenes Thema im Verzeichnis.
    await page.getByRole('link', { name: /Wer sieht was/ }).click();
    await expect(page).toHaveURL(/#kalender\/sichtbarkeit$/);
    const urlaub = page.getByRole('group', { name: 'Urlaub' });
    await urlaub.getByRole('radio', { name: 'Nur Abteilungen' }).click();
    await expect(urlaub).toContainText('Keine Abteilung gewählt');
    await urlaub.getByRole('button', { name: 'Werkstatt' }).click();
    await expect(urlaub.getByRole('button', { name: 'Werkstatt' })).toHaveAttribute('aria-pressed', 'true');
    await designPruefung(page, testInfo, 'einstellungen-kalender-sichtregeln');
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText('Sichtbarkeit im Kalender gespeichert.')).toBeVisible();
    expect(puts).toHaveLength(2);
    expect((puts[1] as typeof EINSTELLUNGEN).sichtregeln[0]).toEqual({ art: 'URLAUB', nurAbteilungen: true, abteilungIds: [1] });
    expect((puts[1] as typeof EINSTELLUNGEN).anfrageFrist).toEqual({ aktiv: true, vonWerktage: 3, bisWerktage: 5 });
});

const FRIST = {
    id: 50, titel: 'Rückmeldung: Max Mustermann – Carport', beschreibung: null, datum: '2026-12-18', startZeit: null, endeZeit: null,
    ganztaegig: true, farbe: null, projektId: null, projektName: null, kundeId: 3, kundeName: 'Max Mustermann', lieferantId: null, lieferantName: null,
    anfrageId: 9, anfrageBetreff: 'Carport', anfrageEingangAm: '2026-12-14',
    erstellerId: null, erstellerName: null, teilnehmer: [{ id: 1, name: 'Max Mustermann' }], darfBearbeiten: false,
    art: 'ANFRAGE_FRIST', erledigtAm: null as string | null,
};
const TERMIN = {
    ...FRIST, id: 11, titel: 'Montage Treppe', datum: '2026-12-16', startZeit: '09:00:00', endeZeit: '11:00:00', ganztaegig: false,
    farbe: '#2563eb', anfrageId: null, anfrageBetreff: null, anfrageEingangAm: null, kundeId: null, kundeName: null, art: 'TERMIN', darfBearbeiten: true,
};
const GEBURTSTAG = { datum: '2026-12-17', art: 'KUNDE', name: 'Erika Musterfrau', firma: 'Muster GmbH', mitarbeiterId: null, kundeId: 7, lieferantId: null };

async function stubbeKalender(page: Page) {
    const erledigtPuts: unknown[] = [];
    let frist = { ...FRIST };
    await page.route('**/api/**', async route => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        if (url.pathname === '/api/auth/me') return json(route, { ...ADMIN, roles: ['USER'], admin: false });
        if (url.pathname === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname === '/api/kalender/50/erledigt' && anfrage.method() === 'PUT') {
            const body = anfrage.postDataJSON() as { erledigt: boolean };
            erledigtPuts.push(body);
            frist = { ...frist, erledigtAm: body.erledigt ? '2026-12-15T10:12:00' : null };
            return json(route, frist);
        }
        if (url.pathname === '/api/kalender/geburtstage') return json(route, [GEBURTSTAG]);
        if (url.pathname === '/api/kalender') return json(route, [frist, TERMIN]);
        if (url.pathname === '/api/zeiterfassung/feiertage') return json(route, []);
        if (url.pathname === '/api/abwesenheit/team') return json(route, []);
        if (url.pathname === '/api/mitarbeiter') return json(route, [{ id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true }]);
        return json(route, []);
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    return erledigtPuts;
}

test('Kalender: Website-Anfrage pink, als erledigt markieren; Geburtstag mit Link zum Kunden', async ({ page }, testInfo) => {
    const erledigtPuts = await stubbeKalender(page);
    await page.goto('/kalender?date=2026-12-16');
    await page.getByRole('radio', { name: 'Monat' }).click();
    await expect(page.getByRole('heading', { name: 'Dezember 2026' })).toBeVisible();

    // Legende kennt beide neuen Arten.
    await expect(page.getByRole('button', { name: 'Website-Anfrage', exact: true })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Geburtstag', exact: true })).toBeVisible();

    const fristChip = page.getByRole('button', { name: 'Rückmeldung: Max Mustermann – Carport, Website-Anfrage' });
    await expect(fristChip).toBeVisible();
    await designPruefung(page, testInfo, 'kalender-frist-monat');

    await fristChip.click();
    const panel = page.getByRole('dialog', { name: 'Rückmeldung: Max Mustermann – Carport' });
    await expect(panel).toContainText('Carport');
    await expect(panel).toContainText('Max Mustermann');
    await expect(panel).toContainText('Montag, 14. Dezember 2026');
    await expect(panel.getByRole('link', { name: 'Anfrage öffnen' })).toHaveAttribute('href', '/anfragen?anfrageId=9');
    await designPruefung(page, testInfo, 'kalender-frist-panel', { primaerAktion: panel.getByRole('link', { name: 'Anfrage öffnen' }) });

    await panel.getByRole('button', { name: 'Als erledigt markieren' }).click();
    await expect(panel).toContainText('Erledigt am 15.12.2026 um 10:12 Uhr.');
    await expect(panel.getByRole('button', { name: 'Wieder öffnen' })).toBeVisible();
    expect(erledigtPuts).toEqual([{ erledigt: true }]);
    await page.keyboard.press('Escape');

    // Im Kalender durchgestrichen und blass.
    const erledigt = page.getByRole('button', { name: 'Rückmeldung: Max Mustermann – Carport, Website-Anfrage, erledigt' });
    await expect(erledigt).toHaveClass(/line-through/);
    await designPruefung(page, testInfo, 'kalender-frist-erledigt');

    // Geburtstag: Chip öffnet Name, Firma, Link zum Kunden; kein Alter.
    await page.getByRole('button', { name: 'Erika Musterfrau, Geburtstag' }).click();
    const geburtstag = page.getByRole('dialog', { name: 'Erika Musterfrau' });
    await expect(geburtstag).toContainText('Muster GmbH');
    await expect(geburtstag.getByRole('link', { name: /Kunden öffnen/ })).toHaveAttribute('href', '/kunden?kundeId=7');
    await designPruefung(page, testInfo, 'kalender-geburtstag-panel');
    await page.keyboard.press('Escape');

    // Woche: beide in der Ganztags-Leiste.
    await page.getByRole('radio', { name: 'Woche' }).click();
    await expect(page.getByRole('button', { name: 'Erika Musterfrau, Geburtstag, 17.12.2026' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Rückmeldung: Max Mustermann – Carport, Website-Anfrage, 18.12.2026, erledigt' })).toBeVisible();
    await designPruefung(page, testInfo, 'kalender-frist-woche');
});
