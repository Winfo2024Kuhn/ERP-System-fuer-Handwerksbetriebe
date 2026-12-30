import type { Locator, Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeOffeneBelege } from './hilfen/api';
import { stubbeWareneingang } from './hilfen/wareneingang';
import { bestellungenAntwort } from './hilfen/bestellungen';
import { designPruefung } from './hilfen/design';

/**
 * Vorschläge an einer Bestellung: „Ist das die neue Version der AB?“ beantworten, rückgängig machen und von
 * Hand festlegen, und eine Gutschrift ihrer Rechnung zuordnen. In Karten und Liste, auch mit sehr langen Namen.
 */

const HEUTE = new Date('2026-10-05T10:00:00');
const LANG = 'Muster Stahl- und Metallhandelsgesellschaft Süddeutschland mbH & Co. KG';
const LANGE_NUMMER = 'EINKAUFSBELEG0000123456789012345678901234567890';
const BASIS = '/api/bestellungen-uebersicht';

/** Eine Seite A4 mit einer Zeile Text, damit in den Screenshots zu sehen ist, wie groß ein Beleg wirklich dasteht. */
function pdf(titel: string): string {
    const text = `BT /F1 10 Tf 60 760 Td (${titel}) Tj 0 -24 Td (Pos 1  Rechteckrohr 40x20x2  12 Stk  97,18 EUR) Tj 0 -24 Td (Liefertermin 20.10.2026) Tj ET`;
    const objekte = ['<</Type/Catalog/Pages 2 0 R>>', '<</Type/Pages/Kids[3 0 R]/Count 1>>',
        '<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>',
        `<</Length ${text.length}>>stream\n${text}\nendstream`, '<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>'];
    return `%PDF-1.4\n${objekte.map((o, i) => `${i + 1} 0 obj${o}endobj\n`).join('')}trailer<</Size 6/Root 1 0 R>>\n%%EOF`;
}

type Extra = Record<string, unknown>;
const dok = (id: number, typ: string, nummer: string, datum: string, extra: Extra = {}) => ({
    id, typ, dokumentNummer: nummer, dokumentDatum: datum, eingangsDatum: datum, betragBrutto: null, betragNetto: null, liefertermin: null,
    dateiname: `${nummer}.pdf`, pdfUrl: `/api/test-pdf/${id}`, ausgeblendet: false, zugeordnet: false, bezahlt: false, positionenAnzahl: 3,
    ersetztDurchId: null, ersetzungBestaetigt: false, ...extra,
});
type Dok = ReturnType<typeof dok>;
const kette = (id: number, lieferantName: string, dokumente: Dok[], extra: Extra = {}) => ({
    id: String(id), lieferantId: id, lieferantName, dokumente, verbindungen: [], rechnungsVorschlag: null, abschluesse: [],
    fassungsVorschlaege: [] as unknown[], gutschriftVorschlaege: [] as unknown[], ...extra,
});
const projekt = (betrag: number, projektName = 'Garage Musterweg') => ({
    projektId: 30, projektName, projektAuftragsnummer: '2026/11/09600', projektKunde: 'Max Mustermann', kostenstelleId: null, kostenstelleName: null, betrag,
});
const option = (rechnung: Dok, extra: Extra = {}) => ({
    rechnung, verbunden: false, sicher: true, gruende: [`Nennt Rechnung ${rechnung.dokumentNummer}`, 'Gleicher Artikel'], art: 'POSITION',
    aufteilung: [projekt(100)], hinweis: null, stand: 's1', ...extra,
});

const AB_ALT = dok(11, 'AUFTRAGSBESTAETIGUNG', '1184', '2026-09-08', { betragBrutto: 1190, liefertermin: '2026-10-12' });
const AB_NEU = dok(12, 'AUFTRAGSBESTAETIGUNG', '1201', '2026-09-15', { betragBrutto: 1166.2, liefertermin: '2026-10-20' });
const LANG_ALT = dok(21, 'AUFTRAGSBESTAETIGUNG', `A${LANGE_NUMMER}`, '2026-09-08', { betragBrutto: 987654.32, liefertermin: '2026-10-12' });
const LANG_NEU = dok(22, 'AUFTRAGSBESTAETIGUNG', `B${LANGE_NUMMER}`, '2026-09-15', { betragBrutto: 987654.32, liefertermin: '2026-10-20' });
const RE = (id: number, nummer: string, extra: Extra = {}) => dok(id, 'RECHNUNG', nummer, '2026-09-10', { betragBrutto: 1190, zugeordnet: true, ...extra });
const GS = (id: number, nummer = `GS-${id}`) => dok(id, 'GUTSCHRIFT', nummer, '2026-09-28', { betragBrutto: -119, betragNetto: -100 });

function bestellt(ersetzt: boolean, gefragt: boolean) {
    const alt = { ...AB_ALT, ersetztDurchId: ersetzt ? AB_NEU.id : null, ersetzungBestaetigt: ersetzt };
    return [
        kette(100, 'Muster Stahl GmbH', [alt, AB_NEU] as Dok[], gefragt ? {} : {
            fassungsVorschlaege: [{ neu: AB_NEU, alt: AB_ALT, unterschiede: ['gleiche Artikel', '2 % günstiger'], gruende: ['Gleiche Bestellnummer 4500123', 'Gleiches Angebot AN-77'] }],
        }),
        kette(110, 'Beispiel Schrauben AG', [dok(111, 'AUFTRAGSBESTAETIGUNG', 'AB-7', '2026-09-20', { betragBrutto: 1166.2, liefertermin: '2026-10-12' })]),
        kette(120, LANG, [LANG_ALT, LANG_NEU], {
            fassungsVorschlaege: [
                { neu: LANG_NEU, alt: LANG_ALT, unterschiede: ['2 Artikel weniger', 'Menge jetzt 12 statt 10: Rechteckrohr warmgefertigt'], gruende: ['Gleiches Angebot', `Nennt Bestellnummer ${LANGE_NUMMER}`] },
                { neu: LANG_NEU, alt: AB_ALT, unterschiede: [], gruende: [] },
            ],
        }),
    ];
}
function zuordnen(erledigt: ReadonlySet<number>) {
    const mit = (id: number, optionen: unknown[], name = 'Muster Stahl GmbH', dokumente: Dok[] = [], nummer?: string) => {
        const gutschrift = { ...GS(id, nummer), zugeordnet: erledigt.has(id) };
        return kette(id, name, [...dokumente, gutschrift], {
            gutschriftVorschlaege: erledigt.has(id) ? [] : [{ gutschriftId: id, gutschriftNummer: gutschrift.dokumentNummer, optionen }],
        });
    };
    return [
        mit(2041, [option(RE(31, 'RE-4711'))], 'Muster Stahl GmbH', [RE(31, 'RE-4711')]),
        mit(2042, [option(RE(32, 'RE-4720'), { sicher: false, gruende: ['Gleicher Artikel'] }), option(RE(33, 'RE-4721'), { sicher: false, gruende: ['Gleicher Betrag'] })], 'Beispiel Schrauben AG'),
        mit(2043, [option(RE(34, `RE${LANGE_NUMMER}${LANGE_NUMMER}`, { zugeordnet: false }), { aufteilung: [], hinweis: 'Ordne zuerst die Rechnung zu.' })], 'Farben Musterfrau KG'),
        mit(2044, [], 'Beispiel Gase GmbH'),
        mit(2045, [option(RE(35, `RE${LANGE_NUMMER}`), { sicher: false, art: 'GESAMT', gruende: [`Nennt Rechnung RE${LANGE_NUMMER}`], aufteilung: [projekt(987654.32, 'Sanierung Treppengeländer und Balkonanlage Mehrfamilienhaus Musterstraße 12 bis 18'), projekt(12.5)].map((z, i) => ({ ...z, projektId: 30 + i })) })], LANG, [], `GS${LANGE_NUMMER}`),
    ].filter(k => !erledigt.has(Number(k.id)));
}

const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

/** Der Stub merkt sich Antworten, damit die Seite danach wirklich anders aussieht. */
async function oeffne(page: Page) {
    const mitschrift: { methode: string; pfad: string; body: unknown }[] = [];
    const kandidaten: string[] = [];
    let ersetzt = false;
    let gefragt = false;
    const erledigt = new Set<number>();
    await page.clock.setFixedTime(HEUTE);
    await page.route('**/api/**', route => {
        const request = route.request();
        const url = new URL(request.url());
        const pfad = url.pathname.replace(BASIS, '');
        if (url.pathname === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (url.pathname === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname.startsWith('/api/test-pdf/')) return route.fulfill({ status: 200, contentType: 'application/pdf', body: pdf(`Auftragsbestaetigung Dokument ${url.pathname.split('/').at(-1)}`) });
        if (request.method() !== 'GET') {
            const body = request.postData() ? request.postDataJSON() as Record<string, unknown> : null;
            mitschrift.push({ methode: request.method(), pfad, body });
            if (pfad === '/fassung') { ersetzt = body?.entscheidung === 'NEUE_VERSION'; gefragt = true; }
            if (request.method() === 'DELETE') ersetzt = false;
            if (pfad === '/gutschrift-bestaetigen') erledigt.add(body?.gutschriftId as number);
            return json(route, { success: true });
        }
        if (url.pathname === BASIS) return json(route, bestellungenAntwort({ offeneAnfragen: [], laufendeBestellungen: bestellt(ersetzt, gefragt), abgeschlossen: zuordnen(erledigt) }, url, HEUTE));
        if (pfad.startsWith('/fassung-kandidaten/')) {
            kandidaten.push(pfad + url.search);
            // Was sich in AB-7 (1.166,20 €) gegenüber dem Eintrag geändert hat
            const alle = [
                { dokument: AB_ALT, unterschiede: ['gleiche Artikel', '2 % günstiger'] },
                { dokument: { ...LANG_ALT, betragBrutto: 1110.67 }, unterschiede: ['5 % teurer', 'Menge jetzt 12 statt 10: Rechteckrohr warmgefertigt'] },
                { dokument: dok(13, 'AUFTRAGSBESTAETIGUNG', 'AB-990', '2026-08-01'), unterschiede: [] },
            ].filter(k => k.dokument.dokumentNummer.includes(url.searchParams.get('suche') ?? ''));
            return json(route, { eintraege: alle, gesamt: alle.length, seite: 0, groesse: 20 });
        }
        return json(route, []);
    });
    await stubbeOffeneBelege(page);
    await stubbeWareneingang(page);
    await page.goto('/bestellungen');
    await expect(page.getByRole('heading', { level: 3, name: 'Muster Stahl GmbH' })).toBeVisible();
    return { mitschrift, kandidaten };
}

const bestellung = (page: Page, id: number) => page.locator(`[data-kette-id="${id}"]`);
/** Beide Belege sind fertig gezeichnet und breit genug zum Lesen (A4 mit 10-Punkt-Schrift braucht rund 500 px). */
async function erwarteBeideBelege(dialog: Locator) {
    for (const name of ['Neue AB', 'Alte AB']) {
        const seite = dialog.getByRole('region', { name }).locator('canvas');
        await expect(seite).toBeVisible();
        expect((await seite.boundingBox())!.width, `${name} ist lesbar breit`).toBeGreaterThanOrEqual(500);
    }
}
const zurListe = async (page: Page) => {
    await page.getByRole('radio', { name: 'Liste' }).click();
    await expect(page.getByRole('table').first()).toBeVisible();
};

test.describe('Bestellungen – Vorschläge', () => {
    test('Versionsfrage: Ja, danach rückgängig an der alten Version', async ({ page }, testInfo) => {
        const { mitschrift } = await oeffne(page);
        const karte = bestellung(page, 100);
        await expect(karte.getByRole('group', { name: 'Neue Version?' })).toContainText('AB 1201 ist vermutlich die neue Version von AB 1184: gleiche Artikel, 2 % günstiger.');
        await designPruefung(page, testInfo, 'vorschlaege-version-karten', { ganzeSeite: true, primaerAktion: karte.getByRole('button', { name: 'Rechnung suchen' }) });

        await karte.getByRole('button', { name: 'Ja, neue Version' }).click();
        await expect(page.getByText('AB 1201 ist die neue Version von AB 1184.')).toBeVisible();
        await expect(karte.getByRole('group', { name: 'Neue Version?' })).toHaveCount(0);
        await expect(karte).toContainText('1.166,20 €');

        await karte.getByRole('button', { name: /2 Belege/ }).click();
        await expect(karte.getByText('Alte Version')).toBeVisible();
        await designPruefung(page, testInfo, 'vorschlaege-version-bestaetigt');
        await karte.getByRole('button', { name: 'Rückgängig: AB 1184 gilt wieder für sich' }).click();
        await expect(page.getByText('AB 1184 gilt wieder für sich.')).toBeVisible();
        expect(mitschrift).toEqual([
            { methode: 'POST', pfad: '/fassung', body: { neuDokumentId: 12, altDokumentId: 11, entscheidung: 'NEUE_VERSION' } },
            { methode: 'DELETE', pfad: '/fassung/11', body: null },
        ]);
    });

    test('Versionsfrage in der Liste: Nein, beide gelten', async ({ page }, testInfo) => {
        const { mitschrift } = await oeffne(page);
        await zurListe(page);
        await designPruefung(page, testInfo, 'vorschlaege-version-liste', { ganzeSeite: true });
        await bestellung(page, 100).getByRole('button', { name: 'Nein, beide gelten' }).click();
        await expect(page.getByText('AB 1201 und AB 1184 gelten beide.')).toBeVisible();
        await expect(bestellung(page, 100).getByRole('group', { name: 'Neue Version?' })).toHaveCount(0);
        expect(mitschrift.map(m => m.body)).toEqual([{ neuDokumentId: 12, altDokumentId: 11, entscheidung: 'BEIDE_GELTEN' }]);
    });

    test('Neue Version von Hand festlegen', async ({ page }, testInfo) => {
        const { mitschrift, kandidaten } = await oeffne(page);
        await page.getByRole('button', { name: 'Weitere Aktionen für Beispiel Schrauben AG' }).click();
        await page.getByRole('menuitem', { name: 'Neue Version festlegen' }).click();
        const dialog = page.getByRole('dialog', { name: 'Neue Version festlegen' });
        await expect(dialog.getByRole('radio')).toHaveCount(3);
        await expect(dialog.getByRole('region', { name: 'Neue AB' }).locator('canvas')).toBeVisible();
        await designPruefung(page, testInfo, 'vorschlaege-version-dialog-leer');

        // Ein Klick irgendwo in die Zeile zeigt die alte AB rechts
        const zeile = dialog.getByRole('listitem').filter({ hasText: 'AB 1184' });
        await expect(zeile).toContainText('In AB-7: gleiche Artikel, 2 % günstiger');
        await zeile.getByText('1.190,00 €').click();
        await expect(dialog.getByRole('radio', { name: 'AB 1184' })).toBeChecked();
        await erwarteBeideBelege(dialog);
        await designPruefung(page, testInfo, 'vorschlaege-version-dialog', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });

        await dialog.getByRole('button', { name: 'Speichern' }).click();
        await expect(dialog).toHaveCount(0);
        await expect(page.getByText('AB-7 ist die neue Version von AB 1184.')).toBeVisible();
        expect(kandidaten).toEqual(['/fassung-kandidaten/111?seite=0&groesse=20']);
        expect(mitschrift.map(m => m.body)).toEqual([{ neuDokumentId: 111, altDokumentId: 11, entscheidung: 'NEUE_VERSION' }]);
    });

    test('Neue Version von Hand: sehr lange Nummern, zwei geltende ABs', async ({ page }, testInfo) => {
        await oeffne(page);
        await page.getByRole('button', { name: `Weitere Aktionen für ${LANG}` }).click();
        await page.getByRole('menuitem', { name: 'Neue Version festlegen' }).click();
        const dialog = page.getByRole('dialog', { name: 'Neue Version festlegen' });
        await expect(dialog.getByRole('tab')).toHaveCount(2);
        await dialog.getByRole('radio', { name: `A${LANGE_NUMMER}` }).check();
        await erwarteBeideBelege(dialog);
        // Nur die Reiter scrollen, Datum und Betrag bleiben ganz im Bild
        await expect(dialog.getByRole('region', { name: 'Neue AB' }).getByText('15.09.2026 · 987.654,32 €')).toBeInViewport({ ratio: 1 });
        await designPruefung(page, testInfo, 'vorschlaege-version-dialog-lang', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });
    });

    test('Versionsfrage: Vergleichen zeigt beide nebeneinander, Ja speichert', async ({ page }, testInfo) => {
        const { mitschrift } = await oeffne(page);
        const karte = bestellung(page, 100);
        await karte.getByRole('button', { name: 'Vergleichen' }).click();
        const dialog = page.getByRole('dialog', { name: 'Neue Version?' });
        await erwarteBeideBelege(dialog);
        await expect(dialog.getByRole('list', { name: 'AB 1201 gegenüber AB 1184' })).toContainText('2 % günstiger');
        const ja = dialog.getByRole('button', { name: 'Ja, neue Version' });
        await designPruefung(page, testInfo, 'vorschlaege-version-vergleich', { primaerAktion: ja });
        await ja.click();
        await expect(dialog).toHaveCount(0);
        await expect(page.getByText('AB 1201 ist die neue Version von AB 1184.')).toBeVisible();
        await expect(karte.getByRole('group', { name: 'Neue Version?' })).toHaveCount(0);
        await expect(karte.getByRole('button', { name: 'Rechnung suchen' })).toBeFocused();
        expect(mitschrift.map(m => m.body)).toEqual([{ neuDokumentId: 12, altDokumentId: 11, entscheidung: 'NEUE_VERSION' }]);
    });

    test('Gutschrift zuordnen: sicher mit einem Klick, bei mehreren erst wählen', async ({ page }, testInfo) => {
        const { mitschrift } = await oeffne(page);
        await page.getByRole('tab', { name: /^Rechnung zuordnen/ }).click();
        const sicher = bestellung(page, 2041);
        await expect(sicher.getByRole('group', { name: 'Gutschrift GS-2041 zuordnen' })).toContainText('Gehört vermutlich zu RE-4711');
        await designPruefung(page, testInfo, 'vorschlaege-gutschrift-karten', { ganzeSeite: true });
        await sicher.getByRole('button', { name: 'Zuordnen', exact: true }).click();
        await expect(page.getByText('Gutschrift GS-2041 zugeordnet.')).toBeVisible();
        await expect(sicher).toHaveCount(0);

        const wahl = bestellung(page, 2042).getByRole('group', { name: 'Gutschrift GS-2042 zuordnen' });
        await expect(wahl.getByRole('button', { name: 'Zuordnen', exact: true })).toBeDisabled();
        await wahl.getByRole('radio', { name: /RE-4721/ }).check();
        await expect(wahl.getByRole('list', { name: 'Aufteilung der Gutschrift' })).toContainText('-100,00 €');
        await wahl.getByRole('button', { name: 'Zuordnen', exact: true }).click();
        await expect(page.getByText('Gutschrift GS-2042 zugeordnet.')).toBeVisible();
        expect(mitschrift.map(m => m.body)).toEqual([
            { gutschriftId: 2041, rechnungId: 31, stand: 's1' }, { gutschriftId: 2042, rechnungId: 33, stand: 's1' },
        ]);

        await zurListe(page);
        await designPruefung(page, testInfo, 'vorschlaege-gutschrift-liste', { ganzeSeite: true });
    });
});
