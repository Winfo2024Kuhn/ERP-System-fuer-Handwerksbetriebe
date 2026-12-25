import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { DUMMY_NACHKALKULATION } from './hilfen/projektStub';
import { designPruefung } from './hilfen/design';

/**
 * Stornierte Rechnung als Vorlage: Im Projekt wird aus der stornierten Rechnung
 * RE-2026-014 per Menü ein neuer Rechnungsentwurf angelegt, der sich im Editor öffnet.
 * Danach zeigt die Liste „Ersetzt durch …“ und „Ersatz für …“ mit Info-Button.
 * /api ist komplett gestubbt (auch für den Editor-Tab), nur Dummy-Daten (DSGVO).
 */

const PROJEKT_ID = 7;

const STORNIERT = {
    id: 14,
    dokumentNummer: 'RE-2026-014',
    typ: 'RECHNUNG' as const,
    datum: '2026-11-20',
    betreff: 'Geländer Treppenhaus',
    betragNetto: 1000,
    betragBrutto: 1190,
    gebucht: true,
    storniert: true,
    bearbeitbar: false,
    projektId: PROJEKT_ID,
    ersatzFuerId: null,
    ersatzFuerNummer: null,
    ersetztDurchId: null as number | null,
    ersetztDurchNummer: null as string | null,
};

const STORNORECHNUNG = {
    ...STORNIERT,
    id: 15,
    dokumentNummer: 'ST-2026-001',
    typ: 'STORNO' as const,
    betragNetto: -1000,
    betragBrutto: -1190,
    storniert: false,
    vorgaengerId: STORNIERT.id,
    vorgaengerNummer: STORNIERT.dokumentNummer,
};

const ENTWURF = {
    ...STORNIERT,
    id: 20,
    dokumentNummer: 'RE-2026-020',
    datum: '2026-12-01',
    gebucht: false,
    storniert: false,
    bearbeitbar: true,
    ersatzFuerId: STORNIERT.id,
    ersatzFuerNummer: STORNIERT.dokumentNummer,
    ersetztDurchId: null,
    ersetztDurchNummer: null,
};

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

/** `nochNichtStorniert`: Die Rechnung ist anfangs nur gebucht und wird im Test erst storniert. */
async function stubProjektApi(page: Page, mitStorno = false, nochNichtStorniert = false) {
    let angelegt = false;
    let storniert = !nochNichtStorniert;
    const posts: string[] = [];
    await page.context().route('**/api/**', (route) => {
        const request = route.request();
        const pfad = new URL(request.url()).pathname;
        const methode = request.method();

        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (/^\/api\/last-accessed\/PROJEKT(\/\d+)?$/.test(pfad)) {
            if (methode === 'POST') return route.fulfill({ status: 204, body: '' });
            return json(route, {});
        }
        if (pfad === '/api/projekte' && methode === 'GET') return json(route, { projekte: [], gesamt: 0 });
        if (pfad === `/api/projekte/${PROJEKT_ID}/nachkalkulation`) return json(route, DUMMY_NACHKALKULATION);
        if (pfad === `/api/projekte/${PROJEKT_ID}`) {
            return json(route, {
                id: PROJEKT_ID, bauvorhaben: 'Geländer Musterstraße', kunde: 'Max Mustermann', kundenId: 3,
                kundennummer: 'K-1003', auftragsnummer: 'A-2026-0007', anlegedatum: '2026-08-15',
                bruttoPreis: 1190, nettoPreis: 1000, bezahlt: false, abgeschlossen: false, kundenEmails: [],
                materialkosten: [], artikel: [], produktkategorien: [], zeiten: [], emails: [],
            });
        }
        if (pfad === `/api/ausgangs-dokumente/projekt/${PROJEKT_ID}`) {
            const ersatz = angelegt ? { ersetztDurchId: ENTWURF.id, ersetztDurchNummer: ENTWURF.dokumentNummer } : {};
            return json(route, [
                { ...STORNIERT, storniert, ...ersatz },
                ...(mitStorno || (nochNichtStorniert && storniert) ? [{ ...STORNORECHNUNG, ...ersatz }] : []),
                ...(angelegt ? [ENTWURF] : []),
            ]);
        }
        if (pfad === `/api/ausgangs-dokumente/${STORNIERT.id}/storno` && methode === 'POST') {
            posts.push(pfad);
            storniert = true;
            return json(route, { ...STORNORECHNUNG, hinweise: [] });
        }
        if (/^\/api\/ausgangs-dokumente\/\d+\/neu-aus-storno$/.test(pfad) && methode === 'POST') {
            posts.push(pfad);
            angelegt = true;
            return json(route, ENTWURF);
        }
        if (pfad === '/api/ausgangs-dokumente/freigabe-status' || pfad === '/api/projekte/freigabe-status') return json(route, {});
        return json(route, []);
    });
    return posts;
}

const karte = (page: Page, nummer: string) =>
    page.getByTitle('Klick für Aktionen, Doppelklick zum Öffnen').filter({ has: page.getByText(nummer, { exact: true }) });

test('stornierte Rechnung als neue Rechnung übernehmen: Entwurf öffnet sich, Liste zeigt den Bezug', async ({ page }, testInfo) => {
    const posts = await stubProjektApi(page);

    await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=geschaeftsdokumente`);
    await karte(page, STORNIERT.dokumentNummer).click();
    const uebernehmen = page.getByRole('button', { name: 'Neue Rechnung daraus erstellen' });
    await expect(uebernehmen).toBeVisible();
    // Eine stornierte Rechnung lässt sich nicht noch einmal stornieren.
    await expect(page.getByRole('button', { name: 'Stornieren' })).toHaveCount(0);
    await designPruefung(page, testInfo, 'storno-vorlage-menue', { primaerAktion: uebernehmen });

    const popupPromise = page.waitForEvent('popup');
    await uebernehmen.click();
    const editor = await popupPromise;
    await expect.poll(() => editor.url()).toContain(`/dokument-editor?projektId=${PROJEKT_ID}&dokumentId=${ENTWURF.id}`);
    await editor.close();
    expect(posts).toHaveLength(1);

    await expect(page.getByText('Neue Rechnung RE-2026-020 als Entwurf erstellt.')).toBeVisible();
    // Liste neu geladen: Bezug in beide Richtungen, Nummern öffnen das Dokument.
    await expect(page.getByRole('button', { name: 'RE-2026-020 im Editor öffnen' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'RE-2026-014 im Editor öffnen' })).toBeVisible();
    // Die stornierte Karte bleibt verblasst, ihr Hinweis „Ersetzt durch“ nicht (Kontrast, Knopf).
    const verblasst = (knopf: string) => page.getByRole('button', { name: knopf })
        .evaluate(el => el.closest('[class*="opacity-"]') !== null);
    expect(await verblasst('RE-2026-020 im Editor öffnen')).toBe(false);
    expect(await page.getByText(STORNIERT.dokumentNummer, { exact: true }).first()
        .evaluate(el => el.closest('[class*="opacity-"]') !== null)).toBe(true);
    await page.getByRole('button', { name: 'Meldung schließen' }).click();

    await page.getByRole('button', { name: 'Mehr zu: Neue Rechnung aus stornierter Rechnung' }).click();
    await expect(page.getByText(/Wird der Entwurf gelöscht, lässt sich die stornierte Rechnung wieder als Vorlage nutzen/)).toBeInViewport({ ratio: 1 });
    await designPruefung(page, testInfo, 'storno-vorlage-hinweis-info');
    await page.keyboard.press('Escape');
    await expect(page.getByText(/Wird der Entwurf gelöscht/)).toBeHidden();
    await designPruefung(page, testInfo, 'storno-vorlage-liste');

    // Mit vorhandenem Ersatz bietet das Menü nur noch das Öffnen an.
    // (Die Nummer RE-2026-014 steht jetzt auch am Entwurf, daher über „Ersetzt durch“ finden.)
    await page.getByTitle('Klick für Aktionen, Doppelklick zum Öffnen').filter({ hasText: 'Ersetzt durch' }).click();
    await expect(page.getByRole('button', { name: 'Neue Rechnung daraus erstellen' })).toHaveCount(0);
    const ersatzPopup = page.waitForEvent('popup');
    await page.getByRole('button', { name: 'Ersatz öffnen (RE-2026-020)' }).click();
    const ersatz = await ersatzPopup;
    await expect.poll(() => ersatz.url()).toContain(`dokumentId=${ENTWURF.id}`);
    await ersatz.close();
    expect(posts).toHaveLength(1);
});

test('auch an der Stornorechnung: neue Rechnung aus dem Storno anlegen, danach „Ersetzt durch“ an beiden', async ({ page }, testInfo) => {
    const posts = await stubProjektApi(page, true);

    await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=geschaeftsdokumente`);
    await karte(page, STORNORECHNUNG.dokumentNummer).click();
    const uebernehmen = page.getByRole('button', { name: 'Neue Rechnung daraus erstellen' });
    await expect(uebernehmen).toBeVisible();
    await designPruefung(page, testInfo, 'storno-vorlage-menue-stornorechnung', { primaerAktion: uebernehmen });

    const popupPromise = page.waitForEvent('popup');
    await uebernehmen.click();
    const editor = await popupPromise;
    await expect.poll(() => editor.url()).toContain(`dokumentId=${ENTWURF.id}`);
    await editor.close();
    // Die ID der Stornorechnung geht direkt an den Server, der nimmt deren Original.
    expect(posts).toEqual([`/api/ausgangs-dokumente/${STORNORECHNUNG.id}/neu-aus-storno`]);

    const ersetzt = page.getByRole('button', { name: 'RE-2026-020 im Editor öffnen' });
    await expect(ersetzt).toHaveCount(2);
    for (const knopf of await ersetzt.all()) {
        expect(await knopf.evaluate(el => el.closest('[class*="opacity-"]') !== null)).toBe(false);
    }
    await page.getByRole('button', { name: 'Meldung schließen' }).click();
    await designPruefung(page, testInfo, 'storno-vorlage-liste-stornorechnung');
});

test('nach dem Stornieren: „Neue Rechnung daraus erstellen“ in der Meldung legt den Entwurf an und öffnet ihn', async ({ page }, testInfo) => {
    const posts = await stubProjektApi(page, false, true);

    await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=geschaeftsdokumente`);
    await karte(page, STORNIERT.dokumentNummer).click();
    await page.getByRole('button', { name: 'Stornieren' }).click();
    await page.getByRole('dialog').getByRole('button', { name: 'Stornieren' }).click();

    const meldung = page.getByRole('status').filter({ hasText: `Stornorechnung ${STORNORECHNUNG.dokumentNummer} wurde erstellt` });
    await expect(meldung).toBeVisible();
    // Der lange Knopf darf den Text nicht zusammendrücken (in der CI mit breiterer Schrift
    // war der Text 0 px breit und damit unsichtbar).
    const text = meldung.getByText(`Stornorechnung ${STORNORECHNUNG.dokumentNummer} wurde erstellt`);
    await expect(text).toBeVisible();
    expect((await text.boundingBox())?.width ?? 0).toBeGreaterThan(200);
    await designPruefung(page, testInfo, 'storno-vorlage-toast-aktion');
    const popupPromise = page.waitForEvent('popup');
    await meldung.getByRole('button', { name: 'Neue Rechnung daraus erstellen' }).click();
    const editor = await popupPromise;
    await expect.poll(() => editor.url()).toContain(`/dokument-editor?projektId=${PROJEKT_ID}&dokumentId=${ENTWURF.id}`);
    await editor.close();

    await expect(page.getByText('Neue Rechnung RE-2026-020 als Entwurf erstellt.')).toBeVisible();
    expect(posts).toEqual([
        `/api/ausgangs-dokumente/${STORNIERT.id}/storno`,
        `/api/ausgangs-dokumente/${STORNIERT.id}/neu-aus-storno`,
    ]);
});
