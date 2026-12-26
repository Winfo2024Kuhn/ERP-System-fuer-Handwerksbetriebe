import { test, expect } from './hilfen/test';
import { datumTippen, stubbeAbwesenheit } from './hilfen/abwesenheit';
import { stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';

/** Seite „Urlaubsanträge“: eigene Anträge für jeden, Genehmigen für Admins. Backend gestubbt, nur Dummy-Daten (DSGVO). */

const ANTRAEGE = [
    { id: 6, typ: 'URLAUB', von: '2027-05-10', bis: '2027-05-14', status: 'GENEHMIGT', bemerkung: null, rueckzug: 'BEANTRAGT', abwesenheitVorschlagen: false },
    { id: 5, typ: 'URLAUB', von: '2027-02-15', bis: '2027-02-19', status: 'OFFEN', bemerkung: 'Winterurlaub, Vertretung macht Erika Musterfrau', rueckzug: 'SOFORT', abwesenheitVorschlagen: false },
    { id: 3, typ: 'URLAUB', von: '2026-12-23', bis: '2027-01-10', status: 'GENEHMIGT', bemerkung: null, rueckzug: 'MIT_GENEHMIGUNG', abwesenheitVorschlagen: true },
    { id: 2, typ: 'ZEITAUSGLEICH', von: '2026-12-14', bis: '2026-12-14', status: 'ABGELEHNT', bemerkung: null, rueckzug: null, abwesenheitVorschlagen: false },
    { id: 4, typ: 'ZEITAUSGLEICH', von: '2026-11-06', bis: '2026-11-06', status: 'GENEHMIGT', bemerkung: null, rueckzug: 'MIT_GENEHMIGUNG', abwesenheitVorschlagen: false },
    { id: 1, typ: 'FORTBILDUNG', von: '2026-10-05', bis: '2026-10-07', status: 'STORNIERT', bemerkung: 'Schweißkurs', rueckzug: null, abwesenheitVorschlagen: false },
];
const person = (mitarbeiterId: number, mitarbeiterName: string) => ({ mitarbeiterId, mitarbeiterName, jahresUrlaub: 30, rueckzugBeantragt: false });
const ALLE_ANTRAEGE = [
    { id: 31, ...person(11, 'Erika Musterfrau'), von: '2027-02-08', bis: '2027-02-12', bemerkung: 'Familienfeier', status: 'OFFEN', typ: 'URLAUB' },
    { id: 32, ...person(12, 'Moritz Muster'), von: '2026-12-11', bis: '2026-12-11', bemerkung: null, status: 'OFFEN', typ: 'ZEITAUSGLEICH' },
];
const RUECKZUEGE = [
    { id: 21, mitarbeiterId: 13, mitarbeiterName: 'Petra Platzhalter', typ: 'URLAUB', von: '2026-11-30', bis: '2026-12-04', bemerkung: null, rueckzugBeantragtAm: '2026-11-30T07:40:00', schonBegonnen: true },
];

test('Urlaub über das Benutzermenü beantragen und wieder zurückziehen', async ({ page }, info) => {
    await stubbeAbwesenheit(page, { antraege: ANTRAEGE });
    await page.goto('/kalender');
    await page.getByRole('button', { name: /Max/ }).first().click();
    await page.getByRole('link', { name: 'Urlaub beantragen' }).first().click();
    await expect(page).toHaveURL(/\/urlaubsantraege\?ansicht=meine$/);
    await expect(inhalt(page).getByText('Zurückziehen beantragt', { exact: true })).toBeVisible();
    await expect(inhalt(page).getByRole('radiogroup', { name: 'Ansicht' })).toHaveCount(0);
    await designPruefung(page, info, 'urlaubsantraege-mitarbeiter-oben');
    await inhalt(page).getByRole('listitem').last().scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'urlaubsantraege-mitarbeiter');

    await datumTippen(page, 'Von', '29.03.2027');
    await datumTippen(page, 'Bis', '09.04.2027');
    await expect(inhalt(page).getByText('Kostet 8 Urlaubstage, danach bleiben 12.')).toBeVisible();
    const stellen = inhalt(page).getByRole('button', { name: 'Antrag stellen' });
    await designPruefung(page, info, 'urlaubsantraege-antrag', { primaerAktion: stellen });
    await stellen.click();
    await expect(page.getByText('Antrag gestellt. Du bekommst Bescheid, sobald ein Admin entschieden hat.')).toBeVisible();

    await inhalt(page).getByRole('button', { name: 'Zurückziehen: Urlaub 29.03.2027 bis 09.04.2027' }).click();
    await page.getByRole('dialog', { name: 'Antrag zurückziehen?' }).getByRole('button', { name: 'Zurückziehen' }).click();
    await expect(page.getByText('Antrag zurückgezogen.')).toBeVisible();
});

test('Genehmigtes: Zurückziehen beantragen, danach filtern', async ({ page }, info) => {
    await stubbeAbwesenheit(page, { antraege: ANTRAEGE });
    await page.goto('/urlaubsantraege');
    await inhalt(page).getByRole('button', { name: 'Zurückziehen beantragen: Urlaub 23.12.2026 bis 10.01.2027' }).click();
    const dialog = page.getByRole('dialog', { name: 'Zurückziehen beantragen?' });
    await expect(dialog.getByText('Dein Urlaub vom 23.12.2026 bis 10.01.2027 bleibt bestehen, bis ein Admin zustimmt.')).toBeVisible();
    await designPruefung(page, info, 'urlaubsantraege-zurueckziehen');
    await dialog.getByRole('button', { name: 'Zurückziehen beantragen' }).click();
    await expect(inhalt(page).getByText('Zurückziehen beantragt', { exact: true })).toHaveCount(2);

    await inhalt(page).getByRole('radio', { name: 'Offen' }).click();
    await expect(inhalt(page).getByRole('listitem').filter({ hasText: '2027' })).toHaveCount(1);
});

test('Admin: Rückzug und offene Anträge entscheiden, eigene unter „Meine Anträge“', async ({ page }, info) => {
    const stub = await stubbeAbwesenheit(page, { admin: true, antraege: ANTRAEGE, alleAntraege: ALLE_ANTRAEGE, rueckzuege: RUECKZUEGE });
    await stubbeZeiterfassungSichtbarkeit(page, true);
    await page.goto('/urlaubsantraege');
    const abschnitt = inhalt(page).getByRole('region', { name: 'Möchten zurückziehen' });
    await expect(abschnitt.getByText('Petra Platzhalter')).toBeVisible();
    await expect(inhalt(page).getByText('Erika Musterfrau')).toBeVisible();
    await designPruefung(page, info, 'urlaubsantraege-admin-genehmigen');

    await abschnitt.getByRole('button', { name: 'Zurückziehen genehmigen' }).click();
    await page.getByRole('dialog').getByRole('button', { name: 'Zurückziehen genehmigen' }).click();
    await expect(page.getByText('Zurückziehen genehmigt. Der Antrag ist storniert.')).toBeVisible();
    await expect(abschnitt).toHaveCount(0);
    expect(stub.geschrieben.map((g) => g.weg)).toEqual(['PUT /api/urlaub/antraege/21/rueckzug/genehmigen']);

    await inhalt(page).getByRole('radio', { name: 'Meine Anträge' }).click();
    await expect(inhalt(page).getByRole('region', { name: 'Neuer Antrag' })).toBeVisible();
    await expect(inhalt(page).getByText('Abgelehnt', { exact: true }).last()).toBeVisible();
    await designPruefung(page, info, 'urlaubsantraege-admin-meine');
});

test('Reicht der Resturlaub nicht, bleibt der Knopf gesperrt', async ({ page }, info) => {
    await stubbeAbwesenheit(page, { verbleibend: 5 });
    await page.goto('/urlaubsantraege');
    await datumTippen(page, 'Von', '23.12.2026');
    await datumTippen(page, 'Bis', '10.01.2027');
    await expect(inhalt(page).getByText('Das reicht nicht: Du brauchst 8 Urlaubstage, hast aber nur noch 5.')).toBeVisible();
    await expect(inhalt(page).getByRole('button', { name: 'Antrag stellen' })).toBeDisabled();
    await designPruefung(page, info, 'urlaubsantraege-reicht-nicht');
});

test('Sofort genehmigt: Hinweis führt zum vorbefüllten Formular', async ({ page }, info) => {
    await stubbeAbwesenheit(page, { sofortGenehmigt: true });
    await page.goto('/urlaubsantraege');
    await datumTippen(page, 'Von', '23.12.2026');
    await datumTippen(page, 'Bis', '10.01.2027');
    await inhalt(page).getByRole('button', { name: 'Antrag stellen' }).click();
    const hinweis = inhalt(page).getByRole('region', { name: 'Dein Urlaub ist genehmigt' });
    await expect(hinweis).toBeInViewport();
    await designPruefung(page, info, 'urlaubsantraege-genehmigt');
    await hinweis.getByRole('link', { name: 'Abwesenheit einstellen' }).click();
    await expect(inhalt(page).getByText('Aus deinem genehmigten Urlaub übernommen')).toBeVisible();
});
