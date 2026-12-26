import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { stubbeZeiterfassungSichtbarkeit } from './hilfen/api';

/**
 * Kalender (PC): Jeder Eintrag öffnet rechts ein Seitenpanel, mehrtägige
 * Abwesenheiten laufen als durchgehender Balken, die Legende ist zugleich
 * Filter, und ein neuer Termin lässt sich anlegen. Ohne Backend, alle Daten
 * Dummy (DSGVO).
 */

const termin = (teil: Record<string, unknown>) => ({
    id: 11, titel: 'Montage Treppe', beschreibung: 'Treppe mit Podest, Geländer folgt.', datum: '2026-10-07', startZeit: '09:00:00', endeZeit: '11:00:00',
    ganztaegig: false, farbe: '#dc2626', projektId: 4, projektName: 'Treppe Musterstraße', kundeId: null, kundeName: null,
    lieferantId: null, lieferantName: null, anfrageId: null, anfrageBetreff: null, erstellerId: 1, erstellerName: 'Max Mustermann',
    teilnehmer: [{ id: 1, name: 'Max Mustermann' }], darfBearbeiten: true, ...teil,
});

const TERMINE = [
    termin({}),
    termin({ id: 12, titel: 'Abnahme Geländer', datum: '2026-10-08', startZeit: '14:00:00', endeZeit: '15:00:00', farbe: '#2563eb',
        darfBearbeiten: false, erstellerId: 2, erstellerName: 'Erika Musterfrau', teilnehmer: [], projektId: null, projektName: null }),
    termin({ id: 13, titel: 'Aufmaß Balkon', datum: '2026-10-14', startZeit: '08:00:00', endeZeit: '09:00:00', farbe: '#16a34a', beschreibung: null }),
];

/** Urlaub Mo 05.10. – Fr 09.10. als ein Block (Backend liefert je Tag eine Zeile). */
const URLAUB = ['2026-10-05', '2026-10-06', '2026-10-07', '2026-10-08', '2026-10-09'].map((datum, i) => ({
    id: 20 + i, datum, typ: 'URLAUB', stunden: 8, mitarbeiterId: 2, mitarbeiterName: 'Erika Musterfrau',
    zeitraumVon: '2026-10-05', zeitraumBis: '2026-10-09', tageImBlock: 5, urlaubsantragId: 3, antragStatus: 'GENEHMIGT', notiz: 'Familienfeier',
}));

const KRANK = {
    id: 30, datum: '2026-10-13', typ: 'KRANKHEIT', stunden: 8, mitarbeiterId: 1, mitarbeiterName: 'Max Mustermann',
    zeitraumVon: '2026-10-13', zeitraumBis: '2026-10-13', tageImBlock: 1, urlaubsantragId: null, antragStatus: null, notiz: null,
};

/** Sechs Mitarbeiter: eine normale Betriebsgröße für den Termin-Dialog. */
const MITARBEITER = [
    { id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true },
    { id: 2, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true },
    ...[3, 4, 5, 6].map(id => ({ id, vorname: 'Max', nachname: `Mustermann ${id}`, aktiv: true })),
];

/** Der Inhalt des Termin-Dialogs passt ohne Scrollen; Teilnehmer und Speichern sind sichtbar. */
async function dialogPasstOhneScrollen(page: Page) {
    const dialog = page.getByRole('dialog', { name: /Neuer Termin|Termin bearbeiten/ });
    const inhalt = dialog.getByTestId('termin-dialog-inhalt');
    const masse = await inhalt.evaluate(el => ({ scroll: el.scrollHeight, sicht: el.clientHeight }));
    expect(masse.scroll, 'Dialog-Inhalt darf nicht scrollen müssen').toBeLessThanOrEqual(masse.sicht);
    await expect(dialog.getByText('Teilnehmer einladen')).toBeInViewport();
    await expect(dialog.getByRole('button', { name: 'Speichern' })).toBeInViewport();
}

async function stubbeApi(page: Page) {
    const schreibzugriffe: { methode: string; pfad: string; body: unknown }[] = [];
    await page.route('**/api/**', async route => {
        const request = route.request();
        const url = new URL(request.url());
        const json = (body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
        if (request.method() !== 'GET') {
            schreibzugriffe.push({ methode: request.method(), pfad: url.pathname, body: request.postDataJSON() });
            return json({ id: 99 });
        }
        if (url.pathname === '/api/auth/me') return json({ id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false, mitarbeiter: { id: 1 } });
        if (url.pathname === '/api/notifications/summary') return json({ totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname === '/api/firma') return json({});
        if (url.pathname === '/api/kalender') {
            const von = url.searchParams.get('von') ?? '';
            const bis = url.searchParams.get('bis') ?? '';
            return json(TERMINE.filter(t => t.datum >= von && t.datum <= bis));
        }
        if (url.pathname === '/api/zeiterfassung/feiertage') {
            return json(url.searchParams.get('jahr') === '2026' ? [{ datum: '2026-10-03', bezeichnung: 'Tag der Deutschen Einheit', halbTag: false }] : []);
        }
        if (url.pathname === '/api/abwesenheit/team') return json([...URLAUB, KRANK]);
        if (url.pathname === '/api/mitarbeiter') {
            return json(MITARBEITER);
        }
        return json([]);
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    return { schreibzugriffe };
}

test('Kalender: Urlaub öffnet das Seitenpanel, Legende filtert, Ansichten bleiben lesbar', async ({ page }, testInfo) => {
    const { schreibzugriffe } = await stubbeApi(page);
    await page.goto('/kalender?date=2026-10-07');
    await page.getByRole('radio', { name: 'Monat' }).click();
    await expect(page.getByRole('heading', { name: 'Oktober 2026' })).toBeVisible();

    // Mehrtägiger Urlaub = ein durchgehender Balken (nicht fünf Einzelchips).
    const urlaub = page.getByRole('button', { name: 'Erika Musterfrau, Urlaub, 05.10.2026 – 09.10.2026' });
    await expect(urlaub).toHaveCount(1);
    await designPruefung(page, testInfo, 'kalender-monat');

    // Klick auf den Urlaub öffnet das Panel rechts mit Zeitraum und Antrag.
    await urlaub.click();
    const panel = page.getByRole('dialog', { name: 'Urlaub' });
    await expect(panel).toContainText('05.10.2026 – 09.10.2026');
    await expect(panel).toContainText('5 Tage');
    await expect(panel).toContainText('Familienfeier');
    await expect(panel.getByRole('link', { name: /Urlaubsanträge öffnen/ })).toBeVisible();
    await designPruefung(page, testInfo, 'kalender-panel-urlaub');
    await page.keyboard.press('Escape');
    await expect(page.getByRole('dialog')).toHaveCount(0);

    // Legende als Filter: Urlaub aus, Balken weg; wieder an, Balken da.
    const legendeUrlaub = page.getByRole('button', { name: 'Urlaub', exact: true });
    await expect(legendeUrlaub).toHaveAttribute('aria-pressed', 'true');
    await legendeUrlaub.click();
    await expect(legendeUrlaub).toHaveAttribute('aria-pressed', 'false');
    await expect(urlaub).toHaveCount(0);
    await expect(page.getByRole('button', { name: /Max Mustermann, Krankheit/ })).toBeVisible();

    // Die Info zur Legende erklärt Herkunft und Wirkung.
    await page.getByRole('button', { name: 'Mehr zu: Legende' }).click();
    await expect(page.getByRole('dialog', { name: 'Legende' })).toContainText('Das merkt sich nur dieser Browser');
    await designPruefung(page, testInfo, 'kalender-legende-info');
    await page.keyboard.press('Escape');

    // Die Auswahl überlebt das Neuladen (localStorage).
    await page.goto('/kalender?date=2026-10-07');
    await page.getByRole('radio', { name: 'Monat' }).click();
    await expect(page.getByRole('button', { name: 'Urlaub', exact: true })).toHaveAttribute('aria-pressed', 'false');
    await page.getByRole('button', { name: 'Urlaub', exact: true }).click();
    await expect(urlaub).toHaveCount(1);

    // Wochenansicht: Urlaub im Ganztags-Streifen, Termine im Stundenraster.
    await page.getByRole('radio', { name: 'Woche' }).click();
    await expect(page.getByRole('heading', { name: /KW 41/ })).toBeVisible();
    await expect(page.getByRole('button', { name: /Montage Treppe/ })).toBeVisible();
    await designPruefung(page, testInfo, 'kalender-woche');

    // Fremder Termin: Panel nur lesend, ohne Bearbeiten.
    await page.getByRole('button', { name: /Abnahme Geländer/ }).click();
    const fremd = page.getByRole('dialog', { name: 'Abnahme Geländer' });
    await expect(fremd).toContainText('Diesen Termin können nur der Ersteller, die Teilnehmer und Admins ändern.');
    await expect(fremd.getByRole('button', { name: 'Bearbeiten' })).toHaveCount(0);
    await page.keyboard.press('Escape');

    // Eigener Termin: Panel mit Verknüpfung und Bearbeiten, kein zweiter Dialog.
    await page.getByRole('button', { name: /Montage Treppe/ }).click();
    const eigen = page.getByRole('dialog', { name: 'Montage Treppe' });
    await expect(eigen).toContainText('Treppe Musterstraße');
    await expect(eigen.getByRole('button', { name: 'Bearbeiten' })).toBeVisible();
    await expect(page.getByRole('dialog')).toHaveCount(1);
    await designPruefung(page, testInfo, 'kalender-panel-termin');

    expect(schreibzugriffe).toEqual([]);
});

test('Kalender: neuen Termin anlegen', async ({ page }, testInfo) => {
    const { schreibzugriffe } = await stubbeApi(page);
    await page.goto('/kalender?date=2026-10-07');
    await page.getByRole('radio', { name: 'Monat' }).click();
    await expect(page.getByRole('heading', { name: 'Oktober 2026' })).toBeVisible();

    await page.getByRole('button', { name: 'Neuer Termin' }).click();
    const dialog = page.getByRole('dialog', { name: 'Neuer Termin' });
    await expect(dialog.getByRole('button', { name: 'Violett' })).toHaveAttribute('aria-pressed', 'true');
    await dialog.getByLabel(/Titel/).fill('Besprechung Werkstatt');
    await dialogPasstOhneScrollen(page);
    await designPruefung(page, testInfo, 'kalender-termin-dialog');
    await dialog.getByRole('button', { name: 'Grün' }).click();

    const gespeichert = page.waitForRequest(req => req.method() === 'POST' && req.url().endsWith('/api/kalender'));
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await gespeichert;
    await expect(page.getByRole('dialog', { name: 'Neuer Termin' })).toHaveCount(0);

    expect(schreibzugriffe).toHaveLength(1);
    expect(schreibzugriffe[0]).toMatchObject({
        methode: 'POST', pfad: '/api/kalender',
        body: { titel: 'Besprechung Werkstatt', datum: '2026-10-07', startZeit: '08:00:00', endeZeit: '17:00:00', farbe: '#16a34a', teilnehmerIds: [1] },
    });
});

test('Kalender: Termin-Dialog scrollt auf kleinem Fenster nur im Inhalt, schmal einspaltig', async ({ page }, testInfo) => {
    await stubbeApi(page);
    await page.setViewportSize({ width: 860, height: 600 });
    await page.goto('/kalender?date=2026-10-07');
    await page.getByRole('button', { name: 'Neuer Termin' }).click();
    const dialog = page.getByRole('dialog', { name: 'Neuer Termin' });
    const inhalt = dialog.getByTestId('termin-dialog-inhalt');

    // Einspaltig: „Mit wem und wozu“ steht unter „Was und wann“.
    const links = await dialog.getByRole('group', { name: 'Was und wann' }).boundingBox();
    const rechts = await dialog.getByRole('group', { name: 'Mit wem und wozu' }).boundingBox();
    expect(rechts!.y).toBeGreaterThan(links!.y + links!.height - 1);

    // Der Fuß bleibt stehen, der Inhalt scrollt bis zu den Teilnehmern.
    const masse = await inhalt.evaluate(el => ({ scroll: el.scrollHeight, sicht: el.clientHeight }));
    expect(masse.scroll).toBeGreaterThan(masse.sicht);
    await expect(dialog.getByRole('button', { name: 'Speichern' })).toBeInViewport();
    await dialog.getByRole('checkbox', { name: /Mustermann 6/ }).scrollIntoViewIfNeeded();
    await expect(dialog.getByRole('checkbox', { name: /Mustermann 6/ })).toBeInViewport();
    await expect(dialog.getByRole('button', { name: 'Speichern' })).toBeInViewport();
    await designPruefung(page, testInfo, 'kalender-termin-dialog-klein');
});
