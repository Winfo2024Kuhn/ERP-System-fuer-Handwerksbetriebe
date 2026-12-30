import type { Page } from '@playwright/test';
import { karte, stubbeOrganigramm } from './hilfen/organigramm';
import { aufBlatt, flaeche, mitte, oeffne, speichern, ziehe, zieheBaustein } from './hilfen/organigrammFlaeche';
import { expect, test } from './hilfen/test';

// Eingaben rechts gehen nie still verloren: Wer tippt und gleich woanders hinklickt, findet das Getippte an der richtigen Karte.

const verbindung = (von: string, nach: string) => ({
    id: `v-${von}-${nach}`, von, nach, vonSeite: 'UNTEN', nachSeite: 'OBEN', linie: 'DURCHGEZOGEN', punkte: [{ x: 130, y: 84 }, { x: 130, y: 150 }],
});
const leiste = (page: Page) => page.getByRole('complementary', { name: 'Eigenschaften' });
const feld = (page: Page, name: string) => leiste(page).getByRole('textbox', { name, exact: true });

async function klicke(page: Page, text: string) {
    const { x, y } = await mitte(page, text);
    await page.mouse.click(x, y);
}

async function starte(page: Page, mitLinie = false) {
    const server = await stubbeOrganigramm(page, {
        karten: [karte('a', 100, 60), karte('b', 100, 150), karte('m', 250, 60, { art: 'MITARBEITER', titel: null, mitarbeiterId: 2, stammName: 'Erika Musterfrau', rolle: 'Büro' })],
        verbindungen: mitLinie ? [verbindung('a', 'b')] : [],
    });
    await oeffne(page);
    return server;
}

/** Speichert und liefert die gesendeten Karten nach ihrer id. */
async function gesendet(page: Page, server: Awaited<ReturnType<typeof starte>>) {
    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    const { inhalt } = server.gespeichert[server.gespeichert.length - 1];
    return { inhalt, karten: Object.fromEntries(inhalt.karten.map(k => [k.id, k])) as Record<string, (typeof inhalt.karten)[number] & { rolle: string | null }> };
}

for (const [name, start, feldname, wert, pruefe] of [
    ['Name', 'Feld a', 'Name', 'Verwaltung', { titel: 'Verwaltung' }],
    ['Zusatz', 'Feld a', 'Zusatz', 'Halle 2', { rolle: 'Halle 2' }],
    ['Breite', 'Feld a', 'Breite in Millimetern', '72', { breite: 72 }],
    ['Rolle', 'Erika Musterfrau', 'Eigener Text für die Rolle', 'Vertretung', { rolle: 'Vertretung' }],
] as const) {
    test(`${name} eintippen und direkt eine andere Karte anklicken`, async ({ page }) => {
        const server = await starte(page);
        await klicke(page, start);
        await feld(page, feldname).fill(wert);
        await klicke(page, 'Feld b');
        await expect(feld(page, 'Name')).toHaveValue('Feld b');
        const { karten } = await gesendet(page, server);
        expect(karten[start === 'Feld a' ? 'a' : 'm']).toMatchObject(pruefe);
        expect(karten.b).toMatchObject({ titel: 'Feld b', rolle: null, breite: 60 });
        // Genau diese eine Eingabe geht mit Rückgängig zurück.
        await page.getByRole('button', { name: /^Rückgängig/ }).click();
        const danach = await gesendet(page, server);
        expect(danach.karten.a).toMatchObject({ titel: 'Feld a', rolle: null, breite: 60 });
        expect(danach.karten.m).toMatchObject({ titel: null, rolle: 'Büro' });
        await expect(page.getByRole('button', { name: 'Rückgängig', exact: true })).toBeDisabled();
    });
}

test('Titel eintippen und direkt eine Karte anklicken', async ({ page }) => {
    const server = await starte(page);
    await feld(page, 'Titel').fill('Unser Betrieb');
    await klicke(page, 'Feld a');
    await expect(feld(page, 'Name')).toHaveValue('Feld a');
    expect((await gesendet(page, server)).inhalt.titel).toBe('Unser Betrieb');
    await page.getByRole('button', { name: /^Rückgängig/ }).click();
    expect((await gesendet(page, server)).inhalt.titel).toBe('Organigramm');
});

test('Name eintippen und direkt eine andere Karte ziehen', async ({ page }) => {
    const server = await starte(page);
    await klicke(page, 'Feld a');
    await feld(page, 'Name').fill('Verwaltung');
    const b = await mitte(page, 'Feld b');
    await ziehe(page, b, { x: b.x + 90, y: b.y + 30 });
    await expect(aufBlatt(page, 'Verwaltung')).toBeVisible();
    // Zwei Schritte im Verlauf: Erst das Verschieben zurück, der Name bleibt.
    await page.getByRole('button', { name: 'Rückgängig: Karte verschoben' }).click();
    await expect(aufBlatt(page, 'Verwaltung')).toBeVisible();
    const { karten } = await gesendet(page, server);
    expect(karten.a.titel).toBe('Verwaltung');
    expect(karten.b).toMatchObject({ titel: 'Feld b', x: 100, y: 150 });
});

test('Ungültiges Maß gilt nirgends, auch nicht für die nächste Karte', async ({ page }) => {
    await starte(page);
    await klicke(page, 'Feld a');
    await feld(page, 'Breite in Millimetern').fill('9999');
    await klicke(page, 'Feld b');
    await expect(page.getByText(/Breite in mm/)).toBeVisible();
    await expect(feld(page, 'Name')).toHaveValue('Feld b');
    await expect(feld(page, 'Breite in Millimetern')).toHaveValue('60');
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
});

test('Maß bei mehreren Karten gilt den gewählten, nicht der dazu genommenen', async ({ page }) => {
    const server = await starte(page);
    await klicke(page, 'Feld a');
    await page.keyboard.down('Shift');
    await klicke(page, 'Feld b');
    await expect(leiste(page).getByRole('heading', { name: '2 Karten' })).toBeVisible();
    await feld(page, 'Höhe in Millimetern').fill('30');
    await klicke(page, 'Erika Musterfrau');
    await page.keyboard.up('Shift');
    await expect(leiste(page).getByRole('heading', { name: '3 Karten' })).toBeVisible();
    await expect(feld(page, 'Höhe in Millimetern')).toHaveValue('');
    const { karten } = await gesendet(page, server);
    expect([karten.a.hoehe, karten.b.hoehe, karten.m.hoehe]).toEqual([30, 30, 24]);
});

test('Auch Linie, Bausteinleiste und Größengriff nehmen die Eingabe mit', async ({ page }) => {
    const server = await starte(page, true);
    await klicke(page, 'Feld a');
    await feld(page, 'Name').fill('Verwaltung');
    const b = await mitte(page, 'Feld b');
    await page.mouse.click(b.x, b.kasten.y - 25);
    await expect(leiste(page).getByRole('heading', { name: 'Linie', exact: true })).toBeVisible();
    await expect(aufBlatt(page, 'Verwaltung')).toBeVisible();

    await klicke(page, 'Feld b');
    await feld(page, 'Zusatz').fill('Halle 2');
    await page.getByTitle('Montage einsetzen').click();
    await expect(aufBlatt(page, 'Montage')).toBeVisible();

    await klicke(page, 'Erika Musterfrau');
    await feld(page, 'Höhe in Millimetern').fill('40');
    const griff = (await flaeche(page).getByTestId('griff-UR').boundingBox())!;
    const [x, y] = [griff.x + griff.width / 2, griff.y + griff.height / 2];
    await page.keyboard.down('Alt');
    await ziehe(page, { x, y }, { x: x + 40, y });
    await page.keyboard.up('Alt');
    await zieheBaustein(page, /^Werkstatt/, { x: b.x + 200, y: b.y });

    const { karten } = await gesendet(page, server);
    expect(karten.a.titel).toBe('Verwaltung');
    expect(karten.b.rolle).toBe('Halle 2');
    expect(karten.m.breite).toBeGreaterThan(60);
});

test('Rückgängig nimmt eine offene Eingabe zurück, nicht den Schritt davor', async ({ page }) => {
    await starte(page);
    await klicke(page, 'Feld a');
    await feld(page, 'Name').fill('Verwaltung');
    await klicke(page, 'Feld b');
    await feld(page, 'Name').fill('Lager');
    await page.getByRole('button', { name: /^Rückgängig/ }).click();
    await expect(aufBlatt(page, 'Feld b')).toBeVisible();
    await expect(aufBlatt(page, 'Verwaltung')).toBeVisible();
});
