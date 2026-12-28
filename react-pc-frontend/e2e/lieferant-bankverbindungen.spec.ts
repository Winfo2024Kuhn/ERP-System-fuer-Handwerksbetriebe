import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeFinanzenSichtbarkeit, stubbeOffeneArtikelnummern } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/**
 * Reiter „Bankdaten“ (Bankverbindungen) in der Lieferanten-Detailansicht: IBAN-Prüfung beim
 * Anlegen und Bestätigen nach Rückfrage. /api ist gestubbt, nur Dummy-Daten (DSGVO).
 */

const LIEFERANT_ID = 42;

interface Bankverbindung {
    id: number;
    iban: string;
    bic: string | null;
    kontoinhaber: string | null;
    bankName: string | null;
    bestaetigt: boolean;
    bestaetigtAm: string | null;
    bestaetigtVon: string | null;
    zuletztGesehenAm: string | null;
    quelle: 'HAND' | 'KI' | 'ZUGFERD' | 'XRECHNUNG';
    aktiv: boolean;
    standard: boolean;
    erstelltAm: string;
}

const BESTAETIGT: Bankverbindung = {
    id: 1, iban: 'DE89370400440532013000', bic: 'COBADEFFXXX', kontoinhaber: 'Musterstahl GmbH', bankName: 'Musterbank',
    bestaetigt: true, bestaetigtAm: '2026-11-02', bestaetigtVon: 'Max Mustermann', zuletztGesehenAm: '2026-12-01',
    quelle: 'ZUGFERD', aktiv: true, standard: true, erstelltAm: '2026-10-01T08:00:00',
};
const NEU_AUS_RECHNUNG: Bankverbindung = {
    ...BESTAETIGT, id: 2, iban: 'DE02120300000000202051', bic: null, bankName: null, bestaetigt: false,
    bestaetigtAm: null, bestaetigtVon: null, quelle: 'KI', standard: false, erstelltAm: '2026-12-10T08:00:00',
};

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

/** Die Bankverbindungen leben im Speicher und ändern sich mit POST/bestaetigen. */
async function stubbeLieferant(page: Page, start: Bankverbindung[]) {
    const liste = start.map(b => ({ ...b }));
    let naechsteId = 100;
    await page.route('**/api/**', (route) => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        const methode = anfrage.method();
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.buero', displayName: 'Max Mustermann', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/telefon/berechtigung') return json(route, { darfTelefonSehen: false });
        if (pfad === `/api/lieferanten/${LIEFERANT_ID}`) {
            return json(route, {
                id: LIEFERANT_ID, lieferantenname: 'Musterstahl GmbH', rollen: [], strasse: 'Musterweg 1', plz: '12345', ort: 'Musterstadt',
                kundenEmails: [], emailAnzahl: 0, dokumenteAnzahl: 0, notizenAnzahl: 0, ansprechpartnerAnzahl: 0,
                bankverbindungAnzahl: liste.filter(b => b.aktiv).length,
                statistik: { gesamtKosten: 0, bestellungAnzahl: 0, artikelAnzahl: 0, lieferzeit: 0 },
            });
        }
        const basis = `/api/lieferanten/${LIEFERANT_ID}/bankverbindungen`;
        if (pfad === basis && methode === 'GET') return json(route, { eintraege: liste, darfBestaetigen: true });
        if (pfad === basis && methode === 'POST') {
            const body = anfrage.postDataJSON() as Partial<Bankverbindung>;
            const neu: Bankverbindung = {
                ...NEU_AUS_RECHNUNG, ...body, id: naechsteId++, quelle: 'HAND', bestaetigt: true,
                bestaetigtAm: '2026-12-20', bestaetigtVon: 'Max Mustermann', zuletztGesehenAm: null,
            };
            liste.push(neu);
            return json(route, neu, 201);
        }
        const bestaetigen = pfad.match(new RegExp(`^${basis}/(\\d+)/bestaetigen$`));
        if (bestaetigen && methode === 'POST') {
            const eintrag = liste.find(b => b.id === Number(bestaetigen[1]))!;
            Object.assign(eintrag, { bestaetigt: true, bestaetigtAm: '2026-12-20', bestaetigtVon: 'Max Mustermann' });
            return json(route, eintrag);
        }
        return json(route, []);
    });
    await stubbeOffeneArtikelnummern(page);
}

const reiter = (page: Page) => page.getByRole('tab', { name: /Bankdaten/ });

test('neue IBAN aus einer Rechnung nach Rückfrage bestätigen', async ({ page }, testInfo) => {
    await stubbeLieferant(page, [BESTAETIGT, NEU_AUS_RECHNUNG]);
    await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}&tab=bankverbindungen`);

    const neu = page.getByRole('listitem', { name: 'DE02 1203 0000 0000 2020 51' });
    await expect(neu).toContainText('Nicht bestätigt');
    await expect(page.getByRole('status').filter({ hasText: '1 Bankverbindung ist noch nicht bestätigt.' })).toBeVisible();
    await expect(reiter(page)).toHaveText(/Bankdaten\s*2/);
    await designPruefung(page, testInfo, 'lieferant-bankverbindungen-liste', {
        primaerAktion: page.getByRole('button', { name: 'Bankverbindung hinzufügen' }),
    });

    await page.getByRole('button', { name: 'Mehr zu: Bankverbindungen' }).click();
    await expect(page.getByText(/gefälschte Rechnung mit fremder IBAN/)).toBeVisible();
    await designPruefung(page, testInfo, 'lieferant-bankverbindungen-info', { strengePruefungen: false });
    await page.keyboard.press('Escape');

    await neu.getByRole('button', { name: 'Bestätigen' }).click();
    const rueckfrage = page.getByRole('dialog').filter({ hasText: 'telefonisch geprüft' });
    await expect(rueckfrage).toContainText('nicht die auf der Rechnung');
    await designPruefung(page, testInfo, 'lieferant-bankverbindung-bestaetigen', { strengePruefungen: false });
    const bestaetigt = page.waitForRequest(r => r.method() === 'POST' && r.url().endsWith('/bankverbindungen/2/bestaetigen'));
    await rueckfrage.getByRole('button', { name: 'Ja, telefonisch geprüft' }).click();
    await bestaetigt;

    await expect(neu).not.toContainText('Nicht bestätigt');
    await expect(neu).toContainText('bestätigt am 20.12.2026 von Max Mustermann');
    await expect(page.getByText('1 Bankverbindung ist noch nicht bestätigt.')).toHaveCount(0);
});

test('Bankverbindung von Hand anlegen: IBAN wird geprüft, bevor gespeichert wird', async ({ page }, testInfo) => {
    await stubbeLieferant(page, []);
    await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}&tab=bankverbindungen`);
    await expect(page.getByText('Noch keine Bankverbindung.', { exact: false })).toBeVisible();
    await expect(reiter(page)).toHaveText(/Bankdaten\s*0/);
    await designPruefung(page, testInfo, 'lieferant-bankverbindungen-leer', {
        primaerAktion: page.getByRole('button', { name: 'Bankverbindung hinzufügen' }),
    });

    await page.getByRole('button', { name: 'Bankverbindung hinzufügen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Bankverbindung hinzufügen' });
    const iban = dialog.getByLabel('IBAN *');
    const speichern = dialog.getByRole('button', { name: 'Speichern' });

    // Tippfehler in der Prüfziffer: Meldung am Feld, Speichern gesperrt.
    await iban.fill('DE89370400440532013001');
    await expect(iban).toHaveValue('DE89 3704 0044 0532 0130 01');
    await expect(dialog.getByText('Die Prüfziffer stimmt nicht. Bitte vergleiche die IBAN Zeichen für Zeichen.')).toBeVisible();
    await expect(speichern).toBeDisabled();
    await designPruefung(page, testInfo, 'lieferant-bankverbindung-iban-falsch', { strengePruefungen: false });

    await iban.fill('DE89 3704 0044 0532 0130 00');
    await expect(dialog.getByText('IBAN stimmt · Deutschland')).toBeVisible();
    await dialog.getByLabel('BIC').fill('cobadeffxxx');
    await expect(speichern).toBeEnabled();
    await designPruefung(page, testInfo, 'lieferant-bankverbindung-iban-ok', { strengePruefungen: false });

    const angelegt = page.waitForRequest(r => r.method() === 'POST' && r.url().endsWith('/bankverbindungen'));
    await speichern.click();
    expect((await angelegt).postDataJSON()).toMatchObject({ iban: 'DE89370400440532013000', bic: 'COBADEFFXXX' });
    await expect(dialog).toBeHidden();
    await expect(page.getByRole('listitem', { name: 'DE89 3704 0044 0532 0130 00' })).toBeVisible();
    await expect(reiter(page)).toHaveText(/Bankdaten\s*1/);
});

test('Offene Posten: „Bankverbindung prüfen“ führt von der Rechnung zu den Bankdaten des Lieferanten', async ({ page }, testInfo) => {
    const rechnung = {
        id: 11, dokumentId: 21, lieferantId: LIEFERANT_ID, lieferantName: 'Musterstahl GmbH', dokumentNummer: 'ER-2026-011',
        dokumentDatum: '2026-12-01', zahlungsziel: '2099-12-31', betragNetto: 1000, betragBrutto: 1190, bezahlt: false, bezahltAm: null,
        bereitsGezahlt: false, zahlungsart: null, dateiname: 'er-011.pdf', pdfUrl: '/api/dokumente/er-011.pdf', ueberfaellig: false,
        genehmigt: true, darfGenehmigen: true, skontoTage: null, skontoProzent: null, nettoTage: null, skontoFrist: null,
        skontoVerbleibendeTage: null, skontoAbgelaufen: false, tatsaechlichGezahlt: null, mitSkonto: false,
        fehlendeAngaben: ['Neue Bankverbindung – bitte beim Lieferanten telefonisch prüfen'],
        ueberweisungSperrgrund: 'Bankverbindung noch nicht bestätigt',
    };
    const ohneKonto = {
        ...rechnung, id: 12, dokumentNummer: 'ER-2026-012', lieferantId: 43, lieferantName: 'Muster Metallhandel KG',
        fehlendeAngaben: [], ueberweisungSperrgrund: 'Keine Bankverbindung beim Lieferanten',
    };
    await stubbeLieferant(page, [BESTAETIGT, NEU_AUS_RECHNUNG]);
    await stubbeOffeneArtikelnummern(page);
    await page.route('**/api/offene-posten/eingang**', route => json(route, [rechnung, ohneKonto]));
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/offeneposten?tab=eingang');

    await expect(page.getByRole('link', { name: 'Bankverbindung hinterlegen (Muster Metallhandel KG)' })).toBeVisible();
    const link = page.getByRole('link', { name: 'Bankverbindung prüfen (Musterstahl GmbH)' });
    await designPruefung(page, testInfo, 'eingangsrechnung-bankverbindung-pruefen', { primaerAktion: link });

    await link.click();
    await expect(page).toHaveURL(new RegExp(`lieferantId=${LIEFERANT_ID}&tab=bankverbindungen`));
    await expect(page.getByText('DE02 1203 0000 0000 2020 51')).toBeVisible();
});
