import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { PIXEL_PNG, stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Kostenstellen: Übersicht → Detailseite → Monat wählen → suchen → Vorschau → Info-Knopf.
 * Dazu Worst-Case-Daten (lange Namen, 500 Buchungen, Millionenbeträge, Gutschriften) und die Leer-/Fehlt-Zustände.
 * /api ist gestubbt (kein Backend). Nur Dummy-Daten (DSGVO).
 */

const MINI_PDF = Buffer.from(
    '%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n' +
    '3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Size 4/Root 1 0 R>>\n%%EOF',
);
const PNG = Buffer.from(PIXEL_PNG.split(',')[1], 'base64');

const LANGER_NAME = 'Fuhrpark und Maschinenpark Werkstatt Nord einschließlich Leasingfahrzeuge, Anhänger und Gabelstapler';
const LANGER_LIEFERANT = 'Muster Stahl- und Metallhandelsgesellschaft mbH & Co. KG Niederlassung Musterstadt-Süd';

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

interface Buchung { [feld: string]: unknown; schluessel: string }

function buchung(nr: number, teil: Record<string, unknown> = {}): Buchung {
    return {
        schluessel: `LIEFERANT_DOKUMENT-${nr}`, quelle: 'LIEFERANT_DOKUMENT', datum: '2025-03-14',
        lieferantId: 5, lieferantName: 'Muster GmbH', nummer: `RE-${4700 + nr}`, beschreibung: 'Winterreifen 205/55 R16',
        betrag: 300, betragImZeitraum: 300, prozent: 100, streckungJahre: null, streckungStartJahr: null,
        dokumentTyp: 'RECHNUNG', dokumentId: nr, belegId: null,
        dateiUrl: `/api/lieferant-dokumente/${nr}/download`, dateiName: 'rechnung.pdf', mimeType: 'application/pdf', ...teil,
    };
}

interface Stand {
    name?: string;
    buchungen: Buchung[];
    /** Treffer insgesamt, wenn mehr als die ausgelieferten Zeilen (Nachladen). */
    gesamt?: number;
    summe?: number;
    lieferanten?: unknown[];
    fehlt?: boolean;
    monatsFaktor?: number;
}

async function stubApi(page: Page, stand: Stand) {
    const name = stand.name ?? 'Fuhrpark';
    const faktor = stand.monatsFaktor ?? 1;
    await page.route('**/api/**', (route) => {
        const url = new URL(route.request().url());
        const pfad = url.pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma/kostenstellen/berechtigung') return json(route, { darfAendern: true });
        if (pfad === '/api/bestellungen-uebersicht/kostenstellen/auswertung') {
            return json(route, [
                { id: 12, bezeichnung: name, typ: 'GEMEINKOSTEN', beschreibung: 'Autos, Reifen und Sprit', istFixkosten: true, istInvestition: false, summeDiesesJahr: 7866.67 * faktor, summeVorjahr: 6666.67, anzahlDiesesJahr: 14 },
                { id: 13, bezeichnung: 'Musterlager', typ: 'LAGER', beschreibung: 'Material auf Vorrat', istFixkosten: false, istInvestition: true, summeDiesesJahr: 2100, summeVorjahr: 2100, anzahlDiesesJahr: 1 },
                { id: 14, bezeichnung: 'Gutschriften Werkzeug', typ: 'SONSTIG', beschreibung: null, istFixkosten: false, istInvestition: false, summeDiesesJahr: -350.5, summeVorjahr: 0, anzahlDiesesJahr: 2 },
            ]);
        }
        if (pfad === '/api/firma/kostenstellen/geloescht') return json(route, []);
        if (pfad === '/api/kostenstellen-auswertung/12/kennzahlen') {
            if (stand.fehlt) return json(route, { message: 'Diese Kostenstelle gibt es nicht mehr.' }, 404);
            const monat = url.searchParams.get('monat');
            return json(route, {
                kostenstelle: { id: 12, bezeichnung: name, typ: 'GEMEINKOSTEN', beschreibung: 'Autos, Reifen und Sprit', aktiv: true },
                jahr: 2025, monat: monat ? Number(monat) : null,
                summe: (monat ? 900 : 7866.67) * faktor, summeVorjahr: monat ? 640 : 6666.67, anzahl: stand.gesamt ?? stand.buchungen.length, anzahlOhneDatum: 2,
                monate: Array.from({ length: 12 }, (_, i) => ({ monat: i + 1, summe: (i % 5 + 1) * 300 * faktor, summeVorjahr: (i % 4 + 1) * 320 })),
                lieferanten: stand.lieferanten ?? [
                    { lieferantId: 5, name: 'Muster GmbH', summe: 4800 * faktor, anzahl: 6 },
                    { lieferantId: 6, name: 'Beispiel Reifenhandel', summe: 1900 * faktor, anzahl: 5 },
                    { lieferantId: null, name: null, summe: 400, anzahl: 3 },
                ],
            });
        }
        if (pfad === '/api/kostenstellen-auswertung/12/buchungen') {
            const suche = (url.searchParams.get('suche') ?? '').toLowerCase();
            const treffer = stand.buchungen.filter(b => !suche || JSON.stringify(b).toLowerCase().includes(suche));
            const seite = Number(url.searchParams.get('page') ?? 0);
            // Beim Nachladen dieselben Zeilen mit neuem Schlüssel: Es geht um Zähler und Layout, nicht um den Inhalt.
            const eintraege = seite === 0 ? treffer : treffer.map(b => ({ ...b, schluessel: `${b.schluessel}-S${seite}` }));
            return json(route, {
                eintraege, gesamt: stand.gesamt ?? treffer.length, summe: stand.summe ?? treffer.length * 300,
                seite, seitenGroesse: 25, lieferantName: null,
            });
        }
        if (/^\/api\/lieferant-dokumente\/\d+\/download$/.test(pfad)) return route.fulfill({ status: 200, contentType: 'application/pdf', body: MINI_PDF });
        if (/^\/api\/buchhaltung\/belege\/\d+\/datei$/.test(pfad)) return route.fulfill({ status: 200, contentType: 'image/png', body: PNG });
        return json(route, []);
    });
}

test('Kostenstellen: von der Übersicht zur Detailseite, Monat wählen, suchen, Rechnung ansehen', async ({ page }, testInfo) => {
    await stubApi(page, {
        buchungen: [
            buchung(812),
            buchung(813, { nummer: 'RE-4713', beschreibung: 'Diesel Tankkarte März', lieferantName: 'Beispiel Tankstelle', lieferantId: 7 }),
            buchung(814, { schluessel: 'BELEG_DIREKT-77', quelle: 'BELEG_DIREKT', lieferantId: null, lieferantName: null, nummer: null, beschreibung: 'Waschanlage', belegId: 77, dokumentId: null, dateiUrl: null, dateiName: null, mimeType: null, prozent: null }),
        ],
    });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/kostenstellen?jahr=2025');

    // Übersicht: Karte mit Anteil und Trend als Text, ganze Karte ist ein Link
    const karte = page.getByRole('link', { name: 'Fuhrpark' });
    await expect(karte).toBeVisible();
    await expect(page.getByText('+1.200,00 € zum Vorjahr (+18 %)').first()).toBeVisible();
    await page.getByRole('button', { name: 'Mehr zu: Welche Beträge zählen hier?' }).click();
    await expect(page.getByText(/die einer Kostenstelle zugeordnet sind/)).toBeVisible();
    await designPruefung(page, testInfo, 'kostenstellen-uebersicht-info', { primaerAktion: page.getByRole('button', { name: 'Neue Kostenstelle' }) });
    await page.keyboard.press('Escape');
    await karte.click();

    // Detailseite: Jahr kommt mit, Kopf und Kennzahlen stehen
    await expect(page).toHaveURL(/\/kostenstellen\/12\?jahr=2025$/);
    await expect(page.getByRole('heading', { level: 1, name: 'Fuhrpark' })).toBeVisible();
    await expect(page.getByText('3 Buchungen · 900,00 €')).toBeVisible();
    await expect(page.getByText('2 Buchungen haben kein Datum und fehlen deshalb in der Jahresansicht.')).toBeVisible();
    await expect(page.locator('canvas')).toBeVisible();
    await designPruefung(page, testInfo, 'kostenstelle-detail', { primaerAktion: page.getByRole('button', { name: 'Für Excel herunterladen' }) });

    // Monat über den Monats-Knopf wählen (dieselbe Bedienung wie der Balken)
    const kennzahlenMaerz = page.waitForResponse(r => r.url().includes('/kennzahlen') && r.url().includes('monat=3'));
    const maerz = page.getByRole('button', { name: /^März 2025/ });
    await maerz.click();
    await kennzahlenMaerz;
    await expect(page).toHaveURL(/monat=3/);
    await expect(maerz).toHaveAttribute('aria-pressed', 'true');
    await expect(page.getByText('Kosten März 2025')).toBeVisible();

    // Suchen: der Server filtert, die Adresse merkt sich den Begriff
    const suche = page.waitForResponse(r => r.url().includes('/buchungen') && r.url().includes('suche=Reifen'));
    await page.getByLabel('Buchungen durchsuchen').fill('Reifen');
    await suche;
    await expect(page.getByText('1 Buchung · 300,00 €')).toBeVisible();
    await expect(page).toHaveURL(/suche=Reifen/);

    // Zeile öffnet die gewohnte PDF-Vorschau; Escape schließt, Fokus zurück auf der Zeile
    const zeile = page.getByRole('button', { name: /Muster GmbH.*RE-5512/ });
    await zeile.click();
    const vorschau = page.getByRole('dialog', { name: 'rechnung.pdf' });
    await expect(vorschau).toBeVisible();
    await expect(vorschau.locator('canvas').first()).toBeVisible();
    await designPruefung(page, testInfo, 'kostenstelle-detail-vorschau');
    await page.keyboard.press('Escape');
    await expect(vorschau).toHaveCount(0);
    await expect(zeile).toBeFocused();

    // Info-Knopf im Kopf der Buchungsliste
    await page.getByRole('button', { name: 'Mehr zu: Kosten über mehrere Jahre verteilt' }).click();
    await expect(page.getByText(/Beim Monatsfilter zählt der Monat des Rechnungsdatums/)).toBeVisible();
    await designPruefung(page, testInfo, 'kostenstelle-detail-info');
    await page.keyboard.press('Escape');

    // Filter zurücksetzen holt alle Buchungen des Monats zurück
    await page.getByRole('button', { name: 'Filter zurücksetzen' }).click();
    await expect(page.getByText('3 Buchungen · 900,00 €')).toBeVisible();
    await expect(page.getByText('keine Datei')).toBeVisible();
});

test('Kostenstellen: lange Namen, 500 Buchungen, Millionenbeträge und Gutschriften passen', async ({ page }, testInfo) => {
    const zeilen = Array.from({ length: 25 }, (_, i) => buchung(900 + i, i === 0
        ? { lieferantName: LANGER_LIEFERANT, nummer: 'RE-2025-000123456789', beschreibung: 'Leasingrate Transporter, Vollkasko, Wartungsvertrag und Reifeneinlagerung für das gesamte Geschäftsjahr einschließlich Sonderzahlung', betrag: 3600000, betragImZeitraum: 1200000, prozent: 33.3, streckungJahre: 3, streckungStartJahr: 2024 }
        : i === 1
            ? { lieferantName: 'Muster GmbH', beschreibung: 'Gutschrift Rücknahme Sommerreifen', betrag: -1250.5, betragImZeitraum: -1250.5, dokumentTyp: 'GUTSCHRIFT' }
            : i === 2
                ? { schluessel: 'BELEG_SPLIT-77', quelle: 'BELEG_SPLIT', belegId: 77, dokumentId: null, lieferantId: null, lieferantName: null, nummer: null, beschreibung: 'Kassenzettel Scheibenwischer', dateiUrl: '/api/buchhaltung/belege/77/datei', dateiName: 'kassenzettel.png', mimeType: 'image/png', prozent: 50, betrag: 24.9, betragImZeitraum: 24.9 }
                : {}));
    await stubApi(page, {
        name: LANGER_NAME, buchungen: zeilen, gesamt: 500, summe: 1234567.89, monatsFaktor: 150,
        lieferanten: [
            { lieferantId: 5, name: LANGER_LIEFERANT, summe: 1200000, anzahl: 312 },
            { lieferantId: 6, name: 'Beispiel Reifenhandel', summe: 34567.89, anzahl: 120 },
            { lieferantId: 7, name: 'Muster GmbH', summe: -1250.5, anzahl: 1 },
            { lieferantId: null, name: null, summe: 24.9, anzahl: 67 },
        ],
    });

    // Übersicht mit langem Namen, Millionenbetrag und Gutschrift-Kostenstelle
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/kostenstellen?jahr=2025');
    await expect(page.getByRole('link', { name: LANGER_NAME })).toBeVisible();
    await expect(page.getByText('−350,50 €').or(page.getByText('-350,50 €')).first()).toBeVisible();
    await designPruefung(page, testInfo, 'kostenstellen-uebersicht-worstcase', { ganzeSeite: true });

    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/kostenstellen/12?jahr=2025');
    await expect(page.getByRole('heading', { level: 1, name: LANGER_NAME })).toBeVisible();
    await expect(page.getByText('500 Buchungen · 1.234.567,89 €')).toBeVisible();
    await expect(page.getByText('verteilt über 3 Jahre (2024–2026), Rechnung 3.600.000,00 €')).toBeVisible();
    await expect(page.getByText('25 von 500 angezeigt')).toBeVisible();
    await designPruefung(page, testInfo, 'kostenstelle-detail-worstcase', { ganzeSeite: true });
    await page.getByText('Kassenzettel Scheibenwischer').first().scrollIntoViewIfNeeded();
    await designPruefung(page, testInfo, 'kostenstelle-detail-worstcase-liste');

    // Nachladen hängt an und zählt weiter
    await page.getByRole('button', { name: 'Mehr laden' }).click();
    await expect(page.getByText('50 von 500 angezeigt')).toBeVisible();

    // Bild-Beleg öffnet den Bildbetrachter statt der PDF-Vorschau
    await page.getByRole('button', { name: /Kassenzettel Scheibenwischer/ }).first().click();
    const bild = page.getByRole('dialog', { name: 'kassenzettel.png' });
    await expect(bild.getByRole('img', { name: 'kassenzettel.png' })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(bild).toHaveCount(0);

    // Lieferant als Filter: sichtbar als entfernbarer Chip
    await page.getByRole('button', { name: new RegExp(`^${LANGER_LIEFERANT.slice(0, 20)}`) }).first().click();
    await expect(page).toHaveURL(/lieferant=5/);
    await expect(page.getByRole('button', { name: /^Filter „Lieferant.*entfernen$/ })).toBeVisible();
});

test('Kostenstellen: keine Buchungen, „Alle Jahre“ und gelöschte Adresse', async ({ page }, testInfo) => {
    const stand: Stand = { buchungen: [], lieferanten: [] };
    await stubApi(page, stand);
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/kostenstellen/12?jahr=2025');

    await expect(page.getByText('Keine Buchungen in 2025.')).toBeVisible();
    await expect(page.getByText('Im Zeitraum gibt es keine Kosten.')).toBeVisible();
    await designPruefung(page, testInfo, 'kostenstelle-detail-leer');

    // Hinweis auf Buchungen ohne Datum führt zu „Alle Jahre“: kein Diagramm, Monat gesperrt
    await page.getByRole('button', { name: 'Alle Jahre anzeigen' }).click();
    await expect(page).toHaveURL(/jahr=alle/);
    await expect(page.getByText('Noch keine Buchungen.')).toBeVisible();
    await expect(page.locator('canvas')).toHaveCount(0);
    await expect(page.getByLabel('Monat')).toBeDisabled();
    await designPruefung(page, testInfo, 'kostenstelle-detail-alle-jahre');

    // Kostenstelle gibt es nicht mehr: eigener Zustand mit Weg zurück
    stand.fehlt = true;
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/kostenstellen/12?jahr=2025&monat=3');
    await expect(page.getByText('Diese Kostenstelle gibt es nicht mehr.')).toBeVisible();
    await designPruefung(page, testInfo, 'kostenstelle-detail-fehlt');
    await page.getByRole('link', { name: 'Zurück zu Kostenstellen' }).click();
    await expect(page).toHaveURL(/\/kostenstellen\?jahr=2025&monat=3$/);
});
