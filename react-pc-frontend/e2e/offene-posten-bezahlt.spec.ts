import { test, expect } from './hilfen/test';
import { stubbeFinanzenSichtbarkeit } from './hilfen/api';
import type { Page } from '@playwright/test';
import { designPruefung } from './hilfen/design';

/**
 * Geldeingang im Offene-Posten-Center: Der Haken „Bezahlt“ fragt nach dem Tag, rechnet das Skonto aus und lässt
 * sich wieder zurücknehmen. Schlägt das Speichern fehl, steht die Meldung als Toast da und nichts ändert sich.
 *
 * Die Uhr steht auf dem 12.10.2026, einen Tag nach der Skontofrist. Alle Namen sind Dummy-Daten (DSGVO).
 */
const rechnung = {
    id: 7,
    rechnungsnummer: 'RE-2026-001',
    rechnungsdatum: '2026-10-01',
    faelligkeitsdatum: '2026-10-15',
    rechnungsbetrag: 1190,
    bezahlt: false,
    skontoProzent: 2, skontoTage: 10, skontoFrist: '2026-10-11', skontoAbgelaufen: true, betragMitSkonto: 1166.2,
    bezahltAm: null, gezahltBrutto: null, abzugBrutto: null, abzugNetto: null, abzugSteuer: null, abzugArt: null,
    mahnung: false,
    projektId: 3,
    projektAuftragsnummer: 'P-2026-003',
    projektKunde: 'Max Mustermann',
};

interface Zahlung { bezahlt: boolean; bezahltAm?: string; gezahltBrutto?: number; restErlassen?: boolean }

/** Stubbt die Seite mit Zustand; mit `konflikt` scheitert jedes Speichern mit 409. Liefert alle gesendeten Zahlungen. */
async function stubbeApi(page: Page, konflikt?: string): Promise<Zahlung[]> {
    const gesendet: Zahlung[] = [];
    let stand: Record<string, unknown> = rechnung;
    await page.clock.setFixedTime(new Date('2026-10-12T10:00:00'));
    await page.route('**/api/**', async (route) => {
        const url = new URL(route.request().url());
        const json = (body: unknown, status = 200) =>
            route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
        if (url.pathname === '/api/auth/me') return json({ id: 1, username: 'test', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: true, requiresInitialSetup: false });
        if (url.pathname === '/api/notifications/summary') return json({ totalCount: 0, categories: [], recentItems: [] });
        if (url.pathname === '/api/firma') return json({});
        // Wie das Backend: Die Liste enthält nur unbezahlte Rechnungen.
        if (url.pathname === '/api/projekte/offene-posten') return json(stand.bezahlt ? [] : [stand]);
        // Bezahlte Kundenrechnungen der letzten 12 Monate (nur mit „Bezahlte anzeigen“).
        if (url.pathname === '/api/projekte/offene-posten/bezahlt') return json(stand.bezahlt ? [stand] : []);
        if (url.pathname === '/api/projekte/dokumente/7/bezahlt' && route.request().method() === 'PUT') {
            if (konflikt) return json({ status: 409, message: konflikt, fields: [] }, 409);
            const zahlung = route.request().postDataJSON() as Zahlung;
            gesendet.push(zahlung);
            stand = !zahlung.bezahlt ? rechnung : {
                ...rechnung, ...zahlung,
                ...(zahlung.gezahltBrutto === 1166.2 && { abzugBrutto: 23.8, abzugNetto: 20, abzugSteuer: 3.8, abzugArt: zahlung.restErlassen ? 'NACHLASS' : 'SKONTO' }),
            };
            return json(stand);
        }
        return json([]);
    });
    await stubbeFinanzenSichtbarkeit(page);
    return gesendet;
}

const haken = (page: Page) => page.getByRole('checkbox', { name: 'Bezahlt', exact: true });
const meldungen = (page: Page) => page.getByRole('region', { name: 'Meldungen' });
const zahlungsDialog = (page: Page) => page.getByRole('dialog', { name: 'Ist das Geld da?' });

test('Zu wenig Geld: erst nach „Den Rest verlange ich nicht mehr“ geht es weiter; bei einem Konflikt bleibt alles offen', async ({ page }, testInfo) => {
    const meldung = 'Jemand anders hat diese Daten gerade gespeichert. Deine Änderungen wurden nicht übernommen — bitte neu laden.';
    await stubbeApi(page, meldung);
    await page.goto('/offeneposten');
    await haken(page).click();

    const dialog = zahlungsDialog(page);
    const speichern = dialog.getByRole('button', { name: /als bezahlt markieren/i });
    // Heute ist die Frist vorbei, also der volle Betrag.
    await expect(dialog.getByTestId('erwarteter-betrag')).toHaveText(/1\.190,00\s€/);
    await dialog.getByRole('button', { name: 'Anderer Betrag eingegangen' }).click();
    await dialog.getByLabel('Eingegangener Betrag').fill('1000');
    await expect(dialog.getByRole('status')).toContainText(/Die Skontofrist ist am 11\.10\.2026 abgelaufen\. Es fehlen 190,00\s€\./);
    await expect(speichern).toBeDisabled();
    await designPruefung(page, testInfo, 'kundenzahlung-zu-wenig');
    await dialog.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' }).check();
    await speichern.click();

    await expect(meldungen(page).getByText(meldung)).toBeVisible();
    await expect(dialog.getByLabel('Eingegangener Betrag')).toHaveValue('1000');
    await dialog.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(dialog).toBeHidden();
    await expect(haken(page)).not.toBeChecked();
    await expect(haken(page)).toBeEnabled();
    await designPruefung(page, testInfo, 'offene-posten-bezahlt-konflikt');
});

test('Mit Skonto bezahlt: Tag eintragen, Betrag stimmt, in „Bezahlte anzeigen“ sehen, korrigieren und zurücknehmen', async ({ page }, testInfo) => {
    const gesendet = await stubbeApi(page);
    await page.goto('/offeneposten');
    await haken(page).click();

    const dialog = zahlungsDialog(page);
    await dialog.getByRole('button', { name: 'Bezahlt am' }).click();
    await page.getByLabel('Datum eingeben').fill('10.10.2026');
    await page.getByLabel('Datum eingeben').press('Enter');
    await expect(dialog.getByTestId('erwarteter-betrag')).toHaveText(/1\.166,20\s€/);
    await expect(dialog).toContainText(/Rechnung 1\.190,00\s€ − 2\s% Skonto 23,80\s€, Frist bis 11\.10\.2026/);
    const stimmt = dialog.getByRole('button', { name: 'Stimmt, als bezahlt markieren' });
    await designPruefung(page, testInfo, 'kundenzahlung-mit-skonto', { primaerAktion: stimmt });
    await stimmt.click();

    await expect(page.getByText('Alle Rechnungen wurden bezahlt.')).toBeVisible();
    await expect(meldungen(page).getByText(/Rechnung RE-2026-001 als bezahlt markiert \(1\.166,20\s€\)/)).toBeVisible();
    expect(gesendet).toEqual([{ bezahlt: true, bezahltAm: '2026-10-10', gezahltBrutto: 1166.2, restErlassen: false }]);

    await page.getByRole('checkbox', { name: 'Bezahlte anzeigen' }).check();
    const zeile = page.locator('tr[data-bezahlt]', { hasText: 'RE-2026-001' });
    await expect(zeile).toContainText('bezahlt am 10.10.2026');
    await expect(zeile).toContainText(/Skonto −23,80\s€/);
    await expect(zeile.getByText('genutzt')).toBeVisible();
    // Die bezahlte Rechnung zählt nicht zu den offenen Posten.
    await expect(page.getByText('Offene Summe').locator('xpath=following-sibling::p')).toHaveText('0,00 €');
    await page.getByRole('button', { name: 'Mehr zu: Bezahlte anzeigen' }).click();
    await expect(page.getByRole('dialog', { name: 'Bezahlte anzeigen' })).toContainText('Stornierte Rechnungen erscheinen hier nicht.');
    await page.keyboard.press('Escape');
    await designPruefung(page, testInfo, 'offene-posten-bezahlte-anzeigen');

    // In der Frist voll gezahlt: nur ein Hinweis, nichts zu bestätigen.
    const korrektur = page.getByRole('dialog', { name: 'Zahlung bearbeiten' });
    await zeile.getByRole('button', { name: /Bearbeiten|bearbeiten/ }).click();
    await korrektur.getByRole('button', { name: 'Anderer Betrag eingegangen' }).click();
    await korrektur.getByRole('button', { name: 'Voller Betrag' }).click();
    await expect(korrektur.getByText(/^23,80\s€ mehr, als mit Skonto nötig war\.$/)).toBeVisible();
    await designPruefung(page, testInfo, 'kundenzahlung-ohne-abzug');
    await korrektur.getByRole('button', { name: 'Abbrechen' }).click();

    // Nur das Datum korrigieren, hier auf nach der Frist: Der Geldeingang bleibt, der Rest muss erlassen werden.
    await zeile.getByRole('button', { name: /Bearbeiten|bearbeiten/ }).click();
    await korrektur.getByRole('button', { name: 'Bezahlt am' }).click();
    await page.getByLabel('Datum eingeben').fill('12.10.2026');
    await page.getByLabel('Datum eingeben').press('Enter');
    await expect(korrektur.getByLabel('Eingegangener Betrag')).toHaveValue('1166,20');
    await expect(korrektur.getByRole('status')).toContainText(/Es fehlen 23,80\s€\./);
    const speichern = korrektur.getByRole('button', { name: 'Speichern' });
    await expect(speichern).toBeDisabled();
    await designPruefung(page, testInfo, 'kundenzahlung-datum-korrigiert');
    await korrektur.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' }).check();
    await speichern.click();
    await expect(zeile).toContainText(/Nachlass −23,80\s€/);
    expect(gesendet.at(-1)).toEqual({ bezahlt: true, bezahltAm: '2026-10-12', gezahltBrutto: 1166.2, restErlassen: true });

    await haken(page).click();
    await page.getByRole('dialog', { name: 'Rechnung wieder offen?' }).getByRole('button', { name: 'Wieder offen' }).click();
    await expect(meldungen(page).getByText('Die Rechnung ist wieder offen.')).toBeVisible();
    expect(gesendet.at(-1)).toEqual({ bezahlt: false });
    await expect(page.locator('tr[data-dokument-id="7"]:not([data-bezahlt])')).toBeVisible();
    await expect(haken(page)).not.toBeChecked();
    await expect(page.getByText('Offene Summe').locator('xpath=following-sibling::p')).toHaveText('1.190,00 €');
});

test('erklärt am Status, was der Haken im Hintergrund auslöst', async ({ page }, testInfo) => {
    await stubbeApi(page);
    await page.goto('/offeneposten');

    await page.getByRole('button', { name: /Haken „Bezahlt“/ }).click();

    await expect(page.getByText(/gilt das Projekt als bezahlt und wird automatisch beendet/)).toBeVisible();
    await designPruefung(page, testInfo, 'offene-posten-bezahlt-info');
});

test('Eingangsrechnungen: zeigt bei einem Konflikt die Meldung und lässt den Haken offen', async ({ page }, testInfo) => {
    const meldung = 'Jemand anders hat diese Daten gerade gespeichert. Deine Änderungen wurden nicht übernommen — bitte neu laden.';
    await stubbeApi(page);
    const lieferantenRechnung = {
        id: 11, dokumentId: 21, lieferantId: 31, lieferantName: 'Musterstahl GmbH',
        dokumentNummer: 'ER-2026-011', dokumentDatum: '2026-10-01', zahlungsziel: '2026-10-31',
        betragNetto: 100, betragBrutto: 119, bezahlt: false, bezahltAm: null, bereitsGezahlt: false,
        zahlungsart: null, dateiname: 'er-011.pdf', pdfUrl: '/api/dokumente/er-011.pdf',
        ueberfaellig: false, genehmigt: true, darfGenehmigen: true,
        skontoTage: null, skontoProzent: null, nettoTage: null, skontoFrist: null,
        skontoVerbleibendeTage: null, skontoAbgelaufen: false, tatsaechlichGezahlt: null, mitSkonto: false,
    };
    // Nach stubbeApi registriert, damit diese Route zuerst greift.
    await page.route('**/api/offene-posten/eingang**', route => route.request().method() === 'PUT'
        ? route.fulfill({ status: 409, contentType: 'application/json', body: JSON.stringify({ status: 409, message: meldung, fields: [] }) })
        : route.fulfill({ contentType: 'application/json', body: JSON.stringify([lieferantenRechnung]) }));
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/offeneposten?tab=eingang');

    const haken = page.getByRole('checkbox', { name: 'Offen' });
    await haken.click();
    // Der Haken fragt zuerst nach dem gezahlten Betrag; gespeichert wird erst im Dialog.
    const dialog = page.getByRole('dialog', { name: 'Wie viel hast du bezahlt?' });
    await dialog.getByRole('button', { name: 'Als bezahlt markieren' }).click();

    await expect(page.getByRole('region', { name: 'Meldungen' }).getByText(meldung)).toBeVisible();
    // Bei einem Fehler bleibt der Dialog mit der Eingabe offen.
    await expect(dialog.getByLabel('Gezahlter Betrag (brutto)')).toHaveValue('119,00');
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(page.getByRole('checkbox', { name: 'Offen' })).not.toBeChecked();
    await expect(page.getByRole('checkbox', { name: 'Offen' })).toBeEnabled();
    await designPruefung(page, testInfo, 'eingangsrechnungen-bezahlt-konflikt');

    // Der Genehmigt-Haken ist eine versteckte Checkbox: Fokus per Tastatur muss sichtbar sein.
    const genehmigt = page.getByRole('checkbox', { name: 'Genehmigung zurücknehmen' });
    await genehmigt.focus();
    await expect(genehmigt).toBeFocused();
    const ring = await genehmigt.evaluate(el => getComputedStyle(el.closest('label')!).boxShadow);
    expect(ring).not.toBe('none');
    await designPruefung(page, testInfo, 'eingangsrechnungen-genehmigt-fokus');
});
