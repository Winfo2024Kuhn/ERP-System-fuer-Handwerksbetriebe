import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { listenSeite } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { spacelosesWort } from './hilfen/testdaten';

/**
 * Reiter „Neue Artikelnummern“ beim Lieferanten: Positionen aus Belegen, deren
 * Nummer keinem Artikel zugeordnet ist. Zuordnen (Vorschlag und Auswahl),
 * Ignorieren mit Rückfrage, Layout mit 25 Zeilen und langen Texten.
 * /api ist gestubbt, nur Dummy-Daten (DSGVO).
 */

const LIEFERANT_ID = 42;

interface Offen {
    externeArtikelnummer: string;
    bezeichnung: string;
    einzelpreis: number;
    preiseinheit: string | null;
    mengeneinheit: string | null;
    belegnummer: string | null;
    belegDatum: string | null;
    dokumentId: number;
    anzahlBelege: number;
    vorschlag: { artikelId: number; artikelName: string; bisherigeArtikelnummer: string | null; aktuellerPreis: number | null; verrechnungseinheit: string | null } | null;
}

const MIT_VORSCHLAG: Offen = {
    externeArtikelnummer: 'W-4711', bezeichnung: 'Sechskantschraube M8 x 40 verzinkt', einzelpreis: 12.34, preiseinheit: '100 Stk',
    mengeneinheit: 'Stk', belegnummer: 'RE-2026-100', belegDatum: '2026-11-03', dokumentId: 9, anzahlBelege: 2,
    vorschlag: { artikelId: 4, artikelName: 'Sechskantschraube M8 x 40', bisherigeArtikelnummer: 'W-0815', aktuellerPreis: 11.9, verrechnungseinheit: 'Stk' },
};
const OHNE_VORSCHLAG: Offen = {
    ...MIT_VORSCHLAG, externeArtikelnummer: 'K-99', bezeichnung: 'Flachstahl 40 x 5 S235', einzelpreis: 1.85,
    preiseinheit: null, mengeneinheit: 'kg', anzahlBelege: 1, vorschlag: null,
};

const ARTIKEL = [{ id: 55, produktname: 'Flachstahl 40 x 5', positionsEinheit: 'kg', guenstigsterPreis: 1.7 }];

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

/** Stubbt die Detailseite; offene Nummern leben im Speicher und verschwinden nach Zuordnen/Ignorieren. */
async function stubbeLieferant(page: Page, start: Offen[]) {
    const offen = [...start];
    const gesendet: { pfad: string; body: unknown }[] = [];
    await page.route('**/api/**', (route) => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        const pfad = url.pathname;
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.buero', displayName: 'Max Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/telefon/berechtigung') return json(route, { darfTelefonSehen: false });
        if (pfad === `/api/lieferanten/${LIEFERANT_ID}`) {
            return json(route, {
                id: LIEFERANT_ID, lieferantenname: 'Musterstahl GmbH', rollen: [], strasse: '', plz: '', ort: '',
                kundenEmails: [], emailAnzahl: 0, dokumenteAnzahl: 0, notizenAnzahl: 0, ansprechpartnerAnzahl: 0,
                statistik: { gesamtKosten: 0, bestellungAnzahl: 0, artikelAnzahl: 0, lieferzeit: 0 },
            });
        }
        const basis = `/api/lieferanten/${LIEFERANT_ID}/offene-artikelnummern`;
        if (pfad === basis) return json(route, listenSeite(offen, url));
        if (pfad === `${basis}/zuordnen` || pfad === `${basis}/ignorieren`) {
            const body = anfrage.postDataJSON() as { externeArtikelnummer: string };
            gesendet.push({ pfad, body });
            offen.splice(offen.findIndex(o => o.externeArtikelnummer === body.externeArtikelnummer), 1);
            if (pfad.endsWith('/ignorieren')) return route.fulfill({ status: 204 });
            return json(route, body.externeArtikelnummer === 'W-4711'
                ? { zugeordnet: true, preisUebernommen: true, neuerPreis: 12.34, hinweis: null }
                : { zugeordnet: true, preisUebernommen: false, neuerPreis: null, hinweis: 'Die Einheit passt nicht zum Artikel, der Preis bleibt unverändert.' });
        }
        if (pfad === '/api/artikel/filteroptionen') return json(route, { herstellverfahren: [], fertigungszustand: [] });
        if (pfad === '/api/artikel') return json(route, { artikel: ARTIKEL, gesamt: ARTIKEL.length, seite: 0, seitenGroesse: 20 });
        return json(route, []);
    });
    return gesendet;
}

const reiter = (page: Page) => page.getByRole('tab', { name: /Artikelnummern/ });
const zeile = (page: Page, nummer: string) => page.getByRole('listitem', { name: `Nr. ${nummer}` });

test('Neue Artikelnummern zuordnen: Vorschlag und eigene Auswahl', async ({ page }, testInfo) => {
    const gesendet = await stubbeLieferant(page, [MIT_VORSCHLAG, OHNE_VORSCHLAG]);
    await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}`);

    await expect(reiter(page)).toHaveText(/Artikelnummern\s*2/);
    await reiter(page).click();
    await expect(zeile(page, 'W-4711')).toContainText('Passt zu: Sechskantschraube M8 x 40 (bisher Nr. W-0815)');
    await expect(zeile(page, 'K-99')).toContainText('Kein passender Artikel gefunden.');
    await designPruefung(page, testInfo, 'lieferant-artikelnummern-liste', {
        primaerAktion: zeile(page, 'W-4711').getByRole('button', { name: 'Zuordnen' }),
    });

    // Info-Knopf: nichts abgeschnitten, nichts überdeckt.
    await page.getByRole('button', { name: 'Mehr zu: Neue Artikelnummern' }).click();
    await expect(page.getByText(/Ältere Belege überschreiben keinen neueren Preis/)).toBeVisible();
    await designPruefung(page, testInfo, 'lieferant-artikelnummern-info', { strengePruefungen: false });
    await page.keyboard.press('Escape');

    // Vorschlag übernehmen
    await zeile(page, 'W-4711').getByRole('button', { name: 'Zuordnen' }).click();
    await expect(page.getByText(/Zugeordnet\. Neuer Preis: 12,34/)).toBeVisible();
    await expect(zeile(page, 'W-4711')).toBeHidden();
    await expect(reiter(page)).toHaveText(/Artikelnummern\s*1/);

    // Ohne Vorschlag: Artikel über die Suche wählen
    await zeile(page, 'K-99').getByRole('button', { name: 'Artikel wählen …' }).click();
    const dialog = page.getByRole('dialog', { name: 'Artikel für Nr. K-99 wählen' });
    await expect(dialog.getByRole('button', { name: 'Flachstahl 40 x 5 an- oder abwählen' })).toBeVisible();
    await designPruefung(page, testInfo, 'lieferant-artikelnummern-auswahl', { strengePruefungen: false });
    await dialog.getByRole('button', { name: 'Flachstahl 40 x 5 an- oder abwählen' }).click();
    await expect(dialog).toBeHidden();
    await expect(page.getByText(/Zugeordnet\. Die Einheit passt nicht zum Artikel/)).toBeVisible();
    await expect(page.getByText('Alle Artikelnummern sind zugeordnet.')).toBeVisible();

    expect(gesendet).toEqual([
        { pfad: `/api/lieferanten/${LIEFERANT_ID}/offene-artikelnummern/zuordnen`, body: { externeArtikelnummer: 'W-4711', artikelId: 4 } },
        { pfad: `/api/lieferanten/${LIEFERANT_ID}/offene-artikelnummern/zuordnen`, body: { externeArtikelnummer: 'K-99', artikelId: 55 } },
    ]);
});

test('Ignorieren fragt nach und blendet die Nummer aus', async ({ page }) => {
    const gesendet = await stubbeLieferant(page, [OHNE_VORSCHLAG]);
    await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}&tab=artikelnummern`);

    await zeile(page, 'K-99').getByRole('button', { name: 'Ignorieren' }).click();
    const rueckfrage = page.getByRole('dialog').filter({ hasText: 'Diese Artikelnummer ausblenden?' });
    await rueckfrage.getByRole('button', { name: 'Ausblenden' }).click();
    await expect(zeile(page, 'K-99')).toBeHidden();
    expect(gesendet).toEqual([{ pfad: `/api/lieferanten/${LIEFERANT_ID}/offene-artikelnummern/ignorieren`, body: { externeArtikelnummer: 'K-99' } }]);
});

test('Ohne offene Nummern gibt es keinen Reiter', async ({ page }) => {
    await stubbeLieferant(page, []);
    await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}`);
    await expect(page.getByRole('tab', { name: /Dokumente/ })).toBeVisible();
    await expect(reiter(page)).toHaveCount(0);
});

test('30 offene Nummern mit langen Texten: 25 je Seite, „Mehr laden“', async ({ page }, testInfo) => {
    const viele: Offen[] = Array.from({ length: 30 }, (_, i) => ({
        ...(i % 2 ? OHNE_VORSCHLAG : MIT_VORSCHLAG),
        externeArtikelnummer: i === 0 ? spacelosesWort(40, 'NR') : `W-${1000 + i}`,
        bezeichnung: i === 0 ? spacelosesWort(120, 'Bezeichnung') : `Sechskantschraube M${8 + (i % 4) * 2} x ${40 + i} verzinkt, DIN 933`,
        vorschlag: i % 2 ? null : { ...MIT_VORSCHLAG.vorschlag!, artikelName: i === 0 ? spacelosesWort(100, 'Artikel') : 'Sechskantschraube M8 x 40' },
    }));
    await stubbeLieferant(page, viele);
    await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}&tab=artikelnummern`);

    await expect(page.getByRole('listitem')).toHaveCount(25);
    await expect(page.getByText('25 von 30 angezeigt')).toBeVisible();
    await designPruefung(page, testInfo, 'lieferant-artikelnummern-25-lang');
    await page.getByRole('button', { name: 'Mehr laden' }).click();
    await expect(page.getByRole('listitem')).toHaveCount(30);
});
