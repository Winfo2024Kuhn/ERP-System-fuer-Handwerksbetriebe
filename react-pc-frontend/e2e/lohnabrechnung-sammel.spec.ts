import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { firmaThema } from './hilfen/firma';

/**
 * Firma → Steuerberater → „Lohnabrechnungen im System“ → „Sammel-PDF zuordnen“: Sammel-PDF ablegen,
 * KI schlägt je Abrechnung Mitarbeiter, Seiten und Bruttolohn vor, alles zusammen speichern.
 * Außerdem: eine Abrechnung direkt in der Liste bearbeiten, Filter und Seite bleiben.
 * Kein Backend: alle /api-Routen gestubbt. Nur Dummy-Daten.
 */

const JAHR = 2026;

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const PDF = `%PDF-1.4
1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj
2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj
3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]>>endobj
trailer<</Root 1 0 R>>
%%EOF`;

const STEUERBERATER = [{
    id: 3, name: 'Kanzlei Mustermann', email: 'kanzlei@example.org', telefon: '', ansprechpartner: '',
    autoProcessEmails: true, aktiv: true, notizen: '', gueltigAb: `${JAHR}-01-01`, gueltigBis: null, weitereEmails: [], ansprechpartnerListe: [],
}];
const MITARBEITER = [
    { id: 7, vorname: 'Max', nachname: 'Mustermann', aktiv: true },
    { id: 8, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true },
    { id: 9, vorname: 'Moritz', nachname: 'Muster', aktiv: true },
];
const VORSCHLAG = {
    kiVerfuegbar: true, seitenGesamt: 4, monat: 11, jahr: JAHR, hinweis: null,
    zuordnungen: [
        { mitarbeiterId: 7, gefundenerName: 'Max Mustermann', seiten: '1', bruttolohn: 2879.8, schonVorhanden: false },
        { mitarbeiterId: null, gefundenerName: 'Erika Musterfrau', seiten: '2-3', bruttolohn: 603, schonVorhanden: false },
        { mitarbeiterId: 9, gefundenerName: 'Moritz Muster', seiten: '4', bruttolohn: 1200, schonVorhanden: true },
    ],
};
const GESPEICHERT = [
    { id: 21, mitarbeiterId: 7, mitarbeiterName: 'Max Mustermann', steuerberaterId: null, steuerberaterName: null, jahr: JAHR, monat: 11,
        originalDateiname: 'sammel.pdf', downloadUrl: '/api/lohnabrechnungen/21/download', bruttolohn: 2879.8, nettolohn: null,
        importDatum: `${JAHR}-12-05`, status: 'VON_HAND', hatPdf: true, anzahlFassungen: 0 },
    { id: 22, mitarbeiterId: 8, mitarbeiterName: 'Erika Musterfrau', steuerberaterId: null, steuerberaterName: null, jahr: JAHR, monat: 11,
        originalDateiname: 'sammel.pdf', downloadUrl: '/api/lohnabrechnungen/22/download', bruttolohn: 603, nettolohn: null,
        importDatum: `${JAHR}-12-05`, status: 'VON_HAND', hatPdf: true, anzahlFassungen: 0 },
];

interface Stand { liste: object[]; gesendet: string[]; vorschlagFrei: Promise<void>; gesamt?: number; suchen?: string[]; geaendert?: object[] }

async function stubbe(page: Page, stand: Stand) {
    // Die Seite zeigt zuerst das laufende Jahr; ohne feste Uhr scheitert der Test ab dem Jahreswechsel.
    await page.clock.setFixedTime(new Date(`${JAHR}-12-10T10:00:00`));
    await page.route('**/api/**', async route => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'test', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma/steuerberater') return json(route, STEUERBERATER);
        if (pfad === '/api/mitarbeiter') return json(route, MITARBEITER);
        if (pfad === '/api/lohnabrechnungen/jahre' || pfad === '/api/bwa/jahre') return json(route, [JAHR]);
        if (pfad === '/api/lohnabrechnungen/suche') {
            const url = new URL(anfrage.url());
            stand.suchen?.push(url.search);
            const seite = Number(url.searchParams.get('seite') ?? 0);
            return json(route, { eintraege: stand.liste, gesamt: stand.gesamt ?? stand.liste.length, seite, seitenGroesse: 25 });
        }
        if (pfad === '/api/lohnabrechnungen/31/download') return route.fulfill({ status: 200, contentType: 'application/pdf', body: PDF });
        if (pfad === '/api/lohnabrechnungen/31/fassungen') return json(route, []);
        if (pfad === '/api/lohnabrechnungen/31' && anfrage.method() === 'PUT') {
            stand.gesendet.push(anfrage.postDataBuffer()?.toString('latin1') ?? '');
            if (stand.geaendert) stand.liste = stand.geaendert;
            return json(route, { id: 31 });
        }
        if (pfad === '/api/lohnabrechnungen/sammel/vorschlag') {
            await stand.vorschlagFrei;
            return json(route, VORSCHLAG);
        }
        if (pfad === '/api/lohnabrechnungen/sammel' && anfrage.method() === 'POST') {
            stand.gesendet.push(anfrage.postDataBuffer()?.toString('latin1') ?? '');
            stand.liste = GESPEICHERT;
            return json(route, GESPEICHERT, 201);
        }
        return json(route, []);
    });
}

test('Sammel-PDF ablegen, Zeilen prüfen und alle zusammen speichern', async ({ page }, info) => {
    let freigeben: () => void = () => {};
    const stand: Stand = { liste: [], gesendet: [], vorschlagFrei: new Promise(r => { freigeben = r; }) };
    await stubbe(page, stand);
    await page.goto('/firma');
    await page.getByRole('tab', { name: 'Steuerberater 1' }).click();
    await firmaThema(page, 'Lohnabrechnungen im System').click();
    await page.getByRole('button', { name: 'Sammel-PDF zuordnen' }).click();

    const dialog = page.getByRole('dialog', { name: 'Sammel-PDF zuordnen' });
    await expect(dialog.getByText(/Zum Auslesen geht die PDF an die KI\./)).toBeVisible();
    await designPruefung(page, info, 'sammel-pdf-leer', { primaerAktion: dialog.getByRole('button', { name: 'PDF auswählen', exact: true }) });

    const daten = await page.evaluateHandle(inhalt => {
        const transfer = new DataTransfer();
        transfer.items.add(new File([inhalt], 'sammel-november.pdf', { type: 'application/pdf' }));
        return transfer;
    }, PDF);
    await dialog.dispatchEvent('dragover', { dataTransfer: daten });
    await dialog.dispatchEvent('drop', { dataTransfer: daten });
    await expect(dialog.getByText('KI liest die PDF …')).toBeVisible();
    freigeben();

    const zeile = (nr: number) => dialog.getByRole('group', { name: `Zeile ${nr}` });
    await expect(zeile(1).getByRole('combobox', { name: 'Mitarbeiter' })).toHaveText(/Max Mustermann/);
    await expect(zeile(2).getByText('In der PDF: Erika Musterfrau. Bitte Mitarbeiter wählen.')).toBeVisible();
    await expect(zeile(3).getByText('Moritz Muster hat für November schon eine Lohnabrechnung und wird nicht gespeichert.')).toBeVisible();
    await expect(dialog.getByRole('combobox', { name: 'Monat' })).toHaveText(/November/);

    await zeile(2).getByRole('combobox', { name: 'Mitarbeiter' }).click();
    await page.getByRole('option', { name: 'Erika Musterfrau' }).click();
    await zeile(2).getByRole('textbox', { name: 'Seiten' }).click();
    await expect(dialog.getByTitle('PDF Vorschau')).toHaveAttribute('src', /#page=2$/);
    const speichern = dialog.getByRole('button', { name: '2 Lohnabrechnungen speichern' });
    await expect(speichern).toBeEnabled();
    await designPruefung(page, info, 'sammel-pdf-zeilen', { primaerAktion: speichern });

    await dialog.getByRole('button', { name: 'Mehr zu: Sammel-PDF' }).click();
    await expect(page.getByRole('dialog', { name: 'Sammel-PDF', exact: true })).toBeVisible();
    await designPruefung(page, info, 'sammel-pdf-info');
    await page.keyboard.press('Escape');

    await speichern.click();
    await expect(page.getByText('2 Lohnabrechnungen für November 2026 gespeichert.')).toBeVisible();
    await expect(dialog).toHaveCount(0);
    await expect(page.getByText('Erika Musterfrau')).toBeVisible();
    expect(stand.gesendet).toHaveLength(1);
    expect(stand.gesendet[0]).toContain('[{"mitarbeiterId":7,"seiten":"1","bruttolohn":2879.8},{"mitarbeiterId":8,"seiten":"2-3","bruttolohn":603}]');
});

const MAERZ = {
    id: 31, mitarbeiterId: 7, mitarbeiterName: 'Max Mustermann', steuerberaterId: 3, steuerberaterName: 'Kanzlei Mustermann', jahr: JAHR, monat: 3,
    originalDateiname: 'Lohn_2026_03.pdf', downloadUrl: '/api/lohnabrechnungen/31/download', bruttolohn: 2879.8, nettolohn: 2000,
    importDatum: `${JAHR}-04-02`, status: 'IMPORTIERT', hatPdf: true, anzahlFassungen: 0,
};

test('Lohnabrechnung direkt in der Liste korrigieren, Filter und Seite bleiben', async ({ page }, info) => {
    const stand: Stand = {
        liste: [MAERZ], gesendet: [], vorschlagFrei: Promise.resolve(), gesamt: 30, suchen: [],
        geaendert: [{ ...MAERZ, bruttolohn: 3100, nettolohn: null, anzahlFassungen: 1 }],
    };
    await stubbe(page, stand);
    await page.goto('/firma');
    await page.getByRole('tab', { name: 'Steuerberater 1' }).click();
    await firmaThema(page, 'Lohnabrechnungen im System').click();
    await page.getByRole('combobox', { name: 'Monat' }).click();
    await page.getByRole('option', { name: 'März' }).click();
    await page.getByRole('button', { name: 'Weiter' }).click();
    await expect(page.getByText('Seite 2 von 2 · 30 Lohnabrechnungen')).toBeVisible();

    const stift = page.getByRole('button', { name: `Lohnabrechnung Max Mustermann März ${JAHR} bearbeiten` });
    await designPruefung(page, info, 'steuerberater-lohnliste', { primaerAktion: stift });
    await stift.click();
    const dialog = page.getByRole('dialog', { name: 'Lohnabrechnung bearbeiten' });
    await expect(dialog.getByRole('textbox', { name: 'Bruttolohn in €' })).toHaveValue('2.879,80');
    await expect(dialog.getByTitle('PDF Vorschau')).toHaveAttribute('src', /^blob:/);
    await dialog.getByRole('textbox', { name: 'Bruttolohn in €' }).fill('3.100,00');
    const speichern = dialog.getByRole('button', { name: 'Lohnabrechnung speichern' });
    await expect(speichern).toBeEnabled();
    await designPruefung(page, info, 'steuerberater-lohn-bearbeiten', { primaerAktion: speichern });

    await speichern.click();
    await expect(page.getByText(`Lohnabrechnung für Max Mustermann, März ${JAHR} gespeichert.`)).toBeVisible();
    await expect(dialog).toHaveCount(0);
    await expect(page.getByText('1 frühere Fassung')).toBeVisible();
    await expect(page.getByText(/Brutto: 3\.100,00 €/)).toBeVisible();
    await expect(page.getByText('Seite 2 von 2 · 30 Lohnabrechnungen')).toBeVisible();
    await expect(page.getByRole('combobox', { name: 'Monat' })).toHaveText(/März/);
    expect(stand.suchen?.at(-1)).toBe(`?jahr=${JAHR}&monat=3&seite=1&groesse=25`);
    expect(stand.gesendet).toHaveLength(1);
    expect(stand.gesendet[0]).toMatch(/name="bruttolohn"\r\n\r\n3100\.00/);
    await designPruefung(page, info, 'steuerberater-lohnliste-nach-speichern', { primaerAktion: page.getByRole('button', { name: 'Sammel-PDF zuordnen' }) });
});
