import type { Page, Route } from '@playwright/test';
import { dokument, gemischt, inOrdnung, nachweis, position, ROHR, wartend, zeile } from '../src/features/bestellungen/wareneingang/wareneingang.testdaten';
import { stubbeOffeneBelege } from './hilfen/api';
import { bestellungenAntwort } from './hilfen/bestellungen';
import { designPruefung, keinTextGekuerzt, keinTextLaeuftUeber } from './hilfen/design';
import { test, expect } from './hilfen/test';
import { LIEFERUNGEN, stubbeWareneingang } from './hilfen/wareneingang';

/**
 * Bestellungen → „Wareneingang“: Liste, Nachweis einer Lieferung, Mangel klären, Kontrolle berichtigen,
 * leere und gesperrte Zustände. /api ist gestubbt, nur Fantasienamen (DSGVO).
 */

const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
const BILD = `<svg xmlns="http://www.w3.org/2000/svg" width="400" height="300"><rect width="400" height="300" fill="#94a3b8"/><rect x="60" y="120" width="280" height="40" fill="#475569"/></svg>`;

async function oeffne(page: Page, optionen: Parameters<typeof stubbeWareneingang>[1], adresse = '/bestellungen?tab=wareneingang', laufend: object[] = []) {
    await page.route('**/api/**', route => {
        const url = new URL(route.request().url());
        if (url.pathname === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (url.pathname === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname.startsWith('/api/test-foto/')) return route.fulfill({ status: 200, contentType: 'image/svg+xml', body: BILD });
        if (url.pathname === '/api/bestellungen-uebersicht') return json(route, bestellungenAntwort({ offeneAnfragen: [], laufendeBestellungen: laufend as never[], abgeschlossen: [] }, url, new Date()));
        return json(route, []);
    });
    await stubbeOffeneBelege(page);
    const mitschrift = await stubbeWareneingang(page, optionen);
    await page.goto(adresse);
    return mitschrift;
}
const meldungen = (page: Page) => page.getByRole('region', { name: 'Meldungen' });

test('Mangel klären: Reiter öffnen, Lieferung ansehen, „Nachgeliefert“, Rechnung ist wieder frei', async ({ page }, testInfo) => {
    const { geschickt } = await oeffne(page, { lieferungen: LIEFERUNGEN }, '/bestellungen');
    await page.getByRole('tab', { name: /^Wareneingang\s*1$/ }).click();
    const zeileOffen = page.getByRole('listitem').filter({ hasText: 'Reklamation offen' });
    await expect(zeileOffen).toBeVisible();
    await keinTextLaeuftUeber(page);
    await designPruefung(page, testInfo, 'wareneingang-liste');

    // Die ganze Zeile ist das Ziel, nicht nur der Name
    await zeileOffen.click({ position: { x: 500, y: 12 } });
    const fenster = page.getByRole('dialog', { name: /Lieferschein 4711/ });
    await expect(fenster.getByText(/^2 von 10 Stk Rohr .* fehlen\. Reklamation offen\.$/)).toBeVisible();
    await expect(fenster.getByRole('button', { name: /^Foto 1 zu Rohr/ })).toBeVisible();
    await designPruefung(page, testInfo, 'wareneingang-lieferung', { primaerAktion: fenster.getByRole('button', { name: 'Mangel klären', exact: true }) });

    await fenster.getByRole('button', { name: 'Mangel klären', exact: true }).click();
    const klaeren = page.getByRole('dialog', { name: 'Mangel klären' });
    await klaeren.getByRole('radio', { name: /Nachgeliefert/ }).check();
    await expect(klaeren.getByText('Die Rechnung RE-4711 wird wieder freigegeben.')).toBeVisible();
    await designPruefung(page, testInfo, 'wareneingang-klaeren', { primaerAktion: klaeren.getByRole('button', { name: 'Speichern' }) });
    await klaeren.getByRole('button', { name: 'Speichern' }).click();

    await expect(klaeren).toHaveCount(0);
    await expect(meldungen(page).getByText(/RE-4711 ist wieder frei/)).toBeVisible();
    await expect(fenster.getByRole('button', { name: 'Mangel klären', exact: true })).toHaveCount(0);
    await designPruefung(page, testInfo, 'wareneingang-geklaert');
    expect(geschickt).toEqual([{ pfad: '/71/klaerung', body: expect.objectContaining({ ergebnis: 'NACHGELIEFERT' }) }]);

    await fenster.getByRole('button', { name: 'Schließen', exact: true }).last().click();
    await expect(page.getByRole('tab', { name: /^Wareneingang\s*0$/ })).toBeVisible();
    await expect(page.getByRole('listitem').filter({ hasText: 'Reklamation offen' })).toHaveCount(0);
});

test('nur mit der Tastatur: Zeile öffnen, Escape schließt, der Fokus ist wieder auf der Zeile', async ({ page }) => {
    await oeffne(page, { lieferungen: LIEFERUNGEN });
    const knopf = page.getByRole('button', { name: /Muster Stahlhandel GmbH.*4711/ });
    await knopf.focus();
    await page.keyboard.press('Enter');
    const fenster = page.getByRole('dialog', { name: /Lieferschein 4711/ });
    await expect(fenster.getByRole('button', { name: 'Mangel klären', exact: true })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(fenster).toHaveCount(0);
    await expect(knopf).toBeFocused();
    await expect(page).toHaveURL(/\/bestellungen\?tab=wareneingang$/);
});

test('schwierige Daten: langer Name, 40 Positionen, 20 Fotos', async ({ page }, testInfo) => {
    const lang = 'Metallgroßhandel Mustermann & Söhne Stahl-, Edelstahl- und Aluminiumhandelsgesellschaft mbH & Co. Kommanditgesellschaft';
    const lieferung = zeile({ lieferantName: lang, nummer: 'LS-2026-0000471100815-NACHLIEFERUNG', projekte: [{ id: 5, name: 'Treppenanlage mit Podest und Absturzsicherung Bürogebäude Beispielstraße' }, { id: 6, name: 'Balkonanlage Musterweg 112' }], anzahlFotos: 20 });
    const viele = nachweis({
        lieferung,
        positionen: Array.from({ length: 40 }, (_, i) => position(i + 1, {
            bezeichnung: `Rechteckrohr warmgefertigt EN 10210 S355J2H ${i + 1} x 120 x 80 x 6,3 mm Länge 12.000 mm`, werkstoff: 'S355J2H', charge: `CH-2026-${810000 + i}`,
            ...(i < 3 ? { angekommen: 7 - i, mangel: (['MENGE_FALSCH', 'FALSCHE_WARE', 'BESCHAEDIGT'] as const)[i], bemerkung: 'Liegt neben der Säge, Enden sind verbogen und die Oberfläche hat Rost.', hinweis: ['UNSICHER', 'FEHLT_AUF_LIEFERSCHEIN', 'NOCH_OFFEN'][i] } : {}),
        })),
        fotos: Array.from({ length: 20 }, (_, i) => ({ id: 100 + i, positionId: i < 14 ? 1 : null, url: `/api/test-foto/${i}`, vorschauUrl: `/api/test-foto/${i}/klein` })),
    });
    await oeffne(page, { lieferungen: [lieferung, ...LIEFERUNGEN.slice(1)], nachweis: viele });
    await expect(page.getByRole('listitem').first()).toContainText('Metallgroßhandel');
    await keinTextLaeuftUeber(page);
    await designPruefung(page, testInfo, 'wareneingang-liste-lang');
    await page.goto('/bestellungen?tab=wareneingang&lieferung=71');
    const fenster = page.getByRole('dialog', { name: /Lieferschein LS-2026/ });
    await expect(fenster.getByRole('button', { name: 'Mangel klären', exact: true })).toBeInViewport();
    await keinTextLaeuftUeber(page);
    await keinTextGekuerzt(page);
    await designPruefung(page, testInfo, 'wareneingang-lieferung-lang');
    // Was passt, ist zusammengefasst und kommt erst auf Wunsch
    await fenster.getByRole('button', { name: /37 weitere Positionen/ }).click();
    await expect(fenster.getByText('CH-2026-810039')).toBeAttached();
    await fenster.getByRole('button', { name: /37 weitere Positionen/ }).scrollIntoViewIfNeeded();
    await designPruefung(page, testInfo, 'wareneingang-lieferung-lang-offen');
});

test('Kontrolle berichtigen: ohne Grund geht es nicht, mit Grund wird gespeichert', async ({ page }, testInfo) => {
    const { geschickt } = await oeffne(page, { lieferungen: LIEFERUNGEN }, '/bestellungen?tab=wareneingang&lieferung=71');
    await page.getByRole('button', { name: 'Kontrolle berichtigen', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'Kontrolle berichtigen' });
    await dialog.getByRole('textbox', { name: /Angekommen/ }).first().fill('9');
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(dialog.getByText('Schreib kurz dazu, warum.')).toBeVisible();
    await expect(dialog.getByLabel('Warum berichtigst du?')).toBeFocused();
    await designPruefung(page, testInfo, 'wareneingang-berichtigen');
    await dialog.getByLabel('Warum berichtigst du?').fill('Beim Zählen vertan');
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(dialog).toHaveCount(0);
    expect(geschickt[0]).toMatchObject({ pfad: '/71/kontrolle', body: { grund: 'Beim Zählen vertan' } });
});

test('Berichtigen, während jemand anders dasselbe ändert: beide Werte stehen da', async ({ page }, testInfo) => {
    const kollege = nachweis({ kontrolle: { ...nachweis().kontrolle!, version: 7 }, positionen: [{ ...ROHR, angekommen: 9, bemerkung: 'Einer lag im Regal' }, position(2)] });
    const { geschickt } = await oeffne(page, { lieferungen: LIEFERUNGEN, kollege }, '/bestellungen?tab=wareneingang&lieferung=71');
    await page.getByRole('button', { name: 'Kontrolle berichtigen', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'Kontrolle berichtigen' });
    await dialog.getByRole('textbox', { name: /Angekommen: Rohr/ }).fill('7');
    await dialog.getByLabel('Warum berichtigst du?').fill('Beim Zählen vertan');
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(dialog.getByText(/Angekommen: jetzt 9.Stk, deine Eingabe 7.Stk/)).toBeVisible();
    await expect(dialog.getByRole('textbox', { name: /Bemerkung: Rohr/ })).toHaveValue('Einer lag im Regal');
    await designPruefung(page, testInfo, 'wareneingang-berichtigen-konflikt');
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(dialog).toHaveCount(0);
    expect(geschickt[1].body).toMatchObject({ version: 7, positionen: [{ id: 1, angekommen: 7, mangel: 'MENGE_FALSCH', bemerkung: 'Einer lag im Regal' }] });
});

const foto = (id: number, positionId: number | null) => ({ id, positionId, url: `/api/test-foto/${id}`, vorschauUrl: `/api/test-foto/${id}/klein` });
for (const [name, stand, text] of [
    ['ohne-stand', nachweis({ kontrolle: null, lieferung: { ...zeile({ kontrolliertAm: null, kontrolliertVon: null, anzahlFotos: 0 }), stand: null }, positionen: [position(1, { id: null, angekommen: null })], fotos: [], verlauf: [], verlaufGesamt: 0, dokumente: [dokument(71, 'LIEFERSCHEIN', '4711')] }), 'Nicht kontrolliert.'],
    ['passt-aber-offen', nachweis({ kontrolle: { ...nachweis().kontrolle!, ergebnis: 'PASST' }, positionen: [position(1), position(2)], fotos: [] }), 'Nach der Berichtigung ist kein Mangel mehr eingetragen. Reklamation offen.'],
    ['ware-fehlt', wartend(), /Kommt der Rest noch, wird die Rechnung danach von selbst frei/],
    ['ware-fehlt-andere', wartend({ text: 'Reklamation offen: Flachstahl 60 x 8, beschädigt (Lieferschein LS-900).', lieferungId: 73, grund: 'REKLAMATION_OFFEN' }), 'Reklamation offen: Flachstahl 60 x 8, beschädigt (Lieferschein LS-900).'],
    ['ohne-mitarbeiter', nachweis({ darfBearbeiten: false }), /oben rechts unter „Benutzer verwalten“/],
    ['gemischt', gemischt(), 'Flachstahl 60 x 8 ist beschädigt. Reklamation offen.'],
    ['storniert', nachweis({ positionen: [{ ...ROHR, mangelOffen: false }, position(2)], lieferung: zeile({ stand: 'GEKLAERT' }), kontrolle: { ...nachweis().kontrolle!, reklamation: { id: 4, status: 'STORNIERT', beschreibung: null } }, dokumente: [dokument(71, 'LIEFERSCHEIN', '4711')], bestellung: null }), /Der Mangel ist geklärt, mehr steht im Verlauf\.$/],
    ['fotos-getrennt', nachweis({ nurTeil: true, positionen: [ROHR], fotos: [foto(31, 1), foto(32, null), foto(33, 99)] }), 'Fotos zu anderen Positionen'],
] as const) {
    test(`Lieferung „${name}“ sagt, was los ist`, async ({ page }, testInfo) => {
        await oeffne(page, { lieferungen: LIEFERUNGEN, nachweis: stand }, '/bestellungen?tab=wareneingang&lieferung=71');
        await expect(page.getByRole('dialog', { name: /Lieferschein 4711/ }).getByText(text)).toBeVisible();
        await designPruefung(page, testInfo, `wareneingang-lieferung-${name}`);
    });
}

test('hängt die Rechnung an einer anderen Lieferung, führt der Link dorthin und „Zurück“ wieder her', async ({ page }) => {
    await oeffne(page, { lieferungen: LIEFERUNGEN, nachweis: wartend({ lieferungId: 73 }), andere: inOrdnung({ lieferung: zeile({ id: 73, nummer: 'LS-900', stand: 'TEILLIEFERUNG' }) }) }, '/bestellungen?tab=wareneingang&lieferung=71');
    await page.getByRole('link', { name: 'Andere Lieferung ansehen' }).click();
    await expect(page.getByRole('dialog', { name: /Lieferschein LS-900/ })).toBeVisible();
    await expect(page.getByRole('dialog')).toHaveCount(1);
    await page.goBack();
    await expect(page.getByRole('dialog', { name: /Lieferschein 4711/ })).toBeVisible();
});

test('Gutschrift: erinnert daran, sie beim Bezahlen selbst abzuziehen', async ({ page }, testInfo) => {
    await oeffne(page, { lieferungen: LIEFERUNGEN }, '/bestellungen?tab=wareneingang&lieferung=71');
    await page.getByRole('button', { name: 'Mangel klären', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'Mangel klären' });
    await dialog.getByRole('radio', { name: /Gutschrift/ }).check();
    await expect(dialog.getByText('Zieh die Gutschrift beim Bezahlen selbst ab.')).toBeVisible();
    await designPruefung(page, testInfo, 'wareneingang-gutschrift');
});

test('langer Verlauf: zählt alles, ältere Einträge kommen auf Klick', async ({ page }, testInfo) => {
    const eintrag = (id: number) => ({ id, am: '2026-12-02T08:00:00', von: 'Erika Musterfrau', art: 'BERICHTIGT' as const, text: `Rohr 60,3: angekommen ${id} → ${id + 1} Stk. Grund: nachgezählt` });
    await oeffne(page, { lieferungen: LIEFERUNGEN, nachweis: nachweis({ verlauf: [{ ...eintrag(6), art: 'UMGEZOGEN', von: 'Automatisch', text: 'Lieferschein neu eingelesen, Kontrolle übernommen.' }, { ...eintrag(5), art: 'FOTO', text: '1 Foto dazu.' }, eintrag(4)], verlaufGesamt: 5 }), aeltererVerlauf: [eintrag(3), eintrag(2)] }, '/bestellungen?tab=wareneingang&lieferung=71');
    const fenster = page.getByRole('dialog', { name: /Lieferschein 4711/ });
    await fenster.getByRole('button', { name: 'Verlauf (5)' }).click();
    const mehr = fenster.getByRole('button', { name: 'Mehr laden' });
    await mehr.scrollIntoViewIfNeeded();
    await designPruefung(page, testInfo, 'wareneingang-verlauf');
    await mehr.click();
    await expect(fenster.getByText(/angekommen 2 →/)).toBeVisible();
    await expect(mehr).toHaveCount(0);
});

for (const [name, optionen, text] of [
    ['leer', {}, 'Noch keine Lieferung.'],
    ['ausgeschaltet', { erweitert: false }, 'Die Wareneingangskontrolle ist ausgeschaltet.'],
    ['kein-recht', { keinRecht: true }, 'Dir fehlt das Recht, Lieferscheine zu sehen.'],
    ['fehler', { listeFehler: 500 }, 'Der Server antwortet gerade nicht.'],
] as const) {
    test(`Zustand „${name}“ sagt, was los ist`, async ({ page }, testInfo) => {
        await oeffne(page, optionen);
        await expect(page.getByRole('main').getByText(text)).toBeVisible();
        await designPruefung(page, testInfo, `wareneingang-${name}`);
    });
}

test('Bestellkarte: geliefert mit offener Reklamation, ein Link führt zur Lieferung', async ({ page }, testInfo) => {
    const beleg = (id: number, typ: string, dokumentNummer: string, dokumentDatum: string, extra = {}) => ({ id, typ, dokumentNummer, dokumentDatum, betragBrutto: 1190, betragNetto: 1000, liefertermin: null, eingangsDatum: dokumentDatum, dateiname: `${dokumentNummer}.pdf`, pdfUrl: `/api/test-pdf/${id}`, ...extra });
    const heute = new Date().toISOString().slice(0, 10);
    const kette = { id: 'l1', lieferantId: 3, lieferantName: 'Muster Stahlhandel GmbH', verbindungen: [{ vonId: 71, zuId: 70 }], rechnungsVorschlag: null,
        dokumente: [beleg(70, 'AUFTRAGSBESTAETIGUNG', 'AB-1201', heute), beleg(71, 'LIEFERSCHEIN', '4711', heute, { lieferungStand: 'REKLAMATION_OFFEN' })] };
    await oeffne(page, { lieferungen: LIEFERUNGEN }, '/bestellungen', [kette]);
    await expect(page.getByText('Reklamation offen')).toBeVisible();
    await page.getByRole('button', { name: /^Mehr anzeigen/ }).click();
    const link = page.getByRole('link', { name: 'Lieferung ansehen (Lieferschein 4711)' });
    await expect(link).toBeVisible();
    await designPruefung(page, testInfo, 'wareneingang-bestellkarte', { ganzeSeite: true });
    await link.click();
    await expect(page.getByRole('dialog', { name: /Lieferschein 4711/ })).toBeVisible();
    await expect(page.getByRole('tab', { name: /^Wareneingang/ })).toHaveAttribute('aria-selected', 'true');
});
