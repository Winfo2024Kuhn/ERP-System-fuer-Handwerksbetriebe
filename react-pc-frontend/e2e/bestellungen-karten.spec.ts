import type { Locator, Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeOffeneBelege } from './hilfen/api';
import { bestellungenAntwort, vergangeneAntwort } from './hilfen/bestellungen';
import { designPruefung } from './hilfen/design';

/**
 * Bestellungen, die Karte selbst: alle geschlossen gleich hoch, Artikel klappen unter ihrem Beleg auf,
 * Drei-Punkte-Menü mit Tastatur, „Vergangene“ mit Filtern, Suche, Ablegen und Zurückholen.
 * Daten absichtlich unbequem: langer Firmenname, 0 bis 8 Belege, große Beträge, 40 Artikel.
 */

const HEUTE = new Date('2026-10-05T10:00:00');
const LANG = 'Muster Stahl- und Metallhandelsgesellschaft Süddeutschland mbH & Co. KG';

type Extra = Record<string, unknown>;
function dok(id: number, typ: string, nummer: string | null, datum: string | null, extra: Extra = {}) {
    return {
        id, typ, dokumentNummer: nummer, dokumentDatum: datum, betragBrutto: null as number | null, betragNetto: null, liefertermin: null,
        eingangsDatum: datum ?? '2026-09-20', dateiname: `${nummer ?? 'scan'}.pdf`, pdfUrl: `/api/test-pdf/${id}`,
        ausgeblendet: false, zugeordnet: false, lagerbestellung: false, bezahlt: false, positionenAnzahl: 4 as number | null, ...extra,
    };
}
type Dok = ReturnType<typeof dok>;
function kette(id: number, lieferantName: string, dokumente: Dok[], extra: Extra = {}) {
    return {
        id: String(id), lieferantId: id, lieferantName, dokumente, rechnungsVorschlag: null as unknown, abschluesse: [] as string[],
        verbindungen: dokumente.slice(1).map(d => ({ vonId: d.id, zuId: dokumente[0].id })), ...extra,
    };
}
function vorschlag(rechnung: Dok, extra: Extra = {}) {
    return {
        rechnung, lieferantName: 'Muster Stahl GmbH', bestellDokumentId: 1, bestellDokumentTyp: 'LIEFERSCHEIN', bestellDokumentNummer: null,
        trefferquote: 88, sicher: true, eindeutig: true, gruende: ['Gleicher Lieferant', 'Gleicher Betrag', 'Gleiche Mengen', '3 Tage danach'], gehoertSchonZu: null, ...extra,
    };
}

const BESTELLT = [
    kette(100, 'Muster Stahl GmbH', [
        dok(101, 'AUFTRAGSBESTAETIGUNG', 'AB-2026-118', '2026-09-20', { betragBrutto: 1190, liefertermin: '2026-09-28' }),
        dok(102, 'LIEFERSCHEIN', 'LS-2026-0977', '2026-09-28'),
    ], { rechnungsVorschlag: vorschlag(dok(901, 'RECHNUNG', 'RE-4711', '2026-10-01', { betragBrutto: 1190 })) }),
    kette(110, LANG, [
        dok(111, 'ANGEBOT', 'AN-2026-000123456789-Nachtrag-03', '2026-08-20', { betragBrutto: 1234567.89 }),
        dok(112, 'AUFTRAGSBESTAETIGUNG', 'RL 99 - 7000123456789/01 Teil 1', '2026-08-25', { betragBrutto: 1234567.89, liefertermin: '2026-10-14', positionenAnzahl: 40 }),
        ...[113, 114, 115, 116, 117].map((id, i) => dok(id, 'LIEFERSCHEIN', `70001234567/0${i + 1}`, `2026-09-1${i}`, { betragBrutto: 98765.43 })),
        dok(118, 'WERKSTOFFZEUGNIS', '4107891', null, { positionenAnzahl: null, eingangsDatum: '2026-09-15' }),
    ], { rechnungsVorschlag: vorschlag(dok(902, 'RECHNUNG', 'RE-2026-000987654321-SCHLUSS', '2026-10-01', { betragBrutto: 1234567.89 }), {
        sicher: false, eindeutig: false, gehoertSchonZu: 'Auftragsbestätigung RL 99 - 7000123456789/02',
        gruende: ['Gleicher Lieferant', 'Belegnummer wird genannt', '38 von 40 Artikeln gleich', 'Datum passt nicht zur Bestellung'],
    }) }),
    kette(120, 'Beispiel Schrauben AG', [dok(121, 'LIEFERSCHEIN', 'LS-9', '2026-09-25', { positionenAnzahl: 0 })]),
    kette(130, 'Erika Musterfrau KG', [dok(131, 'AUFTRAGSBESTAETIGUNG', 'AB-7', '2026-09-22', { betragBrutto: 89.9, positionenAnzahl: 1, liefertermin: '2026-10-12' })]),
    kette(140, 'Musterbau Werkzeuge GmbH', [dok(141, 'LIEFERSCHEIN', null, null, { pdfUrl: null, positionenAnzahl: null })]),
    kette(150, 'Beispiel Gase GmbH', [dok(151, 'AUFTRAGSBESTAETIGUNG', 'AB-88', '2026-07-30', { betragBrutto: 240 })]),
];
const ZUORDNEN = [
    kette(200, 'Muster Stahl GmbH', [
        dok(201, 'LIEFERSCHEIN', 'LS-500', '2026-09-20'), dok(202, 'RECHNUNG', 'RE-500', '2026-09-25', { betragBrutto: 595 }), dok(203, 'RECHNUNG', 'RE-501', '2026-09-27', { betragBrutto: 119 }),
    ]),
    kette(210, LANG, [dok(211, 'RECHNUNG', 'RE-2026-000987654322', '2026-09-22', { betragBrutto: 1234567.89 })]),
];
/** Rechnung ohne Nummer: Der Schritt nennt den Dateinamen, hier lang und ohne Trennstelle. */
const LANGE_DATEI = `Scan_${'Eingangsrechnung_Muster_Stahl_'.repeat(4)}2026.pdf`;
ZUORDNEN.push(kette(220, 'Beispiel Schrauben AG', [dok(221, 'RECHNUNG', null, '2026-09-21', { betragBrutto: 57.12, dateiname: LANGE_DATEI })]));
const VERGANGENE = [
    kette(300, 'Muster Stahl GmbH', [dok(301, 'AUFTRAGSBESTAETIGUNG', 'AB-300', '2026-07-01'), dok(302, 'RECHNUNG', 'RE-300', '2026-07-20', { betragBrutto: 300, zugeordnet: true, bezahlt: true })], { abschluesse: ['BEZAHLT', 'ZUGEORDNET'] }),
    kette(310, 'Erika Musterfrau KG', [dok(311, 'ANGEBOT', 'AN-310', '2026-03-01', { ausgeblendet: true })], { abschluesse: ['ABGELEGT'] }),
    kette(320, LANG, [dok(321, 'RECHNUNG', 'RE-320', '2025-12-20', { betragBrutto: 1234567.89, zugeordnet: true })], { abschluesse: ['ZUGEORDNET'] }),
];

const position = (id: number, extra: Extra = {}) => ({
    id, positionNr: id, positionsArt: 'WARE', externeArtikelnummer: `ART-000${id}`, bezeichnung: `Rechteckrohr warmgefertigt EN 10210 ${id}00x60x5`, menge: 1250.5, mengeneinheit: 'kg',
    einzelpreis: 1234.56, preiseinheit: '100 kg', gesamtpreisNetto: 15438.17, werkstoff: 'S355J2H', charge: `CH-2026-${id}`, abmessung: null, ...extra,
});
const POSITIONEN: Record<number, unknown[]> = {
    102: [position(1), position(2), position(3), position(4, { bezeichnung: 'Flachstahl', externeArtikelnummer: null, werkstoff: null, charge: null })],
    112: Array.from({ length: 40 }, (_, i) => position(i + 1)),
    301: [position(1)],
};

const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

interface Mitschrift { posts: { pfad: string; body: { dokumentIds?: number[] } }[]; vergangene: URL[] }

async function oeffne(page: Page): Promise<Mitschrift> {
    const mitschrift: Mitschrift = { posts: [], vergangene: [] };
    /** Vom Stub gemerkt, damit Ablegen und Zurückholen die Listen wirklich ändern. */
    const abgelegt = new Set<number>();
    const istAbgelegt = (k: { dokumente: Dok[] }) => k.dokumente.some(d => abgelegt.has(d.id));
    await page.clock.setFixedTime(HEUTE);
    await page.route('**/api/**', route => {
        const request = route.request();
        const url = new URL(request.url());
        const pfad = url.pathname.replace('/api/bestellungen-uebersicht', '');
        if (url.pathname === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (url.pathname === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname.startsWith('/api/test-pdf/')) return route.fulfill({ status: 200, contentType: 'application/pdf', body: '%PDF-1.4\n%%EOF' });
        if (request.method() === 'POST' && /^\/(aus|ein)blenden$/.test(pfad)) {
            const body = request.postDataJSON() as { dokumentIds: number[] };
            mitschrift.posts.push({ pfad, body });
            body.dokumentIds.forEach(id => (pfad === '/ausblenden' ? abgelegt.add(id) : abgelegt.delete(id)));
            return json(route, { success: true });
        }
        if (url.pathname === '/api/bestellungen-uebersicht') {
            return json(route, bestellungenAntwort({ offeneAnfragen: [], laufendeBestellungen: BESTELLT.filter(k => !istAbgelegt(k)), abgeschlossen: ZUORDNEN }, url, HEUTE));
        }
        if (pfad === '/vergangene') {
            mitschrift.vergangene.push(url);
            const neu = BESTELLT.filter(istAbgelegt).map(k => ({ ...k, rechnungsVorschlag: null, abschluesse: ['ABGELEGT'], dokumente: k.dokumente.map(d => ({ ...d, ausgeblendet: true })) }));
            return json(route, vergangeneAntwort([...neu, ...VERGANGENE], url));
        }
        const id = Number(/^\/positionen\/(\d+)$/.exec(pfad)?.[1]);
        if (id) return POSITIONEN[id] ? json(route, { positionen: POSITIONEN[id] }) : json(route, {}, 404);
        return json(route, []);
    });
    await stubbeOffeneBelege(page);
    await page.goto('/bestellungen');
    await expect(page.getByRole('heading', { level: 3, name: 'Muster Stahl GmbH' })).toBeVisible();
    return mitschrift;
}

const karte = (page: Page, id: number) => page.locator(`[data-kette-id="${id}"]`);
const hoehen = (karten: Locator) => karten.evaluateAll(alle => alle.map(k => Math.round(k.getBoundingClientRect().height)));

test.describe('Bestellungen – Karten', () => {
    test('alle geschlossenen Karten sind gleich hoch, in jedem Tab', async ({ page }, testInfo) => {
        await oeffne(page);
        const karten = page.locator('[data-kette-id]');
        await expect(karten).toHaveCount(BESTELLT.length);
        const bestellt = await hoehen(karten);
        expect(new Set(bestellt).size, `Höhen: ${bestellt}`).toBe(1);
        await designPruefung(page, testInfo, 'karten-bestellt', { ganzeSeite: true, primaerAktion: page.getByRole('button', { name: 'Rechnung suchen' }).first() });

        await page.getByRole('tab', { name: /^Rechnung zuordnen/ }).click();
        await expect(karten).toHaveCount(ZUORDNEN.length);
        expect(new Set([...bestellt, ...await hoehen(karten)]).size).toBe(1);
        // Langer Dateiname ohne Trennstelle bricht um, statt über den Rand zu laufen
        const langerText = karte(page, 220).getByText(/ist noch offen\.$/);
        expect(await langerText.evaluate(p => p.scrollWidth <= p.clientWidth && p.scrollHeight <= p.clientHeight && p.clientHeight === 60)).toBe(true);
        await designPruefung(page, testInfo, 'karten-rechnung-zuordnen', { primaerAktion: page.getByRole('button', { name: 'Projekten zuordnen (2 offen)' }) });

        await page.getByRole('tab', { name: 'Vergangene' }).click();
        await expect(karten).toHaveCount(VERGANGENE.length);
        expect(new Set([...bestellt, ...await hoehen(karten)]).size).toBe(1);
    });

    test('Artikel klappen direkt unter dem Beleg auf; nur diese Karte wird höher', async ({ page }, testInfo) => {
        await oeffne(page);
        const muster = karte(page, 100);
        const nachbar = karte(page, 110);
        const vorher = (await hoehen(muster))[0];
        /** Lage zur geöffneten Karte; der Klick scrollt die Seite, deshalb nicht absolut. */
        const lage = async () => {
            const [m, n] = [await muster.boundingBox(), await nachbar.boundingBox()];
            return { hoehe: n!.height, breite: n!.width, dx: n!.x - m!.x, dy: n!.y - m!.y };
        };
        const nachbarVorher = await lage();

        await muster.getByRole('button', { name: '4 Artikel von Lieferschein LS-2026-0977 anzeigen' }).click();
        const zeile = muster.getByRole('list', { name: 'Belege der Bestellung' }).locator(':scope > li').first();
        await expect(zeile.getByText('Rechteckrohr warmgefertigt EN 10210 100x60x5')).toBeVisible();
        await expect(zeile.getByText('1.250,5 kg zu 1.234,56 € / 100 kg').first()).toBeVisible();
        expect((await hoehen(muster))[0]).toBeGreaterThan(vorher);
        expect(await lage()).toEqual(nachbarVorher);
        await designPruefung(page, testInfo, 'karten-artikel-offen', { ganzeSeite: true });

        await muster.getByRole('button', { name: '4 Artikel von Lieferschein LS-2026-0977 ausblenden' }).click();
        expect((await hoehen(muster))[0]).toBe(vorher);
        await expect(karte(page, 120).getByText('Keine Artikel erkannt')).toBeVisible();
    });

    test('acht Belege, 40 Artikel: erst fünf, dann alle, nichts abgeschnitten', async ({ page }, testInfo) => {
        await oeffne(page);
        const lang = karte(page, 110);
        await lang.getByRole('button', { name: '6 weitere Belege' }).click();
        await lang.getByRole('button', { name: /^40 Artikel von Auftragsbestätigung/ }).click();
        const artikel = lang.getByRole('list', { name: 'Artikelpositionen' }).getByRole('listitem');
        await expect(artikel).toHaveCount(5);
        await designPruefung(page, testInfo, 'karten-acht-belege', { ganzeSeite: true });
        await lang.getByRole('button', { name: 'Alle 40 anzeigen' }).click();
        await expect(artikel).toHaveCount(40);
    });

    test('Menü mit der Tastatur: Pfeile, Escape gibt den Fokus zurück, Enter legt ab', async ({ page }, testInfo) => {
        const mitschrift = await oeffne(page);
        const knopf = page.getByRole('button', { name: 'Weitere Aktionen für Muster Stahl GmbH' });
        await knopf.focus();
        await page.keyboard.press('Enter');
        await expect(page.getByRole('menuitem', { name: 'Rechnung suchen' })).toBeFocused();
        await page.keyboard.press('ArrowDown');
        await expect(page.getByRole('menuitem', { name: 'Rechnung hochladen' })).toBeFocused();
        await designPruefung(page, testInfo, 'karten-menue-offen');
        await page.keyboard.press('Escape');
        await expect(page.getByRole('menu')).toHaveCount(0);
        await expect(knopf).toBeFocused();

        await page.keyboard.press('Enter');
        await page.keyboard.press('End');
        await expect(page.getByRole('menuitem', { name: 'Ablegen' })).toBeFocused();
        await page.keyboard.press('Enter');
        await expect(karte(page, 100)).toHaveCount(0);
        await expect(page.getByRole('tab', { name: /^Bestellt\s*5$/ })).toBeVisible();
        await expect(page.getByRole('button', { name: `Weitere Aktionen für ${LANG}` })).toBeFocused();
        await designPruefung(page, testInfo, 'karten-abgelegt-meldung');

        await page.getByRole('button', { name: 'Rückgängig' }).click();
        await expect(karte(page, 100)).toBeVisible();
        expect(mitschrift.posts).toEqual([
            { pfad: '/ausblenden', body: { dokumentIds: [101, 102] } }, { pfad: '/einblenden', body: { dokumentIds: [101, 102] } },
        ]);
    });

    test('Abgelegtes steht unter „Vergangene“ und lässt sich zurückholen', async ({ page }) => {
        await oeffne(page);
        await page.getByRole('button', { name: 'Weitere Aktionen für Muster Stahl GmbH' }).click();
        await page.getByRole('menuitem', { name: 'Ablegen' }).click();
        await expect(page.getByText('Bestellung von Muster Stahl GmbH abgelegt.')).toBeVisible();
        await page.getByRole('tab', { name: 'Vergangene' }).click();
        await karte(page, 100).getByRole('button', { name: 'Zurückholen' }).click();
        await expect(page.getByText('Bestellung von Muster Stahl GmbH zurückgeholt.')).toBeVisible();
        await expect(karte(page, 100)).toHaveCount(0);
        await page.getByRole('tab', { name: /^Bestellt\s*6$/ }).click();
        await expect(karte(page, 100)).toBeVisible();
    });

    test('„Vergangene“ filtert nach Abschluss und Zeitraum; ohne Treffer hilft „Filter zurücksetzen“', async ({ page }, testInfo) => {
        const mitschrift = await oeffne(page);
        expect(mitschrift.vergangene).toHaveLength(0);
        await page.getByRole('tab', { name: 'Vergangene' }).click();
        const karten = page.locator('[data-kette-id]');
        await expect(karten).toHaveCount(3);

        await page.getByRole('combobox', { name: 'Abschluss' }).click();
        await page.getByRole('option', { name: 'Zugeordnet' }).click();
        await expect(karten).toHaveCount(2);
        await designPruefung(page, testInfo, 'karten-vergangene-filter');

        await page.getByRole('button', { name: 'Von', exact: true }).click();
        await page.getByRole('button', { name: 'Heute' }).click();
        await expect(page.getByText('Mit diesen Filtern gibt es keine vergangene Bestellung.')).toBeVisible();
        expect(mitschrift.vergangene.at(-1)?.searchParams.get('von')).toBe('2026-10-05');
        await designPruefung(page, testInfo, 'karten-vergangene-ohne-treffer');
        await page.getByRole('button', { name: 'Filter zurücksetzen' }).click();
        await expect(karten).toHaveCount(3);
    });

    test('Info-Knöpfe am Rand bleiben im Bild', async ({ page }, testInfo) => {
        await oeffne(page);
        // Karte ganz rechts in der ersten Reihe ist der Härtefall; „Rechnung gefunden“ steht hier in der zweiten
        await page.getByRole('button', { name: 'Mehr zu: Rechnung gefunden' }).last().click();
        await expect(page.getByText(/vergleicht Nummern, Betrag, Artikel und Datum/)).toBeVisible();
        await designPruefung(page, testInfo, 'karten-info-rechnung-gefunden');
        await page.keyboard.press('Escape');
        await page.getByRole('button', { name: 'Mehr zu: Ablegen' }).click();
        await expect(page.getByText(/Offene Posten ändern sich nicht/)).toBeVisible();
        await designPruefung(page, testInfo, 'karten-info-ablegen');
        await page.keyboard.press('Escape');
        await page.getByRole('tab', { name: 'Vergangene' }).click();
        await page.getByRole('button', { name: 'Mehr zu: Vergangene' }).click();
        await expect(page.getByText(/bezahlte Rechnung ohne Zuordnung bleibt vorne stehen/)).toBeVisible();
        await designPruefung(page, testInfo, 'karten-info-vergangene');
        await page.keyboard.press('Escape');
        await page.getByRole('button', { name: 'Mehr zu: Abschluss' }).click();
        await expect(page.getByText(/dann findest du sie unter beidem/)).toBeVisible();
        await designPruefung(page, testInfo, 'karten-info-abschluss');
    });

    test('Suche zeigt Laufendes mit Tab-Namen und Vergangenes darunter', async ({ page }, testInfo) => {
        await oeffne(page);
        await page.getByLabel('Bestellungen durchsuchen').fill('Muster Stahl');
        const laufend = page.getByRole('region', { name: 'Laufend' });
        await expect(laufend.getByRole('heading', { level: 2 })).toHaveText(/Laufend \(\d+\)/);
        await expect(karte(page, 100).locator('[data-fundort]')).toHaveText('Bestellt');
        await expect(karte(page, 200).locator('[data-fundort]')).toHaveText('Rechnung zuordnen');
        await expect(page.getByRole('region', { name: 'Vergangene' }).locator('[data-kette-id="300"]')).toBeVisible();
        const alle = await hoehen(page.locator('[data-kette-id]'));
        expect(new Set(alle).size, `Höhen: ${alle}`).toBe(1);
        await designPruefung(page, testInfo, 'karten-suche', { ganzeSeite: true });
    });
});
