import type { Page, Route } from '@playwright/test';
import { stubbeFinanzenSichtbarkeit, stubbeOffeneBelege } from './hilfen/api';
import { stubbeWareneingang } from './hilfen/wareneingang';
import { belegBild } from './hilfen/belegBild';
import { bestellungenAntwort } from './hilfen/bestellungen';
import { designPruefung } from './hilfen/design';
import { expect, test } from './hilfen/test';

/**
 * Bestellungen: Belege ohne Lieferant hinter „Belegkosten zuordnen“ und der gescannte Beleg
 * in der Kette, der sich wie ein Dokument aus einer E-Mail öffnen und zuordnen lässt.
 */
const HEUTE = new Date('2026-10-05T10:00:00');
const VORSCHLAG = { id: 4, bezeichnung: 'Fuhrpark', quelle: 'KI', begruendung: 'Diesel getankt, Kennzeichen vom Firmenwagen' };
const TITEL = ['Tankquittung', 'Parkschein', 'Schrauben und Dübel'];

const offeneBelege = () => Array.from({ length: 45 }, (_, i) => ({
    id: i + 1, belegNummer: i === 2 ? null : `B-${1000 + i}`, belegDatum: '2026-09-28', beschreibung: i === 1 ? 'Parkschein Parkhaus am Hauptbahnhof, Montage beim Kunden Mustermann mit sehr langem Zusatztext, der nicht in eine Zeile passt' : TITEL[i % 3],
    betragNetto: i === 3 ? null : 40 + i, betragBrutto: Math.round(119 * (40 + i)) / 100, lieferantName: null, originalDateiname: `scan-${i + 1}.png`, mimeType: 'image/png',
    pdfUrl: `/api/buchhaltung/belege/${i + 1}/datei`, vorschlagKostenstelle: i === 0 ? VORSCHLAG : null,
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
        if (/\/bestellungen-uebersicht\/positionen\//.test(pfad)) return json(route, {}, 404);
        if (request.method() === 'POST' && pfad.startsWith('/api/bestellungen-uebersicht/')) {
            const body = request.postDataJSON() as { belegId?: number };
            stand.posts.push({ pfad, body });
            stand.belege = stand.belege.filter(b => b.id !== body.belegId);
            return json(route, { success: true });
        }
        const einzelner = /^\/api\/buchhaltung\/belege\/(\d+)$/.exec(pfad);
        if (einzelner) {
            const b = offeneBelege()[Number(einzelner[1]) - 1];
            return json(route, { ...b, belegKategorie: 'KASSE_AUSGABE', dokumentTyp: 'KASSENBON', istUmbuchung: false, status: 'NEU', kiAnalyseStatus: 'DONE', mwstSatz: 19, zahlungsart: 'Bar', lieferantId: null, sachkontoId: null, uploadDatum: '2026-09-28T08:00:00' });
        }
        if (pfad === '/api/buchhaltung/kasse/saldo') return json(route, { saldo: 200, mindestbestand: 0 });
        return json(route, []);
    });
    await stubbeOffeneBelege(page, () => stand.belege);
    await stubbeWareneingang(page);
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/bestellungen');
    await expect(page.getByRole('button', { name: 'Belegkosten zuordnen (45)' })).toBeVisible();
    return stand;
}

async function oeffneDialog(page: Page) {
    await page.getByRole('button', { name: /^Belegkosten zuordnen/ }).click();
    const dialog = page.getByRole('dialog', { name: 'Belegkosten zuordnen' });
    await expect(dialog.getByText('20 von 45')).toBeVisible();
    return dialog;
}

test('Belegkosten: nachladen und beim Server suchen', async ({ page }, info) => {
    await oeffne(page);
    const dialog = await oeffneDialog(page);
    await designPruefung(page, info, 'belegkosten-liste');
    await dialog.getByRole('button', { name: 'Mehr laden' }).click();
    await expect(dialog.getByText('40 von 45')).toBeVisible();
    const suche = dialog.getByRole('searchbox', { name: 'Belege durchsuchen' });
    await suche.fill('B-1044');
    await expect(dialog.getByText('1 von 1')).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'B-1044 zuordnen' })).toBeVisible();
    await suche.fill('gibt es nicht');
    await expect(dialog.getByText('Keine Treffer für „gibt es nicht“.')).toBeVisible();
    await designPruefung(page, info, 'belegkosten-keine-treffer');
});

test('Belegkosten: Info-Knopf erklärt den Weg zum Projekt', async ({ page }, info) => {
    await oeffne(page);
    const dialog = await oeffneDialog(page);
    await dialog.getByRole('button', { name: 'Mehr zu: Belegkosten zuordnen' }).click();
    await expect(page.getByText('Soll ein Beleg auf ein Projekt, trag zuerst den Lieferanten ein. Dann steht er unten in der Liste.')).toBeVisible();
    await designPruefung(page, info, 'belegkosten-info', { strengePruefungen: false });
});

test('Belegkosten: Vorschlag übernehmen, speichern, Zahl sinkt', async ({ page }, info) => {
    const stand = await oeffne(page);
    const liste = await oeffneDialog(page);
    await liste.getByRole('button', { name: 'B-1000 zuordnen' }).click();
    const zuordnung = page.getByRole('dialog', { name: 'Beleg B-1000' });
    await zuordnung.getByRole('button', { name: 'Kostenstelle übernehmen' }).click();
    await expect(zuordnung.getByText('übernommen')).toBeVisible();
    expect(stand.posts).toHaveLength(0);
    const speichern = zuordnung.getByRole('button', { name: 'Speichern' });
    await designPruefung(page, info, 'belegkosten-vorschlag', { primaerAktion: speichern });
    await speichern.click();
    await expect(page.getByText('Beleg zugeordnet.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Belegkosten zuordnen (44)' })).toBeVisible();
    expect(stand.posts).toEqual([{ pfad: '/api/bestellungen-uebersicht/beleg-zuordnen', body: { belegId: 1, projektAnteile: [expect.objectContaining({ kostenstelleId: 4 })] } }]);
});

test('Belegkosten: „Lieferant eintragen“ öffnet das Prüf-Fenster über der Liste', async ({ page }, info) => {
    await oeffne(page);
    const liste = await oeffneDialog(page);
    await liste.getByRole('button', { name: 'Lieferant für B-1000 eintragen' }).click();
    const pruefen = page.getByRole('dialog', { name: 'Beleg prüfen' });
    await expect(pruefen.getByRole('heading', { name: 'Von wem war der Beleg?' })).toBeVisible();
    await designPruefung(page, info, 'belegkosten-lieferant-eintragen');
    await page.keyboard.press('Escape');
    await expect(pruefen).toHaveCount(0);
    await expect(liste).toBeVisible();
});

test('Gescannter Beleg in der Kette öffnet sich als Bild', async ({ page }, info) => {
    await oeffne(page);
    await page.getByRole('tab', { name: /^Rechnung zuordnen/ }).click();
    await page.getByRole('button', { name: 'Rechnung RE-71 öffnen' }).click();
    const vorschau = page.getByRole('dialog', { name: 'RE-71' });
    await expect(vorschau.getByRole('img', { name: 'Dokument' })).toBeVisible();
    await designPruefung(page, info, 'kette-scan-vorschau');
});

test('Gescannter Beleg in der Kette lässt sich mit Vorschlag zuordnen', async ({ page }, info) => {
    const stand = await oeffne(page);
    await page.getByRole('tab', { name: /^Rechnung zuordnen/ }).click();
    await page.getByRole('button', { name: 'Projekten zuordnen' }).click();
    const zuordnung = page.getByRole('dialog', { name: 'Rechnung RE-71' });
    await expect(zuordnung.getByRole('img', { name: 'Dokument' })).toBeVisible();
    await zuordnung.getByRole('button', { name: 'Kostenstelle übernehmen' }).click();
    await designPruefung(page, info, 'kette-scan-zuordnen', { primaerAktion: zuordnung.getByRole('button', { name: 'Speichern' }) });
    await zuordnung.getByRole('button', { name: 'Speichern' }).click();
    await expect(zuordnung).toHaveCount(0);
    expect(stand.posts.map(p => p.pfad)).toEqual(['/api/bestellungen-uebersicht/zuordnen']);
});
