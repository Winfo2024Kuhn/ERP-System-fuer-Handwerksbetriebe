import { designPruefung } from './hilfen/design';
import { karte, stubbeOrganigramm } from './hilfen/organigramm';
import { aufBlatt, flaeche, mitte, oeffne, speichern, ziehe, zieheBaustein } from './hilfen/organigrammFlaeche';
import { expect, test } from './hilfen/test';

// Organigramm-Editor im eigenen Tab: ziehen, verbinden, einrasten, umbenennen, festsetzen, Verlauf, Blatt, speichern, Nur-Ansicht.

test('Vom leeren Blatt zum gespeicherten Vorschlag', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page);
    await oeffne(page);
    await expect(page.getByText('Das Blatt ist noch leer')).toBeVisible();
    await designPruefung(page, testInfo, 'organigramm-leer', { strengePruefungen: false });
    await page.getByRole('button', { name: 'Vorschlag erstellen' }).click();
    await expect(flaeche(page).locator('.react-flow__node')).toHaveCount(18);
    // Auch der längste Name bleibt innerhalb seiner Karte: gemessen und gezeichnet wird mit derselben Schrift.
    const zuBreit = await flaeche(page).locator('.react-flow__node').evaluateAll(karten => karten.flatMap(k => {
        const rand = k.getBoundingClientRect();
        return Array.from(k.querySelectorAll('text')).filter(t => t.getBoundingClientRect().width > rand.width * 0.96).map(t => t.textContent);
    }));
    expect(zuBreit).toEqual([]);
    await designPruefung(page, testInfo, 'organigramm-vorschlag', { primaerAktion: speichern(page) });
    await speichern(page).click();
    await expect(page.getByText('Organigramm gespeichert.')).toBeVisible();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    expect(server.gespeichert[0].version).toBe(0);
    expect(server.gespeichert[0].inhalt.verbindungen.every(v => v.punkte.length >= 2)).toBe(true);
});

test('Baustein aufs Blatt ziehen und auf eine offene Stelle fallen lassen', async ({ page }) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('s', 180, 130, { art: 'POSITION', titel: null, rolle: 'Werkstattleiter', offen: true })] });
    await oeffne(page);
    const blatt = (await page.getByTestId('blatt').boundingBox())!;
    await zieheBaustein(page, /^Büro/, { x: blatt.x + blatt.width * 0.25, y: blatt.y + blatt.height * 0.3 });
    await expect(aufBlatt(page, 'Büro')).toBeVisible();
    await zieheBaustein(page, /^Jakob Beispiel/, await mitte(page, 'Position offen'));
    await expect(aufBlatt(page, 'Jakob Beispiel')).toContainText('Werkstattleiter');
    await expect(aufBlatt(page, 'Position offen')).toHaveCount(0);
    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    expect(server.gespeichert[0].inhalt.karten.find(k => k.id === 's')).toMatchObject({ art: 'MITARBEITER', mitarbeiterId: 11, x: 180, y: 130 });
});

test('Karten verbinden, Linie stricheln und löschen', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('eins', 180, 60), karte('zwei', 100, 150), karte('drei', 260, 150)] });
    await oeffne(page);
    const oben = await mitte(page, 'Feld eins');
    const unten = await mitte(page, 'Feld zwei');
    await page.mouse.move(oben.x, oben.y);
    // Der Anfasspunkt unten; losgelassen wird neben dem Zielpunkt, der Magnet holt die Linie heran.
    await ziehe(page, { x: oben.x, y: oben.kasten.y + oben.kasten.height }, { x: unten.x + 10, y: unten.kasten.y - 8 }, () => designPruefung(page, testInfo, 'organigramm-verbinden', { strengePruefungen: false }));
    await expect(flaeche(page).locator('.react-flow__edge')).toHaveCount(1);

    // Zweites Mal dieselben Karten: keine doppelte Linie.
    await page.mouse.move(oben.x, oben.y);
    await ziehe(page, { x: oben.x, y: oben.kasten.y + oben.kasten.height }, { x: unten.x, y: unten.kasten.y });
    await expect(flaeche(page).locator('.react-flow__edge')).toHaveCount(1);

    await page.mouse.click(unten.x, unten.kasten.y - 12);
    await page.getByRole('radio', { name: 'Gestrichelt' }).click();
    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    expect(server.gespeichert[0].inhalt.verbindungen).toMatchObject([{ von: 'eins', nach: 'zwei', linie: 'GESTRICHELT' }]);

    await page.mouse.click(unten.x, unten.kasten.y - 12);
    await page.keyboard.press('Delete');
    await expect(flaeche(page).locator('.react-flow__edge')).toHaveCount(0);
});

test('Verschieben rastet an der Nachbarkarte ein, mit Alt nicht', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('fest', 40, 60), karte('los', 250, 173)] });
    await oeffne(page);
    const fest = await mitte(page, 'Feld fest');
    const los = await mitte(page, 'Feld los');
    await ziehe(page, los, { x: los.x - 40, y: fest.y + 4 }, async () => {
        await expect(page.getByTestId('hilfslinien').locator('line').first()).toBeAttached();
        await designPruefung(page, testInfo, 'organigramm-einrasten', { strengePruefungen: false });
    });
    await expect(page.getByTestId('hilfslinien').locator('line')).toHaveCount(0);
    expect((await mitte(page, 'Feld los')).y).toBeCloseTo(fest.y, 0);

    await page.keyboard.down('Alt');
    const jetzt = await mitte(page, 'Feld los');
    await ziehe(page, jetzt, { x: jetzt.x, y: jetzt.y + 4 });
    await page.keyboard.up('Alt');
    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    const y = server.gespeichert[0].inhalt.karten.find(k => k.id === 'los')!.y;
    expect(y).toBeGreaterThan(60.5);
    expect(y).toBeLessThan(66);
});

test('Umbenennen auf der Karte, festsetzen und Rückgängig', async ({ page }, testInfo) => {
    await stubbeOrganigramm(page, { karten: [karte('b', 60, 60, { art: 'ABTEILUNG', titel: null, abteilungId: 1, stammName: 'Büro' }), karte('c', 200, 130)] });
    await oeffne(page);
    await aufBlatt(page, 'Büro').dblclick();
    await page.getByRole('textbox', { name: 'Name auf der Karte' }).fill('Verwaltung');
    await page.keyboard.press('Enter');
    await expect(aufBlatt(page, 'Verwaltung')).toBeVisible();
    await page.getByRole('button', { name: 'Zurück zum Namen aus den Stammdaten' }).click();
    await expect(aufBlatt(page, 'Büro')).toBeVisible();
    await page.keyboard.press('ControlOrMeta+z');
    await expect(aufBlatt(page, 'Verwaltung')).toBeVisible();

    await page.getByRole('button', { name: 'Festsetzen', exact: true }).click();
    await expect(aufBlatt(page, 'Verwaltung').getByTitle('Festgesetzt')).toBeVisible();
    await designPruefung(page, testInfo, 'organigramm-eigenschaften', { primaerAktion: speichern(page) });
    const vorher = await mitte(page, 'Verwaltung');
    await ziehe(page, vorher, { x: vorher.x + 120, y: vorher.y + 80 });
    expect((await mitte(page, 'Verwaltung')).x).toBeCloseTo(vorher.x, 0);
    await page.keyboard.press('Delete');
    await expect(aufBlatt(page, 'Verwaltung')).toBeVisible();
    await expect(page.getByText(/Festgesetzte Karten bleiben stehen/)).toBeVisible();
});

test('Tastatur: verschieben, verdoppeln, alles wählen, löschen', async ({ page }) => {
    await stubbeOrganigramm(page, { karten: [karte('a', 100, 100)] });
    await oeffne(page);
    const vorher = await mitte(page, 'Feld a');
    await page.mouse.click(vorher.x, vorher.y);
    for (let i = 0; i < 3; i++) await page.keyboard.press('Shift+ArrowRight');
    expect((await mitte(page, 'Feld a')).x).toBeGreaterThan(vorher.x + 5);
    await page.keyboard.press('ControlOrMeta+d');
    await expect(aufBlatt(page, 'Feld a')).toHaveCount(2);
    await page.getByRole('searchbox', { name: 'Bausteine suchen' }).fill('Max');
    await page.keyboard.press('Backspace');
    await expect(aufBlatt(page, 'Feld a')).toHaveCount(2);
    await page.getByRole('heading', { name: 'Bausteine', exact: true }).click();
    await page.keyboard.press('ControlOrMeta+a');
    await expect(page.getByRole('heading', { name: '2 Karten' })).toBeVisible();
    await page.keyboard.press('Delete');
    await expect(page.getByText('Das Blatt ist noch leer')).toBeVisible();
});

test('Karte darunter hinzufügen verbindet gleich mit', async ({ page }) => {
    await stubbeOrganigramm(page, { karten: [karte('a', 180, 60)] });
    await oeffne(page);
    await aufBlatt(page, 'Feld a').click();
    await page.getByRole('button', { name: 'Darunter hinzufügen' }).click();
    await expect(aufBlatt(page, 'Position offen')).toBeVisible();
    await expect(flaeche(page).locator('.react-flow__edge')).toHaveCount(1);
});

test('Blatt wechseln rechnet um und warnt bei zu kleiner Schrift', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('a', 200, 100)] });
    await oeffne(page);
    await page.getByRole('radio', { name: 'A4' }).click();
    await expect(page.getByText(/^Auf A4 schlecht lesbar/)).toHaveCount(0);
    await page.getByRole('radio', { name: 'Hoch' }).click();
    await designPruefung(page, testInfo, 'organigramm-hochformat', { strengePruefungen: false });
    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    const { inhalt } = server.gespeichert[0];
    expect(inhalt).toMatchObject({ format: 'A4', ausrichtung: 'HOCH' });
    expect(inhalt.karten[0].x + inhalt.karten[0].breite).toBeLessThan(210);
    expect(inhalt.karten[0].breite / inhalt.karten[0].hoehe).toBeCloseTo(2.5, 1);
});

test('PDF-Vorschau und Stände', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('a', 180, 60)] });
    await oeffne(page);
    await page.getByRole('button', { name: 'PDF', exact: true }).click();
    await expect(page.getByRole('dialog')).toBeVisible();
    expect(server.aufrufe).toContain('POST /api/organigramm/pdf');
    await page.keyboard.press('Escape');
    await expect(page.getByRole('dialog')).toHaveCount(0);

    await page.getByRole('button', { name: 'Stände' }).click();
    await page.getByRole('textbox', { name: 'Stand festhalten' }).fill('Aushang Januar');
    await page.getByRole('button', { name: 'Festhalten', exact: true }).click();
    await expect(page.getByText('Stand 1 vom 30.12.2026')).toBeVisible();
    await designPruefung(page, testInfo, 'organigramm-staende', { strengePruefungen: false });
    await page.getByRole('button', { name: 'Ansehen' }).click();
    await expect(page.getByRole('img', { name: /^Stand 1/ })).toBeVisible();
});

test('Ohne Admin nur ansehen', async ({ page }, testInfo) => {
    const server = await stubbeOrganigramm(page, { admin: false, karten: [karte('a', 180, 60), karte('b', 180, 150)] });
    await oeffne(page);
    await expect(page.getByRole('button', { name: 'PDF öffnen' })).toBeVisible();
    await expect(speichern(page)).toHaveCount(0);
    // Ziehen verschiebt das ganze Blatt, nie eine einzelne Karte.
    const abstand = async () => (await mitte(page, 'Feld a')).x - (await page.getByTestId('blatt').boundingBox())!.x;
    const vorher = await mitte(page, 'Feld a');
    const abstandVorher = await abstand();
    await designPruefung(page, testInfo, 'organigramm-ansicht', { primaerAktion: page.getByRole('button', { name: 'PDF öffnen' }) });
    await page.mouse.dblclick(vorher.x, vorher.y);
    await expect(page.getByRole('textbox')).toHaveCount(0);
    await ziehe(page, vorher, { x: vorher.x + 60, y: vorher.y });
    expect(await abstand()).toBeCloseTo(abstandVorher, 0);
    expect(server.aufrufe).not.toContain('GET /api/organigramm/bausteine');
});

test('Änderungen im Betrieb: Hinweis zeigt, wer neu ist', async ({ page }, testInfo) => {
    await stubbeOrganigramm(page, {
        karten: [karte('a', 100, 60, { art: 'MITARBEITER', titel: null, mitarbeiterId: 90, rolle: 'Schweißer', offen: true }), karte('b', 220, 60)],
        aenderungen: { neueMitarbeiter: [{ id: 14, name: 'Mia Muster' }], ausgeschieden: 1 },
    });
    await oeffne(page);
    await expect(page.getByText(/^Seit dem letzten Speichern: 1 neuer Mitarbeiter, 1 Stelle unbesetzt/)).toBeVisible();
    await page.getByRole('button', { name: 'Zeigen' }).click();
    await expect(page.getByRole('button', { name: /^Mia Muster/ })).toContainText('Neu');
    await designPruefung(page, testInfo, 'organigramm-aenderungen', { primaerAktion: speichern(page) });
});

test('Reiter „Organigramm“ unter Firma: Vorschau und Positionen', async ({ page }, testInfo) => {
    await stubbeOrganigramm(page);
    await oeffne(page);
    await page.getByRole('button', { name: 'Vorschlag erstellen' }).click();
    await speichern(page).click();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    await page.getByRole('link', { name: 'Zurück' }).click();
    await expect(page.getByRole('img', { name: /^Organigramm, Stand/ })).toBeVisible();
    await designPruefung(page, testInfo, 'firma-organigramm', { primaerAktion: page.getByRole('link', { name: 'Organigramm bearbeiten' }) });
    await page.getByRole('link', { name: 'Positionen' }).click();
    await expect(page.getByText('Teilt die Werkstatt ein und prüft die Schweißnähte.')).toBeVisible();
    await designPruefung(page, testInfo, 'firma-positionen', { primaerAktion: page.getByRole('button', { name: 'Neue Position' }) });
});

test('200 Karten bleiben beim Verschieben flüssig', async ({ page }, testInfo) => {
    const karten = Array.from({ length: 200 }, (_, i) => karte(`k${i}`, 8 + (i % 20) * 20, 40 + Math.floor(i / 20) * 20, { breite: 18, hoehe: 10, titel: `K${i}` }));
    await stubbeOrganigramm(page, { karten });
    await oeffne(page);
    const von = (await flaeche(page).locator('.react-flow__node').first().boundingBox())!;
    await page.mouse.move(von.x + 5, von.y + 5);
    await page.mouse.down();
    const bilder = await page.evaluate(() => {
        const zeiten: number[] = [];
        (window as unknown as { bilder: number[] }).bilder = zeiten;
        let letzte = performance.now();
        const miss = (t: number) => { zeiten.push(t - letzte); letzte = t; requestAnimationFrame(miss); };
        requestAnimationFrame(miss);
        return zeiten.length;
    });
    expect(bilder).toBe(0);
    await page.mouse.move(von.x + 400, von.y + 250, { steps: 60 });
    await page.mouse.up();
    const zeiten = (await page.evaluate(() => (window as unknown as { bilder: number[] }).bilder)).sort((a, b) => a - b);
    // Großzügig, damit volle Testrechner nicht wackeln; auf freiem Rechner sind es rund 17 ms.
    expect(zeiten[Math.floor(zeiten.length / 2)]).toBeLessThan(50);
    testInfo.annotations.push({ type: 'Bildabstand (Median, 95 %)', description: `${zeiten[Math.floor(zeiten.length / 2)].toFixed(1)} / ${zeiten[Math.floor(zeiten.length * 0.95)].toFixed(1)} ms` });
});

test('Bausteinleiste: Köpfe bleiben sichtbar, Abteilungen mit einem Klick erreichbar', async ({ page }, testInfo) => {
    await stubbeOrganigramm(page, { karten: [karte('a', 180, 60)] });
    await oeffne(page);
    const abteilungen = page.getByRole('button', { name: /^Abteilungen, \d+/ });
    const mitarbeiter = page.getByRole('button', { name: /^Mitarbeiter, \d+/ });
    await expect(page.getByTitle('Offene Stelle einsetzen')).toBeInViewport();
    await expect(page.getByTitle('Freies Feld einsetzen')).toBeInViewport();
    await expect(abteilungen).toBeInViewport({ ratio: 1 });
    await designPruefung(page, testInfo, 'organigramm-leiste', { strengePruefungen: false });

    await page.getByTitle('Mia Muster einsetzen').scrollIntoViewIfNeeded();
    await expect(mitarbeiter).toBeInViewport({ ratio: 1 });
    await page.getByTitle('Max Mustermann einsetzen').scrollIntoViewIfNeeded();
    await abteilungen.click();
    await expect(page.getByTitle('Büro einsetzen')).toBeInViewport();
    await expect(mitarbeiter).toBeInViewport({ ratio: 1 });
    await designPruefung(page, testInfo, 'organigramm-leiste-abteilungen', { strengePruefungen: false });

    await mitarbeiter.click();
    await page.reload();
    await expect(mitarbeiter).toHaveAttribute('aria-expanded', 'false');
    await expect(page.getByTitle('Werkstatt einsetzen')).toBeInViewport();
    await designPruefung(page, testInfo, 'organigramm-leiste-zu', { strengePruefungen: false });
});

test('Strg+S beim Umbenennen speichert den neuen Namen mit', async ({ page }) => {
    const server = await stubbeOrganigramm(page, { karten: [karte('a', 180, 60)] });
    await oeffne(page);
    const { x, y } = await mitte(page, 'Feld a');
    await page.mouse.dblclick(x, y);
    await page.keyboard.type('Steuerberater');
    await page.keyboard.press('ControlOrMeta+s');
    await expect(page.getByText('Organigramm gespeichert.')).toBeVisible();
    expect(server.gespeichert[0].inhalt.karten[0].titel).toBe('Steuerberater');
});
