import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { firmaThema } from './hilfen/firma';

/**
 * Firma → Unfallversicherung, je Ablauf ein Test: Bescheid mit PDF eintragen (Zeile und Kasten zeigen ihn, Seiten
 * blättern), „Mit KI auslesen“ (füllt Felder, fragt bei eigenen abweichenden Werten nach) und Korrigieren ohne
 * neue PDF (frühere Fassung samt PDF-Vorschau). Kein Backend, nur Dummy-Daten (Max Mustermann).
 */

const JAHR = new Date().getFullYear();
const VORJAHR = JAHR - 1;

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const PDF = `%PDF-1.4
1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj
2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj
3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>endobj
4 0 obj<</Length 52>>stream
BT /F1 18 Tf 72 760 Td (Beitragsbescheid Muster) Tj ET
endstream endobj
5 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>endobj
trailer<</Root 1 0 R>>
%%EOF`;

const FIRMA = {
    id: 1, firmenname: 'Mustermann Metallbau GmbH', geschaeftsfuehrer: 'Max Mustermann', firmenfarbe: '#500010', logoDateiname: '',
    mahnverfahrenAktiv: true, tageBisZahlungserinnerung: 7, tageBisErsteMahnung: 14, tageBisZweiteMahnung: 14, mahnverfahrenNeuesZahlungszielTage: 7,
    gewerkId: 4, gewerkName: 'Metallbau', bgName: 'BGHM', bgSatzVorschlag: 1.85, bgSatzOverride: null,
};

const BESCHEID = {
    id: 7, jahr: VORJAHR, beitrag: 3786, lohnsumme: 176900, satzProzent: 2.1402, pdfName: 'BGHM-Bescheid.pdf',
    eingetragenAm: `${JAHR}-04-12T09:30:00`, geaendertAm: `${JAHR}-04-12T09:30:00`, anzahlFassungen: 0,
};
const KORRIGIERT = { ...BESCHEID, beitrag: 3800, satzProzent: 2.1481, geaendertAm: `${JAHR}-06-01T10:00:00`, anzahlFassungen: 1 };
const FASSUNG = {
    id: 3, jahr: VORJAHR, beitrag: 3786, lohnsumme: 176900, satzProzent: 2.1402, pdfName: 'BGHM-Bescheid-alt.pdf',
    ersetztAm: `${JAHR}-06-01T10:00:00`, ersetztVon: 'Max Mustermann',
};

interface Stand { mitBescheid: boolean; korrigiert: boolean; gesendet: string[]; jahrAbrufe: number[] }
const neuerStand = (teil: Partial<Stand> = {}): Stand => ({ mitBescheid: false, korrigiert: false, gesendet: [], jahrAbrufe: [], ...teil });
const aktuellerBescheid = (stand: Stand) => (stand.korrigiert ? KORRIGIERT : BESCHEID);

function zeile(jahr: number, stand: Stand) {
    return {
        jahr,
        lohnsummeErp: jahr === VORJAHR ? 176900 : 150000 + (JAHR - jahr) * 1000,
        hochgerechnetProzent: 1.85,
        hochgerechnetBeitrag: Math.round((jahr === VORJAHR ? 176900 : 150000) * 1.85) / 100,
        bescheid: stand.mitBescheid && jahr === VORJAHR ? aktuellerBescheid(stand) : null,
    };
}

/** Zwölf Jahre: Seite 1 mit zehn, Seite 2 mit zwei. */
function jahresSeite(seite: number, stand: Stand) {
    const alle = Array.from({ length: 12 }, (_, i) => zeile(JAHR - i, stand));
    return { eintraege: alle.slice(seite * 10, seite * 10 + 10), gesamt: alle.length, seite, seitenGroesse: 10 };
}

function satz(stand: Stand) {
    return stand.mitBescheid
        ? { prozent: aktuellerBescheid(stand).satzProzent, quelle: 'BESCHEID', bescheidJahr: VORJAHR, gewerkName: null }
        : { prozent: 1.85, quelle: 'GEWERK', bescheidJahr: null, gewerkName: 'Metallbau' };
}

async function stubbe(page: Page, stand: Stand) {
    await page.route('**/api/**', async (route) => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        const pfad = url.pathname;
        const methode = anfrage.method();
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true,
                requiresInitialSetup: false, kiAktiv: true, kiFunktionen: ['LOHN_AUSLESEN'] });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma') return json(route, FIRMA);
        if (pfad === '/api/lohn-stammdaten/gewerke') return json(route, [{ id: 4, name: 'Metallbau', bgName: 'BGHM', bgSatzProzent: 1.85, aktiv: true }]);
        const jahrPfad = /^\/api\/firma\/bg-beitraege\/(\d+)$/.exec(pfad);
        if (jahrPfad) {
            stand.jahrAbrufe.push(Number(jahrPfad[1]));
            return json(route, zeile(Number(jahrPfad[1]), stand));
        }
        if (pfad === '/api/firma/bg-satz') return json(route, satz(stand));
        if (pfad === '/api/firma/bg-beitraege') return json(route, jahresSeite(Number(url.searchParams.get('seite') ?? 0), stand));
        if (pfad === '/api/firma/bg-bescheide/vorschlag') {
            return json(route, { kiVerfuegbar: true, jahr: VORJAHR, beitrag: 3786, lohnsumme: 176900, hinweis: null });
        }
        if (pfad === '/api/firma/bg-bescheide' && methode === 'POST') {
            stand.gesendet.push(anfrage.postDataBuffer()?.toString('latin1') ?? '');
            stand.mitBescheid = true;
            return json(route, BESCHEID, 201);
        }
        if (pfad === '/api/firma/bg-bescheide/7' && methode === 'PUT') {
            stand.gesendet.push(anfrage.postDataBuffer()?.toString('latin1') ?? '');
            stand.korrigiert = true;
            return json(route, KORRIGIERT);
        }
        if (pfad === '/api/firma/bg-bescheide/7/fassungen') {
            return json(route, { gesamt: stand.korrigiert ? 1 : 0, seite: 0, seitenGroesse: 10, eintraege: stand.korrigiert ? [FASSUNG] : [] });
        }
        if (pfad === '/api/firma/bg-bescheide/7/pdf' || pfad === `/api/firma/bg-bescheide/fassungen/${FASSUNG.id}/pdf`) {
            return route.fulfill({ status: 200, contentType: 'application/pdf', body: PDF });
        }
        return json(route, []);
    });
}

const pdfDatei = { name: 'BGHM-Bescheid.pdf', mimeType: 'application/pdf', buffer: Buffer.from(PDF) };

test('BG-Bescheid mit PDF eintragen: Zeile und Kasten zeigen den Bescheid, Seiten blättern', async ({ page }, testInfo) => {
    const stand = neuerStand();
    await stubbe(page, stand);
    await page.goto('/firma?reiter=unfallversicherung');

    // Vorher: Standard des Gewerks, eigener Satz möglich, Vorjahr noch offen.
    const kasten = page.getByRole('region', { name: 'Satz für die Kalkulation' });
    await expect(kasten.getByText('Standard für Metallbau, noch kein Bescheid eingetragen')).toBeVisible();
    await expect(page.getByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' })).toBeVisible();
    await designPruefung(page, testInfo, 'bg-bescheid-satz-vorher', { primaerAktion: page.getByRole('button', { name: 'Speichern', exact: true }) });

    // Erklärung zum Satz geöffnet: nichts abgeschnitten.
    await kasten.getByRole('button', { name: 'Mehr zu: Satz für die Kalkulation' }).click();
    await expect(page.getByRole('dialog', { name: 'Satz für die Kalkulation' }).getByText(/aus dem letzten Bescheid davor/)).toBeVisible();
    await designPruefung(page, testInfo, 'bg-bescheid-info-satz');
    await page.keyboard.press('Escape');

    await firmaThema(page, 'Beiträge je Jahr').click();
    const vorjahr = page.getByRole('row', { name: new RegExp(`^${VORJAHR}`) });
    await expect(vorjahr.getByText('noch offen')).toBeVisible();
    const eintragen = page.getByRole('button', { name: 'Bescheid eintragen', exact: true });
    await designPruefung(page, testInfo, 'bg-bescheid-reiter-vorher', { primaerAktion: eintragen });

    // Eintragen von Hand: Jahr und Lohnsumme kommen vorbelegt, KI erst mit PDF.
    await eintragen.click();
    const dialog = page.getByRole('dialog', { name: 'BG-Bescheid eintragen' });
    await expect(dialog.getByRole('combobox', { name: 'Jahr' })).toHaveText(String(VORJAHR));
    await expect(dialog.getByRole('textbox', { name: 'Lohnsumme laut Bescheid in €' })).toHaveValue('176.900,00');
    expect(stand.jahrAbrufe).toEqual([VORJAHR]);
    await expect(dialog.getByRole('button', { name: 'Mit KI auslesen', exact: true })).toHaveCount(0);
    await dialog.getByLabel('PDF des Bescheids auswählen').setInputFiles(pdfDatei);
    await dialog.getByRole('textbox', { name: 'Beitrag laut Bescheid in €' }).fill('3786');
    await expect(dialog.getByText(/Daraus ergibt sich ein Satz von/)).toContainText('2,14');
    const speichern = dialog.getByRole('button', { name: 'Bescheid speichern' });
    await designPruefung(page, testInfo, 'bg-bescheid-dialog', { primaerAktion: speichern });

    await speichern.click();
    await expect(dialog).toBeHidden();
    await expect(page.getByText(`BG-Bescheid für ${VORJAHR} gespeichert.`)).toBeVisible();
    expect(stand.gesendet).toHaveLength(1);
    expect(stand.gesendet[0]).toContain('3786.00');
    expect(stand.gesendet[0]).toContain('176900.00');

    // Nachher: Zeile mit Beitrag und Satz.
    await expect(vorjahr.getByText('3.786,00 €')).toBeVisible();
    await expect(vorjahr.getByText('2,14 %')).toBeVisible();
    await designPruefung(page, testInfo, 'bg-bescheid-reiter-nachher', { primaerAktion: eintragen, ganzeSeite: true });

    // Seiten: zwölf Jahre, zehn je Seite.
    await expect(page.getByText('Seite 1 von 2 · 12 Jahre')).toBeVisible();
    await page.getByRole('button', { name: 'Weiter' }).click();
    await expect(page.getByText('Seite 2 von 2 · 12 Jahre')).toBeVisible();
    await expect(page.getByRole('row', { name: new RegExp(`^${JAHR - 11}`) })).toBeVisible();
    await expect(page.getByRole('row', { name: new RegExp(`^${VORJAHR}`) })).toHaveCount(0);

    // Der Kasten nennt jetzt den Bescheid, der eigene Satz ist weg.
    await firmaThema(page, /^Gewerk und Satz/).click();
    await expect(kasten.getByText(`aus deinem Bescheid für ${VORJAHR}`)).toBeVisible();
    await expect(page.getByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' })).toHaveCount(0);
});

async function oeffneEintragenMitPdf(page: Page) {
    await page.goto('/firma?reiter=unfallversicherung&unterreiter=beitraege');
    await page.getByRole('button', { name: 'Bescheid eintragen', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'BG-Bescheid eintragen' });
    await expect(dialog.getByRole('textbox', { name: 'Lohnsumme laut Bescheid in €' })).toHaveValue('176.900,00');
    return dialog;
}

test('Mit KI auslesen füllt die Felder erst auf Wunsch', async ({ page }) => {
    await stubbe(page, neuerStand());
    const dialog = await oeffneEintragenMitPdf(page);
    await dialog.getByLabel('PDF des Bescheids auswählen').setInputFiles(pdfDatei);
    await expect(dialog.getByRole('textbox', { name: 'Beitrag laut Bescheid in €' })).toHaveValue('');

    await dialog.getByRole('button', { name: 'Mit KI auslesen', exact: true }).click();
    await expect(dialog.getByText('Von der KI gelesen. Bitte prüfen.')).toBeVisible();
    await expect(dialog.getByRole('textbox', { name: 'Beitrag laut Bescheid in €' })).toHaveValue('3.786,00');
    await expect(dialog.getByText('Vorschlag der KI. Bitte prüfen.').first()).toBeVisible();
    await expect(dialog.getByText(/Daraus ergibt sich ein Satz von/)).toContainText('2,14');
});

test('Mit KI auslesen fragt nach, wenn der eigene Eintrag abweicht', async ({ page }) => {
    await stubbe(page, neuerStand());
    const dialog = await oeffneEintragenMitPdf(page);
    const beitrag = dialog.getByRole('textbox', { name: 'Beitrag laut Bescheid in €' });
    await beitrag.fill('3700');
    await dialog.getByLabel('PDF des Bescheids auswählen').setInputFiles(pdfDatei);
    await dialog.getByRole('button', { name: 'Mit KI auslesen', exact: true }).click();

    const frage = page.getByRole('dialog', { name: 'Werte der KI übernehmen?' });
    await expect(frage.getByText(/bei Beitrag andere Werte gelesen/)).toBeVisible();
    await frage.getByRole('button', { name: 'Eigene Werte behalten' }).click();
    await expect(frage).toBeHidden();
    await expect(beitrag).toHaveValue('3700');
});

test('Korrigieren ohne neue PDF legt eine frühere Fassung an, deren PDF sich öffnen lässt', async ({ page }, testInfo) => {
    const stand = neuerStand({ mitBescheid: true });
    await stubbe(page, stand);
    await page.goto('/firma?reiter=unfallversicherung&unterreiter=beitraege');
    const vorjahr = page.getByRole('row', { name: new RegExp(`^${VORJAHR}`) });
    await expect(vorjahr.getByText('3.786,00 €')).toBeVisible();
    await expect(vorjahr.getByRole('button', { name: /frühere Fassung/ })).toHaveCount(0);

    await vorjahr.getByRole('button', { name: `Bescheid ${VORJAHR} korrigieren` }).click();
    const dialog = page.getByRole('dialog', { name: 'BG-Bescheid korrigieren' });
    const speichern = dialog.getByRole('button', { name: 'Bescheid speichern' });
    await expect(speichern).toBeDisabled();
    const beitrag = dialog.getByRole('textbox', { name: 'Beitrag laut Bescheid in €' });
    await beitrag.fill('3800');
    await expect(speichern).toBeEnabled();
    await designPruefung(page, testInfo, 'bg-bescheid-korrigieren', { primaerAktion: speichern });

    await speichern.click();
    await expect(dialog).toBeHidden();
    await expect(page.getByText(`BG-Bescheid für ${VORJAHR} gespeichert.`)).toBeVisible();
    expect(stand.gesendet[0]).toContain('3800.00');
    expect(stand.gesendet[0]).not.toContain('filename=');

    await vorjahr.getByRole('button', { name: '1 frühere Fassung' }).click();
    const fassungen = page.getByRole('dialog', { name: `Frühere Fassungen ${VORJAHR}` });
    await expect(fassungen.getByText(/von Max Mustermann$/)).toBeVisible();
    await expect(fassungen.getByText(/Beitrag 3\.786,00\s€/)).toBeVisible();
    await designPruefung(page, testInfo, 'bg-bescheid-fassungen');

    await fassungen.getByRole('button', { name: /^PDF der Fassung vom/ }).click();
    await expect(page.getByRole('dialog', { name: FASSUNG.pdfName })).toBeVisible();
});
