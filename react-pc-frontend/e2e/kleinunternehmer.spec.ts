import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { oeffneDokumentEditor, stubbeDokumentEditorApi, type AusgangsDokumentStand } from './hilfen/dokument-editor';

/**
 * Kleinunternehmer (§ 19 UStG, Issue #486): Schalter unter Firma, Rechnung ohne
 * Umsatzsteuer im Editor, bestehendes Dokument umstellen.
 *
 * Rechenlogik, Fehlerfälle und Sperren prüfen die Vitest-Tests neben den Dateien
 * (lib/umsatzsteuer, document-editor/steuer, index.steuer, KleinunternehmerSchalter).
 * Hier zählen der echte Ablauf und das Layout. Nur Dummy-Daten, /api ist gestubbt.
 */

const VERMERK = 'Steuerfrei als Kleinunternehmer nach § 19 UStG.';
const OHNE_STEUER = { steuerart: 'KLEINUNTERNEHMER', mwstSatz: 0, steuerHinweis: VERMERK } as const;
const GELAENDER = { id: 's1', type: 'SERVICE', title: 'Geländer Stahl verzinkt', quantity: 1, unit: 'psch', price: 3200, fontSize: 10 };
const MIT_GELAENDER = { positionenJson: JSON.stringify({ blocks: [GELAENDER], globalRabatt: 0 }) };

function json(route: Route, body: unknown) {
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
}

const umstellen = (page: Page) => page.getByRole('button', { name: 'Umsatzsteuer umstellen' });

test('Firma: Kleinunternehmer einschalten, nachfragen und speichern', async ({ page }, testInfo) => {
    let firma: Record<string, unknown> = {
        id: 1, firmenname: 'Mustermann Metallbau', geschaeftsfuehrer: 'Max Mustermann',
        strasse: 'Musterstraße 1', plz: '12345', ort: 'Musterstadt', bundesland: 'BY', steuernummer: '123/456/78901',
        mahnverfahrenAktiv: false, tageBisZahlungserinnerung: 7, tageBisErsteMahnung: 14, tageBisZweiteMahnung: 14,
        mahnverfahrenNeuesZahlungszielTage: 7, kleinunternehmer: false,
    };
    const gespeichert: Record<string, unknown>[] = [];
    await page.route('**/api/**', route => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma') {
            if (route.request().method() === 'PUT') {
                gespeichert.push(route.request().postDataJSON() as Record<string, unknown>);
                firma = { ...firma, ...gespeichert.at(-1) };
            }
            return json(route, firma);
        }
        return json(route, []);
    });
    await page.goto('/firma?reiter=firma&unterreiter=steuer');

    const schalter = page.getByRole('switch', { name: 'Kleinunternehmer (§ 19 UStG)' });
    await expect(schalter).not.toBeChecked();
    await schalter.scrollIntoViewIfNeeded();
    await page.getByRole('button', { name: 'Mehr zu: Kleinunternehmer (§ 19 UStG)' }).click();
    await expect(page.getByText(/Entwürfe kannst du im Dokument selbst umstellen/)).toBeVisible();
    await designPruefung(page, testInfo, 'kleinunternehmer-firma-info');
    await page.keyboard.press('Escape');

    await schalter.click();
    await expect(schalter).toBeChecked();
    await designPruefung(page, testInfo, 'kleinunternehmer-firma-an');

    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    const frage = page.getByRole('dialog', { name: 'Als Kleinunternehmer ohne Umsatzsteuer rechnen?' });
    await expect(frage).toBeVisible();
    await designPruefung(page, testInfo, 'kleinunternehmer-firma-rueckfrage', { primaerAktion: frage.getByRole('button', { name: 'Speichern' }) });
    await frage.getByRole('button', { name: 'Speichern' }).click();

    await expect(page.getByText('Firmendaten gespeichert.')).toBeVisible();
    expect(gespeichert).toHaveLength(1);
    expect(gespeichert[0].kleinunternehmer).toBe(true);
    await expect(schalter).toBeChecked();
});

/** Beantwortet das Umstellen wie der Server und schreibt mit, was gesendet wurde. */
async function stubbeUmstellen(page: Page): Promise<unknown[]> {
    const gesendet: unknown[] = [];
    await page.route('**/api/ausgangs-dokumente/1/steuerart', async route => {
        gesendet.push(route.request().postDataJSON());
        const stand = await page.evaluate(() => fetch('/api/ausgangs-dokumente/1').then(r => r.json() as Promise<AusgangsDokumentStand>));
        return json(route, { ...stand, ...OHNE_STEUER, steuerartVorschlag: null, steuerartVorschlagGrund: null, steuerartSperrgrund: null });
    });
    return gesendet;
}

test('Editor: Rechnung mit 19 % auf Kleinunternehmer umstellen', async ({ page }, testInfo) => {
    await stubbeDokumentEditorApi(page, { dokument: { ...MIT_GELAENDER, steuerartVorschlag: 'KLEINUNTERNEHMER', steuerartVorschlagGrund: 'FIRMENEINSTELLUNG' } });
    const gesendet = await stubbeUmstellen(page);
    await oeffneDokumentEditor(page);

    await expect(page.getByText('3.808,00 €')).toBeVisible();
    await expect(page.getByText(/^MwSt 19\s%:$/)).toBeVisible();
    await expect(page.getByText(/Dieses Dokument rechnet noch mit 19\s% Umsatzsteuer/)).toBeVisible();
    await designPruefung(page, testInfo, 'kleinunternehmer-editor-hinweis', { primaerAktion: umstellen(page) });

    const vorschau = page.waitForRequest(anfrage => anfrage.url().endsWith('/api/dokument-generator/preview')
        && (anfrage.postDataJSON() as { steuerart?: string }).steuerart === 'KLEINUNTERNEHMER');
    await umstellen(page).click();

    await expect(page.getByText('Umsatzsteuer umgestellt. Das Dokument rechnet jetzt ohne Umsatzsteuer.')).toBeVisible();
    await expect(page.getByText('ohne Umsatzsteuer (§ 19 UStG)')).toBeVisible();
    await expect(page.getByText(VERMERK)).toBeVisible();
    await expect(page.getByText(/^MwSt/)).toHaveCount(0);
    await expect(page.getByText('3.808,00 €')).toHaveCount(0);
    await expect(umstellen(page)).toHaveCount(0);
    await vorschau;
    expect(gesendet).toEqual([{ steuerart: 'KLEINUNTERNEHMER' }]);
    await designPruefung(page, testInfo, 'kleinunternehmer-editor-umgestellt');
});

test('Editor: neue Rechnung aus Storno übernimmt 19 % und lässt sich umstellen', async ({ page }, testInfo) => {
    await stubbeDokumentEditorApi(page, {
        dokument: { ...MIT_GELAENDER, steuerartVorschlag: 'KLEINUNTERNEHMER', steuerartVorschlagGrund: 'ERSATZRECHNUNG' },
    });
    const gesendet = await stubbeUmstellen(page);
    await oeffneDokumentEditor(page);

    await expect(page.getByText(/^Diese Rechnung hat die 19\s% Umsatzsteuer der stornierten Rechnung übernommen\./)).toBeVisible();
    await designPruefung(page, testInfo, 'kleinunternehmer-ersatzrechnung', { primaerAktion: umstellen(page) });
    await umstellen(page).click();

    await expect(page.getByText('Umsatzsteuer umgestellt. Das Dokument rechnet jetzt ohne Umsatzsteuer.')).toBeVisible();
    await expect(page.getByText('ohne Umsatzsteuer (§ 19 UStG)')).toBeVisible();
    await expect(umstellen(page)).toHaveCount(0);
    expect(gesendet).toEqual([{ steuerart: 'KLEINUNTERNEHMER' }]);
});

test('Editor: Umstellen ist gesperrt, wenn im Auftrag schon anders abgerechnet wurde', async ({ page }, testInfo) => {
    // Wortlaut wie SPERRGRUND_ANDERE_RECHNUNG in SteuerartErmittlung.java.
    const grund = 'In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer. Klär das bitte mit deinem Steuerberater.';
    await stubbeDokumentEditorApi(page, {
        dokument: { ...MIT_GELAENDER, steuerartVorschlag: 'KLEINUNTERNEHMER', steuerartVorschlagGrund: 'FIRMENEINSTELLUNG', steuerartSperrgrund: grund },
    });
    await oeffneDokumentEditor(page);

    await expect(page.getByText(grund)).toBeVisible();
    await expect(umstellen(page)).toBeDisabled();
    await designPruefung(page, testInfo, 'kleinunternehmer-editor-gesperrt');
});
