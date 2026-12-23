import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';

/**
 * Artikelübersicht: Fenster „Aufschläge“ mit Ordnerbaum, nur für Benutzer mit dem Recht „Aufschläge ändern“.
 * /api ist gestubbt (kein Backend). Nur Dummy-Daten (DSGVO).
 */

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

interface Kategorie { id: number; oberkategorieId: number | null; name: string; prozent: number | null }
interface Auftrag { allgemein?: { prozent: number | null }; kategorien: { id: number; prozent: number | null }[] }

/** „Name“, „Name=Prozent“, darunter die Unterordner. */
type Ast = [string, ...Ast[]];
const BAUM: Ast[] = [
    ['Betriebsstoffe', ['Gase', ['Schweißgase'], ['Brenngase']], ['Reinigungsmittel', ['Entfetter'], ['Korrosionsschutz']], ['Schmierstoffe']],
    ['Elektrik', ['Antriebe'], ['Kabel', ['Steuerleitung']], ['Taster und Schalter']],
    ['Befestigungstechnik', ['Dübel'], ['Schrauben', ['Edelstahl A2'], ['Verzinkt']]],
    ['Stahl=25', ['Bleche', ['Feinblech'], ['Grobblech'], ['Tränenblech']],
        ['Rohre', ['Rundrohre', ['Nahtlos', ['Wandstärke ab 5 mm', ['Sonderlängen über 12 Meter mit Abnahmeprüfzeugnis 3.1 nach Kundenvorgabe=40']]], ['Geschweißt=30']], ['Vierkantrohre']],
        ['Träger', ['HEA'], ['HEB'], ['IPE']]],
    ['Edelstahl', ['Bleche'], ['Geländerteile']],
    ['Aluminium', ['Profile'], ['Bleche']],
    ['Beschläge', ['Bänder'], ['Schlösser']],
    ['Verbrauchsmaterial', ['Trennscheiben'], ['Schweißdraht']],
];

function alsKategorien(): Kategorie[] {
    const liste: Kategorie[] = [];
    const besuche = ([beschriftung, ...unter]: Ast, oberkategorieId: number | null) => {
        const [name, prozent] = beschriftung.split('=');
        const id = liste.length + 1;
        liste.push({ id, oberkategorieId, name, prozent: prozent ? Number(prozent) : null });
        unter.forEach((ast) => besuche(ast, id));
    };
    BAUM.forEach((ast) => besuche(ast, null));
    return liste;
}

async function stubApi(page: Page, { darfAendern = true, serverFehler = null as string | null } = {}) {
    let allgemein: number | null = null;
    const kategorien = alsKategorien();
    const gesendet: Auftrag[] = [];
    const aufrufe: string[] = [];
    await page.route('**/api/**', (route) => {
        const pfad = new URL(route.request().url()).pathname;
        const methode = route.request().method();
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/artikel') return json(route, { artikel: [], gesamt: 0 });
        if (pfad === '/api/artikel/werkstoffe') return json(route, []);
        if (pfad === '/api/artikel/filteroptionen') return json(route, { herstellverfahren: [], fertigungszustand: [], profilform: [] });
        if (pfad === '/api/aufschlaege/berechtigung') return json(route, { darfAendern });
        if (pfad.startsWith('/api/aufschlaege')) aufrufe.push(`${methode} ${pfad}`);
        if (pfad === '/api/aufschlaege' && methode === 'PUT') {
            const auftrag = route.request().postDataJSON() as Auftrag;
            gesendet.push(auftrag);
            if (serverFehler) return json(route, { message: serverFehler }, 400);
            if (auftrag.allgemein) allgemein = auftrag.allgemein.prozent;
            for (const { id, prozent } of auftrag.kategorien) kategorien[id - 1].prozent = prozent;
        }
        if (pfad === '/api/aufschlaege') return json(route, { allgemein, kategorien });
        return json(route, []);
    });
    const id = (name: string) => (kategorien.find((k) => k.name === name) as Kategorie).id;
    return { gesendet, aufrufe, id };
}

async function oeffne(page: Page) {
    await page.goto('/artikel');
    await page.getByRole('button', { name: 'Aufschläge', exact: true }).click();
    const fenster = page.getByRole('dialog', { name: 'Aufschläge' });
    await expect(fenster.getByTestId('aufschlag-zeile-alle')).toBeVisible();
    return fenster;
}

test('Aufschläge: Ordner aufklappen, eintragen, Unterordner rechnen mit, einmal speichern', async ({ page }, testInfo) => {
    const { gesendet, id } = await stubApi(page);
    const fenster = await oeffne(page);
    const zeile = (name: string) => fenster.getByTestId(`aufschlag-zeile-${id(name)}`);
    const speichern = fenster.getByRole('button', { name: 'Speichern' });
    await expect(zeile('Betriebsstoffe')).toContainText('100,00 €, ohne Aufschlag');
    await designPruefung(page, testInfo, 'aufschlaege-geoeffnet', { primaerAktion: speichern });

    await fenster.getByRole('button', { name: 'Betriebsstoffe' }).click();
    await fenster.getByRole('button', { name: 'Reinigungsmittel' }).click();
    await zeile('Betriebsstoffe').getByRole('textbox').fill('20');
    await zeile('Elektrik').getByRole('textbox').fill('35');
    await expect(zeile('Korrosionsschutz')).toContainText('120,00 € (wie Betriebsstoffe)');
    await expect(zeile('Elektrik')).toContainText('135,00 €');
    await expect(fenster.getByText('2 Änderungen')).toBeVisible();
    await designPruefung(page, testInfo, 'aufschlaege-eingetragen', { primaerAktion: speichern });

    await speichern.click();
    await expect(page.getByText('Aufschläge gespeichert.')).toBeVisible();
    await expect(fenster).toBeHidden();
    expect(gesendet).toEqual([{ kategorien: [{ id: id('Betriebsstoffe'), prozent: 20 }, { id: id('Elektrik'), prozent: 35 }] }]);
});

test('Aufschläge: tiefe Ordner und lange Namen passen ins Fenster', async ({ page }, testInfo) => {
    const { id } = await stubApi(page);
    const fenster = await oeffne(page);
    const lang = fenster.getByTestId(`aufschlag-zeile-${id('Sonderlängen über 12 Meter mit Abnahmeprüfzeugnis 3.1 nach Kundenvorgabe')}`);
    await lang.scrollIntoViewIfNeeded();
    await expect(lang).toContainText('140,00 €');
    await designPruefung(page, testInfo, 'aufschlaege-tief');
    const liste = fenster.getByTestId('aufschlag-liste');
    expect(await liste.evaluate((el) => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(0);

    await fenster.getByRole('button', { name: 'Stahl', exact: true }).click();
    await expect(fenster.getByTestId(`aufschlag-zeile-${id('Stahl')}`)).toContainText('2 Unterordner mit eigenem Aufschlag');
    await designPruefung(page, testInfo, 'aufschlaege-zugeklappt');
});

test('Aufschläge: falsche Eingabe wird nicht gesendet und auch weggefiltert wieder gezeigt', async ({ page }, testInfo) => {
    const { gesendet, id } = await stubApi(page);
    const fenster = await oeffne(page);
    const feld = fenster.getByTestId(`aufschlag-zeile-${id('Geschweißt')}`).getByRole('textbox');
    await feld.fill('1000');
    await fenster.getByRole('searchbox', { name: 'Ordner suchen' }).fill('kabel');
    await expect(fenster.getByTestId(`aufschlag-zeile-${id('Kabel')}`)).toBeVisible();
    await expect(feld).toHaveCount(0);
    await designPruefung(page, testInfo, 'aufschlaege-suche');

    await fenster.getByRole('button', { name: 'Speichern' }).click();
    await expect(feld).toBeFocused();
    await expect(feld).toBeInViewport();
    await expect(fenster.getByText('Trag eine Zahl von 0 bis 999,99 ein.')).toBeVisible();
    expect(gesendet).toEqual([]);
    await designPruefung(page, testInfo, 'aufschlaege-falsche-eingabe');
});

test('Aufschläge: Fehler beim Speichern behält die Eingaben, Escape fragt nach', async ({ page }, testInfo) => {
    await stubApi(page, { serverFehler: 'Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.' });
    const fenster = await oeffne(page);
    const feld = fenster.getByTestId('aufschlag-zeile-alle').getByRole('textbox');
    await feld.fill('15,5');
    await fenster.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.')).toBeVisible();
    await expect(feld).toHaveValue('15,5');

    await feld.press('Escape');
    const frage = page.getByRole('dialog', { name: 'Änderungen verwerfen?' });
    await expect(frage).toBeVisible();
    await designPruefung(page, testInfo, 'aufschlaege-verwerfen');
    await frage.getByRole('button', { name: 'Verwerfen' }).click();
    await expect(fenster).toBeHidden();
});

test('Aufschläge: Zurück im Browser fragt bei offenen Änderungen nach', async ({ page }) => {
    await stubApi(page);
    await page.goto('/textbausteine');
    await page.getByRole('link', { name: 'Artikel', exact: true }).click();
    await expect(page).toHaveURL(/\/artikel/);
    await page.getByRole('button', { name: 'Aufschläge', exact: true }).click();
    const fenster = page.getByRole('dialog', { name: 'Aufschläge' });
    const feld = fenster.getByTestId('aufschlag-zeile-alle').getByRole('textbox');
    await feld.fill('15,5');

    await page.goBack();
    const frage = page.getByRole('dialog', { name: 'Änderungen verwerfen?' });
    await frage.getByRole('button', { name: 'Weiter bearbeiten' }).click();
    await expect(feld).toHaveValue('15,5');
    await expect(page).toHaveURL(/\/artikel/);

    await page.goBack();
    await frage.getByRole('button', { name: 'Verwerfen' }).click();
    await expect(page).toHaveURL(/\/textbausteine/);
    await expect(fenster).toBeHidden();
});

test('Aufschläge: Info-Button erklärt die Folgen', async ({ page }, testInfo) => {
    await stubApi(page);
    const fenster = await oeffne(page);
    await fenster.getByRole('button', { name: 'Mehr zu: Aufschläge' }).click();
    await expect(page.getByText('Was passiert im Hintergrund?')).toBeVisible();
    await designPruefung(page, testInfo, 'aufschlaege-info');
});

test('Artikelübersicht: ohne das Recht gibt es keinen Knopf und keine Abfrage der Aufschläge', async ({ page }) => {
    const { aufrufe } = await stubApi(page, { darfAendern: false });
    await page.goto('/artikel');

    await expect(page.getByRole('button', { name: /Kategorien bearbeiten/ })).toBeVisible();
    await expect(page.getByRole('button', { name: /^Aufschläge/ })).toHaveCount(0);
    expect(aufrufe).toEqual([]);
});
