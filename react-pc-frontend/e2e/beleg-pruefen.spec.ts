import { expect, test } from './hilfen/test';
import { listenSeite, stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { belegBild } from './hilfen/belegBild';
import { designPruefung } from './hilfen/design';
import type { Locator, Page, Route } from '@playwright/test';

const ID = 1301;
let putBody: Record<string, unknown> | null = null;
let uebernahme: string | null = null;
const beleg = { id: ID, belegKategorie: 'KASSE_AUSGABE', dokumentTyp: 'RECHNUNG', istUmbuchung: false, status: 'NEU', kiAnalyseStatus: 'DONE', belegDatum: '2026-09-12', belegNummer: null, beschreibung: 'Material für Musterbaustelle', betragNetto: 84.03, betragBrutto: 100, mwstSatz: 19, zahlungsart: 'Überweisung', lieferantId: 8, lieferantName: 'Am Handy GmbH', sachkontoId: null, uploadDatum: '2026-09-12T08:00:00', originalDateiname: 'musterbeleg.jpg', mimeType: 'image/jpeg', kiBetragBrutto: 100, kiBelegdatum: '2026-09-12', kiZahlungsart: 'Überweisung', kiVorgeschlagenerLieferant: 'KI Baustoffe GmbH', kiKostenkontoHinweis: 'Kein passendes Konto gefunden', vorschlagSachkonto: { id: 1, nummer: '4930', bezeichnung: 'Bürobedarf', quelle: 'KI', begruendung: 'Passt zum Beleg' }, eingangsrechnungBezahlt: false, eingangsrechnungBezahltAm: null };
const sachkonten = [{ id: 1, nummer: '4930', bezeichnung: 'Bürobedarf', kontoTyp: 'AUFWAND', aktiv: true, sortierung: 1 }];

function json(route: Route, body: unknown) { return route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) }); }
async function stub(page: Page) {
    await page.route('**/api/**', route => {
        const path = new URL(route.request().url()).pathname;
        if (route.request().method() === 'PUT' && path === `/api/buchhaltung/belege/${ID}`) { putBody = route.request().postDataJSON() as Record<string, unknown>; return json(route, { ...beleg, ...putBody, uebernahme }); }
        if (path === '/api/auth/me') return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true });
        if (path === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (path === '/api/buchhaltung/belege') return json(route, listenSeite([beleg], route.request().url()));
        if (path === `/api/buchhaltung/belege/${ID}`) return json(route, beleg);
        if (path === `/api/buchhaltung/belege/${ID}/datei`) return route.fulfill({ contentType: 'image/png', body: belegBild() });
        if (path === '/api/buchhaltung/sachkonten') return json(route, sachkonten);
        if (path === '/api/buchhaltung/zahlungsarten') return json(route, [{ id: 1, bezeichnung: 'Bar', aktiv: true, sortierung: 1 }, { id: 2, bezeichnung: 'Überweisung', aktiv: true, sortierung: 2 }]);
        if (path === '/api/buchhaltung/kasse/saldo') return json(route, { saldo: 200, mindestbestand: 0 });
        if (path === '/api/buchhaltung/kassenbuch') return json(route, { saldoStart: 0, saldoEnde: 0, summeEinnahmen: 0, summeAusgaben: 0, summePrivatentnahmen: 0, summePrivateinlagen: 0, bewegungen: [] });
        return json(route, []);
    });
}

async function oeffne(page: Page): Promise<Locator> {
    putBody = null;
    uebernahme = null;
    await stub(page);
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/belege-kasse');
    await page.getByRole('button', { name: /Am Handy GmbH Kasse/ }).click();
    const dialog = page.getByRole('dialog', { name: 'Beleg prüfen' });
    await expect(dialog.getByRole('heading', { name: 'Ist die Rechnung schon bezahlt?' })).toBeVisible();
    return dialog;
}

test('Beleg prüfen führt in fester Reihenfolge durch Belegart, Zahlung, Lieferant und Konto', async ({ page }, info) => {
    const dialog = await oeffne(page);
    await expect(dialog.getByText('Kassenstand jetzt')).toHaveCount(0);
    const headings = await dialog.getByRole('heading').allTextContents();
    expect(headings.filter(h => h !== 'Beleg prüfen & validieren')).toEqual(['Wie viel und wann?', 'Was ist das für ein Beleg?', 'Wie wurde bezahlt?', 'Von wem war der Beleg?', 'Ist die Rechnung schon bezahlt?', 'Wofür war das?']);
    await dialog.getByRole('button', { name: 'Konto übernehmen' }).click();
    await expect(dialog.getByRole('combobox', { name: /konto/i })).toContainText('4930 Bürobedarf');
    const form = dialog.locator('.lg\\:col-span-2'); const preview = dialog.locator('.lg\\:col-span-1').first();
    const [formBox, previewBox] = await Promise.all([form.boundingBox(), preview.boundingBox()]);
    expect(formBox!.width / previewBox!.width).toBeGreaterThan(1.8);
    expect(formBox!.width / previewBox!.width).toBeLessThan(2.2);
    await designPruefung(page, info, 'beleg-pruefen', { primaerAktion: dialog.getByRole('button', { name: 'Prüfen & speichern' }) });
    uebernahme = 'OFFENE_POSTEN';
    await dialog.getByRole('button', { name: 'Prüfen & speichern' }).click();
    await expect(page.getByText('Beleg gespeichert. Die Rechnung steht jetzt in Offene Posten.')).toBeVisible();
    expect(putBody).toMatchObject({ zahlungsstatus: 'OFFEN', bezahltAm: null, belegKategorie: 'BANK', lieferantId: 8, sachkontoId: 1 });
    expect(putBody).not.toHaveProperty('kostenstellenSplits');
});

test('Beleg prüfen: Bar gilt sofort als bezahlt, bei Überweisung kommt die Frage', async ({ page }) => {
    const dialog = await oeffne(page);
    const zahlung = dialog.getByRole('combobox', { name: 'Wie wurde bezahlt?' });
    const frage = dialog.getByRole('heading', { name: 'Ist die Rechnung schon bezahlt?' });
    await zahlung.click();
    await page.getByRole('option', { name: 'Bar', exact: true }).click();
    await expect(dialog.getByText('Bar und EC-Karte gelten als sofort bezahlt.')).toBeVisible();
    await expect(frage).toHaveCount(0);
    // Nur Bar bewegt die Kasse: 200 € Bestand minus 100 € Beleg.
    await expect(dialog.getByText('Nach Validierung')).toContainText('100,00');
    await zahlung.click();
    await page.getByRole('option', { name: 'Überweisung', exact: true }).click();
    await expect(frage).toBeVisible();
    await expect(dialog.getByText('Kassenstand jetzt')).toHaveCount(0);
});

test('Beleg prüfen: Kassenbon mit Lieferant wird wie eine Rechnung gefragt, ohne Lieferant nicht', async ({ page }, info) => {
    const dialog = await oeffne(page);
    await dialog.getByRole('combobox', { name: 'Was ist das für ein Beleg?' }).click();
    await page.getByRole('option', { name: 'Kassenbon oder Sonstiges' }).click();
    const frage = dialog.getByRole('heading', { name: 'Ist die Rechnung schon bezahlt?' });
    await expect(frage).toBeVisible();
    await designPruefung(page, info, 'beleg-pruefen-kassenbon');
    await dialog.getByRole('button', { name: 'Entfernen', exact: true }).click();
    await expect(frage).toHaveCount(0);
    await dialog.getByRole('button', { name: 'Prüfen & speichern' }).click();
    await expect(page.getByText('Beleg gespeichert.')).toBeVisible();
    expect(putBody).toMatchObject({ dokumentTyp: 'SONSTIG', lieferantId: 0 });
    expect(putBody).not.toHaveProperty('zahlungsstatus');
});

test('Beleg prüfen: KI-Name führt in die Lieferantensuche', async ({ page }) => {
    const dialog = await oeffne(page);
    await expect(dialog.getByText('Eingetragen: Am Handy GmbH. Die KI hat gelesen: KI Baustoffe GmbH.')).toBeVisible();
    await dialog.getByRole('button', { name: 'Übernehmen', exact: true }).click();
    await expect(page.getByPlaceholder('Suche nach Name, Ort, Typ, Ansprechpartner …')).toHaveValue('KI Baustoffe GmbH');
});

test('Beleg prüfen: offene Rechnung ohne Lieferant wird nicht gespeichert', async ({ page }, info) => {
    const dialog = await oeffne(page);
    await dialog.getByRole('button', { name: 'Entfernen', exact: true }).click();
    await dialog.getByRole('button', { name: 'Prüfen & speichern' }).click();
    await expect(dialog.getByRole('alert')).toBeVisible();
    await expect(dialog.getByRole('alert')).toBeInViewport();
    expect(putBody).toBeNull();
    await designPruefung(page, info, 'beleg-pruefen-lieferant-fehlt');
});

test('Beleg prüfen: Info-Knopf erklärt, was mit dem Lieferanten passiert', async ({ page }, info) => {
    const dialog = await oeffne(page);
    await dialog.getByRole('button', { name: 'Mehr zu: Von wem war der Beleg?' }).click();
    await expect(page.getByText('Was passiert im Hintergrund?')).toBeVisible();
    await designPruefung(page, info, 'beleg-pruefen-info', { strengePruefungen: false });
});
