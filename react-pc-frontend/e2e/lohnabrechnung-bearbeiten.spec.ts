import type { Locator, Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { mitarbeiterSeite, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Lohnabrechnung am Mitarbeiter: Sammel-PDF in den Dialog ablegen, KI-Vorschlag prüfen und speichern,
 * eine gespeicherte Abrechnung über den Stift bearbeiten, Mitarbeiter-Übersicht in Seiten.
 * Kein Backend: alle /api-Routen gestubbt. Nur Dummy-Daten (Max Mustermann).
 */

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

/** Kleinste gültige PDF mit einer Seite, damit die Vorschau etwas zeigt. */
const PDF = `%PDF-1.4
1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj
2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj
3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>endobj
4 0 obj<</Length 58>>stream
BT /F1 18 Tf 72 760 Td (Lohnabrechnung Max Mustermann) Tj ET
endstream endobj
5 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>endobj
trailer<</Root 1 0 R>>
%%EOF`;

const MAX = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', strasse: 'Musterstraße 1', plz: '12345', ort: 'Musterstadt',
    email: 'max@example.invalid', telefon: null, festnetz: null, qualifikation: 'Facharbeiter', stundenlohn: 21.5,
    geburtstag: null, eintrittsdatum: '2024-01-01', aktiv: true, fuehrtZeitkonto: false, abteilungIds: [], abteilungNames: 'Werkstatt',
    loginToken: null, jahresUrlaub: 30, lohnart: 'STUNDENLOHN', keineVerkaufbarenStunden: false,
};
const NOVEMBER = {
    id: 1, mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', steuerberaterId: 2, steuerberaterName: 'Steuerbüro Muster', jahr: 2026, monat: 11,
    originalDateiname: 'Lohn_2026_11.pdf', downloadUrl: '/api/lohnabrechnungen/1/download', bruttolohn: 2879.8, nettolohn: 2000,
    importDatum: '2026-12-01', status: 'IMPORTIERT', hatPdf: true, anzahlFassungen: 1,
};
const FASSUNGEN = [{
    id: 11, ersetztAm: '2026-12-02T09:30:00', ersetztVon: 'Max Mustermann', bruttolohn: 2779.8, nettolohn: 1950,
    originalDateiname: 'Lohn_2026_11_alt.pdf', hatPdf: true, downloadUrl: '/api/lohnabrechnungen/fassungen/11/download',
}];
const VORSCHLAG = {
    kiVerfuegbar: true, seitenGesamt: 12, seiten: '3-4', bruttolohn: 2979.8, monat: 10, jahr: 2026,
    gefundenerName: 'Max Mustermann', hinweis: 'Die Abrechnung ist laut PDF für Oktober 2026. Bitte Monat prüfen.',
};

interface Stand { abrechnungen: object[]; gesendet: { methode: string; pfad: string; form: string }[]; vorschlagFrei: Promise<void> }

async function stubbe(page: Page, stand: Stand) {
    await page.route('**/api/**', async (route) => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        const methode = anfrage.method();
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/mitarbeiter/seite') return json(route, mitarbeiterSeite([MAX]));
        if (pfad === '/api/lohnabrechnungen/berechtigung') return json(route, { darfLohnSehen: true });
        if (pfad === '/api/lohnabrechnungen/mitarbeiter/4') return json(route, stand.abrechnungen);
        if (pfad === '/api/lohnabrechnungen/1/fassungen') return json(route, FASSUNGEN);
        if (pfad === '/api/lohnabrechnungen/fassungen/11/download') return route.fulfill({ status: 200, contentType: 'application/pdf', body: PDF });
        if (pfad === '/api/lohnabrechnungen/1/download') return route.fulfill({ status: 200, contentType: 'application/pdf', body: PDF });
        if (pfad === '/api/lohnabrechnungen/vorschlag' && methode === 'POST') {
            await stand.vorschlagFrei;
            return json(route, VORSCHLAG);
        }
        if (pfad.startsWith('/api/lohnabrechnungen') && (methode === 'POST' || methode === 'PUT')) {
            stand.gesendet.push({ methode, pfad, form: anfrage.postDataBuffer()?.toString('latin1') ?? '' });
            return json(route, { id: 9 }, methode === 'POST' ? 201 : 200);
        }
        return json(route, []);
    });
    await stubbeZeiterfassungSichtbarkeit(page, false);
}

async function oeffneLohnabrechnungen(page: Page) {
    await page.goto('/mitarbeiter');
    await page.getByText('Mustermann', { exact: true }).click();
    await page.getByTestId('mitarbeiter-reiterleiste').getByRole('button', { name: 'Lohnabrechnungen' }).click();
    await expect(page.getByText('November 2026')).toBeVisible();
}

/** Zieht eine PDF wie aus dem Finder über den Dialog und legt sie ab. */
async function legePdfAb(page: Page, ziel: Locator, name: string) {
    const daten = await page.evaluateHandle(({ inhalt, dateiname }) => {
        const transfer = new DataTransfer();
        transfer.items.add(new File([inhalt], dateiname, { type: 'application/pdf' }));
        return transfer;
    }, { inhalt: PDF, dateiname: name });
    await ziel.dispatchEvent('dragover', { dataTransfer: daten });
    await ziel.dispatchEvent('drop', { dataTransfer: daten });
}

/** Wert eines Feldes im multipart-Body. */
const feld = (form: string, name: string) => form.match(new RegExp(`name="${name}"\\r\\n\\r\\n([^\\r]*)`))?.[1] ?? null;

test('Sammel-PDF ablegen: KI schlägt Seiten und Bruttolohn vor, gespeichert wird nach Prüfung', async ({ page }, info) => {
    let freigeben: () => void = () => {};
    const stand: Stand = { abrechnungen: [NOVEMBER], gesendet: [], vorschlagFrei: new Promise(r => { freigeben = r; }) };
    await stubbe(page, stand);
    await oeffneLohnabrechnungen(page);

    await page.getByRole('button', { name: 'Lohnabrechnung nachtragen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Lohnabrechnung nachtragen' });
    await expect(dialog.getByText('PDF hierher ziehen')).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'PDF auswählen' })).toBeVisible();
    await designPruefung(page, info, 'lohnabrechnung-nachtragen-leer', { primaerAktion: dialog.getByRole('button', { name: 'PDF auswählen' }) });

    await legePdfAb(page, dialog, 'Sammel_Lohn_2026_10.pdf');
    await expect(dialog.getByText('KI liest die PDF …')).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'Lohnabrechnung speichern' })).toBeDisabled();
    await expect(dialog.getByTitle('PDF Vorschau')).toBeVisible();

    freigeben();
    await expect(dialog.getByRole('textbox', { name: 'Seiten für diesen Mitarbeiter' })).toHaveValue('3-4');
    await expect(dialog.getByRole('textbox', { name: 'Bruttolohn in €' })).toHaveValue('2.979,80');
    await expect(dialog.getByText('von 12 Seiten')).toBeVisible();
    await expect(dialog.getByText('Die Abrechnung ist laut PDF für Oktober 2026. Bitte Monat prüfen.')).toBeVisible();
    await expect(dialog.getByRole('combobox', { name: 'Monat' })).toHaveText(/Oktober/);
    await expect(dialog.getByTitle('PDF Vorschau')).toHaveAttribute('src', /#page=3$/);
    await designPruefung(page, info, 'lohnabrechnung-nachtragen-vorschlag', { primaerAktion: dialog.getByRole('button', { name: 'Lohnabrechnung speichern' }) });

    await dialog.getByRole('button', { name: 'Mehr zu: Vorschlag der KI' }).click();
    await expect(page.getByRole('dialog', { name: 'Vorschlag der KI' })).toBeVisible();
    await designPruefung(page, info, 'lohnabrechnung-info-vorschlag');
    await page.keyboard.press('Escape');

    await dialog.getByRole('button', { name: 'Lohnabrechnung speichern' }).click();
    await expect(page.getByText('Lohnabrechnung für Max Mustermann, Oktober 2026 gespeichert.')).toBeVisible();
    expect(stand.gesendet).toHaveLength(1);
    const form = stand.gesendet[0].form;
    expect(feld(form, 'seiten')).toBe('3-4');
    expect(feld(form, 'bruttolohn')).toBe('2979.80');
    expect(feld(form, 'monat')).toBe('10');
    expect(form).toContain('filename="Sammel_Lohn_2026_10.pdf"');
});

test('Gespeicherte Lohnabrechnung über den Stift korrigieren', async ({ page }, info) => {
    const stand: Stand = { abrechnungen: [NOVEMBER], gesendet: [], vorschlagFrei: Promise.resolve() };
    await stubbe(page, stand);
    await oeffneLohnabrechnungen(page);

    await page.getByRole('button', { name: 'Lohnabrechnung bearbeiten' }).click();
    const dialog = page.getByRole('dialog', { name: 'Lohnabrechnung bearbeiten' });
    await expect(dialog.getByRole('combobox', { name: 'Monat' })).toBeDisabled();
    await expect(dialog.getByRole('textbox', { name: 'Bruttolohn in €' })).toHaveValue('2.879,80');
    await expect(dialog.getByText('Lohn_2026_11.pdf')).toBeVisible();
    await expect(dialog.getByTitle('PDF Vorschau')).toHaveAttribute('src', /^blob:/);
    const speichern = dialog.getByRole('button', { name: 'Lohnabrechnung speichern' });
    await expect(speichern).toBeDisabled();
    await expect(speichern).toHaveAttribute('title', 'Nichts geändert.');
    await designPruefung(page, info, 'lohnabrechnung-bearbeiten', { primaerAktion: dialog.getByRole('button', { name: 'PDF ersetzen', exact: true }) });

    await dialog.getByRole('button', { name: 'Mehr zu: PDF ersetzen' }).click();
    await expect(page.getByText('Die neue PDF wird die aktuelle Fassung. Die bisherige PDF und der bisherige Bruttolohn bleiben als frühere Fassung gespeichert.')).toBeVisible();
    await designPruefung(page, info, 'lohnabrechnung-info-pdf-ersetzen');
    await page.keyboard.press('Escape');

    stand.abrechnungen = [{ ...NOVEMBER, bruttolohn: 2979.8 }];
    await dialog.getByRole('textbox', { name: 'Bruttolohn in €' }).fill('2.979,80');
    await speichern.click();
    await expect(page.getByText('Lohnabrechnung für Max Mustermann, November 2026 geändert.')).toBeVisible();
    await expect(page.getByText(/Brutto: 2\.979,80\s€/)).toBeVisible();
    expect(stand.gesendet.map(g => `${g.methode} ${g.pfad}`)).toEqual(['PUT /api/lohnabrechnungen/1']);
    expect(feld(stand.gesendet[0].form, 'bruttolohn')).toBe('2979.80');
    expect(stand.gesendet[0].form).not.toContain('name="datei"');
});

test('Frühere Fassung einer Lohnabrechnung ansehen', async ({ page }, info) => {
    const stand: Stand = { abrechnungen: [NOVEMBER], gesendet: [], vorschlagFrei: Promise.resolve() };
    await stubbe(page, stand);
    await oeffneLohnabrechnungen(page);
    await expect(page.getByText('1 frühere Fassung')).toBeVisible();

    await page.getByRole('button', { name: 'Lohnabrechnung bearbeiten' }).click();
    const dialog = page.getByRole('dialog', { name: 'Lohnabrechnung bearbeiten' });
    await dialog.getByRole('button', { name: 'Frühere Fassungen (1)' }).click();
    const eintrag = dialog.getByRole('list', { name: 'Frühere Fassungen' }).getByRole('listitem');
    await expect(eintrag).toContainText('02.12.2026, 09:30 Uhr');
    await expect(eintrag).toContainText('2.779,80');
    await eintrag.getByRole('button', { name: 'PDF ansehen' }).click();
    await expect(dialog.getByText('Frühere Fassung vom 02.12.2026, 09:30 Uhr')).toBeVisible();
    await expect(dialog.getByText('Lohn_2026_11_alt.pdf')).toBeVisible();
    await expect(dialog.getByTitle('PDF Vorschau')).toHaveAttribute('src', /^blob:/);
    await designPruefung(page, info, 'lohnabrechnung-fruehere-fassung', { primaerAktion: dialog.getByRole('button', { name: 'Zur aktuellen PDF' }) });

    await dialog.getByRole('button', { name: 'Zur aktuellen PDF' }).click();
    await expect(dialog.getByText('Lohn_2026_11.pdf')).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'PDF ersetzen', exact: true })).toBeVisible();
});

test('Mitarbeiter-Übersicht blättert und sucht beim Server', async ({ page }, info) => {
    const alle = Array.from({ length: 30 }, (_, i) => ({ ...MAX, id: 100 + i, nachname: `Mustermann ${String(i + 1).padStart(2, '0')}` }));
    const abfragen: string[] = [];
    await page.route('**/api/**', (route) => {
        const url = new URL(route.request().url());
        if (url.pathname === '/api/auth/me') {
            return json(route, { id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        }
        if (url.pathname === '/api/mitarbeiter/seite') {
            abfragen.push(url.search);
            const seite = Number(url.searchParams.get('page'));
            const suche = (url.searchParams.get('suche') ?? '').toLowerCase();
            const treffer = alle.filter(m => `${m.vorname} ${m.nachname}`.toLowerCase().includes(suche));
            return json(route, mitarbeiterSeite(treffer.slice(seite * 24, seite * 24 + 24), treffer.length, seite));
        }
        return json(route, []);
    });
    await stubbeZeiterfassungSichtbarkeit(page, false);

    await page.goto('/mitarbeiter');
    await expect(page.getByText('Seite 1 von 2 · 30 Mitarbeiter')).toBeVisible();
    await expect(page.getByText('Mustermann 24', { exact: true })).toBeVisible();
    await expect(page.getByText('Mustermann 25', { exact: true })).toHaveCount(0);

    await page.getByRole('button', { name: 'Weiter' }).click();
    await expect(page).toHaveURL(/\/mitarbeiter\?seite=2$/);
    await expect(page.getByText('Mustermann 30', { exact: true })).toBeVisible();
    await expect(page.getByText('Seite 2 von 2 · 30 Mitarbeiter')).toBeVisible();
    await designPruefung(page, info, 'mitarbeiter-uebersicht-seite-2', { primaerAktion: page.getByRole('button', { name: 'Neu' }) });

    await page.getByRole('searchbox', { name: 'Mitarbeiter suchen' }).fill('Mustermann 0');
    await expect(page).toHaveURL(/\/mitarbeiter\?suche=Mustermann\+0$/);
    await expect(page.getByText('Seite 1 von 1 · 9 Mitarbeiter')).toBeVisible();
    expect(abfragen.at(-1)).toBe('?page=0&size=24&suche=Mustermann+0');

    await page.getByRole('searchbox', { name: 'Mitarbeiter suchen' }).fill('Niemand');
    await expect(page.getByText('Keine Mitarbeiter gefunden')).toBeVisible();
    await designPruefung(page, info, 'mitarbeiter-uebersicht-nichts-gefunden', { primaerAktion: page.getByRole('button', { name: 'Suche leeren' }) });
});
