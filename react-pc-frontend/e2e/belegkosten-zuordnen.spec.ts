import type { Page, Route } from '@playwright/test';
import { stubbeFinanzenSichtbarkeit, stubbeOffeneBelege } from './hilfen/api';
import { stubbeWareneingang } from './hilfen/wareneingang';
import { belegBild } from './hilfen/belegBild';
import { bestellungenAntwort, vergangeneAntwort } from './hilfen/bestellungen';
import { designPruefung } from './hilfen/design';
import { expect, test } from './hilfen/test';

/**
 * Bestellungen, Reiter „Kosten zuordnen“: Abschnitt „Belege ohne Bestellung“ und der gescannte
 * Beleg in der Kette, der sich wie ein Dokument aus einer E-Mail öffnen und zuordnen lässt.
 */
const HEUTE = new Date('2026-10-05T10:00:00');
const VORSCHLAG = { id: 4, bezeichnung: 'Fuhrpark', quelle: 'KI', begruendung: 'Diesel getankt, Kennzeichen vom Firmenwagen' };
const TITEL = ['Tankquittung', 'Parkschein', 'Schrauben und Dübel'];

const offeneBelege = () => Array.from({ length: 45 }, (_, i) => ({
    id: i + 1, belegNummer: i === 2 ? null : `B-${1000 + i}`, belegDatum: '2026-09-28', beschreibung: i === 1 ? 'Parkschein Parkhaus am Hauptbahnhof, Montage beim Kunden Mustermann mit sehr langem Zusatztext, der nicht in eine Zeile passt' : TITEL[i % 3],
    betragNetto: i === 3 ? null : 40 + i, betragBrutto: Math.round(119 * (40 + i)) / 100, lieferantName: null, originalDateiname: `scan-${i + 1}.png`, mimeType: 'image/png',
    pdfUrl: `/api/buchhaltung/belege/${i + 1}/datei`, vorschlagKostenstelle: i === 0 ? VORSCHLAG : null, dokumentTyp: 'BELEG', bar: i % 2 === 0, kassenbon: i % 2 === 1,
}));

const kette = {
    id: 'k1', lieferantId: 8, lieferantName: 'Musterbaustoffe GmbH', verbindungen: [{ vonId: 71, zuId: 70 }], rechnungsVorschlag: null,
    dokumente: [
        { id: 70, typ: 'LIEFERSCHEIN', dokumentNummer: 'LS-70', dokumentDatum: '2026-09-20', betragBrutto: null, betragNetto: null, liefertermin: null, dateiname: 'LS-70.pdf', pdfUrl: '/api/lieferanten/8/dokumente/70/download' },
        { id: 71, typ: 'RECHNUNG', dokumentNummer: 'RE-71', dokumentDatum: '2026-09-28', betragBrutto: 119, betragNetto: 100, liefertermin: null, dateiname: 'scan-re-71.png', pdfUrl: '/api/lieferant-dokumente/71/download', zugeordnet: false },
    ],
};

const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

async function oeffne(page: Page) {
    const stand = { belege: offeneBelege(), posts: [] as { pfad: string; body: unknown }[] };
    await page.clock.setFixedTime(HEUTE);
    await page.route('**/api/**', route => {
        const request = route.request();
        const url = new URL(request.url());
        const pfad = url.pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (/\/(download|datei)$/.test(pfad)) return route.fulfill({ status: 200, contentType: 'image/png', body: belegBild() });
        if (pfad === '/api/bestellungen-uebersicht') return json(route, bestellungenAntwort({ offeneAnfragen: [], laufendeBestellungen: [], abgeschlossen: [kette] }, url, HEUTE));
        const beleg = /^\/api\/bestellungen-uebersicht\/belegdaten\/(\d+)$/.exec(pfad);
        if (beleg) {
            const b = offeneBelege()[Number(beleg[1]) - 1];
            return json(route, { id: b.id, dokumentNummer: b.belegNummer, dokumentDatum: b.belegDatum, betragNetto: b.betragNetto, betragBrutto: b.betragBrutto, lieferantName: null, vorschlagKostenstelle: b.vorschlagKostenstelle });
        }
        if (pfad === '/api/bestellungen-uebersicht/geschaeftsdaten/71') {
            return json(route, { id: 71, dokumentNummer: 'RE-71', dokumentDatum: '2026-09-28', betragNetto: 100, betragBrutto: 119, lieferantId: 8, lieferantName: 'Musterbaustoffe GmbH', vorschlagKostenstelle: VORSCHLAG });
        }
        if (pfad === '/api/bestellungen-uebersicht/vergangene') return json(route, vergangeneAntwort([], url));
        if (/\/bestellungen-uebersicht\/positionen\//.test(pfad)) return json(route, {}, 404);
        if (request.method() === 'POST' && pfad.startsWith('/api/bestellungen-uebersicht/')) {
            const body = request.postDataJSON() as { belegId?: number };
            stand.posts.push({ pfad, body });
            stand.belege = stand.belege.filter(b => b.id !== body.belegId);
            return json(route, { success: true });
        }
        if (pfad === '/api/projekte/simple') return json(route, [{ id: 11, bauvorhaben: 'Treppe Beispielweg', auftragsnummer: 'A-2026-0011', kunde: 'Max Mustermann' }]);
        return json(route, []);
    });
    await stubbeOffeneBelege(page, () => stand.belege);
    await stubbeWareneingang(page);
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/bestellungen');
    await page.getByRole('tab', { name: /^Kosten zuordnen/ }).click();
    await expect(page.getByRole('heading', { name: 'Belege ohne Bestellung (45)' })).toBeVisible();
    return stand;
}

const abschnitt = (page: Page) => page.getByRole('region', { name: 'Belege ohne Bestellung' });

test('Belege ohne Bestellung: der Zähler zählt mit, nachladen und mit der Suche der Seite finden', async ({ page }, info) => {
    await oeffne(page);
    // 1 Kette + 45 Belege
    await expect(page.getByRole('tab', { name: /^Kosten zuordnen/ })).toContainText('46');
    const belege = abschnitt(page);
    await belege.scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'belegkosten-liste');
    const mehr = belege.getByRole('button', { name: 'Mehr laden' });
    const vorher = await belege.getByRole('listitem').count();
    await mehr.click();
    await expect.poll(() => belege.getByRole('listitem').count()).toBeGreaterThan(vorher);
    await page.getByRole('searchbox').first().fill('B-1044');
    await expect(abschnitt(page).getByRole('listitem')).toHaveCount(1);
    await expect(abschnitt(page).getByText(/B-1044/)).toBeVisible();
    await designPruefung(page, info, 'belegkosten-suche');
});

test('Belege ohne Bestellung: Vorschlag übernehmen, speichern, Zahl sinkt', async ({ page }, info) => {
    const stand = await oeffne(page);
    await abschnitt(page).getByRole('listitem').first().getByRole('button').click();
    const zuordnung = page.getByRole('dialog', { name: 'Beleg B-1000' });
    await zuordnung.getByRole('button', { name: 'Kostenstelle übernehmen' }).click();
    await expect(zuordnung.getByText('übernommen')).toBeVisible();
    expect(stand.posts).toHaveLength(0);
    const speichern = zuordnung.getByRole('button', { name: 'Speichern' });
    await designPruefung(page, info, 'belegkosten-vorschlag', { primaerAktion: speichern });
    await speichern.click();
    await expect(page.getByText('Kosten zugeordnet.')).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Belege ohne Bestellung (44)' })).toBeVisible();
    expect(stand.posts).toEqual([{ pfad: '/api/bestellungen-uebersicht/beleg-zuordnen', body: { belegId: 1, projektAnteile: [expect.objectContaining({ kostenstelleId: 4 })] } }]);
});

test('Belege ohne Bestellung: ohne Leserecht fehlt der Abschnitt ohne Fehlermeldung', async ({ page }) => {
    await oeffne(page);
    await page.route('**/api/bestellungen-uebersicht/belege-offen?*', (route) => json(route, { message: 'Kein Recht' }, 403));
    await page.reload();
    await expect(page.getByRole('tab', { name: /^Kosten zuordnen/ })).toContainText('1');
    await expect(page.getByRole('button', { name: 'Projekten zuordnen' })).toBeVisible();
    await expect(abschnitt(page)).toHaveCount(0);
    await expect(page.getByRole('region', { name: 'Meldungen' })).toBeHidden();
});

test('Gescannter Beleg in der Kette öffnet sich als Bild', async ({ page }, info) => {
    await oeffne(page);
    await page.getByRole('button', { name: 'Rechnung RE-71 öffnen' }).click();
    const vorschau = page.getByRole('dialog', { name: 'RE-71' });
    await expect(vorschau.getByRole('img', { name: 'Dokument' })).toBeVisible();
    await designPruefung(page, info, 'kette-scan-vorschau');
});

test('Gescannter Beleg in der Kette lässt sich mit Vorschlag zuordnen', async ({ page }, info) => {
    const stand = await oeffne(page);
    await page.getByRole('button', { name: 'Projekten zuordnen' }).click();
    const zuordnung = page.getByRole('dialog', { name: 'Rechnung RE-71' });
    await expect(zuordnung.getByRole('img', { name: 'Dokument' })).toBeVisible();
    await zuordnung.getByRole('button', { name: 'Kostenstelle übernehmen' }).click();
    await designPruefung(page, info, 'kette-scan-zuordnen', { primaerAktion: zuordnung.getByRole('button', { name: 'Speichern' }) });
    await zuordnung.getByRole('button', { name: 'Speichern' }).click();
    await expect(zuordnung).toHaveCount(0);
    expect(stand.posts.map(p => p.pfad)).toEqual(['/api/bestellungen-uebersicht/zuordnen']);
});
