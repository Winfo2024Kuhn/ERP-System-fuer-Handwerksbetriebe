import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeZeiterfassungSichtbarkeit, stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';

/**
 * Erfolgsanalyse rechnet nur mit echtem Geld: Umsatz netto (vom Server, gestellte Rechnungen) − Eingangsrechnungen
 * − Kassenbons & Barausgaben − gezahlte Löhne − feste Kosten.
 * Die Uhr steht auf November 2026, damit die Monate bis heute fest sind.
 * Kein Backend, alle /api-Aufrufe gestubbt, nur Dummy-Daten.
 */

interface Monat {
    monat: number; diesesJahr: number; lieferantenkosten: number; belegausgaben: number; lohnkosten: number | null;
    /** Skonto und Nachlässe; ohne Angabe 0. */
    kundenabzuege?: number;
}

interface Fehlend { mitarbeiterId: number; mitarbeiterName: string; jahr: number; monat: number }

const ADMIN_MONATE: Monat[] = [
    { monat: 1, diesesJahr: 10_000, lieferantenkosten: 2_000, belegausgaben: 80, lohnkosten: 3_000 },
    { monat: 2, diesesJahr: 10_000, lieferantenkosten: 1_000, belegausgaben: 0, lohnkosten: 3_000 },
    { monat: 3, diesesJahr: 20_000, lieferantenkosten: 6_000, belegausgaben: 420, lohnkosten: 4_000 },
    { monat: 4, diesesJahr: 5_000, lieferantenkosten: 1_000, belegausgaben: 0, lohnkosten: 0 },
    { monat: 5, diesesJahr: 0, lieferantenkosten: 0, belegausgaben: 0, lohnkosten: 0 },
];

const FEHLEND: Fehlend[] = [
    { mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', jahr: 2026, monat: 4 },
    { mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', jahr: 2026, monat: 5 },
    { mitarbeiterId: 5, mitarbeiterName: 'Erika Mustermann', jahr: 2026, monat: 5 },
];

interface Stand {
    admin: boolean;
    monate: Monat[];
    fehlend?: Fehlend[] | null;
    keineImJahr?: boolean | null;
}

const formularWert = (body: string, name: string) => body.match(new RegExp(`name="${name}"\\r\\n\\r\\n([^\\r]*)`))?.[1];

/**
 * Stubs mit Zustand: „Nachtragen“ (POST) nimmt den Eintrag aus der Liste und zählt den Bruttolohn
 * zum Monat; „Kein Lohn“ (PUT/DELETE) nimmt ihn heraus bzw. legt ihn zurück.
 */
async function stubbeErfolgsanalyse(page: Page, start: Stand) {
    const stand = { ...start, monate: start.monate.map(m => ({ ...m })), fehlend: start.fehlend === null ? null : [...(start.fehlend ?? [])] };
    const gesendet: { methode: string; pfad: string; brutto?: string }[] = [];
    await page.route('**/api/**', async route => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        const pfad = url.pathname;
        const methode = anfrage.method();
        if (pfad === '/api/website-analytics/latest') return route.fulfill({ status: 204, body: '' });
        if (pfad === '/api/feste-kosten') return route.fulfill({ status: 200, contentType: 'application/json', body: '{"eintraege":[],"gesamt":0}' });
        if (pfad === '/api/lohnabrechnungen' && methode === 'POST') {
            const daten = anfrage.postData() ?? '';
            const monat = Number(formularWert(daten, 'monat'));
            const mitarbeiterId = Number(formularWert(daten, 'mitarbeiterId'));
            const brutto = formularWert(daten, 'bruttolohn');
            gesendet.push({ methode, pfad, brutto });
            stand.fehlend = stand.fehlend?.filter(f => !(f.monat === monat && f.mitarbeiterId === mitarbeiterId)) ?? null;
            const m = stand.monate.find(x => x.monat === monat);
            if (m && m.lohnkosten !== null) m.lohnkosten += Number(brutto);
            return route.fulfill({ status: 201, contentType: 'application/json', body: '{"id":99}' });
        }
        if (pfad === '/api/lohnabrechnungen/kein-lohn') {
            gesendet.push({ methode, pfad: `${pfad}${url.search}` });
            if (methode === 'PUT') {
                const { mitarbeiterId, monat } = JSON.parse(anfrage.postData() ?? '{}') as Fehlend;
                stand.fehlend = stand.fehlend?.filter(f => !(f.monat === monat && f.mitarbeiterId === mitarbeiterId)) ?? null;
            } else {
                const zurueck = start.fehlend?.find(f => String(f.mitarbeiterId) === url.searchParams.get('mitarbeiterId')
                    && String(f.monat) === url.searchParams.get('monat'));
                if (zurueck && stand.fehlend) stand.fehlend = [...stand.fehlend, zurueck].sort((a, b) => a.monat - b.monat);
            }
            return route.fulfill({ status: 204, body: '' });
        }
        let body: unknown = [];
        if (pfad === '/api/mitarbeiter') {
            body = [{ id: 4, vorname: 'Max', nachname: 'Mustermann', aktiv: true }];
        }
        if (pfad === '/api/auth/me') {
            body = { id: 1, username: 'test', email: 'test@example.com', vorname: 'Max', nachname: 'Mustermann', admin: stand.admin, roles: stand.admin ? ['ADMIN'] : [], requiresInitialSetup: false };
        }
        if (pfad === '/api/projekte/umsatz/statistiken') {
            body = {
                kategorien: [],
                monatsUmsaetze: stand.monate.map(m => ({
                    kundenabzuege: 0, kundenabzuegeVorjahr: 0, ...m, letztesJahr: 8_000, lieferantenkostenVorjahr: 500, belegausgabenVorjahr: 0, lohnkostenVorjahr: m.lohnkosten,
                    festeKosten: 0, festeKostenVorjahr: 0,
                })),
                konversion: { jahr: 2026, anfragenGesamt: 0, anfragenZuProjekt: 0, conversionRate: 0 },
                ortHeatmap: [],
                topKunden: [
                    { kundenId: 1, kundenName: 'Max Mustermann', umsatzNetto: 20_000, projektAnzahl: 2, ergebnisNachkalkulation: -1_250 },
                    { kundenId: 2, kundenName: 'Erika Musterfrau', umsatzNetto: 10_000, projektAnzahl: 1, ergebnisNachkalkulation: 2_400 },
                ],
                fehlendeLohnabrechnungen: stand.fehlend,
                keineLohnabrechnungenImJahr: stand.keineImJahr ?? (stand.fehlend === null ? null : false),
                offeneKundenrechnungen: { anzahl: 2, summeBrutto: 5_950 },
                bwaAbgleich: null,
            };
        }
        return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.clock.setFixedTime(new Date('2026-11-15T10:00:00'));
    return gesendet;
}

const karte = (page: Page, name: string) => inhalt(page).getByRole('group', { name, exact: true });
/** Oben die drei Summen, darunter die vier Einzelposten, je eine Reihe gleich hoher Kacheln; Titel und Unterzeile einzeilig. */
async function erwarteKachelReihen(page: Page, oben = ['Bleibt übrig', 'Umsatz (netto)', 'Ausgaben']) {
    for (const namen of [oben, ['Einkauf', 'Kassenbons & Barausgaben', 'Löhne', 'Feste Kosten']]) {
        const rahmen = await Promise.all(namen.map(async n => (await karte(page, n).boundingBox())!));
        for (const r of rahmen) {
            expect(Math.abs(r.y - rahmen[0].y)).toBeLessThan(1);
            expect(Math.abs(r.height - rahmen[0].height)).toBeLessThan(1);
        }
        for (const n of namen) {
            const hoehen = await karte(page, n).locator('p.text-xs').evaluateAll(ps => ps.map(p => p.getBoundingClientRect().height));
            for (const h of hoehen) expect(h, `Text in „${n}“ bricht um`).toBeLessThan(20);
        }
    }
}

const lohnHinweis = (page: Page) => inhalt(page).getByRole('region', { name: /Lohnabrechnung/ });

test('Erfolgsanalyse als Admin: „Bleibt übrig“ aus echtem Geld, Hinweis auf fehlende Lohnabrechnung, Nachkalkulation getrennt', async ({ page }, info) => {
    await stubbeErfolgsanalyse(page, { admin: true, monate: ADMIN_MONATE, fehlend: FEHLEND });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/analyse');

    await expect(karte(page, 'Bleibt übrig')).toHaveText(/24\.500,00\s€.*Umsatz minus Ausgaben, vor Steuern/);
    // Der Server liefert netto: kein Zurückrechnen, keine Brutto- oder MwSt-Kachel mehr.
    await expect(karte(page, 'Umsatz (netto)')).toHaveText(/45\.000,00\s€.*Gestellte Kundenrechnungen/);
    await expect(karte(page, 'Brutto')).toHaveCount(0);
    await expect(karte(page, 'MwSt')).toHaveCount(0);
    await expect(karte(page, 'Einkauf')).toHaveText(/10\.000,00\s€.*Bezahlte Eingangsrechnungen/);
    await expect(karte(page, 'Kassenbons & Barausgaben')).toHaveText(/500,00\s€.*Geprüft, ohne Lieferantenrechnung/);
    await erwarteKachelReihen(page);
    await expect(karte(page, 'Löhne')).toHaveText(/10\.000,00\s€/);
    await expect(karte(page, 'Ausgaben')).toHaveText(/20\.500,00\s€.*Einkauf, Kassenbons, Löhne und feste Kosten/);
    const stand = inhalt(page).getByRole('region', { name: 'So stehst du gerade' });
    await expect(stand.getByRole('row', { name: /Umsatz/ })).toContainText(/gestellte Rechnungen, netto/);
    await expect(stand.getByRole('row', { name: /– Kassenbons & Barausgaben/ })).toContainText(/500,00\s€/);
    await expect(stand.getByRole('row', { name: /Bleibt übrig/ })).toContainText(/24\.500,00\s€/);
    await expect(stand).toContainText(/Kommt noch rein: 5\.950,00\s€ brutto aus 2 offenen Kundenrechnungen/);
    await expect(lohnHinweis(page)).toContainText('Es fehlen 3 Lohnabrechnungen. „Bleibt übrig“ ist dadurch zu hoch.');
    await expect(lohnHinweis(page).getByRole('listitem')).toHaveText([
        /April 2026 · Max Mustermann/, /Mai 2026 · Max Mustermann/, /Mai 2026 · Erika Mustermann/,
    ]);
    await expect(inhalt(page).getByRole('heading', { name: 'Entwicklung: Umsatz und was übrig bleibt' })).toBeVisible();

    const spalte = inhalt(page).getByRole('columnheader', { name: /Ergebnis laut Nachkalkulation/ });
    await expect(spalte).toBeVisible();
    // Das Wort „Gewinn“ kommt auf der Seite nicht mehr vor (die Zahl ist vor Steuern).
    await expect(inhalt(page).getByText(/Gewinn/)).toHaveCount(0);
    await expect(inhalt(page).getByRole('columnheader', { name: /Umsatz \(netto\)/ })).toHaveAttribute('aria-sort', 'descending');
    await expect(inhalt(page).getByRole('columnheader', { name: /Brutto/ })).toHaveCount(0);
    await expect(inhalt(page).getByRole('row', { name: /Max Mustermann/ })).toContainText('-1.250,00 €');

    await designPruefung(page, info, 'erfolgsanalyse-admin', {
        primaerAktion: inhalt(page).getByRole('button', { name: 'Filtern' }),
    });

    await inhalt(page).getByRole('button', { name: 'Mehr zu: So wird „Bleibt übrig“ gerechnet' }).click();
    const erklaerung = page.getByRole('dialog', { name: 'So wird „Bleibt übrig“ gerechnet' });
    await expect(erklaerung).toContainText('Deine eigenen Stunden und die Stundensätze aus der Kalkulation werden hier nicht abgezogen.');
    await expect(erklaerung).toBeInViewport({ ratio: 1 });
    await page.screenshot({ path: info.outputPath('bleibt-uebrig-info-offen.png') });
    await page.keyboard.press('Escape');

    await karte(page, 'Kassenbons & Barausgaben').getByRole('button', { name: 'Mehr zu: Kassenbons & Barausgaben' }).click();
    const belegInfo = page.getByRole('dialog', { name: 'Kassenbons & Barausgaben' });
    await expect(belegInfo).toContainText('Belege, die noch nicht geprüft oder noch nicht bezahlt sind, fehlen hier.');
    await expect(belegInfo).toBeInViewport({ ratio: 1 });
    await page.screenshot({ path: info.outputPath('kassenbons-info-offen.png') });
    await page.keyboard.press('Escape');

    await spalte.getByRole('button', { name: 'Mehr zu: Ergebnis laut Nachkalkulation' }).click();
    await expect(page.getByRole('dialog', { name: 'Ergebnis laut Nachkalkulation' }))
        .toContainText('lässt sich nicht zu „Bleibt übrig“ oben dazurechnen');
    await page.screenshot({ path: info.outputPath('nachkalkulation-info-offen.png') });
    await page.keyboard.press('Escape');

    await inhalt(page).getByRole('heading', { name: 'Entwicklung: Umsatz und was übrig bleibt' }).scrollIntoViewIfNeeded();
    await inhalt(page).getByRole('button', { name: 'Mehr zu: Wie wird der Umsatz gezählt?' }).click();
    const umsatzInfo = page.getByRole('dialog', { name: 'Wie wird der Umsatz gezählt?' });
    await expect(umsatzInfo).toContainText('auch wenn sie noch nicht bezahlt ist');
    await expect(umsatzInfo).toContainText('dieselbe wie in der Rechnungsübersicht (netto)');
    await expect(umsatzInfo).toBeInViewport({ ratio: 1 });
    await page.screenshot({ path: info.outputPath('umsatz-info-offen.png') });
    await page.keyboard.press('Escape');
    await page.screenshot({ path: info.outputPath('verlauf.png') });
});

test('Skonto & Nachlässe: eigene Kachel und Zeile, mindern „Bleibt übrig“', async ({ page }, info) => {
    await stubbeErfolgsanalyse(page, { admin: true, monate: ADMIN_MONATE.map(m => (m.monat === 3 ? { ...m, kundenabzuege: 400 } : m)), fehlend: [] });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/analyse');

    await expect(karte(page, 'Skonto & Nachlässe')).toHaveText(/400,00\s€.*Von Kunden abgezogen, netto/);
    await expect(karte(page, 'Umsatz (netto)')).toHaveText(/45\.000,00\s€/);
    await expect(karte(page, 'Bleibt übrig')).toHaveText(/24\.100,00\s€.*Umsatz minus Abzüge und Ausgaben, vor Steuern/);
    await erwarteKachelReihen(page, ['Bleibt übrig', 'Umsatz (netto)', 'Skonto & Nachlässe', 'Ausgaben']);
    await expect(inhalt(page).getByRole('row', { name: /– Skonto & Nachlässe/ })).toContainText(/400,00\s€/);
    await designPruefung(page, info, 'erfolgsanalyse-skonto', { primaerAktion: inhalt(page).getByRole('button', { name: 'Filtern' }) });
});

test('Erfolgsanalyse ohne Lohnzahlen: neutraler Hinweis statt Betrag, keine „Bleibt übrig“-Linie', async ({ page }, info) => {
    await stubbeErfolgsanalyse(page, {
        admin: false,
        monate: ADMIN_MONATE.map(m => ({ ...m, lohnkosten: null })),
        fehlend: null,
        keineImJahr: null,
    });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/analyse');

    await expect(karte(page, 'Einkauf')).toHaveText(/10\.000,00\s€/);
    for (const name of ['Bleibt übrig', 'Löhne', 'Ausgaben']) {
        await expect(karte(page, name)).toContainText('Nur mit Recht auf Löhne sichtbar');
        await expect(karte(page, name)).not.toContainText('€');
    }
    await expect(lohnHinweis(page)).toHaveCount(0);
    await expect(inhalt(page).getByRole('heading', { name: 'Entwicklung: Umsatz', exact: true })).toBeVisible();

    await designPruefung(page, info, 'erfolgsanalyse-ohne-lohn', {
        primaerAktion: inhalt(page).getByRole('button', { name: 'Filtern' }),
    });
});

test('Mit Recht auf Löhne, aber ohne Admin: fehlende Lohnabrechnungen nur ansehen', async ({ page }, info) => {
    await stubbeErfolgsanalyse(page, { admin: false, monate: ADMIN_MONATE, fehlend: FEHLEND });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/analyse');

    await expect(lohnHinweis(page)).toContainText('Es fehlen 3 Lohnabrechnungen.');
    await expect(lohnHinweis(page)).toContainText('Lohnabrechnungen nachtragen können nur Admins.');
    await expect(lohnHinweis(page).getByRole('listitem')).toHaveCount(3);
    await expect(lohnHinweis(page).getByRole('listitem').getByRole('button')).toHaveCount(0);
    await lohnHinweis(page).scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'fehlende-lohnabrechnungen-nur-ansehen');
});

test('Fehlende Lohnabrechnung nachtragen: Liste wird kürzer, Löhne steigen, „Bleibt übrig“ sinkt', async ({ page }, info) => {
    const gesendet = await stubbeErfolgsanalyse(page, { admin: true, monate: ADMIN_MONATE, fehlend: FEHLEND });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/analyse');
    await expect(karte(page, 'Löhne')).toHaveText(/10\.000,00\s€/);

    await lohnHinweis(page).getByRole('button', { name: 'Lohn für Max Mustermann, April 2026 nachtragen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Lohnabrechnung nachtragen' });
    await expect(dialog.getByRole('combobox', { name: 'Mitarbeiter' })).toHaveText(/Max Mustermann/);
    await expect(dialog.getByRole('combobox', { name: 'Monat' })).toBeDisabled();
    await dialog.getByRole('textbox', { name: 'Bruttolohn in €' }).fill('2.879,80');
    await designPruefung(page, info, 'lohn-nachtragen-dialog', {
        primaerAktion: dialog.getByRole('button', { name: 'Lohnabrechnung speichern' }),
    });
    await dialog.getByRole('button', { name: 'Lohnabrechnung speichern' }).click();

    await expect(page.getByText('Lohnabrechnung für Max Mustermann, April 2026 gespeichert.')).toBeVisible();
    await expect(dialog).toHaveCount(0);
    expect(gesendet).toContainEqual({ methode: 'POST', pfad: '/api/lohnabrechnungen', brutto: '2879.80' });
    await expect(lohnHinweis(page)).toContainText('Es fehlen 2 Lohnabrechnungen.');
    await expect(lohnHinweis(page).getByText('April 2026 · Max Mustermann')).toHaveCount(0);
    await expect(karte(page, 'Löhne')).toHaveText(/12\.879,80\s€/);
    await expect(karte(page, 'Bleibt übrig')).toHaveText(/21\.620,20\s€/);
});

test('Viele fehlende Abrechnungen, langer Name: aufklappen, „Kein Lohn“ und Rückgängig', async ({ page }, info) => {
    const langerName = 'Maximilian-Alexander von Mustermann-Schmidtgruber';
    const viele: Fehlend[] = Array.from({ length: 40 }, (_, i) => ({
        mitarbeiterId: i + 1, mitarbeiterName: i === 0 ? langerName : `Max Mustermann ${i + 1}`, jahr: 2026, monat: 1 + Math.floor(i / 4),
    }));
    const gesendet = await stubbeErfolgsanalyse(page, { admin: true, monate: ADMIN_MONATE, fehlend: viele });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/analyse');

    await expect(lohnHinweis(page)).toContainText('Es fehlen 40 Lohnabrechnungen.');
    await expect(lohnHinweis(page).getByRole('listitem')).toHaveCount(5);
    await designPruefung(page, info, 'fehlende-lohnabrechnungen-zugeklappt', {
        primaerAktion: inhalt(page).getByRole('button', { name: 'Filtern' }),
    });

    const aufklappen = lohnHinweis(page).getByRole('button', { name: 'Alle 40 anzeigen' });
    await expect(aufklappen).toHaveAttribute('aria-expanded', 'false');
    await aufklappen.click();
    await expect(lohnHinweis(page).getByRole('listitem')).toHaveCount(40);
    await expect(lohnHinweis(page).getByRole('button', { name: 'Weniger anzeigen' })).toHaveAttribute('aria-expanded', 'true');

    await lohnHinweis(page).getByRole('button', { name: `Für ${langerName} im Januar 2026 keinen Lohn erwarten` }).click();
    await expect(page.getByText(`Für ${langerName} wird im Januar 2026 kein Lohn erwartet.`)).toBeVisible();
    await expect(lohnHinweis(page)).toContainText('Es fehlen 39 Lohnabrechnungen.');
    await page.screenshot({ path: info.outputPath('kein-lohn-toast.png') });

    await page.getByRole('button', { name: 'Rückgängig' }).click();
    await expect(lohnHinweis(page)).toContainText('Es fehlen 40 Lohnabrechnungen.');
    expect(gesendet.map(g => g.methode)).toEqual(['PUT', 'DELETE']);
    expect(gesendet[1].pfad).toBe('/api/lohnabrechnungen/kein-lohn?mitarbeiterId=1&jahr=2026&monat=1');
});

test('Jahr ganz ohne Lohnabrechnungen: Hinweis und freies Nachtragen', async ({ page }, info) => {
    await stubbeErfolgsanalyse(page, { admin: true, monate: ADMIN_MONATE, fehlend: [], keineImJahr: true });
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/analyse');

    await expect(lohnHinweis(page)).toContainText('sind keine Lohnabrechnungen hinterlegt. Die Löhne fehlen in den Ausgaben, „Bleibt übrig“ ist dadurch zu hoch.');
    await lohnHinweis(page).getByRole('button', { name: 'Lohnabrechnung nachtragen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Lohnabrechnung nachtragen' });
    await expect(dialog.getByRole('combobox', { name: 'Mitarbeiter' })).toBeEnabled();
    await expect(dialog.getByRole('combobox', { name: 'Jahr' })).toBeDisabled();
    await page.screenshot({ path: info.outputPath('keine-im-jahr-dialog.png') });
});
