import type { Locator, Page, Route } from '@playwright/test';
import { bestellungenAntwort } from './hilfen/bestellungen';
import { stubbeOffeneArtikelnummern, stubbeOffeneBelege } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { beleg, stubbeKasse } from './hilfen/kasse';
import { pdfMitSeiten } from './hilfen/pdf';
import { expect, test } from './hilfen/test';
import { tippflaechenGrossGenug } from './hilfen/tippflaechen';
import { stubbeWareneingang } from './hilfen/wareneingang';

/**
 * Hochladen, lesen lassen, links ansehen und rechts prüfen, speichern: dasselbe Fenster an der Bestellung,
 * beim Lieferanten und bei den Belegen. /api ist gestubbt, nur Dummy-Daten.
 */

const HEUTE = new Date('2026-12-10T10:00:00');
const LIEFERANT = { id: 7, lieferantenname: 'Stahlhandel Beispiel GmbH', lieferantenTyp: 'Lieferant', rollen: [], emailAnzahl: 0, notizen: [], kundenEmails: [], dokumente: [] };
const AB = { id: 11, typ: 'AUFTRAGSBESTAETIGUNG', dokumentNummer: 'AB-5', dokumentDatum: '2026-12-01', betragBrutto: 191, betragNetto: 160.5, liefertermin: null, dateiname: 'AB-5.pdf', pdfUrl: '/api/test-pdf/11', ausgeblendet: false, positionenAnzahl: 0, bezahlt: false };
const UEBERSICHT = { offeneAnfragen: [], laufendeBestellungen: [{ id: 'l1', lieferantId: 7, lieferantName: 'Stahlhandel Beispiel GmbH', dokumente: [AB], verbindungen: [], rechnungsVorschlag: null, abschluesse: [] }], abgeschlossen: [] };

const gelesen = (nummer: string, extra: Record<string, unknown> = {}) => ({
    dokumentTyp: 'RECHNUNG', dokumentNummer: nummer, dokumentDatum: '2026-12-03', betragNetto: 100, betragBrutto: 119, zahlungsziel: '2026-12-31',
    bestellnummer: 'B-2026-118', zahlungsart: 'Überweisung', bereitsGezahlt: null, aiConfidence: 0.95, analyseQuelle: 'KI', ...extra,
});
const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
const datei = (name: string, ...seiten: string[]) => ({ name, mimeType: 'application/pdf', buffer: pdfMitSeiten(seiten) });

interface Stub {
    eintraege: unknown[];
    /** Hält das Lesen an, bis der Test es freigibt. */
    lesenFreigeben?: Promise<void>;
    kiAus?: boolean;
    /** Diese Nummer gibt es beim Lieferanten schon: Speichern antwortet mit 409. */
    vergebeneNummer?: string;
    /** Gesendete Angaben je gespeicherter Rechnung. */
    gespeichert: { pfad: string; metadaten: Record<string, unknown>; roh: string }[];
}

async function stubbe(page: Page, stub: Stub) {
    await page.clock.setFixedTime(HEUTE);
    await page.route('**/api/**', async (route) => {
        const url = new URL(route.request().url());
        const pfad = url.pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false, kiAktiv: !stub.kiAus });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad.startsWith('/api/test-pdf/')) return route.fulfill({ contentType: 'application/pdf', body: pdfMitSeiten(['Auftrag']) });
        if (pfad === '/api/bestellungen-uebersicht') return json(route, bestellungenAntwort(UEBERSICHT, url, HEUTE));
        if (pfad === '/api/bestellungen-uebersicht/rechnung-vorgabe') return json(route, { lieferantId: 7, lieferantName: 'Stahlhandel Beispiel GmbH', bestellDokumentNummer: 'AB-5', bestellDokumentTyp: 'AUFTRAGSBESTAETIGUNG', bestellnummer: 'B-2026-118' });
        if (pfad === '/api/lieferanten/7/dokumente/analyze') {
            await stub.lesenFreigeben;
            return json(route, stub.eintraege);
        }
        if (pfad === '/api/bestellungen-uebersicht/rechnung-hochladen' || pfad === '/api/lieferanten/7/dokumente/import') {
            const roh = route.request().postDataBuffer()?.toString('utf8') ?? '';
            const metadaten = JSON.parse(/\r\n\r\n({"dokumentTyp".*})\r\n--/.exec(roh)?.[1] ?? '{}') as Record<string, unknown>;
            if (stub.vergebeneNummer && metadaten.dokumentNummer === stub.vergebeneNummer) return json(route, { message: `Die Nummer ${stub.vergebeneNummer} gibt es bei diesem Lieferanten schon.` }, 409);
            stub.gespeichert.push({ pfad, metadaten, roh });
            return json(route, { id: 90 + stub.gespeichert.length, typ: 'RECHNUNG', originalDateiname: 'rechnung.pdf', uploadDatum: '2026-12-10T10:00:00', geschaeftsdaten: metadaten, projektAnteile: [], verknuepfteDokumente: [] });
        }
        if (pfad === '/api/lieferanten/7') return json(route, LIEFERANT);
        if (pfad === '/api/lieferanten') return json(route, { lieferanten: [], gesamt: 0 });
        if (pfad.startsWith('/api/datensatz-locks/')) return json(route, { status: 'ACQUIRED', holderUserId: 1, holderDisplayName: 'Max Mustermann', acquiredAt: HEUTE.toISOString(), lastHeartbeatAt: HEUTE.toISOString() });
        return json(route, []);
    });
    await stubbeOffeneArtikelnummern(page);
}

const pdfSteht = (dialog: Locator) => expect(dialog.locator('[data-spalte=datei] canvas').first()).toBeVisible();

async function oeffneAnBestellung(page: Page): Promise<Locator> {
    await stubbeOffeneBelege(page);
    await stubbeWareneingang(page);
    await page.goto('/bestellungen');
    await page.getByRole('button', { name: 'Weitere Aktionen für Stahlhandel Beispiel GmbH' }).click();
    await page.getByRole('menuitem', { name: 'Rechnung hochladen' }).click();
    return page.getByRole('dialog', { name: 'Rechnung hochladen' });
}

test('Bestellung: Die KI liest 119 €, links stehen 191 €, korrigiert hängt die Rechnung an der Bestellung', async ({ page }, info) => {
    let freigeben: () => void = () => undefined;
    const stub: Stub = { eintraege: [{ pageRange: '1', splitPdfBase64: null, analyzeResponse: gelesen('RE-4711') }], gespeichert: [], lesenFreigeben: new Promise((r) => { freigeben = r; }) };
    await stubbe(page, stub);
    const dialog = await oeffneAnBestellung(page);
    await expect(dialog.getByRole('button', { name: 'Datei auswählen' })).toBeVisible();
    await designPruefung(page, info, 'hochladen-datei-waehlen', { primaerAktion: dialog.getByRole('button', { name: 'Datei auswählen' }) });
    await dialog.getByLabel('Rechnungsdatei').setInputFiles(datei('rechnung-4711.pdf', 'Rechnung RE-4711  Summe 191,00 EUR'));

    await expect(dialog.getByText('Analysiere Datei mit KI …')).toBeVisible();
    await pdfSteht(dialog);
    await designPruefung(page, info, 'hochladen-liest', { primaerAktion: dialog.getByRole('button', { name: 'Angaben selbst eintragen' }) });
    freigeben();

    await expect(dialog.getByText('Von der KI gelesen, bitte prüfen.')).toBeVisible();
    await dialog.getByLabel('Betrag brutto (€)').fill('191');
    await designPruefung(page, info, 'hochladen-bestellung-pruefen', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });
    await dialog.getByRole('button', { name: 'Speichern' }).click();

    await expect(page.getByText('Rechnung gespeichert und zugeordnet.')).toBeVisible();
    await expect(dialog).toHaveCount(0);
    expect(stub.gespeichert[0].metadaten).toMatchObject({ dokumentNummer: 'RE-4711', betragBrutto: 191, bereitsGezahlt: false });
    expect(stub.gespeichert[0].roh).toMatch(/name="bestellDokumentId"\r\n\r\n11\r\n/);
});

test('KI aus: von Hand erfassen, eine vergebene Nummer wird abgelehnt und lässt die Eingaben stehen', async ({ page }, info) => {
    const nichts = { dokumentNummer: null, dokumentDatum: null, betragNetto: null, betragBrutto: null, zahlungsziel: null, bestellnummer: null, zahlungsart: null, aiConfidence: null, analyseQuelle: 'KEINE' };
    const stub: Stub = { kiAus: true, vergebeneNummer: 'RE-1', eintraege: [{ pageRange: '1', splitPdfBase64: null, analyzeResponse: gelesen('', nichts) }], gespeichert: [] };
    await stubbe(page, stub);
    const dialog = await oeffneAnBestellung(page);
    await dialog.getByLabel('Rechnungsdatei').setInputFiles(datei('papier.pdf', 'Rechnung RE-1'));
    await dialog.getByLabel('Rechnungsnummer').fill('RE-1');
    await dialog.getByLabel('Betrag brutto (€)').fill('191');
    await dialog.getByLabel('MwSt-Satz (%)').fill('19');
    await expect(dialog.getByText(/von der KI gelesen/i)).toHaveCount(0);
    await dialog.getByRole('button', { name: 'Speichern' }).click();

    await expect(dialog.getByText('Die Nummer RE-1 gibt es bei diesem Lieferanten schon.')).toBeVisible();
    await expect(dialog.getByLabel('Betrag brutto (€)')).toHaveValue('191');
    expect(stub.gespeichert).toHaveLength(0);
    await designPruefung(page, info, 'hochladen-ohne-ki-abgelehnt', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });
    await dialog.getByLabel('Rechnungsnummer').fill('RE-2');
    await dialog.getByRole('button', { name: 'Speichern' }).click();

    await expect(dialog).toHaveCount(0);
    expect(stub.gespeichert[0].metadaten).toMatchObject({ dokumentNummer: 'RE-2', betragBrutto: 191, mwstSatz: 0.19, liefertermin: null });
});

test('Lieferant: Sammel-PDF nacheinander prüfen, eine überspringen', async ({ page }, info) => {
    const teil = (nummer: string) => pdfMitSeiten([`Rechnung ${nummer}`]).toString('base64');
    const stub: Stub = { gespeichert: [], eintraege: [
        { pageRange: '1', splitPdfBase64: teil('ER-1'), analyzeResponse: gelesen('ER-1') },
        { pageRange: '2', splitPdfBase64: teil('ER-2'), analyzeResponse: gelesen('', { dokumentNummer: null, dokumentDatum: null, betragBrutto: null }) },
    ] };
    await stubbe(page, stub);
    await page.goto('/lieferanten?lieferantId=7&tab=dokumente');
    await page.getByRole('button', { name: 'Dokument hochladen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Dokument hochladen' });
    await dialog.getByLabel('Dokumentdatei').setInputFiles(datei('sammel.pdf', 'Rechnung ER-1', 'Rechnung ER-2'));
    await expect(dialog.getByText('Rechnung 1 von 2')).toBeVisible();
    expect(stub.gespeichert).toHaveLength(0);
    await dialog.getByRole('button', { name: 'Speichern & nächste' }).click();

    await expect(dialog.getByText('Rechnung 2 von 2')).toBeVisible();
    await expect(dialog.getByText('Nicht erkannt, bitte eintragen')).toHaveCount(3);
    await expect(dialog.getByRole('button', { name: 'Speichern' })).toBeDisabled();
    await pdfSteht(dialog);
    await designPruefung(page, info, 'hochladen-sammel-nicht-erkannt', { primaerAktion: dialog.getByRole('button', { name: 'Überspringen' }) });
    await dialog.getByRole('button', { name: 'Überspringen' }).click();

    await expect(page.getByText('1 Rechnung gespeichert, 1 übersprungen.')).toBeVisible();
    expect(stub.gespeichert.map((g) => g.metadaten.dokumentNummer)).toEqual(['ER-1']);
});

test('Belege: hochladen, lesen lassen und gleich prüfen', async ({ page }, info) => {
    await page.clock.setFixedTime(HEUTE);
    const neu = beleg({ id: 31, belegKategorie: 'BANK', zahlungsart: 'EC-Karte', gegenpartei: 'Tankstelle Beispiel', beschreibung: 'Diesel', betragBrutto: 71.4, betragNetto: 60, platz: 'KASSENBONS', seite: 'BELEGE' });
    let liest = true;
    const s = await stubbeKasse(page, { sonst: (route, pfad) => {
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false, kiAktiv: true });
        const post = route.request().method() === 'POST' && pfad === '/api/buchhaltung/belege';
        if (post) { s.belege.push(neu); return json(route, { ...neu, kiAnalyseStatus: 'PENDING' }); }
        if (pfad === '/api/buchhaltung/belege/31' && route.request().method() === 'GET' && liest) return json(route, { ...neu, betragBrutto: null, gegenpartei: null, kiAnalyseStatus: 'LAEUFT' });
        return undefined;
    } });
    await page.goto('/belege');
    await page.getByRole('button', { name: 'Beleg hochladen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Beleg hochladen' });
    await dialog.getByLabel('Belegdatei').setInputFiles(datei('quittung.pdf', 'Quittung 71,40 EUR'));
    await expect(dialog.getByText('Analysiere Datei mit KI …')).toBeVisible();
    await pdfSteht(dialog);
    await designPruefung(page, info, 'hochladen-beleg-liest', { primaerAktion: dialog.getByRole('button', { name: 'Angaben selbst eintragen' }) });
    liest = false;

    await expect(dialog.getByTestId('folge')).toContainText('Steht danach in Belege, Kassenbons.');
    await designPruefung(page, info, 'hochladen-beleg-pruefen', { primaerAktion: dialog.getByRole('button', { name: 'Speichern', exact: true }) });
    await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(dialog).toHaveCount(0);
    expect(s.gespeichert.at(-1)).toMatchObject({ pfad: '/api/buchhaltung/belege/31', body: { status: 'VALIDIERT' } });
});

test('Handy: Angaben zuerst, die Datei auf Knopfdruck', async ({ page }, info) => {
    test.skip(info.project.name !== 'pc-14zoll', 'Die Handybreite ist überall gleich.');
    await page.setViewportSize({ width: 390, height: 844 });
    await stubbe(page, { eintraege: [{ pageRange: '1', splitPdfBase64: null, analyzeResponse: gelesen('RE-4711') }], gespeichert: [] });
    const dialog = await oeffneAnBestellung(page);
    await dialog.getByLabel('Rechnungsdatei').setInputFiles(datei('rechnung.pdf', 'Rechnung RE-4711'));
    await expect(dialog.getByLabel('Rechnungsnummer')).toHaveValue('RE-4711');
    await tippflaechenGrossGenug(dialog);
    await designPruefung(page, info, 'hochladen-handy', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });
    await dialog.getByRole('button', { name: 'Datei ansehen' }).click();
    await pdfSteht(dialog);
    await dialog.getByRole('button', { name: 'Zurück zu den Angaben' }).click();
    await expect(dialog.getByLabel('Rechnungsnummer')).toBeVisible();
});
