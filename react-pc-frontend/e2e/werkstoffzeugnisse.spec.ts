import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { listenSeite, stubbeOffeneArtikelnummern } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { pdfMitSeiten } from './hilfen/pdf';
import { PROJEKT_ID, stubProjektApi } from './hilfen/projektStub';

/**
 * Werkstoffzeugnisse (docs/WERKSTOFFZEUGNISSE.md): im Projektordner „Zertifizierungsunterlagen“ und als
 * Zeugnis-Ansicht im Dialog „Dokument bearbeiten“. /api ist gestubbt, nur Fantasienamen (DSGVO).
 */

const DOKUMENT_ID = 42;
const BASIS = '/api/werkstoffzeugnisse';
const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
const PDF = pdfMitSeiten(['Flachstahl S235JR', 'Rundstahl S355J2', 'Rundstahl Blatt 2', 'Edelstahl 1.4301']);

const position = (positionId: number, positionNr: number, bezeichnung: string, charge: string | null = null) => ({
    positionId, dokumentId: 11, dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-2026-100', positionNr, bezeichnung,
    artikelnummer: `ART-${positionNr}`, werkstoff: 'S235JR', abmessung: '50 x 5', charge, menge: 12, einheit: 'm',
});
const zuordnung = (extra: Record<string, unknown> = {}) => ({ stand: 'OFFEN', herkunft: null, von: null, am: null, positionen: [], vorschlaege: [], ...extra });
const zeile = (id: number, bezeichnung: string, extra: Record<string, unknown> = {}) => ({
    id, bezeichnung, werkstoff: 'S235JR', charge: `CH-${id}`, abmessung: '50 x 5', artikelnummer: null, menge: 12, einheit: 'm', vonHand: false, platzhalter: false, zuordnung: zuordnung(), ...extra,
});
const SICHER = position(30, 9, 'Edelstahl Flach 40x8, Restmenge');
/** Eine Position steht schon fest, für den Rest gibt es zwei Vorschläge. */
const VORSCHLAG = zeile(103, 'Edelstahl Flach 40x8', {
    werkstoff: '1.4301', zuordnung: zuordnung({ stand: 'VORSCHLAG', herkunft: 'AUTOMATISCH', positionen: [SICHER], vorschlaege: [position(33, 3, 'Edelstahl Flachstange 40x8, gebürstet'), position(34, 4, 'Edelstahl Flachstange 40x8, blank')] }),
});
const zugeordnet = (p: ReturnType<typeof position>, extra: Record<string, unknown> = {}) => zuordnung({ stand: 'ZUGEORDNET', herkunft: 'AUTOMATISCH', positionen: [p], ...extra });

const LS_POSITION = { ...position(21, 1, 'Winkel 40x4'), dokumentId: 21, dokumentTyp: 'LIEFERSCHEIN', dokumentNummer: 'LS-2026-7712' };
const RECHNUNGSPOSITION = position(35, 5, 'Winkelstahl 40x40x4');
const NUR_LIEFERSCHEIN = zeile(104, 'Winkel 40x4', { abmessung: '40 x 4', zuordnung: zugeordnet(LS_POSITION) });

const projektZeugnis = (teilId: number, material: string, extra: Record<string, unknown> = {}) => ({
    teilId, dokumentId: DOKUMENT_ID, material, werkstoff: 'S235JR', charge: `CH-2026-${1000 + teilId}`, abmessung: '50 x 5', art: '3.1',
    lieferantId: 7, lieferantName: 'Musterstahl GmbH', lieferschein: { id: 21, nummer: 'LS-2026-7712' }, rechnung: { id: 11, nummer: 'RE-2026-100' },
    datum: '2026-11-02', vonHandHinzugefuegt: false, hinzugefuegtVon: null, hinzugefuegtAm: null, pdfUrl: `${BASIS}/teile/${teilId}/pdf`, ...extra,
});

test.describe('Werkstoffzeugnisse im Projekt', () => {
    async function oeffneOrdner(page: Page, weitere: ReturnType<typeof zeile>[] = []) {
        const zeugnisse = [
            projektZeugnis(1, 'Flachstahl 50x5'), projektZeugnis(2, 'Rundstahl 20'),
            projektZeugnis(3, 'Quadratrohr 100x100x5 warmgefertigt nach DIN EN 10210, gebeizt und gefettet', {
                rechnung: null, lieferantName: 'Stahlhandel Beispiel GmbH und Co. KG', vonHandHinzugefuegt: true, hinzugefuegtVon: 'Max Mustermann', hinzugefuegtAm: '2026-11-03T08:00:00',
            }),
            ...Array.from({ length: 57 }, (_, i) => projektZeugnis(10 + i, `Blech ${i + 2} mm`)),
        ];
        let offen = [VORSCHLAG, ...weitere].map(z => ({ dokumentId: DOKUMENT_ID, lieferantId: 7, lieferantName: 'Musterstahl GmbH', zeile: z }));
        const mitschrift: string[] = [];
        await stubProjektApi(page);
        await page.route(`**${BASIS}/**`, route => {
            const request = route.request();
            const url = new URL(request.url());
            const pfad = url.pathname.slice(BASIS.length);
            if (request.method() !== 'GET') mitschrift.push(`${request.method()} ${pfad} ${request.postData() ?? ''}`.trim());
            if (pfad.endsWith('/pdf')) return route.fulfill({ status: 200, contentType: 'application/pdf', body: PDF });
            if (pfad === `/projekt/${PROJEKT_ID}/offen`) return json(route, listenSeite(offen, url));
            if (pfad === `/projekt/${PROJEKT_ID}/ohne-zeugnis`) return json(route, listenSeite([5, 6, 7].map(nr => ({ position: position(50 + nr, nr, `Schrauben M${nr * 2}`), lieferantName: 'Musterstahl GmbH' })), url));
            if (pfad === '/zeilen/104/positionen') return json(route, listenSeite([RECHNUNGSPOSITION], url));
            if (pfad === '/zeilen/104/zuordnung') return json(route, { ...NUR_LIEFERSCHEIN, zuordnung: zugeordnet(LS_POSITION, { positionen: [LS_POSITION, RECHNUNGSPOSITION], herkunft: 'HAND', von: 'Max Mustermann', am: '2026-12-31T09:00:00' }) });
            if (pfad === '/zeilen/103/zuordnung') {
                offen = [];
                zeugnisse.unshift(projektZeugnis(4, 'Edelstahl Flach 40x8'));
                return json(route, { ...VORSCHLAG, zuordnung: zugeordnet(SICHER, { positionen: [SICHER, position(33, 3, 'Edelstahl Flachstange 40x8, gebürstet')], herkunft: 'HAND', von: 'Max Mustermann', am: '2026-12-31T09:00:00' }) });
            }
            if (pfad === '/suche') return json(route, listenSeite([{ zeugnis: zeugnisse[0], schonImProjekt: true }, { zeugnis: projektZeugnis(90, 'Rohr 40x2'), schonImProjekt: false }], url));
            if (request.method() === 'POST') return route.fulfill({ status: 204, body: '' });
            return json(route, { zeugnisse: listenSeite(zeugnisse, url), offeneVorschlaege: offen.length, rechnungenNeuAufteilen: 1, positionenOhneZeugnis: 3, darfBearbeiten: true });
        });
        await page.goto(`/projekte?projektId=${PROJEKT_ID}`);
        await page.getByRole('button', { name: /^Dateien \(/ }).click();
        await page.getByRole('button', { name: /^Zertifizierungsunterlagen/ }).click();
        return { bereich: page.getByRole('region', { name: 'Werkstoffzeugnisse' }), mitschrift };
    }

    test('zeigt die Zeugnisse im Ordner, lädt nach, öffnet eine PDF und listet Positionen ohne Zeugnis', async ({ page }, testInfo) => {
        const { bereich } = await oeffneOrdner(page);
        await expect(page.getByRole('button', { name: /^Zertifizierungsunterlagen/ })).toContainText('(60)');
        await expect(bereich.getByText('50 von 60 angezeigt')).toBeVisible();
        await expect(bereich.getByText('von Hand hinzugefügt, Max Mustermann am 03.11.2026')).toBeVisible();
        await expect(bereich.getByText(/^Eine Rechnung dieses Projekts wurde neu ausgelesen/)).toBeVisible();
        await bereich.scrollIntoViewIfNeeded();
        await page.getByRole('heading', { name: 'Werkstoffzeugnisse' }).evaluate(el => el.scrollIntoView({ block: 'start' }));
        await designPruefung(page, testInfo, 'projekt-zeugnisse', { primaerAktion: bereich.getByRole('button', { name: 'Zuordnen' }) });

        await bereich.getByRole('button', { name: 'Mehr laden' }).click();
        await expect(bereich.getByText('60 von 60 angezeigt')).toBeVisible();

        await bereich.getByRole('cell', { name: 'CH-2026-1002' }).click();
        const vorschau = page.getByRole('dialog', { name: 'Werkstoffzeugnis Rundstahl 20' });
        await expect(vorschau.locator('canvas').first()).toBeVisible();
        await vorschau.getByRole('button', { name: 'Vorschau schließen' }).click();

        await bereich.getByRole('radio', { name: 'Kein Zeugnis (3)' }).click();
        await expect(bereich.getByRole('list', { name: 'Positionen ohne Zeugnis' }).getByRole('listitem')).toHaveCount(3);
        await designPruefung(page, testInfo, 'projekt-kein-zeugnis');
    });

    test('ordnet einen Vorschlag zu und fügt ein Zeugnis von Hand hinzu', async ({ page }, testInfo) => {
        const { bereich, mitschrift } = await oeffneOrdner(page);
        await expect(bereich.getByText('1 Zeugnis wartet auf deine Zuordnung')).toBeVisible();
        await bereich.getByRole('button', { name: 'Zuordnen' }).click();
        const dialog = page.getByRole('dialog', { name: 'Zeugnisse zuordnen' });
        const speichern = dialog.getByRole('button', { name: 'Zuordnung speichern' });
        await expect(speichern).toBeDisabled();
        await expect(dialog.getByRole('list', { name: 'Schon zugeordnet' })).toContainText('Restmenge');
        await designPruefung(page, testInfo, 'projekt-zeugnis-zuordnen', { primaerAktion: speichern });
        await dialog.getByRole('checkbox', { name: /gebürstet/ }).check();
        await speichern.click();
        await expect(dialog.getByText('Von Hand zugeordnet, Max Mustermann am 31.12.2026')).toBeVisible();
        await dialog.getByRole('button', { name: 'Schließen', exact: true }).last().click();
        await expect(bereich.getByRole('cell', { name: /Edelstahl Flach 40x8/ })).toBeVisible();
        await expect(bereich.getByText(/wartet auf deine Zuordnung/)).toHaveCount(0);

        await bereich.getByRole('button', { name: 'Zeugnis hinzufügen' }).click();
        const suche = page.getByRole('dialog', { name: 'Zeugnis hinzufügen' });
        await suche.getByRole('searchbox').fill('Rohr');
        await expect(suche.getByText('Schon im Projekt')).toHaveCount(1);
        await designPruefung(page, testInfo, 'projekt-zeugnis-hinzufuegen');
        await suche.getByRole('button', { name: 'Zeugnis „Rohr 40x2“ hinzufügen' }).click();
        await expect(suche.getByText('Schon im Projekt')).toHaveCount(2);
        expect(mitschrift).toEqual(['PUT /zeilen/103/zuordnung {"positionIds":[30,33]}', `POST /projekt/${PROJEKT_ID}/teile {"teilId":90}`]);
    });

    test('zeigt auch Zeugnisse ohne Treffer oder nur mit Lieferschein und ergänzt die Rechnungsposition', async ({ page }, testInfo) => {
        const ohneMaterial = zeile(105, 'Blatt 7 der Sammel-PDF', { werkstoff: null, charge: null, abmessung: null, menge: null, einheit: null, platzhalter: true });
        const { bereich, mitschrift } = await oeffneOrdner(page, [NUR_LIEFERSCHEIN, ohneMaterial]);
        await expect(bereich.getByText('3 Zeugnisse warten auf deine Zuordnung')).toBeVisible();
        await bereich.getByRole('button', { name: 'Zuordnen' }).click();
        const dialog = page.getByRole('dialog', { name: 'Zeugnisse zuordnen' });
        const winkel = dialog.getByRole('group', { name: 'Winkel 40x4' });
        await expect(winkel).toContainText('Auf der Rechnung fehlt noch die passende Position');
        const leer = dialog.getByRole('group', { name: 'Blatt 7 der Sammel-PDF' });
        await expect(leer).toContainText('Noch kein Material eingetragen.');
        await expect(leer).toContainText('Noch keine passende Position gefunden');
        await leer.scrollIntoViewIfNeeded();
        await designPruefung(page, testInfo, 'projekt-zeugnis-ohne-treffer');

        await winkel.getByRole('button', { name: 'Position auswählen' }).click();
        const wahl = page.getByRole('dialog', { name: 'Position auswählen' });
        await wahl.getByRole('checkbox', { name: /Winkelstahl 40x40x4/ }).check();
        await wahl.getByRole('button', { name: 'Speichern' }).click();
        await expect(winkel).toContainText('Von Hand zugeordnet, Max Mustermann am 31.12.2026');
        expect(mitschrift).toEqual(['PUT /zeilen/104/zuordnung {"positionIds":[21,35]}']);
    });

    test('„Keine davon“ lässt die schon zugeordnete Position stehen', async ({ page }) => {
        const { bereich, mitschrift } = await oeffneOrdner(page);
        await bereich.getByRole('button', { name: 'Zuordnen' }).click();
        const dialog = page.getByRole('dialog', { name: 'Zeugnisse zuordnen' });
        await dialog.getByRole('button', { name: 'Keine davon' }).click();
        await expect(page.getByText('Vorschläge für „Edelstahl Flach 40x8“ abgelehnt.')).toBeVisible();
        expect(mitschrift).toEqual(['PUT /zeilen/103/zuordnung {"positionIds":[30]}']);
    });
});

test('Zeugnis im Dokument: Zuordnung sehen, Position wechseln und Seiten per Klick aufteilen', async ({ page }, testInfo) => {
    const dokument = {
        id: DOKUMENT_ID, typ: 'WERKSTOFFZEUGNIS', originalDateiname: 'zeugnisse.pdf', uploadDatum: '2026-11-02T10:00:00',
        geschaeftsdaten: { dokumentNummer: 'WZ-2026-7', dokumentDatum: '2026-11-02' }, projektAnteile: [], verknuepfteDokumente: [],
    };
    const teil = (id: number, seiten: string, bezeichnung: string, zeilen: unknown[], extra: Record<string, unknown> = {}) =>
        ({ id, nr: id, seiten, bezeichnung, art: '3.1', unsicher: false, pdfUrl: `${BASIS}/teile/${id}/pdf`, zeilen, ...extra });
    let zeugnis: Record<string, unknown> = {
        dokumentId: DOKUMENT_ID, version: 3, seitenGesamt: 4, stand: 'PRUEFEN', vonHand: false, bearbeitetVon: null, bearbeitetAm: null,
        aufteilbar: true, nichtAufteilbarGrund: null, offeneSeiten: [4], originalUrl: `${BASIS}/${DOKUMENT_ID}/pdf`, darfBearbeiten: true,
        teile: [
            teil(1, '1', 'Flachstahl S235JR', [zeile(101, 'Flachstahl 50x5', { zuordnung: zugeordnet(position(31, 1, 'Flachstahl 50x5')) })]),
            teil(2, '2-3', 'Rundstahl S355J2 nach EN 10025 und Edelstahl 1.4301', [zeile(102, 'Rundstahl 20', { abmessung: '20' }), VORSCHLAG], { unsicher: true }),
        ],
    };
    let gesendet: unknown = null;
    await page.route('**/api/**', route => {
        const request = route.request();
        const url = new URL(request.url());
        const pfad = url.pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad.endsWith('/download') || pfad.endsWith('/pdf')) return route.fulfill({ status: 200, contentType: 'application/pdf', body: PDF });
        if (pfad === '/api/lieferanten/7') return json(route, { id: 7, lieferantenname: 'Musterstahl GmbH', lieferantenTyp: 'Lieferant', rollen: [], emailAnzahl: 0, notizen: [], kundenEmails: [], dokumente: [dokument] });
        if (pfad.startsWith('/api/datensatz-locks/')) return json(route, { status: 'ACQUIRED', holderUserId: 1, holderDisplayName: 'Anna Büro', acquiredAt: '2026-12-31T09:00:00Z', lastHeartbeatAt: '2026-12-31T09:00:00Z' });
        if (pfad === `${BASIS}/zeilen/102/positionen`) return json(route, listenSeite([position(32, 2, 'Rundstahl 20', 'CH-102'), ...Array.from({ length: 30 }, (_, i) => position(60 + i, 5 + i, `Winkel ${20 + i}x5`))], url));
        if (pfad === `${BASIS}/${DOKUMENT_ID}/aufteilung`) {
            gesendet = request.postDataJSON();
            const teile = zeugnis.teile as ReturnType<typeof teil>[];
            zeugnis = {
                ...zeugnis, version: 4, stand: 'AUFGETEILT', offeneSeiten: [], vonHand: true, bearbeitetVon: 'Anna Büro', bearbeitetAm: '2026-12-31T09:05:00',
                teile: [teile[0], { ...teile[1], unsicher: false, zeilen: teile[1].zeilen.slice(0, 1) }, teil(3, '4', 'Edelstahl 1.4301', teile[1].zeilen.slice(1))],
            };
            return json(route, zeugnis);
        }
        if (pfad === `${BASIS}/${DOKUMENT_ID}`) return json(route, zeugnis);
        return json(route, []);
    });
    await stubbeOffeneArtikelnummern(page);
    await page.goto('/lieferanten?lieferantId=7&tab=dokumente');
    await page.getByRole('button', { name: /^WZ-2026-7/ }).click();
    const modal = page.getByRole('dialog', { name: 'Dokument bearbeiten' });
    await expect(modal.getByText('Seite 4 gehört zu keinem Zeugnis.')).toBeVisible();
    await expect(modal.getByRole('heading', { name: 'Betrag' })).toHaveCount(0);
    const aufteilen = modal.getByRole('button', { name: 'Aufteilung bearbeiten' });
    await modal.getByRole('article').nth(1).scrollIntoViewIfNeeded();
    await designPruefung(page, testInfo, 'zeugnis-ansicht', { primaerAktion: modal.getByRole('button', { name: 'Speichern', exact: true }) });

    await modal.getByRole('group', { name: 'Rundstahl 20' }).getByRole('button', { name: 'Position auswählen' }).click();
    const wahl = page.getByRole('dialog', { name: 'Position auswählen' });
    await wahl.getByRole('checkbox', { name: /Pos. 2: Rundstahl 20/ }).check();
    await designPruefung(page, testInfo, 'zeugnis-position-waehlen', { primaerAktion: wahl.getByRole('button', { name: 'Speichern' }) });
    // Escape schließt nur die Auswahl, das Dokument bleibt offen.
    await page.keyboard.press('Escape');
    await expect(wahl).toHaveCount(0);
    await expect(modal).toBeVisible();

    await aufteilen.click();
    const dialog = page.getByRole('dialog', { name: 'Aufteilung bearbeiten' });
    const speichern = dialog.getByRole('button', { name: 'Speichern' });
    await dialog.getByRole('button', { name: 'Teil hinzufügen' }).click();
    await expect(dialog.getByRole('textbox', { name: 'Seiten von Teil 3' })).toHaveValue('4');
    await expect(speichern).toBeDisabled();
    await dialog.getByRole('textbox', { name: 'Bezeichnung von Teil 3' }).fill('Edelstahl 1.4301');
    await dialog.getByRole('combobox', { name: 'Teil für „Edelstahl Flach 40x8“' }).click();
    await page.getByRole('option', { name: 'Teil 3' }).click();
    // Teil 3 ist jetzt gewählt: Seite 3 dort dazu und wieder weg.
    const seite3 = dialog.getByRole('button', { name: /^Seite 3:/ });
    await seite3.click();
    await expect(dialog.getByRole('textbox', { name: 'Seiten von Teil 3' })).toHaveValue('3-4');
    await seite3.click();
    await expect(seite3).toHaveAttribute('aria-pressed', 'false');
    // Gezeichnet: Eine unberührte Leinwand ist immer 300 breit.
    await expect.poll(() => dialog.locator('canvas').first().evaluate((c: HTMLCanvasElement) => c.width)).not.toBe(300);
    await designPruefung(page, testInfo, 'zeugnis-aufteilung', { primaerAktion: speichern });
    // Escape wirft den Entwurf nicht ohne Rückfrage weg.
    await page.keyboard.press('Escape');
    const frage = page.getByRole('dialog', { name: 'Änderungen verwerfen?' });
    await expect(frage).toBeVisible();
    await expect(frage.getByRole('button', { name: 'Weiter bearbeiten' })).toBeFocused();
    await designPruefung(page, testInfo, 'zeugnis-aufteilung-verwerfen');
    await frage.getByRole('button', { name: 'Weiter bearbeiten' }).click();
    await expect(frage).toHaveCount(0);
    await expect(dialog.getByRole('textbox', { name: 'Bezeichnung von Teil 3' })).toHaveValue('Edelstahl 1.4301');
    await speichern.click();
    await expect(dialog).toHaveCount(0);
    await expect(modal.getByRole('article')).toHaveCount(3);
    await expect(modal.getByText('Von Hand aufgeteilt, Anna Büro am 31.12.2026')).toBeVisible();
    expect(gesendet).toEqual({ version: 3, teile: [
        { id: 1, seiten: '1', bezeichnung: 'Flachstahl S235JR', art: '3.1', zeilenIds: [101] },
        { id: 2, seiten: '2-3', bezeichnung: 'Rundstahl S355J2 nach EN 10025 und Edelstahl 1.4301', art: '3.1', zeilenIds: [102] },
        { id: null, seiten: '4', bezeichnung: 'Edelstahl 1.4301', art: null, zeilenIds: [103] },
    ] });
});
