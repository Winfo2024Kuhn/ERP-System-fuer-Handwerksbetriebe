import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeFinanzenSichtbarkeit, stubbeOffeneArtikelnummern } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * E-Rechnung im Eingang: Ein Lieferant schickt nur eine XML. Das Programm zeigt dazu eine
 * Lesefassung (PDF), kennzeichnet den Beleg und bietet die Original-XML zum Herunterladen an.
 * Beim Hochladen einer XML von Hand zeigt das Fenster „Dokument hochladen“ die Lesefassung vor dem Speichern.
 *
 * /api ist vollständig gestubbt (kein Backend). DSGVO: nur Dummy-Daten.
 */

const LIEFERANT_ID = 7;
const XML_URL = (id: number) => `/api/lieferanten/${LIEFERANT_ID}/dokumente/${id}/original-xml`;

const beleg = (id: number, nummer: string, dateiname: string, extra: { originalXmlUrl?: string; lesefassung?: boolean } = {}) => ({
    id,
    typ: 'RECHNUNG',
    originalDateiname: dateiname,
    uploadDatum: '2026-11-02T08:00:00',
    url: `/api/lieferanten/${LIEFERANT_ID}/dokumente/${id}/download`,
    geschaeftsdaten: { dokumentNummer: nummer, dokumentDatum: '2026-11-01', betragNetto: 100, betragBrutto: 119, mwstSatz: 0.19 },
    projektAnteile: [],
    verknuepfteDokumente: [],
    ...extra,
} as { id: number; originalDateiname: string; url: string; geschaeftsdaten: { dokumentNummer: string }; originalXmlUrl?: string; lesefassung?: boolean });

/** Nur XML geschickt: Das Programm hat die Lesefassung erzeugt. */
const LESEFASSUNG = beleg(41, 'RE-2026-041', 'RE-2026-041.xml', { originalXmlUrl: XML_URL(41), lesefassung: true });
/** XML und PDF zusammen: ein Beleg, Ansicht ist das PDF des Lieferanten. */
const MIT_PDF = beleg(42, 'RE-2026-042', 'RE-2026-042.pdf', { originalXmlUrl: XML_URL(42), lesefassung: false });
/** Gewöhnliche PDF-Rechnung, Antwort ohne die neuen Felder. */
const NUR_PDF = beleg(43, 'RE-2026-043', 'RE-2026-043.pdf');
const DOKUMENTE = [LESEFASSUNG, MIT_PDF, NUR_PDF];
/** Lieferschein, der mit der Lesefassung eine Kette bildet (nur in der Ketten-Prüfung). */
const LIEFERSCHEIN = {
    ...beleg(40, 'LS-2026-040', 'LS-2026-040.pdf'),
    typ: 'LIEFERSCHEIN',
    geschaeftsdaten: { dokumentNummer: 'LS-2026-040', dokumentDatum: '2026-10-30' },
    verknuepfteDokumente: [{ id: 41, typ: 'RECHNUNG', dokumentNummer: 'RE-2026-041' }],
};

const LIEFERANT = {
    id: LIEFERANT_ID,
    lieferantenname: 'Musterlieferant GmbH',
    lieferantenTyp: 'Lieferant',
    rollen: [],
    emailAnzahl: 0,
    notizen: [],
    kundenEmails: [],
    dokumente: DOKUMENTE,
};

const MINI_PDF = Buffer.from(
    '%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n' +
    '3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Size 4/Root 1 0 R>>\n%%EOF',
);
const XML_INHALT = '<?xml version="1.0" encoding="UTF-8"?><Invoice><ID>RE-2026-041</ID></Invoice>';

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

interface Stub {
    /** `false` = der Server findet die XML nicht (404). */
    xmlVorhanden: boolean;
    /** Hält die Antwort auf die Lesefassungs-Vorschau an, bis der Test sie freigibt. */
    lesefassungFreigeben?: Promise<void>;
    /** Antwort der Lesefassungs-Vorschau: PDF oder Fehlermeldung des Servers. */
    lesefassungFehler?: string;
    /** Lesefassung hängt in einer Kette mit einem Lieferschein. */
    mitKette?: boolean;
}

/** Stubbt alles unter /api; was die Spec nicht kennt, bekommt eine leere Liste. */
async function stubbeApi(page: Page, stub: Stub) {
    await page.route('**/api/**', async route => {
        const pfad = new URL(route.request().url()).pathname;
        const methode = route.request().method();
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (/\/dokumente\/\d+\/original-xml$/.test(pfad)) {
            if (!stub.xmlVorhanden) return route.fulfill({ status: 404, body: '' });
            return route.fulfill({
                status: 200,
                contentType: 'application/xml',
                headers: { 'Content-Disposition': 'attachment; filename="RE-2026-041.xml"' },
                body: XML_INHALT,
            });
        }
        if (/\/dokumente\/\d+\/download$/.test(pfad)) return route.fulfill({ status: 200, contentType: 'application/pdf', body: MINI_PDF });
        if (pfad === `/api/lieferanten/${LIEFERANT_ID}/dokumente/lesefassung` && methode === 'POST') {
            await stub.lesefassungFreigeben;
            if (stub.lesefassungFehler) return json(route, { message: stub.lesefassungFehler }, 400);
            return route.fulfill({ status: 200, contentType: 'application/pdf', body: MINI_PDF });
        }
        if (pfad === `/api/lieferanten/${LIEFERANT_ID}/dokumente/analyze` && methode === 'POST') {
            return json(route, [{
                pageRange: 'alle',
                splitPdfBase64: null,
                analyzeResponse: {
                    dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-2026-050', dokumentDatum: '2026-11-03',
                    betragNetto: 200, betragBrutto: 238, aiConfidence: 1, analyseQuelle: 'XML',
                },
            }]);
        }
        if (pfad === `/api/lieferanten/${LIEFERANT_ID}/dokumente`) return json(route, stub.mitKette ? [LIEFERSCHEIN, ...DOKUMENTE] : DOKUMENTE);
        if (pfad === '/api/offene-posten/eingang') {
            return json(route, DOKUMENTE.map(d => ({
                id: d.id, dokumentId: d.id, lieferantId: LIEFERANT_ID, lieferantName: 'Musterlieferant GmbH',
                dokumentNummer: d.geschaeftsdaten.dokumentNummer, dokumentDatum: '2026-11-01', zahlungsziel: '2026-12-01',
                betragNetto: 100, betragBrutto: 119, bezahlt: false, bezahltAm: null, bereitsGezahlt: false, zahlungsart: null,
                dateiname: d.originalDateiname, pdfUrl: d.url, ueberfaellig: false, genehmigt: true, darfGenehmigen: true,
                skontoTage: null, skontoProzent: null, nettoTage: 30, skontoFrist: null, skontoVerbleibendeTage: null,
                skontoAbgelaufen: false, tatsaechlichGezahlt: null, mitSkonto: false,
                originalXmlUrl: d.originalXmlUrl ?? null, lesefassung: d.lesefassung ?? false,
            })));
        }
        if (pfad === `/api/lieferanten/${LIEFERANT_ID}`) return json(route, stub.mitKette ? { ...LIEFERANT, dokumente: [LIEFERSCHEIN, ...DOKUMENTE] } : LIEFERANT);
        if (pfad === '/api/lieferanten') return json(route, { lieferanten: [], gesamt: 0 });
        if (/^\/api\/datensatz-locks\//.test(pfad)) {
            if (methode === 'DELETE') return route.fulfill({ status: 204, body: '' });
            return json(route, {
                status: 'ACQUIRED', holderUserId: 1, holderDisplayName: 'Max Mustermann',
                acquiredAt: new Date().toISOString(), lastHeartbeatAt: new Date().toISOString(),
            });
        }
        if (/\/zuordnung/.test(pfad)) return json(route, { zuordnungen: [], nachPositionen: false });
        if (pfad === '/api/rechnungsuebersicht/eingang') {
            const zeile = { dokumentDatum: '2026-11-01', lieferantId: LIEFERANT_ID, lieferantName: 'Musterlieferant GmbH', bezahlt: false, zahlungsart: null, betragNetto: 100, betragBrutto: 119 };
            return json(route, DOKUMENTE.map(d => ({
                ...zeile, id: d.id, dokumentId: d.id, dokumentNummer: d.geschaeftsdaten.dokumentNummer,
                originalDateiname: d.originalDateiname, pdfUrl: d.url,
                ...(d.originalXmlUrl ? { originalXmlUrl: d.originalXmlUrl, lesefassung: d.lesefassung } : {}),
            })));
        }
        return json(route, []);
    });
}

async function oeffneDokumente(page: Page) {
    await stubbeOffeneArtikelnummern(page);
    await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}&tab=dokumente`);
    await expect(page.getByRole('button', { name: /^RE-2026-041/ })).toBeVisible();
}

test.describe('E-Rechnung vom Lieferanten', () => {
    test('Reiter „Dokumente“: Lesefassung ist gekennzeichnet und erklärt, die Original-XML lässt sich herunterladen', async ({ page }, testInfo) => {
        const stub: Stub = { xmlVorhanden: true };
        await stubbeApi(page, stub);
        await oeffneDokumente(page);

        // Drei Belege, zwei davon E-Rechnungen; die gewöhnliche PDF-Rechnung bleibt ohne Kennzeichen.
        await expect(page.getByText('E-Rechnung · Lesefassung')).toHaveCount(1);
        await expect(page.getByText('E-Rechnung', { exact: true })).toHaveCount(1);
        await expect(page.getByRole('button', { name: /Original-XML/ })).toHaveCount(2);
        const xmlKnopf = page.getByRole('button', { name: 'Original-XML zu Rechnung RE-2026-041 herunterladen' });
        // Die Belegkarten stehen auf 14 Zoll unter Suche und Kennzahlen: für das Bild dorthin rollen.
        await xmlKnopf.scrollIntoViewIfNeeded();
        await designPruefung(page, testInfo, 'erechnung-dokumente-karten', { primaerAktion: xmlKnopf });

        // Info am Kennzeichen erklärt die Lesefassung.
        await page.getByRole('button', { name: /Lesefassung einer E-Rechnung/ }).click();
        await expect(page.getByText('Maßgeblich bleibt die XML-Datei.', { exact: false })).toBeVisible();
        await expect(page.getByText('Was passiert im Hintergrund?')).toBeVisible();
        await designPruefung(page, testInfo, 'erechnung-dokumente-info', { strengePruefungen: false });
        await page.keyboard.press('Escape');

        // Download der Original-XML.
        const [download] = await Promise.all([page.waitForEvent('download'), xmlKnopf.click()]);
        expect(download.suggestedFilename()).toBe('RE-2026-041.xml');
        await expect(xmlKnopf).toBeEnabled();

        // Findet der Server die XML nicht, kommt ein Toast statt einer leeren Seite.
        stub.xmlVorhanden = false;
        await xmlKnopf.click();
        await expect(page.getByText('Die XML-Datei konnte nicht geladen werden.')).toBeVisible();
        await designPruefung(page, testInfo, 'erechnung-dokumente-fehler', { strengePruefungen: false });
    });

    test('Dialog „Dokument bearbeiten“ und Rechnungsübersicht zeigen dasselbe Kennzeichen mit Download', async ({ page }, testInfo) => {
        await stubbeApi(page, { xmlVorhanden: true });
        await oeffneDokumente(page);

        await page.getByRole('button', { name: /^RE-2026-041/ }).click();
        const dialog = page.getByRole('dialog', { name: 'Dokument bearbeiten' });
        await expect(dialog.getByText('E-Rechnung · Lesefassung')).toBeVisible();
        // Die Vorschau zeigt das PDF (Lesefassung), keine XML.
        await expect(dialog.getByTitle('PDF Vorschau')).toBeVisible();
        const xmlKnopf = dialog.getByRole('button', { name: 'Original-XML herunterladen' });
        await expect(xmlKnopf).toHaveText('Original-XML herunterladen');
        const [download] = await Promise.all([page.waitForEvent('download'), xmlKnopf.click()]);
        expect(download.suggestedFilename()).toBe('RE-2026-041.xml');
        await designPruefung(page, testInfo, 'erechnung-dialog-bearbeiten', { primaerAktion: xmlKnopf });

        await stubbeFinanzenSichtbarkeit(page);
        await page.goto('/rechnungsuebersicht');
        await page.getByRole('button', { name: 'Eingangsrechnungen', exact: true }).click();
        const zeile = page.getByRole('row').filter({ hasText: 'RE-2026-041' });
        await expect(zeile.getByText('E-Rechnung · Lesefassung')).toBeVisible();
        await expect(page.getByRole('row').filter({ hasText: 'RE-2026-042' }).getByText('E-Rechnung', { exact: true })).toBeVisible();
        await expect(page.getByRole('row').filter({ hasText: 'RE-2026-043' }).getByRole('button', { name: /Original-XML/ })).toHaveCount(0);
        await zeile.getByRole('button', { name: /E-Rechnung mit PDF|Lesefassung einer E-Rechnung/ }).click();
        await expect(page.getByText('Maßgeblich bleibt die XML-Datei.', { exact: false })).toBeVisible();
        await designPruefung(page, testInfo, 'erechnung-rechnungsuebersicht', {
            primaerAktion: zeile.getByRole('button', { name: /Original-XML/ }),
            strengePruefungen: false,
        });
    });

    test('Dokument hochladen: Eine XML zeigt erst den Platzhalter, dann die Lesefassung mit Erklärung', async ({ page }, testInfo) => {
        let freigeben: () => void = () => undefined;
        const stub: Stub = { xmlVorhanden: true, lesefassungFreigeben: new Promise<void>(r => { freigeben = r; }) };
        await stubbeApi(page, stub);
        await oeffneDokumente(page);

        await page.getByRole('button', { name: 'Dokument hochladen' }).click();
        const dialog = page.getByRole('dialog');
        await dialog.getByLabel('Dokumentdatei').setInputFiles({
            name: 'rechnung-musterlieferant.xml', mimeType: 'text/xml', buffer: Buffer.from(XML_INHALT),
        });

        // Lädt: Platzhalter mit Text, noch kein PDF.
        await expect(dialog.getByText('Lesefassung wird erzeugt …')).toBeVisible();
        await expect(dialog.getByText('E-Rechnung · Lesefassung')).toBeVisible();
        await expect(dialog.getByTitle('PDF Vorschau')).toHaveCount(0);
        await designPruefung(page, testInfo, 'erechnung-import-laedt', { strengePruefungen: false });

        // Fertig: die Lesefassung als PDF, daneben die gelesenen Angaben.
        freigeben();
        await expect(dialog.getByTitle('PDF Vorschau')).toBeVisible();
        await expect(dialog.getByText('Lesefassung wird erzeugt …')).toHaveCount(0);
        await expect(dialog.getByTitle('PDF Vorschau')).toHaveAttribute('src', /^blob:/);

        await dialog.getByRole('button', { name: /Vorschau einer E-Rechnung/ }).click();
        await expect(page.getByText('Gespeichert wird noch nichts.', { exact: false })).toBeVisible();
        await designPruefung(page, testInfo, 'erechnung-import-lesefassung', { strengePruefungen: false });
    });

    test('Dokument hochladen: Eine nicht lesbare XML meldet den Grund und zeigt „keine Vorschau“', async ({ page }, testInfo) => {
        await stubbeApi(page, { xmlVorhanden: true, lesefassungFehler: 'Die Datei ist keine lesbare E-Rechnung.' });
        await oeffneDokumente(page);

        await page.getByRole('button', { name: 'Dokument hochladen' }).click();
        const dialog = page.getByRole('dialog');
        await dialog.getByLabel('Dokumentdatei').setInputFiles({
            name: 'kaputt.xml', mimeType: 'text/xml', buffer: Buffer.from('<kaputt'),
        });

        await expect(dialog.getByRole('alert').filter({ hasText: 'Für diese Datei gibt es keine Vorschau.' })).toBeVisible();
        await expect(page.getByText('Die Datei ist keine lesbare E-Rechnung.')).toBeVisible();
        await expect(dialog.getByTitle('PDF Vorschau')).toHaveCount(0);
        await expect(dialog.getByText('E-Rechnung · Lesefassung')).toHaveCount(0);
        await designPruefung(page, testInfo, 'erechnung-import-fehler', { strengePruefungen: false });
    });

    test('Offene Posten und Dokumentkette zeigen das Kennzeichen direkt in der Zeile', async ({ page }, testInfo) => {
        await stubbeApi(page, { xmlVorhanden: true, mitKette: true });
        await stubbeOffeneArtikelnummern(page);
        await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}&tab=dokumente`);

        const kette = page.getByRole('list', { name: 'Belege der Kette RE-2026-041' });
        await expect(kette.getByText('E-Rechnung · Lesefassung')).toBeVisible();
        await expect(kette.getByText(/E-Rechnung/)).toHaveCount(1);
        const kettenKnopf = kette.getByRole('button', { name: 'Original-XML zu Rechnung RE-2026-041 herunterladen' });
        const [kettenDownload] = await Promise.all([page.waitForEvent('download'), kettenKnopf.click()]);
        expect(kettenDownload.suggestedFilename()).toBe('RE-2026-041.xml');
        // Der Download öffnet nicht nebenbei den Dialog der Zeile.
        await expect(page.getByRole('dialog', { name: 'Dokument bearbeiten' })).toHaveCount(0);
        await designPruefung(page, testInfo, 'erechnung-dokumentkette', { primaerAktion: kettenKnopf });

        await stubbeFinanzenSichtbarkeit(page);
        await page.goto('/offeneposten');
        await page.getByRole('button', { name: 'Eingangsrechnungen', exact: true }).click();
        const zeile = page.getByRole('row').filter({ hasText: 'RE-2026-041' });
        await expect(zeile.getByText('E-Rechnung · Lesefassung')).toBeVisible();
        await expect(page.getByRole('row').filter({ hasText: 'RE-2026-042' }).getByText('E-Rechnung', { exact: true })).toBeVisible();
        await expect(page.getByRole('row').filter({ hasText: 'RE-2026-043' }).getByRole('button', { name: /Original-XML/ })).toHaveCount(0);
        const opKnopf = zeile.getByRole('button', { name: 'Original-XML zu Rechnung RE-2026-041 herunterladen' });
        const [opDownload] = await Promise.all([page.waitForEvent('download'), opKnopf.click()]);
        expect(opDownload.suggestedFilename()).toBe('RE-2026-041.xml');
        await designPruefung(page, testInfo, 'erechnung-offene-posten', { primaerAktion: opKnopf });
    });
});
