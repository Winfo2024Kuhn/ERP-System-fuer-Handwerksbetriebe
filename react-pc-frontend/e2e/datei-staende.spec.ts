import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { DUMMY_NACHKALKULATION } from './hilfen/projektStub';
import { KEINE_ZEUGNISSE } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { ANFRAGE_ID, stubAnfrageApi } from './hilfen/anfrageStub';

/**
 * Frühere Stände von Planungsdateien (docs/datei-staende-api.md): Frage beim Hochladen,
 * Kennzeichen an der Karte, Ansicht mit Wiederherstellen und Ausschalten.
 * Nur Dummy-Daten (DSGVO).
 */
const PROJEKT_ID = 5;
const MB = 1024 * 1024;
const LANGER_NAME = 'Treppengelaender-Musterstrasse-12-Obergeschoss-Kalkulation-mit-Nachtrag-Endfassung.xlsx';

const PROJEKT = {
    id: PROJEKT_ID, bauvorhaben: 'Treppengeländer Musterstraße', kunde: 'Max Mustermann', kundenId: 3,
    kundennummer: 'K-1003', auftragsnummer: 'A-2026-0005', anlegedatum: '2026-01-15',
    bruttoPreis: 12500, nettoPreis: 10504.2, bezahlt: false, abgeschlossen: false,
    kundenEmails: [], materialkosten: [], artikel: [], produktkategorien: [], zeiten: [], emails: [],
};

const stand = (id: number, gespeichertAm: string, anlass: string, aktuell = false) =>
    ({ id, gespeichertAm, dateigroesse: 4 * MB, aktuell, anlass });
const FUENF = [
    stand(15, '2026-12-29T14:30:00', 'GEAENDERT', true),
    stand(14, '2026-12-28T16:02:00', 'WIEDERHERGESTELLT'),
    stand(13, '2026-12-28T15:58:00', 'VOR_WIEDERHERSTELLEN'),
    stand(12, '2026-12-22T09:15:00', 'GEAENDERT'),
    stand(11, '2026-12-19T07:40:00', 'EINGESCHALTET'),
];
const staende = (liste: object[], aktiv = true) => ({
    aktiv, maxStaende: 5, dateigroesse: 4 * MB, zusatzSpeicherMax: 20 * MB, belegterSpeicher: liste.length * 4 * MB, staende: liste,
});

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

async function stubbeApi(page: Page, dokumente: Record<string, unknown>[], start: object) {
    const uploads: string[] = [];
    const schreibend: string[] = [];
    let jetzt = start;
    let wiederherstellVersuche = 0;
    await page.route('**/api/**', route => {
        const request = route.request();
        const url = new URL(request.url());
        const pfad = url.pathname;
        const methode = request.method();

        if (pfad.startsWith('/api/werkstoffzeugnisse/projekt/')) return json(route, KEINE_ZEUGNISSE);
        if (pfad.startsWith('/api/datei-staende/')) {
            if (methode !== 'GET') schreibend.push(`${methode} ${pfad} ${request.postData() ?? ''}`.trim());
            if (pfad.endsWith('/wiederherstellen')) {
                wiederherstellVersuche += 1;
                if (wiederherstellVersuche === 1) return json(route, { message: 'Die Datei ist noch in Excel geöffnet. Schließ sie überall und versuch es erneut.' }, 409);
                jetzt = staende([stand(16, '2026-12-29T15:10:00', 'WIEDERHERGESTELLT', true), ...FUENF.slice(0, 4).map(s => ({ ...s, aktuell: false }))]);
            } else if (methode === 'PUT') {
                jetzt = (request.postDataJSON() as { aktiv: boolean }).aktiv ? staende(FUENF.slice(0, 1)) : staende([], false);
            }
            return json(route, jetzt);
        }
        if (pfad === `/api/projekte/${PROJEKT_ID}/dokumente`) {
            if (methode === 'POST') {
                uploads.push(url.search);
                const mit = url.searchParams.get('staende') === 'true';
                const neu = [
                    { id: 51, originalDateiname: LANGER_NAME, gespeicherterDateiname: 'abc-51.xlsx', url: '/api/dokumente/abc-51.xlsx', dokumentGruppe: 'PLANUNGSDOKUMENTE', uploadDatum: '2026-12-29', staendeMoeglich: true, staendeAktiv: mit },
                    { id: 52, originalDateiname: 'Aufmass.pdf', gespeicherterDateiname: 'abc-52.pdf', url: '/api/dokumente/abc-52.pdf', dokumentGruppe: 'PLANUNGSDOKUMENTE', uploadDatum: '2026-12-29', staendeMoeglich: false, staendeAktiv: false },
                ];
                dokumente.push(...neu);
                return json(route, neu);
            }
            return json(route, dokumente);
        }
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad.startsWith('/api/last-accessed/')) return methode === 'POST' ? route.fulfill({ status: 204, body: '' }) : json(route, {});
        if (pfad === '/api/projekte' && methode === 'GET') return json(route, { projekte: [], gesamt: 0 });
        if (pfad.endsWith('/freigabe-status')) return json(route, {});
        if (pfad === `/api/projekte/${PROJEKT_ID}/nachkalkulation`) return json(route, DUMMY_NACHKALKULATION);
        if (pfad === `/api/projekte/${PROJEKT_ID}`) return json(route, PROJEKT);
        return json(route, []);
    });
    return { uploads, schreibend };
}

async function oeffnePlanung(page: Page, anzahl: number) {
    await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=dokumente`);
    await page.getByRole('button', { name: new RegExp(`Planungsdokumente\\s*\\(${anzahl}\\)`) }).click();
}

test('Hochladen fragt nach früheren Ständen, die Karte zeigt sie an', async ({ page }, info) => {
    const { uploads } = await stubbeApi(page, [], staende(FUENF.slice(0, 1)));
    await oeffnePlanung(page, 0);
    await page.locator('input[type=file]').last().setInputFiles([
        { name: LANGER_NAME, mimeType: 'application/octet-stream', buffer: Buffer.alloc(3 * MB) },
        { name: 'Tor.sza', mimeType: 'application/octet-stream', buffer: Buffer.alloc(MB) },
        { name: 'Aufmass.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4') },
    ]);

    const dialog = page.getByRole('dialog', { name: 'Frühere Stände aufheben?' });
    const primaer = dialog.getByRole('button', { name: 'Stände aufheben' });
    await expect(primaer).toBeFocused();
    await expect(dialog).toContainText('jetzt 4,0 MB, mit Ständen bis zu 20,0 MB mehr.');
    expect(uploads).toEqual([]);
    await designPruefung(page, info, 'datei-staende-hochladen', { primaerAktion: primaer });

    await dialog.getByRole('button', { name: 'Mehr zu: Frühere Stände' }).click();
    await expect(page.getByText('Was bewirkt das?')).toBeVisible();
    await designPruefung(page, info, 'datei-staende-info');
    await page.keyboard.press('Escape');
    await expect(dialog).toBeVisible();

    await primaer.click();
    await expect(page.getByRole('button', { name: /Planungsdokumente\s*\(2\)/ })).toBeVisible();
    expect(uploads).toEqual(['?gruppe=PLANUNGSDOKUMENTE&staende=true']);
    const kennzeichen = page.getByText('Stände an');
    await expect(kennzeichen).toHaveCount(1);
    await page.getByText('Weitere Dateien hinzufügen').scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'datei-staende-karte', { primaerAktion: kennzeichen });
});

test('Frühere Stände: mit der Tastatur öffnen, wiederherstellen, ausschalten und wieder einschalten', async ({ page }, info) => {
    const { schreibend } = await stubbeApi(page, [
        { id: 51, originalDateiname: LANGER_NAME, gespeicherterDateiname: 'abc-51.xlsx', url: '/api/dokumente/abc-51.xlsx', dokumentGruppe: 'PLANUNGSDOKUMENTE', uploadDatum: '2026-12-29', staendeMoeglich: true, staendeAktiv: true },
        { id: 52, originalDateiname: 'Tor.sza', gespeicherterDateiname: 'abc-52.sza', url: '/api/dokumente/abc-52.sza', dokumentGruppe: 'PLANUNGSDOKUMENTE', uploadDatum: '2026-12-29', staendeMoeglich: true, staendeAktiv: false },
    ], staende(FUENF));
    await oeffnePlanung(page, 2);

    // Tab von der Gruppenzeile aus: erste Kachel, die Aktionen werden mit dem Fokus sichtbar.
    const knopf = page.getByRole('button', { name: `${LANGER_NAME}: Frühere Stände` });
    const aktionen = knopf.locator('xpath=../..');
    await page.mouse.move(0, 0);
    await expect(aktionen).toHaveCSS('opacity', '0');
    for (let i = 0; i < 3; i++) await page.keyboard.press('Tab');
    await expect(knopf).toBeFocused();
    await expect(aktionen).toHaveCSS('opacity', '1');
    await page.getByText('Weitere Dateien hinzufügen').scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'datei-staende-karte-fokus', { primaerAktion: knopf });
    await page.keyboard.press('Enter');

    const panel = page.getByRole('dialog', { name: 'Frühere Stände', exact: true });
    await expect(panel.getByRole('listitem')).toHaveCount(5);
    await expect(panel).toContainText('Belegter Speicher: 20,0 MB');
    await designPruefung(page, info, 'datei-staende-liste', { primaerAktion: panel.getByRole('button', { name: 'Keine Stände mehr aufheben' }) });

    // Erster Versuch: Datei ist noch offen, die Meldung des Servers erscheint und die Liste bleibt.
    const zurueck = panel.getByRole('button', { name: 'Stand vom 22.12.2026, 09:15 Uhr wiederherstellen' });
    const frage = page.getByRole('dialog', { name: 'Stand wiederherstellen?' });
    await zurueck.click();
    await expect(frage.getByRole('button', { name: 'Abbrechen' })).toBeFocused();
    await designPruefung(page, info, 'datei-staende-wiederherstellen', { primaerAktion: frage.getByRole('button', { name: 'Wiederherstellen' }) });
    await frage.getByRole('button', { name: 'Wiederherstellen' }).click();
    await expect(page.getByRole('alert')).toContainText('noch in Excel geöffnet');
    await expect(panel.getByRole('listitem')).toHaveCount(5);

    await zurueck.click();
    await frage.getByRole('button', { name: 'Wiederherstellen' }).click();
    await expect(panel.getByRole('listitem').first()).toContainText('29.12.2026, 15:10 Uhr');
    await expect(panel.getByRole('listitem').first()).toContainText('Aktuell');
    await expect(page.getByRole('alert')).toHaveCount(0);

    await panel.getByRole('button', { name: 'Keine Stände mehr aufheben' }).click();
    const loeschen = page.getByRole('dialog', { name: 'Keine Stände mehr aufheben?' });
    await expect(loeschen.getByRole('button', { name: 'Abbrechen' })).toBeFocused();
    await designPruefung(page, info, 'datei-staende-ausschalten');
    await loeschen.getByRole('button', { name: 'Stände löschen' }).click();

    const ein = panel.getByRole('button', { name: 'Stände aufheben', exact: true });
    await expect(ein).toBeEnabled();
    await expect(page.getByText('Stände an')).toHaveCount(0);
    await designPruefung(page, info, 'datei-staende-aus', { primaerAktion: ein });
    await ein.click();
    await expect(panel.getByRole('listitem')).toHaveCount(1);

    expect(schreibend).toEqual([
        'POST /api/datei-staende/abc-51.xlsx/12/wiederherstellen',
        'POST /api/datei-staende/abc-51.xlsx/12/wiederherstellen',
        'PUT /api/datei-staende/abc-51.xlsx {"aktiv":false}',
        'PUT /api/datei-staende/abc-51.xlsx {"aktiv":true}',
    ]);
    await page.keyboard.press('Escape');
    await expect(panel).toHaveCount(0);
    await expect(knopf).toBeFocused();
    await expect(page.getByText('Stände an')).toHaveCount(1);
});

test('Anfrage: Datei mit Ständen hochladen, die Ansicht warnt bei vollem Server', async ({ page }, info) => {
    await stubAnfrageApi(page);
    const uploads: string[] = [];
    const dokumente: object[] = [];
    await page.route(url => url.pathname === `/api/anfragen/${ANFRAGE_ID}/dokumente`, route => {
        if (route.request().method() !== 'POST') return json(route, dokumente);
        uploads.push(new URL(route.request().url()).search);
        const neu = { id: 61, originalDateiname: 'Tor.sza', gespeicherterDateiname: 'abc-61.sza', url: '/api/dokumente/abc-61.sza', dokumentGruppe: 'PLANUNGSDOKUMENTE', uploadDatum: '2026-12-29', staendeMoeglich: true, staendeAktiv: true };
        dokumente.push(neu);
        return json(route, [neu]);
    });
    await page.route('**/api/datei-staende/abc-61.sza', route =>
        json(route, { ...staende(FUENF.map(s => ({ ...s, aktuell: false }))), letzterFehler: 'KEIN_PLATZ' }));

    await page.goto(`/anfragen?anfrageId=${ANFRAGE_ID}&tab=dokumente`);
    await page.getByRole('button', { name: /Planungsdokumente\s*\(0\)/ }).click();
    await page.locator('input[type=file]').last().setInputFiles({ name: 'Tor.sza', mimeType: 'application/octet-stream', buffer: Buffer.alloc(MB) });
    await page.getByRole('dialog', { name: 'Frühere Stände aufheben?' }).getByRole('button', { name: 'Stände aufheben' }).click();

    await expect(page.getByText('Stände an')).toBeVisible();
    expect(uploads).toEqual(['?gruppe=PLANUNGSDOKUMENTE&staende=true']);
    // force: beim Überfahren legen sich die Aktionen über das Bild, genau das soll passieren.
    await page.getByRole('img', { name: 'Tor.sza' }).hover({ force: true });
    await page.getByRole('button', { name: 'Tor.sza: Frühere Stände' }).click();

    const panel = page.getByRole('dialog', { name: 'Frühere Stände', exact: true });
    await expect(panel.getByRole('listitem')).toHaveCount(5);
    const warnung = panel.getByText('Auf dem Server ist zu wenig Speicherplatz frei.');
    await designPruefung(page, info, 'datei-staende-warnung', { primaerAktion: warnung });
});
