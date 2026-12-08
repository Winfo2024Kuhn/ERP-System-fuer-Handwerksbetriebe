import { test, expect } from './hilfen/test';
import { listenSeite, stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import type { Page, Route } from '@playwright/test';

const EINSTELLUNG = {
    mindestbestand: 50,
    ehegattengehaltAktiv: true,
    ehegattengehaltBetrag: null,
    ehegattengehaltTag: 5,
    ehegattengehaltMitarbeiterId: null,
    ehegattengehaltMitarbeiterName: null,
    privateinlageSachkontoId: null,
    datevBeraternummer: '1234567',
    datevMandantennummer: '54321',
    wirtschaftsjahrBeginnMonat: 1,
    kassenkontoNummer: '1000',
    bankkontoNummer: '1200',
};

// Dummy-Daten (DSGVO). Erika steht beim Mitarbeiter auf „Minijob-Grenze“, Max hat Stundenlohn.
const MITARBEITER = [
    { id: 7, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true, lohnart: 'MINIJOB_GRENZE', monatslohnAktuell: 603 },
    { id: 3, vorname: 'Max', nachname: 'Mustermann', aktiv: true, lohnart: 'STUNDENLOHN', monatslohnAktuell: null },
];

function json(route: Route, body: unknown) {
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });
}

async function stub(page: Page, writes: Record<string, unknown>[]) {
    const stand = { ...EINSTELLUNG };
    await page.route('**/api/**', async route => {
        const request = route.request();
        const path = new URL(request.url()).pathname;
        if (path === '/api/auth/me') return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        if (path === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (path === '/api/buchhaltung/kasse/einstellung' && request.method() === 'GET') return json(route, stand);
        if (path === '/api/buchhaltung/kasse/einstellung' && request.method() === 'PUT') { writes.push(request.postDataJSON() as Record<string, unknown>); return json(route, stand); }
        if (path === '/api/buchhaltung/kasse/saldo') return json(route, { saldo: 250, mindestbestand: 50 });
        if (path === '/api/buchhaltung/kassenbuch') return json(route, { saldoStart: 250, saldoEnde: 250, summeEinnahmen: 0, summeAusgaben: 0, summePrivatentnahmen: 0, summePrivateinlagen: 0, bewegungen: [], letzterAbschluss: null, offeneBewegungen: 0 });
        if (path === '/api/buchhaltung/sachkonten') return json(route, []);
        if (path === '/api/buchhaltung/belege') return json(route, listenSeite([], request.url()));
        if (path === '/api/mitarbeiter') return json(route, MITARBEITER);
        if (path === '/api/buchhaltung/kasse/lohn-zahlung') { writes.push(request.postDataJSON() as Record<string, unknown>); return json(route, {}); }
        return json(route, []);
    });
    return stand;
}

test('Kassen-Einstellungen: Person fürs Ehegattengehalt wählen, Betrag kommt vom Mitarbeiter, Auszahlung mit Lohnquittung', async ({ page }, info) => {
    const writes: Record<string, unknown>[] = [];
    const stand = await stub(page, writes);
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/belege-kasse');
    await page.getByRole('tab', { name: 'Kassenbuch', exact: true }).click();
    await page.getByTitle('Mindestbestand & Automatik einstellen').click();

    await expect(page.getByRole('heading', { name: 'Kassen-Einstellungen' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Mindestbestand der Kasse' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Für den Steuerberater' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Ehegattengehalt-Automatik' })).toBeVisible();
    await expect(page.getByRole('textbox', { name: 'Beraternummer' })).toHaveValue('1234567');
    await expect(page.getByRole('textbox', { name: 'Mandantennummer' })).toHaveValue('54321');
    await expect(page.getByRole('textbox', { name: 'Kassenkonto' })).toHaveValue('1000');
    await expect(page.getByRole('textbox', { name: 'Bankkonto' })).toHaveValue('1200');
    const speichern = page.getByRole('button', { name: 'Speichern', exact: true });
    await expect(speichern).toBeInViewport();
    await designPruefung(page, info, 'kasse-einstellungen-dialog', { primaerAktion: speichern });
    await page.getByRole('textbox', { name: 'Tag des Monats (1–28)' }).scrollIntoViewIfNeeded();
    await expect(speichern).toBeInViewport();

    await page.getByRole('textbox', { name: 'Beraternummer' }).fill('ABC');
    await expect(page.getByText('Bitte nur Ziffern, höchstens 7 Stellen.')).toBeVisible();
    await speichern.click();
    expect(writes).toHaveLength(0);
    await page.getByRole('textbox', { name: 'Beraternummer' }).fill('1234567');
    await page.getByRole('textbox', { name: 'Kassenkonto' }).fill('12x');
    await expect(page.getByText('Bitte nur Ziffern, höchstens 8 Stellen.')).toBeVisible();
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    expect(writes).toHaveLength(0);

    await page.getByRole('textbox', { name: 'Kassenkonto' }).fill('1000');
    // Automatik an, aber noch keine Person: Speichern bleibt mit Meldung stehen.
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText('Ehegattengehalt: Bitte die Person wählen, die das Gehalt bekommt.')).toBeVisible();
    expect(writes).toHaveLength(0);

    const person = page.getByRole('combobox', { name: 'Wer bekommt das Gehalt?' });
    await person.scrollIntoViewIfNeeded();
    await person.click();
    await page.getByRole('option', { name: 'Max Mustermann' }).click();
    await expect(page.getByText(/Bei Max Mustermann ist kein fester Monatslohn hinterlegt/)).toBeVisible();
    await expect(page.getByRole('link', { name: 'Zu den Mitarbeitern' })).toBeVisible();
    await person.click();
    await page.getByRole('option', { name: 'Erika Musterfrau' }).click();
    await expect(page.getByText(/603,00\s€\s*im Monat, laut Mitarbeiter/)).toBeVisible();
    await page.getByRole('button', { name: 'Mehr zu: Wer bekommt das Gehalt?' }).click();
    await expect(page.getByRole('dialog', { name: 'Wer bekommt das Gehalt?' })).toContainText('Lohnquittung');
    await designPruefung(page, info, 'kasse-einstellungen-ehegattengehalt-info', { primaerAktion: speichern });
    await page.keyboard.press('Escape');
    await expect(page.getByRole('dialog', { name: 'Wer bekommt das Gehalt?' })).toHaveCount(0);

    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect.poll(() => writes.length).toBe(1);
    expect(writes[0]).toMatchObject({ datevBeraternummer: '1234567', datevMandantennummer: '54321', wirtschaftsjahrBeginnMonat: 1, kassenkontoNummer: '1000', bankkontoNummer: '1200', ehegattengehaltAktiv: true, ehegattengehaltMitarbeiterId: 7 });
    expect(writes[0]).not.toHaveProperty('ehegattengehaltBetrag');
    Object.assign(stand, { ehegattengehaltMitarbeiterId: 7, ehegattengehaltMitarbeiterName: 'Erika Musterfrau', ehegattengehaltBetrag: 603 });

    await page.getByTitle('Mindestbestand & Automatik einstellen').click();
    await page.getByRole('button', { name: /Jetzt einmalig auszahlen/ }).click();
    await expect(page.getByRole('heading', { name: 'Ehegattengehalt zahlen' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Ehegattengehalt', exact: true })).toHaveCount(0);
    await expect(page.getByRole('textbox', { name: 'Betrag (€)' })).toHaveValue('603');
    await expect(page.getByRole('textbox', { name: 'Empfänger (Name)' })).toHaveValue('Erika Musterfrau');
    await page.getByRole('button', { name: 'Lohn buchen' }).click();
    await expect(page.getByText('Lohn 603,00 € gebucht. Lohnquittung zum Unterschreiben liegt am Beleg.')).toBeVisible();
    expect(writes[1]).toMatchObject({ betrag: 603, empfaengerName: 'Erika Musterfrau' });
});
