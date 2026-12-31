import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeFinanzenSichtbarkeit, stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';

/**
 * Feste Kosten ohne Rechnung: Hinweis an der „Bleibt übrig“-Kachel → Dialog → Vorschlag des
 * Steuerberaters übernehmen → „Bleibt übrig“ sinkt. Kein Backend, alle /api-Aufrufe gestubbt,
 * nur Dummy-Daten. Die Uhr steht auf November 2026 (11 gezählte Monate).
 */

interface FesteKosten { id: number; bezeichnung: string; betrag: number; kostengruppe: string; bwaKontonummer: string | null }

const VORSCHLAEGE = [
    { kontonummer: '4360', bezeichnung: 'Versicherungen', kostengruppe: 'VERSICHERUNG_BEITRAG', betragBisher: 5_500, monate: 11, betragJeMonat: 500, meistMitRechnung: false },
    { kontonummer: '4240', bezeichnung: 'Strom, Gas & Wasser', kostengruppe: 'RAUM', betragBisher: 2_200, monate: 11, betragJeMonat: 200, meistMitRechnung: true },
];

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

/** Stubs mit Zustand: Übernommene oder gespeicherte Kosten zählen ab Januar 2026 jeden Monat. */
async function stubbeSeite(page: Page) {
    const liste: FesteKosten[] = [];
    const gesendet: unknown[] = [];
    const jeMonat = () => liste.reduce((s, k) => s + k.betrag, 0);
    const dto = (k: FesteKosten) => ({
        ...k, rhythmus: 'MONATLICH', kostengruppeName: 'Versicherungen & Beiträge', abMonat: '2026-01', bisMonat: null,
        betragJeMonat: k.betrag, version: 0,
    });

    await page.route('**/api/**', async (route) => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        const methode = anfrage.method();
        if (pfad === '/api/website-analytics/latest') return route.fulfill({ status: 204, body: '' });
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'test', vorname: 'Max', nachname: 'Mustermann', admin: true, roles: ['ADMIN'], requiresInitialSetup: false });
        }
        if (pfad === '/api/feste-kosten' && methode === 'POST') {
            const eingabe = anfrage.postDataJSON() as FesteKosten;
            gesendet.push(eingabe);
            const neu = { ...eingabe, id: liste.length + 1 };
            liste.push(neu);
            return json(route, dto(neu), 201);
        }
        if (pfad === '/api/feste-kosten') return json(route, { eintraege: liste.map(dto), gesamt: liste.length });
        if (pfad === '/api/feste-kosten/summe') return json(route, { jeMonatAktuell: jeMonat() });
        if (pfad === '/api/feste-kosten/vorschlaege') {
            const offen = VORSCHLAEGE.filter((v) => !liste.some((k) => k.bwaKontonummer === v.kontonummer));
            return json(route, { quelle: { jahr: 2026, bisMonat: 11 }, vorschlaege: offen });
        }
        if (pfad === '/api/projekte/umsatz/statistiken') {
            return json(route, {
                kategorien: [],
                monatsUmsaetze: Array.from({ length: 12 }, (_, i) => ({
                    monat: i + 1, diesesJahr: i < 11 ? 10_000 : 0, letztesJahr: 8_000,
                    lieferantenkosten: i < 11 ? 2_000 : 0, lieferantenkostenVorjahr: 500,
                    belegausgaben: i < 11 ? 100 : 0, belegausgabenVorjahr: 0,
                    lohnkosten: i < 11 ? 3_000 : 0, lohnkostenVorjahr: 3_000,
                    festeKosten: jeMonat(), festeKostenVorjahr: 0,
                })),
                konversion: { jahr: 2026, anfragenGesamt: 0, anfragenZuProjekt: 0, conversionRate: 0 },
                ortHeatmap: [],
                topKunden: [],
                fehlendeLohnabrechnungen: [],
                keineLohnabrechnungenImJahr: false,
                offeneKundenrechnungen: { anzahl: 1, summeBrutto: 2_380 },
                bwaAbgleich: { jahr: 2026, bisMonat: 11, ergebnisVorSteuern: 49_500 },
            });
        }
        return json(route, []);
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    await stubbeFinanzenSichtbarkeit(page);
    await page.clock.setFixedTime(new Date('2026-11-15T10:00:00'));
    return gesendet;
}

const karte = (page: Page, name: string) => inhalt(page).getByRole('group', { name, exact: true });

test('Feste Kosten fehlen: Vorschlag des Steuerberaters übernehmen, „Bleibt übrig“ sinkt', async ({ page }, info) => {
    const gesendet = await stubbeSeite(page);
    await page.goto('/analyse');

    // 11 × (10.000 − 2.000 − 100 − 3.000) = 53.900
    await expect(karte(page, 'Bleibt übrig')).toHaveText(/53\.900,00\s€/);
    const hinweis = inhalt(page).getByRole('status').filter({ hasText: 'Feste Kosten fehlen noch' });
    await expect(hinweis).toHaveText(/Feste Kosten fehlen noch\. „Bleibt übrig“ ist dadurch zu hoch\./);
    const stand = inhalt(page).getByRole('region', { name: 'So stehst du gerade' });
    await expect(stand).toContainText(/Zum Vergleich: dein Steuerberater bis November 2026: 49\.500,00\s€\. Das Programm bis November: 53\.900,00\s€\./);
    await designPruefung(page, info, 'erfolgsanalyse-feste-kosten-fehlen', {
        primaerAktion: inhalt(page).getByRole('button', { name: 'Filtern' }),
    });

    await hinweis.getByRole('button', { name: 'Jetzt eintragen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Was zahlst du regelmäßig ohne Rechnung?' });
    await expect(dialog.getByText(/Noch keine festen Kosten eingetragen/)).toBeVisible();
    const vorschlaege = dialog.getByRole('region', { name: /Vorschläge von deinem Steuerberater/ });
    await expect(vorschlaege.getByRole('listitem', { name: 'Strom, Gas & Wasser' }))
        .toContainText('Kommt meist als Rechnung oder Kassenbon. Nur speichern, wenn beides nicht im Programm ist.');
    const versicherung = vorschlaege.getByRole('listitem', { name: 'Versicherungen' });
    await expect(versicherung).toContainText(/bis November: 5\.500,00\s€ → ca\. 500,00\s€ im Monat/);
    await designPruefung(page, info, 'feste-kosten-dialog-leer', {
        primaerAktion: versicherung.getByRole('button', { name: 'Speichern' }),
    });

    await versicherung.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('„Versicherungen“ gespeichert.')).toBeVisible();
    await expect(versicherung).toHaveCount(0);
    const zeile = dialog.getByRole('group', { name: 'Versicherungen' });
    await expect(zeile.getByRole('textbox', { name: 'Betrag' })).toHaveValue('500,00');
    await expect(dialog).toContainText(/Zusammen: ca\. 500,00\s€ im Monat/);
    expect(gesendet).toEqual([{
        bezeichnung: 'Versicherungen', betrag: 500, rhythmus: 'MONATLICH', kostengruppe: 'VERSICHERUNG_BEITRAG',
        abMonat: '2026-01', bisMonat: null, bwaKontonummer: '4360',
    }]);

    await dialog.getByRole('button', { name: 'Miete', exact: true }).click();
    await dialog.getByRole('group', { name: 'Miete' }).getByRole('textbox', { name: 'Betrag' }).fill('1250');
    await designPruefung(page, info, 'feste-kosten-dialog-zeilen', {
        primaerAktion: dialog.getByRole('group', { name: 'Miete' }).getByRole('button', { name: 'Speichern' }),
    });
    await dialog.getByRole('group', { name: 'Miete' }).getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('„Miete“ gespeichert.')).toBeVisible();
    await expect(dialog).toContainText(/Zusammen: ca\. 1\.750,00\s€ im Monat/);

    await dialog.getByRole('button', { name: 'Schließen', exact: true }).click();
    await expect(dialog).toHaveCount(0);

    // 53.900 − 11 × 1.750 = 34.650
    await expect(karte(page, 'Feste Kosten')).toHaveText(/19\.250,00\s€/);
    await expect(karte(page, 'Bleibt übrig')).toHaveText(/34\.650,00\s€/);
    await expect(karte(page, 'Kassenbons & Barausgaben')).toHaveText(/1\.100,00\s€/);
    await expect(hinweis).toHaveCount(0);
    await expect(stand.getByRole('row', { name: /Feste Kosten/ })).toContainText(/1\.750,00\s€.*19\.250,00\s€/);
    await designPruefung(page, info, 'erfolgsanalyse-feste-kosten-eingetragen', {
        primaerAktion: inhalt(page).getByRole('button', { name: 'Filtern' }),
    });
});
