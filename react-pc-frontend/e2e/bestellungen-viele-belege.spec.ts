import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeOffeneBelege } from './hilfen/api';
import { stubbeWareneingang } from './hilfen/wareneingang';
import { bestellungenAntwort } from './hilfen/bestellungen';
import { designPruefung } from './hilfen/design';

/**
 * Bestellungen mit vielen Belegen je Art: drei Angebote, zwei ABs, drei Lieferscheine, zwei Rechnungen, dazu
 * ein Extremfall. In beiden Ansichten läuft nichts über, nichts überlappt, und zugeklappt ist die Bestellung
 * so hoch wie eine mit einem einzigen Beleg.
 */

const HEUTE = new Date('2026-10-07T10:00:00');
const LANG = 'Muster Stahl- und Metallhandelsgesellschaft Süddeutschland mbH & Co. KG';
const NUMMER = 'EINKAUFSBELEG0000123456789012345678901234567890';

type Extra = Record<string, unknown>;
const dok = (id: number, typ: string, nummer: string, datum: string, extra: Extra = {}) => ({
    id, typ, dokumentNummer: nummer, dokumentDatum: datum, eingangsDatum: datum, betragBrutto: null, betragNetto: null, liefertermin: null,
    dateiname: `${nummer}.pdf`, pdfUrl: `/api/test-pdf/${id}`, ausgeblendet: false, zugeordnet: false, bezahlt: false, positionenAnzahl: 3, ...extra,
});
type Dok = ReturnType<typeof dok>;
const kette = (id: number, lieferantName: string, dokumente: Dok[], kanten: [number, number][] = []) => ({
    id: String(id), lieferantId: id, lieferantName, dokumente, verbindungen: kanten.map(([vonId, zuId]) => ({ vonId, zuId })), rechnungsVorschlag: null, abschluesse: [],
});
const mehrere = (anzahl: number, bau: (i: number) => Dok) => Array.from({ length: anzahl }, (_, i) => bau(i));

/** Angebote, ABs und Lieferscheine der Kette mit mehreren Belegen je Art, ohne Rechnungen. */
const teilKette = (ab: number) => [
    dok(ab + 1, 'ANGEBOT', 'AN-7001', '2026-08-20', { betragBrutto: 1900 }), dok(ab + 2, 'ANGEBOT', 'AN-7002', '2026-08-24', { betragBrutto: 2000 }), dok(ab + 3, 'ANGEBOT', 'AN-7003', '2026-08-28', { betragBrutto: 2100 }),
    dok(ab + 4, 'AUFTRAGSBESTAETIGUNG', 'AB-26-1184', '2026-09-01', { betragBrutto: 2100, liefertermin: '2026-09-15', ersetztDurchId: ab + 5 }),
    dok(ab + 5, 'AUFTRAGSBESTAETIGUNG', 'AB-26-1184', '2026-09-04', { betragBrutto: 2058, liefertermin: '2026-09-22' }),
    dok(ab + 6, 'LIEFERSCHEIN', 'LS-88211', '2026-09-15'), dok(ab + 7, 'LIEFERSCHEIN', 'LS-88213', '2026-09-22'), dok(ab + 8, 'LIEFERSCHEIN', 'LS-88219', '2026-09-30'),
];
const teilKanten = (ab: number): [number, number][] => [[4, 1], [5, 3], [6, 4], [7, 5], [8, 5]].map(([a, b]) => [ab + a, ab + b]);
const extrem = (ab: number) => [
    ...mehrere(3, i => dok(ab + i, 'ANGEBOT', `AN${i}${NUMMER}`, `2026-08-1${i}`, { betragBrutto: 987654.32 })),
    ...mehrere(3, i => dok(ab + 10 + i, 'AUFTRAGSBESTAETIGUNG', `AB${i}${NUMMER}`, `2026-08-2${i}`, { betragBrutto: 987654.32, liefertermin: `2026-10-1${i}` })),
    ...mehrere(12, i => dok(ab + 20 + i, 'LIEFERSCHEIN', `LS${i}${NUMMER}`, `2026-09-${10 + i}`)),
];

const BESTELLT = [
    kette(100, 'Beispiel Schrauben GmbH', [dok(101, 'AUFTRAGSBESTAETIGUNG', 'AB-1', '2026-09-20', { betragBrutto: 119, liefertermin: '2026-10-15' })]),
    kette(200, 'Muster Stahl GmbH', teilKette(200), teilKanten(200)),
    // Zwei Bestellungen in einer Kette: eine geliefert, eine kommt noch
    kette(300, 'Musterwerk Beschläge AG', [
        dok(301, 'AUFTRAGSBESTAETIGUNG', 'AB-61', '2026-09-10', { betragBrutto: 1190, liefertermin: '2026-09-28' }), dok(302, 'AUFTRAGSBESTAETIGUNG', 'AB-62', '2026-09-12', { betragBrutto: 595, liefertermin: '2026-10-22' }),
        dok(303, 'LIEFERSCHEIN', 'LS-61', '2026-09-29'),
    ], [[303, 301]]),
    // Eine geliefert, eine kommt, eine fehlt; kein Beleg nennt einen Betrag
    kette(310, 'Muster Edelstahl GmbH', [
        dok(311, 'AUFTRAGSBESTAETIGUNG', 'AB-71', '2026-09-10', { liefertermin: '2026-09-28' }), dok(312, 'AUFTRAGSBESTAETIGUNG', 'AB-72', '2026-09-12', { liefertermin: '2026-10-22' }),
        dok(313, 'AUFTRAGSBESTAETIGUNG', 'AB-73', '2026-09-14', { liefertermin: '2026-10-01' }), dok(314, 'LIEFERSCHEIN', 'LS-71', '2026-09-29'),
    ], [[314, 311]]),
    // Montag, heute ist Mittwoch: kann die ganze Woche gemeint sein
    kette(320, 'Beispiel Bleche GmbH', [dok(321, 'AUFTRAGSBESTAETIGUNG', 'AB-81', '2026-09-21', { betragBrutto: 480, liefertermin: '2026-10-05' })]),
    kette(1000, LANG, extrem(1000)),
];
const ZUORDNEN = [
    kette(400, 'Farben Musterfrau KG', [dok(401, 'RECHNUNG', 'RE-9', '2026-09-23', { betragBrutto: 327.25 })]),
    kette(500, 'Muster Stahl GmbH', [
        ...teilKette(500), dok(509, 'RECHNUNG', 'RE-4711', '2026-09-24', { betragBrutto: 1200 }), dok(510, 'RECHNUNG', 'RE-4712', '2026-10-01', { betragBrutto: 858 }),
    ], [...teilKanten(500), [509, 507], [510, 508]]),
    kette(600, 'Beispiel Bleche GmbH', [
        dok(601, 'RECHNUNG', 'RE-60', '2026-09-20', { betragBrutto: 1000 }), dok(602, 'RECHNUNG', 'RE-61', '2026-09-22', { betragBrutto: 200 }), dok(603, 'GUTSCHRIFT', 'GS-7', '2026-09-28', { betragBrutto: -100 }),
    ], [[602, 601], [603, 601]]),
    kette(2000, LANG, [
        ...extrem(2000), ...mehrere(5, i => dok(2050 + i, 'RECHNUNG', `RE${i}${NUMMER}`, `2026-09-2${i}`, { betragBrutto: i === 4 ? null : 198765.43 })),
        ...mehrere(2, i => dok(2060 + i, 'GUTSCHRIFT', `GS${i}${NUMMER}`, `2026-09-2${i}`, { betragBrutto: -1234.56 })),
    ]),
];

async function oeffne(page: Page) {
    const json = (route: Route, body: unknown) => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    await page.clock.setFixedTime(HEUTE);
    await page.route('**/api/**', route => {
        const url = new URL(route.request().url());
        if (url.pathname === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (url.pathname === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname === '/api/bestellungen-uebersicht') return json(route, bestellungenAntwort({ offeneAnfragen: [], laufendeBestellungen: BESTELLT, abgeschlossen: ZUORDNEN }, url, HEUTE));
        if (url.pathname.includes('/positionen/')) return json(route, { positionen: [1, 2, 3].map(i => ({ id: i, positionNr: i, positionsArt: 'WARE', bezeichnung: `Flachstahl ${i}0x5`, menge: 6, mengeneinheit: 'm', einzelpreis: 4.5, preiseinheit: 'm', gesamtpreisNetto: 27 })) });
        return json(route, []);
    });
    await stubbeOffeneBelege(page);
    await stubbeWareneingang(page);
    await page.goto('/bestellungen');
    await expect(page.locator('[data-kette-id="100"]')).toBeVisible();
}

const bestellung = (page: Page, id: number) => page.locator(`[data-kette-id="${id}"]`);
const aufklapper = (page: Page, id: number) => bestellung(page, id).getByRole('button', { name: /^\d+ Belege?\b.* zu / });

/** Läuft Text oder ein Knopf aus der Bestellung heraus oder über einen anderen? Verglichen wird nur, was man wirklich sieht. */
const layoutFehler = (page: Page) => page.evaluate(() => {
    const fehler: string[] = [];
    if (document.documentElement.scrollWidth > document.documentElement.clientWidth) fehler.push('Seite scrollt waagrecht');
    document.querySelectorAll('table').forEach(t => { if (t.parentElement!.scrollWidth > t.parentElement!.clientWidth) fehler.push('Tabelle scrollt waagrecht'); });
    // Zwei Zeilen Herkunft müssen reichen, sonst fehlt die Gutschrift stillschweigend
    document.querySelectorAll('.line-clamp-2').forEach(e => { if (e.scrollHeight > e.clientHeight + 1) fehler.push(`abgeschnitten: ${e.textContent}`); });
    for (const b of document.querySelectorAll<HTMLElement>('[data-kette-id]')) {
        const rand = b.getBoundingClientRect();
        const teile = [...b.querySelectorAll<HTMLElement>('button, p, h3, li > span, div > span, th > span')].filter(e => {
            const r = e.getBoundingClientRect();
            return r.width > 1 && r.height > 1 && !e.parentElement?.closest('button, p, h3');
        });
        teile.forEach((e, i) => {
            const r = e.getBoundingClientRect();
            if (r.left < rand.left - 0.5 || r.right > rand.right + 0.5 || r.bottom > rand.bottom + 0.5) fehler.push(`${b.dataset.ketteId}: ragt heraus: ${e.textContent}`);
            for (const f of teile.slice(i + 1)) {
                if (e.contains(f) || f.contains(e)) continue;
                const s = f.getBoundingClientRect();
                const breit = Math.min(r.right, s.right) - Math.max(r.left, s.left);
                const hoch = Math.min(r.bottom, s.bottom) - Math.max(r.top, s.top);
                if (breit > 1 && hoch > 2) fehler.push(`${b.dataset.ketteId}: überlappt: ${e.textContent} / ${f.textContent}`);
            }
        });
    }
    return fehler;
});
const hoehen = (page: Page) => page.locator('[data-kette-id]').evaluateAll(alle => alle.map(k => Math.round(k.getBoundingClientRect().height)));

for (const ansicht of ['Karten', 'Liste']) {
    test(`${ansicht}: viele Belege je Art laufen nirgends über, zugeklappt gleich hoch wie ein Beleg`, async ({ page }, testInfo) => {
        await oeffne(page);
        await page.getByRole('radio', { name: ansicht }).click();
        for (const [reiter, ketten] of [['Bestellt', BESTELLT], ['Rechnung zuordnen', ZUORDNEN]] as const) {
            await page.getByRole('tab', { name: new RegExp(`^${reiter}`) }).click();
            await expect(page.locator('[data-kette-id]')).toHaveCount(ketten.length);
            const zu = await hoehen(page);
            // 1 px Spiel: Der letzten Tabellenzeile fehlt die Linie zur nächsten
            expect(Math.max(...zu) - Math.min(...zu), `Höhen ${reiter}: ${zu}`).toBeLessThanOrEqual(1);
            expect(await layoutFehler(page)).toEqual([]);
            for (const k of ketten) await aufklapper(page, Number(k.id)).click();
            await expect(page.getByRole('list', { name: 'Artikelpositionen' })).toHaveCount(ketten.length);
            expect(await layoutFehler(page)).toEqual([]);
            await designPruefung(page, testInfo, `viele-belege-${ansicht}-${reiter}`, { ganzeSeite: true });
        }
    });

    test(`${ansicht}: Betrag und Liefertermin stimmen bei mehreren Belegen`, async ({ page }) => {
        await oeffne(page);
        await page.getByRole('radio', { name: ansicht }).click();
        const zeigt = async (id: number, ...texte: (string | RegExp)[]) => {
            for (const text of texte) await expect(bestellung(page, id).getByText(text).first()).toBeVisible();
        };
        // Geänderte AB: nur die neue zählt
        await zeigt(200, '2.058,00 €', 'laut AB', '30.09.2026', /3 Lieferscheine/);
        // Zwei verschiedene ABs: beide zählen, die zweite kommt noch
        await zeigt(300, '1.785,00 €', 'laut 2 ABs', 'Do, 22.10.2026', /ein Teil kam am 29\.09\.2026/);
        // Was kommt, steht vorne; was fehlt, bleibt daneben sichtbar und verdrängt nichts
        await zeigt(310, 'Do, 22.10.2026', '1 Lieferung fehlt seit 01.10.2026', 'Betrag unbekannt');
        await zeigt(320, 'Mo, 05.10.2026', /evtl\. im Lauf der Woche/);
        if (ansicht === 'Karten') {
            for (const text of [bestellung(page, 310).getByText('Nächster Termin'), bestellung(page, 320).getByText('Mo, 05.10.2026')]) {
                expect(await text.evaluate(e => e.scrollWidth <= e.clientWidth), 'nichts gekürzt').toBe(true);
            }
        }
        await zeigt(1000, '2.962.962,96 €', /2 weitere Termine/);
        await page.getByRole('tab', { name: /^Rechnung zuordnen/ }).click();
        await zeigt(500, '2.058,00 €', 'laut 2 Rechnungen');
        await zeigt(600, '1.100,00 €', 'laut 2 Rechnungen, 1 Gutschrift');
        await zeigt(2000, '792.592,60 €', /1 Betrag fehlt/);
    });
}

test('„+2“ klappt die Bestellung auf; Belege stehen nach Art, die alte Version unter der neuen', async ({ page }) => {
    await oeffne(page);
    const kette200 = bestellung(page, 200);
    await kette200.getByRole('button', { name: '2 weitere Lieferscheine anzeigen' }).click();
    const alle = kette200.getByRole('group', { name: 'Belege der Bestellung' });
    await expect(alle.getByText(/\(\d+\)$/)).toHaveText(['Angebote (3)', 'Auftragsbestätigungen (2)', 'Lieferscheine (3)']);
    const abs = alle.getByRole('list', { name: 'Auftragsbestätigungen (2)' }).locator(':scope > li');
    await expect(abs.nth(0)).toContainText('04.09.2026');
    await expect(abs.nth(1)).toContainText('Alte Version');
    await aufklapper(page, 1000).click();
    const ls = bestellung(page, 1000).getByRole('list', { name: 'Lieferscheine (12)' }).locator(':scope > li');
    await expect(ls).toHaveCount(5);
    await bestellung(page, 1000).getByRole('button', { name: 'Alle 12 Lieferscheine anzeigen' }).click();
    await expect(ls).toHaveCount(12);
});
