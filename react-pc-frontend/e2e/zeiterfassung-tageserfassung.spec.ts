import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Issue #269: Tageserfassung im Zeiterfassungs-Kalender.
 * - Verlauf einer gespeicherten Buchung in Klartext ansehen.
 * - „Ende vor Beginn“ wird markiert statt über Mitternacht gerechnet.
 * - Schließen mit ungespeicherten Änderungen fragt nach.
 * - Überschneidungen: Rückfrage nennt die Einträge, „Kürzen und speichern“ passt die Zeiten an.
 *
 * DSGVO: nur Dummy-Daten (Max Mustermann). Ohne Backend, alles gestubbt.
 */

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const buchung = {
    id: 1, projektId: 9, arbeitsgangId: 4, projektName: 'Treppe Musterweg', arbeitsgangName: 'Montage',
    projektAuftragsnummer: 'A-26-001', projektKunde: 'Max Mustermann',
    startZeit: '08:00:00', endeZeit: '12:00:00', dauerMinuten: 240, dauerFormatiert: '4:00', notiz: '', typ: null,
};

async function stubbeApi(page: Page, buchungen: object[] = [buchung]) {
    await page.route('**/api/**', (route) => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'anna.buero', vorname: 'Anna', nachname: 'Büro', admin: true, roles: ['ADMIN'], requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/mitarbeiter') return json(route, [{ id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true }]);
        if (pfad === '/api/projekte/simple') return json(route, [{ id: 9, bauvorhaben: 'Treppe Musterweg', auftragsnummer: 'A-26-001' }]);
        if (pfad === '/api/arbeitsgaenge') return json(route, [{ id: 4, beschreibung: 'Montage' }]);
        if (pfad.endsWith('/berechtigung')) return json(route, { darfMonatAbschliessen: true });
        if (pfad === '/api/zeitverwaltung/monatsabschluesse/1/2026/8') {
            return json(route, { mitarbeiterId: 1, jahr: 2026, monat: 8, festgeschrieben: false, version: 1, sollStunden: 8, gesamtIst: 4, differenz: -4, audit: [] });
        }
        if (pfad === '/api/zeitverwaltung/kalender') {
            return json(route, {
                jahr: 2026, monat: 8, sollStundenMonat: 8, istStundenMonat: 4, differenz: -4,
                tage: [{ datum: '2026-08-03', wochentag: 1, istFeiertag: false, feiertagName: null, sollStunden: 8, istStunden: 4, buchungen }],
            });
        }
        if (pfad === '/api/zeitverwaltung/mitarbeiter/1/saldo') {
            return json(route, { urlaub: { jahresanspruch: 30, genommen: 0, geplant: 0, verbleibend: 30 }, gesamt: { istStunden: 4, sollStunden: 8, saldo: -4 } });
        }
        if (pfad === '/api/zeitverwaltung/buchungen/1/historie') {
            return json(route, [
                { id: 2, version: 2, aktion: 'GEAENDERT', startZeit: '2026-08-03T08:00:00', endeZeit: '2026-08-03T12:00:00', anzahlInStunden: 4, notiz: null, geaendertVon: 'Anna Büro', geaendertAm: '2026-08-04T09:30:00', geaendertVia: 'DESKTOP', aenderungsgrund: 'Korrektur im Zeiterfassungskalender' },
                { id: 1, version: 1, aktion: 'ERSTELLT', startZeit: '2026-08-03T08:00:00', endeZeit: '2026-08-03T12:30:00', anzahlInStunden: 4.5, notiz: null, geaendertVon: 'Max Mustermann', geaendertAm: '2026-08-03T12:31:00', geaendertVia: 'MOBILE_APP', aenderungsgrund: null },
            ]);
        }
        return json(route, []);
    });
}

const zelle = (page: Page, nr: string) => page.locator('[class*="min-h-32"]').filter({ has: page.getByText(nr, { exact: true }) }).first();

test('Tageserfassung: Verlauf ansehen, Ende vor Beginn markieren, Schließen mit Rückfrage', async ({ page }, testInfo) => {
    await stubbeApi(page);
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/zeitbuchungen?mitarbeiterId=1&jahr=2026&monat=8');

    // Erst wenn die Buchung im Raster steht, sind die Daten da.
    await expect(zelle(page, '3')).toContainText('4,0h');
    // Projekt mit Nummer und Kunde, im Raster wie in der Tageserfassung
    const projekt = 'A-26-001 – Treppe Musterweg (Max Mustermann)';
    await expect(zelle(page, '3')).toContainText(projekt);
    await zelle(page, '3').dblclick();
    const editor = page.getByRole('dialog', { name: 'Tageserfassung' });
    await expect(editor).toBeVisible();
    await expect(editor.getByText(projekt)).toBeVisible();
    await designPruefung(page, testInfo, 'tageserfassung-projekt-mit-nummer', { primaerAktion: editor.getByRole('button', { name: 'Alle Speichern' }) });
    await expect(editor.getByRole('combobox', { name: 'Tätigkeit Buchung 1' })).toContainText('Montage');

    // Verlauf: neueste Änderung oben, alles in Klartext.
    await editor.getByRole('button', { name: 'Verlauf Buchung 1' }).click();
    const verlauf = page.getByRole('dialog', { name: 'Verlauf der Buchung' });
    const eintraege = verlauf.getByRole('listitem');
    await expect(eintraege).toHaveCount(2);
    await expect(eintraege.first()).toContainText('Geändert');
    await expect(eintraege.first()).toContainText('über Büro (PC)');
    await expect(eintraege.last()).toContainText('Angelegt');
    await expect(eintraege.last()).toContainText('über Handy-App');
    await expect(eintraege.last()).toContainText('4,50 Std.');
    await verlauf.getByRole('button', { name: 'Mehr zu: Verlauf' }).click();
    await expect(page.getByRole('dialog', { name: 'Verlauf', exact: true })).toContainText('nicht verändern oder löschen');
    await designPruefung(page, testInfo, 'tageserfassung-verlauf', { strengePruefungen: false });
    await page.keyboard.press('Escape');
    await page.keyboard.press('Escape');
    await expect(verlauf).toHaveCount(0);

    // Ende vor Beginn: Zeile markiert, keine Dauer über Mitternacht, Speichern gesperrt.
    const bis = editor.getByRole('textbox', { name: 'Bis Buchung 1' });
    await bis.fill('07:00');
    await expect(editor.getByText('Ende vor Beginn')).toBeVisible();
    await editor.getByRole('button', { name: 'Alle Speichern' }).click();
    await expect(page.getByText(/Buchungen über Mitternacht bitte auf zwei Tage aufteilen/)).toBeVisible();
    await designPruefung(page, testInfo, 'tageserfassung-ende-vor-beginn', { strengePruefungen: false });

    // Schließen mit ungespeicherter Änderung → Rückfrage; „Weiter bearbeiten“ behält den Stand.
    await editor.getByRole('button', { name: 'Schließen', exact: true }).click();
    const rueckfrage = page.getByRole('dialog', { name: 'Ungespeicherte Änderungen verwerfen?' });
    await expect(rueckfrage).toBeVisible();
    await rueckfrage.getByRole('button', { name: 'Weiter bearbeiten' }).click();
    await expect(rueckfrage).toHaveCount(0);
    await expect(bis).toHaveValue('07:00');

    // Über das X und „Verwerfen“ schließt die Tageserfassung.
    await editor.getByRole('button', { name: 'Tageserfassung schließen' }).click();
    await rueckfrage.getByRole('button', { name: 'Verwerfen' }).click();
    await expect(editor).toHaveCount(0);
});

const zeile = (id: number, startZeit: string, endeZeit: string, felder: object = {}) => ({ ...buchung, id, startZeit, endeZeit, typ: 'ARBEIT', ...felder });
const pause = (id: number, startZeit: string, endeZeit: string) => zeile(id, startZeit, endeZeit, { typ: 'PAUSE', projektId: -1, projektName: '[INTERN] Pause', projektAuftragsnummer: null, projektKunde: null, arbeitsgangId: null, arbeitsgangName: '' });

/** Öffnet den 3. August mit diesen Buchungen; `gesendet` sammelt, was gespeichert wird. */
async function oeffneTag(page: Page, buchungen: object[]) {
    const gesendet: { weg: string; inhalt: Record<string, unknown> }[] = [];
    await stubbeApi(page, buchungen);
    await page.route(/\/api\/zeitverwaltung\/buchungen(\/\d+)?$/, (route) => {
        const anfrage = route.request();
        const id = Number(new URL(anfrage.url()).pathname.split('/').pop()) || 900 + gesendet.length;
        gesendet.push({ weg: anfrage.method() === 'PUT' ? `PUT ${id}` : anfrage.method(), inhalt: anfrage.postDataJSON() });
        return json(route, { id });
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/zeitbuchungen?mitarbeiterId=1&jahr=2026&monat=8');
    await expect(zelle(page, '3')).toContainText('4,0h');
    await zelle(page, '3').dblclick();
    const editor = page.getByRole('dialog', { name: 'Tageserfassung' });
    await expect(editor).toBeVisible();
    return { editor, gesendet, frage: page.getByRole('dialog', { name: 'Buchungen überschneiden sich' }) };
}

test('Überschneidung mit der Pause: Rückfrage zeigt die Einträge, Kürzen schickt nur das geänderte Ende', async ({ page }, testInfo) => {
    const { editor, gesendet, frage } = await oeffneTag(page, [zeile(1, '07:00', '12:00'), pause(2, '12:00', '12:30'), zeile(3, '12:30', '16:00')]);
    const bis = editor.getByRole('textbox', { name: 'Bis Buchung 1' });
    await bis.fill('12:15');
    await editor.getByRole('button', { name: 'Alle Speichern' }).click();

    const paar = frage.getByRole('list', { name: 'Überschneidungen' }).getByRole('listitem');
    await expect(paar).toHaveCount(1);
    await expect(paar).toContainText('A-26-001 – Treppe Musterweg (Max Mustermann) · Montage');
    await expect(paar).toContainText('15 Min. doppelt');
    await expect(frage.getByRole('list', { name: 'Nach dem Kürzen' })).toContainText('07:00–12:15 wird 07:00–12:00');
    await designPruefung(page, testInfo, 'ueberschneidung-pause', { primaerAktion: frage.getByRole('button', { name: 'Kürzen und speichern' }) });

    await frage.getByRole('button', { name: 'Mehr zu: Passend kürzen' }).click();
    await expect(page.getByRole('dialog', { name: 'Passend kürzen', exact: true })).toContainText('jede Minute nur einmal gebucht');
    await designPruefung(page, testInfo, 'ueberschneidung-info', { strengePruefungen: false });
    await page.keyboard.press('Escape');

    // Esc = Abbrechen: nichts geschickt, Eingabe bleibt.
    await page.keyboard.press('Escape');
    await expect(frage).toHaveCount(0);
    await expect(bis).toHaveValue('12:15');
    expect(gesendet).toEqual([]);

    await editor.getByRole('button', { name: 'Alle Speichern' }).click();
    await frage.getByRole('button', { name: 'Kürzen und speichern' }).click();
    await expect(editor.getByRole('button', { name: /Gespeichert/ })).toBeVisible();
    await expect(bis).toHaveValue('12:00');
    // Das Ende steht wieder auf dem gespeicherten Stand: keine Uhrzeit im PUT, die Sekunden bleiben.
    expect(gesendet.map(g => g.weg)).toEqual(['PUT 1']);
    expect(gesendet[0].inhalt).not.toHaveProperty('startZeit');
    expect(gesendet[0].inhalt).not.toHaveProperty('endeZeit');
});

test('Viele Überschneidungen: Liste scrollt, Knöpfe bleiben sichtbar, Teilen legt neue Einträge an', async ({ page }, testInfo) => {
    const kurze = Array.from({ length: 8 }, (_, i) => zeile(i + 2, `${String(8 + i).padStart(2, '0')}:00`, `${String(8 + i).padStart(2, '0')}:30`));
    const { editor, gesendet, frage } = await oeffneTag(page, [zeile(1, '07:00', '16:00'), ...kurze]);
    await editor.getByRole('button', { name: 'Alle Speichern' }).click();

    await expect(frage.getByRole('list', { name: 'Überschneidungen' }).getByRole('listitem')).toHaveCount(8);
    for (const name of ['Abbrechen', 'Trotzdem speichern', 'Kürzen und speichern']) await expect(frage.getByRole('button', { name })).toBeInViewport({ ratio: 1 });
    await designPruefung(page, testInfo, 'ueberschneidung-viele', { primaerAktion: frage.getByRole('button', { name: 'Kürzen und speichern' }) });
    const vorschau = frage.getByRole('list', { name: 'Nach dem Kürzen' });
    await vorschau.scrollIntoViewIfNeeded();
    await expect(vorschau).toContainText('07:00–16:00 wird 07:00–08:00, 08:30–09:00');
    await designPruefung(page, testInfo, 'ueberschneidung-viele-vorschau');

    await frage.getByRole('button', { name: 'Kürzen und speichern' }).click();
    await expect(editor.getByRole('button', { name: /Gespeichert/ })).toBeVisible();
    expect(gesendet.map(g => g.weg)).toEqual(['PUT 1', ...Array(8).fill('POST')]);
    expect(gesendet[0].inhalt.endeZeit).toBe('2026-08-03T08:00:00');
});

test('Nicht automatisch lösbar: Kürzen ist gesperrt und nennt den Grund, Trotzdem speichern geht', async ({ page }, testInfo) => {
    const { editor, gesendet, frage } = await oeffneTag(page, [zeile(1, '12:05', '12:20'), pause(2, '12:00', '12:30')]);
    await editor.getByRole('textbox', { name: 'Bis Buchung 1' }).fill('12:25');
    await editor.getByRole('button', { name: 'Alle Speichern' }).click();

    await expect(frage.getByRole('button', { name: 'Kürzen und speichern' })).toBeDisabled();
    await expect(frage.getByText(/liegt ganz in der Pause 12:00–12:30/)).toBeVisible();
    await designPruefung(page, testInfo, 'ueberschneidung-gesperrt', { primaerAktion: frage.getByRole('button', { name: 'Trotzdem speichern' }) });

    await frage.getByRole('button', { name: 'Trotzdem speichern' }).click();
    await expect(editor.getByRole('button', { name: /Gespeichert/ })).toBeVisible();
    expect(gesendet.map(g => [g.weg, g.inhalt.endeZeit])).toEqual([['PUT 1', '2026-08-03T12:25:00']]);
});
