import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { beleg, stubbeKasse } from './hilfen/kasse';
import { inhalt } from './hilfen/seite';
import { isoTag, stubbeTelefonApi, type Anruf, type Nachricht } from './hilfen/telefon';

/**
 * Seitenweise Listen mit „Mehr laden“ (gemeinsamer Baustein useNachladeListe + holeSeite):
 * Anrufbeantworter (25 je Seite), Anrufe (50) und Belege (50 je Gruppe). Der Server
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

test.describe('Belege: seitenweise', () => {
    test('Gruppe zeigt 50 Belege, „Mehr laden“ hängt an, die Zahl am Reiter kommt vom Server', async ({ page }, info) => {
        await stubbeKasse(page, { belege: Array.from({ length: 60 }, (_, i) => beleg({ id: 500 + i, zahlungsart: 'EC-Karte', belegKategorie: 'BANK', platz: 'KASSENBONS', seite: 'BELEGE', gegenpartei: `Tankstelle Beispiel ${i + 1}` })) });
        await page.goto('/belege');
        const zeilen = inhalt(page).getByRole('region', { name: 'Kassenbons und Quittungen' }).getByRole('listitem');
        await expect(zeilen).toHaveCount(50);
        await expect(inhalt(page).getByRole('tab', { name: /Noch zu prüfen/ })).toContainText('60');
        const mehr = inhalt(page).getByRole('button', { name: 'Mehr laden' });
        await mehr.scrollIntoViewIfNeeded();
        await designPruefung(page, info, 'belege-mehr-laden', { primaerAktion: mehr });
        const antwort = zweiteSeite(page, '/api/buchhaltung/belege');
        await mehr.click();
        await antwort;
        await expect(zeilen).toHaveCount(60);
    });

    test('Kassenbons: die Suche fragt den Server ab Seite 1', async ({ page }, info) => {
        const abfragen: URL[] = [];
        page.on('request', (r) => { const url = new URL(r.url()); if (url.pathname === '/api/buchhaltung/belege') abfragen.push(url); });
        await stubbeKasse(page, { belege: Array.from({ length: 60 }, (_, i) => beleg({ id: 500 + i, status: 'VALIDIERT', zahlungsart: 'EC-Karte', belegKategorie: 'BANK', platz: 'KASSENBONS', seite: 'BELEGE', gegenpartei: i % 2 ? 'Tankstelle Beispiel' : 'Baumarkt Beispiel' })) });
        await page.goto('/belege');
        await inhalt(page).getByRole('tab', { name: /^Kassenbons/ }).click();
        await expect(inhalt(page).getByText('50 von 60 angezeigt')).toBeVisible();
        await inhalt(page).getByRole('searchbox', { name: 'Kassenbons durchsuchen' }).fill('Tankstelle');
        await expect(inhalt(page).getByRole('listitem')).toHaveCount(30);
        expect(abfragen.at(-1)!.searchParams.get('suche')).toBe('Tankstelle');
        expect(abfragen.at(-1)!.searchParams.get('seite') ?? '0').toBe('0');
        await inhalt(page).getByRole('searchbox', { name: 'Kassenbons durchsuchen' }).fill('Nirgendwo');
        await expect(inhalt(page).getByText(/„Nirgendwo“/)).toBeVisible();
        await designPruefung(page, info, 'belege-suche-ohne-treffer');
    });
});
