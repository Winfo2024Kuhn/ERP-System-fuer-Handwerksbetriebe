import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Mahnung an einen Kunden ohne E-Mail-Adresse: „Nicht versendet“, drucken, nach der
 * Rückfrage steht das Druckdatum da. /api ist gestubbt, nur Dummy-Daten (DSGVO).
 */
const basis = { bezahlt: false, mahnung: false, rechnungsbetrag: 1190 };
const rechnung = (id: number, nummer: string, kunde: string) => ({
    ...basis, id, rechnungsnummer: nummer, rechnungsdatum: '2026-11-01', emailVersandDatum: '2026-11-01', faelligkeitsdatum: '2026-11-15',
    url: `/api/dokumente/${id}.pdf`, projektId: id, projektAuftragsnummer: `2026/11/0960${id}`, projektKunde: kunde,
});
const erinnerung = (id: number, zu: number, nummer: string) => ({
    ...basis, id, mahnung: true, mahnstufe: 'ZAHLUNGSERINNERUNG', referenzDokumentId: zu, rechnungsnummer: `${nummer}-Z`,
    rechnungsdatum: '2026-12-01', faelligkeitsdatum: null as string | null, url: `/api/dokumente/${id}.pdf`, perPost: true, gedrucktAm: null as string | null,
});

/** Eine leere A4-Seite, die der PDF-Betrachter wirklich lädt. */
const LEERES_PDF = '%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n'
    + '3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]>>endobj\ntrailer<</Size 4/Root 1 0 R>>\n%%EOF';

// Der volle Chromium lädt ein PDF im iframe, der sonst genutzte schlanke Test-Browser nicht.
test.use({ channel: 'chromium' });

const json = (route: Route, body: unknown) => route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });

async function stubbeApi(page: Page) {
    const offen = erinnerung(70, 1, 'RE-2026-001');
    const posten = [
        rechnung(1, 'RE-2026-001', 'Max Mustermann'), offen,
        rechnung(2, 'RE-2026-002', 'Musterbau und Beispielverwaltung GmbH & Co. KG'), { ...erinnerung(71, 2, 'RE-2026-002'), gedrucktAm: '2026-12-05', faelligkeitsdatum: '2026-12-12' },
        rechnung(3, 'RE-2026-003', 'Erika Musterfrau'), { ...erinnerung(72, 3, 'RE-2026-003'), perPost: false, emailVersandDatum: '2026-12-01', faelligkeitsdatum: '2026-12-08' },
    ];
    const daten = () => ({ id: 70, url: offen.url, rechnungsdatum: offen.rechnungsdatum, faelligkeitsdatum: offen.faelligkeitsdatum, gedrucktAm: offen.gedrucktAm });
    // Nur `print()` ist ersetzt: Der Druckdialog „steht offen“, bis der Test ihn mit `schliesseDruckdialog`
    // zumacht. Solange hat die Seite keinen Fokus; danach kommt wie im echten Browser kein `focus`-Ereignis,
    // weil der Fokus im Druckfenster mit dem PDF bleibt.
    await page.addInitScript(() => {
        window.print = () => {
            const seite = window.top!.document;
            seite.hasFocus = () => false;
            seite.documentElement.dataset.druckdialog = `offen, ${document.contentType}, ${seite.activeElement?.tagName}`;
        };
    });
    await page.route('**/api/**', (route) => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'test', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma') return json(route, {});
        if (pfad === '/api/projekte/offene-posten') return json(route, posten);
        if (pfad.endsWith('.pdf')) return route.fulfill({ contentType: 'application/pdf', body: LEERES_PDF });
        if (pfad === '/api/mahnwesen/mahnungen/70/druck-vorbereiten') {
            offen.rechnungsdatum = '2026-12-28';
            return json(route, daten());
        }
        if (pfad === '/api/mahnwesen/mahnungen/70/gedruckt') {
            offen.gedrucktAm = '2026-12-28';
            offen.faelligkeitsdatum = '2027-01-04';
            return json(route, daten());
        }
        return json(route, []);
    });
    await stubbeFinanzenSichtbarkeit(page);
}

const schliesseDruckdialog = (page: Page) => page.evaluate(() => { document.hasFocus = () => true; });

const mahnZeile = (page: Page) => page.locator('tr', { hasText: 'RE-2026-001-Z' });

test('Mahnung ohne E-Mail-Adresse drucken: danach steht das Druckdatum da', async ({ page }, testInfo) => {
    await stubbeApi(page);
    await page.goto('/offeneposten');

    const zeile = mahnZeile(page);
    const knopf = zeile.getByRole('button', { name: 'RE-2026-001-Z drucken' });
    await expect(zeile.getByText('Nicht versendet')).toBeVisible();
    await expect(page.getByText('1 Mahnung zum Drucken')).toBeVisible();
    await expect(zeile.getByRole('cell', { name: 'ab Druck', exact: true })).toBeVisible();
    await expect(zeile.getByRole('button', { name: 'Vorschau öffnen. Datum und Frist setzt erst „Drucken“.' })).toBeVisible();
    // Ganz im Bild, nicht nur angeschnitten: Die letzte Spalte rutschte auf 14 Zoll aus der Tabelle.
    await expect(knopf).toBeInViewport({ ratio: 1 });
    await expect(page.getByRole('checkbox', { name: 'Bezahlt', exact: true }).first()).toBeInViewport({ ratio: 1 });
    await designPruefung(page, testInfo, 'mahnung-post-nicht-versendet', { primaerAktion: knopf });

    await knopf.click();
    const frage = page.getByRole('dialog', { name: 'Wurde die Zahlungserinnerung gedruckt?' });
    await expect(page.locator('html')).toHaveAttribute('data-druckdialog', 'offen, application/pdf, IFRAME');
    await expect(frage).toHaveCount(0);
    await expect(knopf).toBeDisabled();
    await schliesseDruckdialog(page);
    await expect(frage).toBeVisible();
    await designPruefung(page, testInfo, 'mahnung-post-rueckfrage', { primaerAktion: frage.getByRole('button', { name: 'Ja, gedruckt' }) });

    await frage.getByRole('button', { name: 'Ja, gedruckt' }).click();
    await expect(zeile.getByText('Gedruckt am 28.12.2026')).toBeVisible();
    await expect(zeile.getByText('4.1.2027')).toBeVisible();
    await expect(zeile.getByText('ab Druck')).toHaveCount(0);
    await expect(zeile.getByText('Nicht versendet')).toHaveCount(0);
    await expect(page.getByText('1 Mahnung zum Drucken')).toHaveCount(0);
    await designPruefung(page, testInfo, 'mahnung-post-gedruckt');
});

/** So viel Platz bleibt neben der Tabelle, wenn sie so schmal wie möglich wird; negativ = sie muss scrollen. */
const reserve = (page: Page) => page.locator('table').first().evaluate(tabelle => {
    const breite = tabelle.style.width;
    tabelle.style.width = 'min-content';
    const frei = tabelle.parentElement!.clientWidth - tabelle.getBoundingClientRect().width;
    tabelle.style.width = breite;
    return Math.round(frei);
});

test('Tabelle passt auch mit breiterer Schrift ganz ins Bild', async ({ page }, testInfo) => {
    await stubbeApi(page);
    await page.goto('/offeneposten');
    const zeile = mahnZeile(page);
    await expect(zeile.getByText('Nicht versendet')).toBeVisible();

    // Windows und Linux haben breitere Systemschriften als der Mac. Mehr Buchstabenabstand
    // stellt das auf jedem Rechner nach, ohne dass eine bestimmte Schrift installiert sein muss.
    await page.addStyleTag({ content: 'table, table * { letter-spacing: 0.06em !important; }' });

    expect(await reserve(page)).toBeGreaterThanOrEqual(0);
    await expect(zeile.getByRole('button', { name: 'RE-2026-001-Z drucken' })).toBeInViewport({ ratio: 1 });
    // Der schon gedruckte Brief hat mit „Gedruckt am …“ den breitesten Text in der Spalte „Versandt“.
    await expect(page.locator('tr', { hasText: 'RE-2026-002-Z' }).getByText('05.12.2026')).toBeVisible();
    await expect(page.getByText('Bezahlt', { exact: true }).first()).toBeInViewport({ ratio: 1 });
    await designPruefung(page, testInfo, 'mahnung-post-breite-schrift');
});

test('Info-Knopf erklärt, was beim Drucken passiert', async ({ page }, testInfo) => {
    await stubbeApi(page);
    await page.goto('/offeneposten');

    await page.getByRole('button', { name: 'Mehr zu: Nicht versendet' }).click();
    await expect(page.getByRole('dialog', { name: 'Nicht versendet' })).toContainText('Die Zahlungsfrist beginnt erst mit dem Druck.');
    await designPruefung(page, testInfo, 'mahnung-post-info');
});
