import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { listenSeite, stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';
import { isoTag, stubbeTelefonApi, type Anruf, type Nachricht } from './hilfen/telefon';

/**
 * Seitenweise Listen mit „Mehr laden“ (gemeinsamer Baustein useNachladeListe + holeSeite):
 * Anrufbeantworter (25 je Seite), Anrufe (50) und Belege & Kasse (50). Der Server
 * antwortet überall mit { eintraege, gesamt, seite, seitenGroesse }. Nur Dummy-Daten.
 */

const zeitpunkt = (i: number) => `${isoTag(2 + Math.floor(i / 20))}T${String(8 + (i % 10)).padStart(2, '0')}:00:00`;

const zusatzNachrichten = (anzahl: number): Nachricht[] => Array.from({ length: anzahl }, (_, i) => ({
    id: 100 + i, anrufbeantworter: 0, zeitpunkt: zeitpunkt(i), nummer: `0931 55${String(i).padStart(5, '0')}`, dauerSekunden: 12,
    neu: false, abgehoertAm: null, abgehoertVon: null, zuordnung: 'KEINE', kontakt: null, kandidaten: [], nameFritzbox: null,
}));

const zusatzAnrufe = (anzahl: number): Anruf[] => Array.from({ length: anzahl }, (_, i) => ({
    id: 100 + i, zeitpunkt: zeitpunkt(i), art: 'ANGENOMMEN', anrufbeantworter: null, nummer: `0931 66${String(i).padStart(5, '0')}`,
    eigeneNummer: '0931 7654321', dauerMinuten: 2, nameFritzbox: null, zuordnung: 'KEINE', kontakt: null, kandidaten: [], sprachnachrichtId: null,
}));

const zweiteSeite = (page: Page, pfad: string) => page.waitForResponse((res) => {
    const url = new URL(res.url());
    return url.pathname === pfad && url.searchParams.get('seite') === '1';
});

test.describe('Telefon – seitenweise', () => {
    test('Anrufbeantworter zeigt 25 Nachrichten und holt mit „Mehr laden“ die nächsten', async ({ page }, info) => {
        await stubbeTelefonApi(page, { zusatzNachrichten: zusatzNachrichten(30) });
        await page.goto('/telefon/anrufbeantworter');
        const liste = inhalt(page).getByRole('list', { name: 'Nachrichten auf dem Anrufbeantworter' });
        await expect(liste.locator(':scope > li')).toHaveCount(25);
        await expect(inhalt(page).getByText('25 von 32 angezeigt')).toBeVisible();
        await designPruefung(page, info, 'anrufbeantworter-seite-1', { primaerAktion: page.getByRole('button', { name: 'Anrufe abrufen' }) });
        const mehr = inhalt(page).getByRole('button', { name: 'Mehr laden' });
        await mehr.scrollIntoViewIfNeeded();
        await designPruefung(page, info, 'anrufbeantworter-mehr-laden', { primaerAktion: mehr });

        const antwort = zweiteSeite(page, '/api/telefon/sprachnachrichten');
        await mehr.click();
        expect(new URL((await antwort).url()).searchParams.get('groesse')).toBe('25');
        await expect(liste.locator(':scope > li')).toHaveCount(32);
        await expect(inhalt(page).getByText('32 von 32 angezeigt')).toBeVisible();
        await expect(inhalt(page).getByRole('button', { name: 'Mehr laden' })).toHaveCount(0);
        await designPruefung(page, info, 'anrufbeantworter-alles-geladen');
    });

    test('Anrufliste holt mit „Mehr laden“ die zweite Seite', async ({ page }) => {
        await stubbeTelefonApi(page, { zusatzAnrufe: zusatzAnrufe(55) });
        await page.goto('/telefon/anrufe');
        const zeilen = inhalt(page).getByRole('table').locator('tbody > tr');
        await expect(zeilen).toHaveCount(50);
        await expect(inhalt(page).getByText('50 von 60 angezeigt')).toBeVisible();

        const antwort = zweiteSeite(page, '/api/telefon/anrufe');
        await inhalt(page).getByRole('button', { name: 'Mehr laden' }).click();
        await antwort;
        await expect(zeilen).toHaveCount(60);
        await expect(inhalt(page).getByText('60 von 60 angezeigt')).toBeVisible();
    });
});

const BELEGE = Array.from({ length: 60 }, (_, i) => ({
    id: 500 + i, belegKategorie: i % 3 === 0 ? 'KASSE_AUSGABE' : 'BANK', status: 'NEU', kiAnalyseStatus: 'DONE',
    belegDatum: '2026-09-12', belegNummer: `RE-MUSTER-${String(i + 1).padStart(3, '0')}`, beschreibung: 'Material Musterbaustelle',
    betragBrutto: 100 + i, mwstSatz: 19, lieferantName: i % 2 === 0 ? 'Mustermann GmbH' : 'Beispiel Baustoffe KG',
    uploadDatum: '2026-09-12T08:00:00', originalDateiname: `beleg-${i + 1}.jpg`, kostenstellenSplits: [],
}));

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

async function stubbeBelege(page: Page) {
    const abfragen: URL[] = [];
    await page.route('**/api/**', (route) => {
        const url = new URL(route.request().url());
        const pfad = url.pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/buchhaltung/belege/anzahl-eingang') return json(route, { anzahl: 60 });
        if (pfad === '/api/buchhaltung/belege') {
            abfragen.push(url);
            const suche = (url.searchParams.get('suche') ?? '').toLowerCase();
            const treffer = suche ? BELEGE.filter((b) => b.lieferantName.toLowerCase().includes(suche)) : BELEGE;
            return json(route, listenSeite(treffer, url));
        }
        return json(route, []);
    });
    return abfragen;
}

test.describe('Belege & Kasse – seitenweise', () => {
    test('Eingang zeigt 50 Belege, „Mehr laden“ hängt an, Suche fragt den Server ab Seite 1', async ({ page }, info) => {
        const abfragen = await stubbeBelege(page);
        await stubbeFinanzenSichtbarkeit(page);
        await page.goto('/belege-kasse');
        const liste = inhalt(page).getByRole('list', { name: 'Belege' });
        await expect(liste.getByRole('listitem')).toHaveCount(50);
        await expect(inhalt(page).getByText('50 von 60 angezeigt')).toBeVisible();
        await expect(inhalt(page).getByRole('tab', { name: /Eingang \(Validierung\)/ })).toContainText('60');
        expect(abfragen[0].searchParams.get('ansicht')).toBe('eingang');
        await designPruefung(page, info, 'belege-seite-1', { primaerAktion: page.getByRole('button', { name: 'Beleg hochladen' }) });
        const mehr = inhalt(page).getByRole('button', { name: 'Mehr laden' });
        await mehr.scrollIntoViewIfNeeded();
        await designPruefung(page, info, 'belege-mehr-laden', { primaerAktion: mehr });

        const antwort = zweiteSeite(page, '/api/buchhaltung/belege');
        await mehr.click();
        await antwort;
        await expect(liste.getByRole('listitem')).toHaveCount(60);
        await expect(inhalt(page).getByText('60 von 60 angezeigt')).toBeVisible();

        await inhalt(page).getByRole('searchbox', { name: 'Belege durchsuchen' }).fill('Mustermann');
        await expect(inhalt(page).getByText('30 von 30 angezeigt')).toBeVisible();
        const letzte = abfragen.at(-1)!;
        expect(letzte.searchParams.get('suche')).toBe('Mustermann');
        expect(letzte.searchParams.get('seite')).toBe('0');

        await inhalt(page).getByRole('searchbox', { name: 'Belege durchsuchen' }).fill('Nirgendwo');
        await expect(inhalt(page).getByText('Keine Belege zu „Nirgendwo“ gefunden.')).toBeVisible();
        await designPruefung(page, info, 'belege-suche-ohne-treffer');
    });
});
