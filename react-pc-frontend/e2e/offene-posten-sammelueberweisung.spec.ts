import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Lieferantenrechnungen im Offene-Posten-Center: „Bezahlt“ fragt nach dem gezahlten
 * Betrag (mit Skonto-Schnellwahl), und mehrere Rechnungen lassen sich als
 * Sammelüberweisung herunterladen und danach in einem Schritt als bezahlt markieren.
 * /api ist gestubbt, nur Dummy-Daten (DSGVO).
 */

const IBAN_A = 'DE89370400440532013000';
const IBAN_B = 'DE02120300000000202051';

const basis = {
    dokumentId: 0, lieferantId: 0, dokumentDatum: '2026-12-01', zahlungsziel: '2026-12-31',
    bezahlt: false, bezahltAm: null, bereitsGezahlt: false, zahlungsart: null, dateiname: 'rechnung.pdf',
    pdfUrl: null, ueberfaellig: false, genehmigt: true, darfGenehmigen: true,
    skontoTage: null, skontoProzent: null, nettoTage: null, skontoFrist: null, skontoVerbleibendeTage: null,
    skontoAbgelaufen: false, tatsaechlichGezahlt: null, mitSkonto: false, gezahltBestaetigen: false,
};

const MIT_SKONTO = {
    ...basis, id: 11, dokumentId: 21, lieferantId: 31, lieferantName: 'Musterstahl GmbH', dokumentNummer: 'ER-2026-011',
    betragNetto: 1000, betragBrutto: 1190, skontoTage: 10, skontoProzent: 2, nettoTage: 30,
    skontoFrist: '2099-12-31', skontoVerbleibendeTage: 9, vorschlagGezahltBrutto: 1166.2, betragMitSkonto: 1166.2, ueberweisungSperrgrund: null,
};
const OHNE_SKONTO = {
    ...basis, id: 12, dokumentId: 22, lieferantId: 32, lieferantName: 'Muster Metallhandel KG', dokumentNummer: 'ER-2026-012',
    betragNetto: 500, betragBrutto: 595, vorschlagGezahltBrutto: 595, ueberweisungSperrgrund: null,
};
const GESPERRT = {
    ...basis, id: 13, dokumentId: 23, lieferantId: 33, lieferantName: 'Beispiel Werkzeuge GmbH', dokumentNummer: 'ER-2026-013',
    betragNetto: 200, betragBrutto: 238, vorschlagGezahltBrutto: 238, ueberweisungSperrgrund: 'Bankverbindung noch nicht bestätigt',
};

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

interface Mitschrift {
    bezahlt: unknown[];
    datei: unknown[];
    sammelBezahlt: unknown[];
}

/** Stubbt die Seite; bezahlte Rechnungen verschwinden wie beim Backend aus der Liste. */
async function stubbeApi(page: Page, sperrgrundInVorschau: string | null = null, rechnungen: object[] = [MIT_SKONTO, OHNE_SKONTO, GESPERRT], admin = true): Promise<Mitschrift> {
    const offen = new Map((rechnungen as { id: number }[]).map(r => [r.id, { ...r }]));
    const mitschrift: Mitschrift = { bezahlt: [], datei: [], sammelBezahlt: [] };
    await page.route('**/api/**', (route) => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        const methode = anfrage.method();
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.buero', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma') return json(route, {});
        if (pfad === '/api/offene-posten/eingang' && methode === 'GET') return json(route, [...offen.values()]);
        const bezahlt = pfad.match(/^\/api\/offene-posten\/eingang\/(\d+)\/bezahlt$/);
        if (bezahlt && methode === 'PUT') {
            mitschrift.bezahlt.push(anfrage.postDataJSON());
            offen.delete(Number(bezahlt[1]));
            return json(route, {});
        }
        if (pfad === '/api/offene-posten/eingang/sammelueberweisung/vorschau') {
            const { ids, ausfuehrungsdatum } = anfrage.postDataJSON() as { ids: number[]; ausfuehrungsdatum: string };
            const antwort = vorschau(ids, ausfuehrungsdatum);
            // Der Server darf auch eine vorher ankreuzbare Rechnung noch sperren (Stand hat sich geändert).
            if (!sperrgrundInVorschau) return json(route, antwort);
            const posten = antwort.posten.map(p => ({ ...p, sperrgrund: sperrgrundInVorschau }));
            return json(route, { ...antwort, posten, anzahl: 0, summe: 0 });
        }
        if (pfad === '/api/offene-posten/eingang/sammelueberweisung') {
            const body = anfrage.postDataJSON() as { ausfuehrungsdatum: string };
            mitschrift.datei.push(body);
            return route.fulfill({
                status: 200,
                contentType: 'application/xml',
                headers: { 'Content-Disposition': `attachment; filename="Sammelueberweisung_${body.ausfuehrungsdatum}.xml"` },
                body: '<?xml version="1.0" encoding="UTF-8"?><Document/>',
            });
        }
        if (pfad === '/api/offene-posten/eingang/bezahlt-sammel') {
            const body = anfrage.postDataJSON() as { posten: { id: number }[] };
            mitschrift.sammelBezahlt.push(body);
            body.posten.forEach(p => offen.delete(p.id));
            return json(route, { anzahl: body.posten.length, uebersprungen: 0 });
        }
        return json(route, []);
    });
    await stubbeFinanzenSichtbarkeit(page);
    return mitschrift;
}

function vorschau(ids: number[], datum: string) {
    const posten = ids.map((id) => {
        if (id === MIT_SKONTO.id) {
            return {
                id, lieferantName: MIT_SKONTO.lieferantName, dokumentNummer: MIT_SKONTO.dokumentNummer, betrag: 1166.2, betragBrutto: 1190,
                skontoBetrag: 1166.2, skontoProzent: 2, skontoFrist: MIT_SKONTO.skontoFrist, mitSkonto: true,
                iban: IBAN_A, kontoinhaber: 'Musterstahl GmbH', verwendungszweck: 'Rechnung ER-2026-011 vom 01.12.2026', sperrgrund: null,
            };
        }
        if (id === OHNE_SKONTO.id) {
            return {
                id, lieferantName: OHNE_SKONTO.lieferantName, dokumentNummer: OHNE_SKONTO.dokumentNummer, betrag: 595, betragBrutto: 595,
                skontoBetrag: null, skontoProzent: null, skontoFrist: null, mitSkonto: false,
                iban: IBAN_B, kontoinhaber: 'Muster Metallhandel KG', verwendungszweck: 'Rechnung ER-2026-012 vom 01.12.2026', sperrgrund: null,
            };
        }
        return {
            id, lieferantName: GESPERRT.lieferantName, dokumentNummer: GESPERRT.dokumentNummer, betrag: 238, betragBrutto: 238,
            skontoBetrag: null, skontoProzent: null, skontoFrist: null, mitSkonto: false,
            iban: null, kontoinhaber: null, verwendungszweck: '', sperrgrund: GESPERRT.ueberweisungSperrgrund,
        };
    });
    const frei = posten.filter(p => p.sperrgrund === null);
    return {
        posten, anzahl: frei.length, summe: frei.reduce((s, p) => s + p.betrag, 0),
        auftraggeberName: 'Muster Metallbau', auftraggeberIban: 'AT611904300234573201', auftraggeberFehler: null,
        ausfuehrungsdatum: datum,
    };
}

const zeile = (page: Page, nummer: string) => page.locator('tr', { hasText: nummer });
const meldungen = (page: Page) => page.getByRole('region', { name: 'Meldungen' });

test('Bezahlt mit Skonto: Dialog fragt den Betrag ab, Schnellwahl setzt den vollen Betrag', async ({ page }, testInfo) => {
    const mitschrift = await stubbeApi(page);
    await page.goto('/offeneposten?tab=eingang');

    await zeile(page, 'ER-2026-011').getByRole('checkbox', { name: 'Offen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Wie viel hast du bezahlt?' });
    const betrag = dialog.getByLabel('Gezahlter Betrag (brutto)');
    await expect(betrag).toHaveValue('1166,20');
    await expect(dialog).toContainText('mit 2 % Skonto');
    await designPruefung(page, testInfo, 'eingangsrechnung-bezahlt-skonto', {
        primaerAktion: dialog.getByRole('button', { name: 'Als bezahlt markieren' }),
    });

    // Leer gelassen: eigene Meldung, nichts wird gespeichert.
    await betrag.fill('');
    await dialog.getByRole('button', { name: 'Als bezahlt markieren' }).click();
    await expect(dialog.getByText('Bitte gib einen Betrag über 0 € ein.')).toBeVisible();
    expect(mitschrift.bezahlt).toHaveLength(0);

    await dialog.getByRole('button', { name: /Voller Betrag/ }).click();
    await expect(betrag).toHaveValue('1190,00');
    await dialog.getByRole('button', { name: 'Als bezahlt markieren' }).click();

    await expect(dialog).toBeHidden();
    await expect(meldungen(page).getByText(/ER-2026-011 als bezahlt markiert/)).toBeVisible();
    expect(mitschrift.bezahlt).toEqual([{ bezahlt: true, gezahltBrutto: 1190 }]);
    await expect(zeile(page, 'ER-2026-011')).toHaveCount(0);
});

test('Sammelüberweisung: auswählen, Betrag anpassen, Datei laden, als bezahlt markieren', async ({ page }, testInfo) => {
    const mitschrift = await stubbeApi(page);
    await page.goto('/offeneposten?tab=eingang');

    // Gesperrte Rechnung lässt sich nicht auswählen, der Grund steht dabei.
    const gesperrt = zeile(page, 'ER-2026-013').getByRole('checkbox', { name: 'ER-2026-013 für Überweisung auswählen' });
    await expect(gesperrt).toBeDisabled();

    await page.getByRole('checkbox', { name: 'Alle überweisbaren Rechnungen auswählen' }).check();
    const leiste = page.getByRole('region', { name: 'Ausgewählte Rechnungen' });
    await expect(leiste).toContainText('2 Rechnungen');
    await expect(leiste).toContainText('1.761,20');
    await designPruefung(page, testInfo, 'sammelueberweisung-leiste', {
        primaerAktion: leiste.getByRole('button', { name: 'Überweisung herunterladen', exact: true }),
    });

    await leiste.getByRole('button', { name: 'Überweisung herunterladen', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'Sammelüberweisung' });
    const skontoBetrag = dialog.getByRole('textbox', { name: 'Betrag für ER-2026-011' });
    await expect(skontoBetrag).toHaveValue('1166,20');
    await expect(dialog).toContainText('DE89 3704 0044 0532 0130 00');
    await designPruefung(page, testInfo, 'sammelueberweisung-dialog', {
        primaerAktion: dialog.getByRole('button', { name: 'Datei herunterladen', exact: true }),
    });

    // Eigener Betrag (z. B. Teilzahlung) und Summe zieht mit.
    await skontoBetrag.fill('1000');
    await expect(dialog).toContainText('1.595,00');

    const download = page.waitForEvent('download');
    await dialog.getByRole('button', { name: 'Datei herunterladen', exact: true }).click();
    expect((await download).suggestedFilename()).toMatch(/^Sammelueberweisung_\d{4}-\d{2}-\d{2}\.xml$/);
    expect(mitschrift.datei).toEqual([expect.objectContaining({
        posten: [{ id: 11, betrag: 1000 }, { id: 12, betrag: 595 }],
    })]);

    await expect(dialog.getByText('Datei gespeichert')).toBeVisible();
    await designPruefung(page, testInfo, 'sammelueberweisung-gespeichert', {
        primaerAktion: dialog.getByRole('button', { name: 'Als bezahlt markieren' }),
    });
    await dialog.getByRole('button', { name: 'Als bezahlt markieren' }).click();

    await expect(dialog).toBeHidden();
    await expect(meldungen(page).getByText('2 Rechnungen als bezahlt markiert.')).toBeVisible();
    const datum = (mitschrift.datei[0] as { ausfuehrungsdatum: string }).ausfuehrungsdatum;
    expect(mitschrift.sammelBezahlt).toEqual([{
        bezahltAm: datum,
        posten: [{ id: 11, gezahltBrutto: 1000 }, { id: 12, gezahltBrutto: 595 }],
    }]);
    await expect(zeile(page, 'ER-2026-011')).toHaveCount(0);
    await expect(leiste).toBeHidden();
});

test('Buchhaltung ohne Genehmigungsrecht: Haken setzen, Datei laden, als bezahlt markieren', async ({ page }, testInfo) => {
    // Recht „Genehmigte Rechnungen sehen“: nur freigegebene Rechnungen, alle mit darfGenehmigen=false.
    const nurSehen = [MIT_SKONTO, OHNE_SKONTO, GESPERRT].map(r => ({ ...r, darfGenehmigen: false }));
    const mitschrift = await stubbeApi(page, null, nurSehen, false);
    await page.goto('/offeneposten?tab=eingang');

    // Genehmigen bleibt gesperrt, Überweisen geht.
    await expect(zeile(page, 'ER-2026-012').getByRole('checkbox', { name: 'Genehmigung zurücknehmen' })).toBeDisabled();
    await expect(zeile(page, 'ER-2026-013').getByRole('checkbox', { name: 'ER-2026-013 für Überweisung auswählen' })).toBeDisabled();
    await zeile(page, 'ER-2026-012').getByRole('checkbox', { name: 'ER-2026-012 für Überweisung auswählen' }).check();
    const leiste = page.getByRole('region', { name: 'Ausgewählte Rechnungen' });
    const knopf = leiste.getByRole('button', { name: 'Überweisung herunterladen', exact: true });
    await designPruefung(page, testInfo, 'sammelueberweisung-buchhaltung', { primaerAktion: knopf });

    await knopf.click();
    const dialog = page.getByRole('dialog', { name: 'Sammelüberweisung' });
    const download = page.waitForEvent('download');
    await dialog.getByRole('button', { name: 'Datei herunterladen', exact: true }).click();
    expect((await download).suggestedFilename()).toMatch(/^Sammelueberweisung_\d{4}-\d{2}-\d{2}\.xml$/);
    expect(mitschrift.datei).toEqual([expect.objectContaining({ posten: [{ id: 12, betrag: 595 }] })]);

    await dialog.getByRole('button', { name: 'Als bezahlt markieren' }).click();
    await expect(meldungen(page).getByText('1 Rechnung als bezahlt markiert.')).toBeVisible();
    expect(mitschrift.sammelBezahlt).toEqual([expect.objectContaining({ posten: [{ id: 12, gezahltBrutto: 595 }] })]);
    await expect(zeile(page, 'ER-2026-012')).toHaveCount(0);
});

test('Sammelüberweisung: ein langer Sperrgrund vom Server bricht sauber um und sperrt den Download', async ({ page }, testInfo) => {
    const grund = 'Mehrere Bankverbindungen – bitte eine als Standard festlegen';
    await stubbeApi(page, grund);
    await page.goto('/offeneposten?tab=eingang');

    await zeile(page, 'ER-2026-012').getByRole('checkbox', { name: 'ER-2026-012 für Überweisung auswählen' }).check();
    await page.getByRole('region', { name: 'Ausgewählte Rechnungen' })
        .getByRole('button', { name: 'Überweisung herunterladen', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'Sammelüberweisung' });
    await expect(dialog.locator('tr[data-gesperrt]')).toContainText(grund);
    await expect(dialog.getByRole('button', { name: 'Datei herunterladen', exact: true })).toBeDisabled();
    await expect(dialog).toContainText('Keine der ausgewählten Rechnungen kann überwiesen werden.');
    await designPruefung(page, testInfo, 'sammelueberweisung-langer-sperrgrund');
});

test('Gutschrift: der Haken erledigt sie direkt, ohne nach einem Betrag zu fragen', async ({ page }) => {
    const gutschrift = {
        ...basis, id: 14, dokumentId: 24, lieferantId: 31, lieferantName: 'Musterstahl GmbH', dokumentNummer: 'GS-2026-014',
        typ: 'GUTSCHRIFT', betragNetto: -50, betragBrutto: -59.5, vorschlagGezahltBrutto: null, betragMitSkonto: null,
        ueberweisungSperrgrund: 'Gutschrift – wird nicht überwiesen',
    };
    const mitschrift = await stubbeApi(page, null, [OHNE_SKONTO, gutschrift]);
    await page.goto('/offeneposten?tab=eingang');

    await zeile(page, 'GS-2026-014').getByRole('checkbox', { name: 'Offen' }).click();
    await expect(zeile(page, 'GS-2026-014')).toHaveCount(0);
    expect(mitschrift.bezahlt).toEqual([{ bezahlt: true }]);
    await expect(page.getByRole('dialog', { name: 'Wie viel hast du bezahlt?' })).toHaveCount(0);
});
