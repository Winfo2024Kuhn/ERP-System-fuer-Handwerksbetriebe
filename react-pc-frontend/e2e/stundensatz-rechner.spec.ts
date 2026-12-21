import { type Page, type Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';

/**
 * Stundensatz-Rechner (/stundensatz-rechner) und BWA-Zeilen (Firma → Steuerberater).
 * /api komplett gestubbt nach docs/stundensatz-rechner-api.md. Nur Dummy-Daten (DSGVO).
 */

const JAHR = new Date().getFullYear();

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const ADMIN = { id: 1, username: 'test', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false };

function grundstand() {
    return {
        jahr: JAHR, modus: 'HOCHRECHNUNG',
        lohnzeilen: [
            { mitarbeiterId: 1, name: 'Max Mustermann', istGeschaeftsfuehrer: true, beschaeftigungsart: 'Geschäftsführer', bruttoJahr: 60000, agAnteilSv: 0, bgBeitrag: 900, geldwerterVorteilJahr: 3600, gesamtkosten: 64500, quelle: 'KALKULATORISCH', bruttoIstDefault: false, lohnabrechnungenMonate: 0 },
            { mitarbeiterId: 2, name: 'Erika Musterfrau', istGeschaeftsfuehrer: false, beschaeftigungsart: 'Vollzeit', bruttoJahr: 42000, agAnteilSv: 8400, bgBeitrag: 1260, geldwerterVorteilJahr: 0, gesamtkosten: 51660, quelle: 'LOHNABRECHNUNG_HOCHGERECHNET', bruttoIstDefault: false, lohnabrechnungenMonate: 8 },
        ],
        stundenzeilen: [
            { mitarbeiterId: 1, name: 'Max Mustermann', istGeschaeftsfuehrer: true, sollstunden: 2080, urlaubsstunden: 240, krankheitsstunden: 40, interneStunden: 0, feiertagsstunden: 80, verkaeuflicheStunden: 1320, urlaubIstDefault: false, krankheitIstDefault: false, interneIstDefault: false, sollIstDefault: false, ausgeklammerteTage: 0, keineVerkaufbarenStunden: false, produktiveStundenProWoche: 30, stundenAusWochenangabe: true, interneQuelle: 'KEINE', interneAnteilProzent: 0 },
            { mitarbeiterId: 2, name: 'Erika Musterfrau', istGeschaeftsfuehrer: false, sollstunden: 2080, urlaubsstunden: 240, krankheitsstunden: 80, interneStunden: 104, feiertagsstunden: 80, verkaeuflicheStunden: 1576, urlaubIstDefault: false, krankheitIstDefault: true, interneIstDefault: false, sollIstDefault: false, ausgeklammerteTage: 0, keineVerkaufbarenStunden: false, produktiveStundenProWoche: null, stundenAusWochenangabe: false, interneQuelle: 'ZEITBUCHUNGEN', interneAnteilProzent: 5.9 },
        ],
        datenLuecken: [{ mitarbeiterId: 2, mitarbeiterName: 'Erika Musterfrau', problem: 'Für März fehlt die Lohnabrechnung.', art: 'LOHNABRECHNUNGEN_UNVOLLSTAENDIG' }],
        gemeinkostenQuelle: 'BWA',
        bwaStand: { bwaId: 7, jahr: JAHR, monat: 9, anzahlMonate: 9, hochgerechnet: true, faktor: 1.3333, leseQuelle: 'LOKAL' },
        gemeinkostenZeilen: [
            { schluessel: 'BWA:RAUM', bezeichnung: 'Miete, Strom & Werkstatt', betragAutomatisch: 14400, betragEigen: null, betrag: 14400, quelle: 'BWA', gestreckt: false, fehltVermutlich: false },
            { schluessel: 'BWA:VERSICHERUNG_BEITRAG', bezeichnung: 'Versicherungen & Beiträge', betragAutomatisch: 4200, betragEigen: null, betrag: 4200, quelle: 'BWA', gestreckt: false, fehltVermutlich: false },
            { schluessel: 'BWA:FAHRZEUG', bezeichnung: 'Fahrzeuge', betragAutomatisch: 9600, betragEigen: null, betrag: 9600, quelle: 'BWA', gestreckt: false, fehltVermutlich: false },
            { schluessel: 'BWA:WERBUNG', bezeichnung: 'Werbung', betragAutomatisch: 0, betragEigen: null, betrag: 0, quelle: 'BWA', gestreckt: false, fehltVermutlich: true },
            { schluessel: 'BWA:ABSCHREIBUNG', bezeichnung: 'Abschreibungen (große Anschaffungen)', betragAutomatisch: 0, betragEigen: null, betrag: 0, quelle: 'BWA', gestreckt: false, fehltVermutlich: true },
        ],
        abschreibungFehlt: true,
        belegeVergleichSumme: 36151.93,
        zusatzkosten: [] as { id: number; bezeichnung: string; betragJahr: number }[],
        lohnsummeGesamt: 116160, verkaeuflicheStundenGesamt: 2896, gemeinkostenGesamt: 28200, zusatzkostenGesamt: 0,
        selbstkostenProStunde: 49.85,
        einstellungen: { interneQuoteProzent: 5, gewinnProzent: 20, wagnisProzent: 3, gespeichert: true },
        abteilungen: [{ abteilungId: 2, name: 'Montage', aufschlagEuro: 5 }, { abteilungId: 3, name: 'Werkstatt', aufschlagEuro: 0 }],
        wagnisEuroProStunde: 1.5, gewinnEuroProStunde: 9.97, verkaufspreisProStunde: 61.32,
        satzVergleich: [
            { arbeitsgangId: 4, bezeichnung: 'Geländer montieren', abteilungId: 2, abteilungName: 'Montage', aktuellerSatz: 58, satzAusJahr: JAHR - 1, vorschlag: 66.32, differenzEuro: 8.32, differenzProzent: 14.3, zuNiedrig: true },
            { arbeitsgangId: 5, bezeichnung: 'Aufmaß', abteilungId: null, abteilungName: null, aktuellerSatz: null, satzAusJahr: null, vorschlag: 61.32, differenzEuro: null, differenzProzent: null, zuNiedrig: true },
            { arbeitsgangId: 6, bezeichnung: 'Schweißen', abteilungId: 3, abteilungName: 'Werkstatt', aktuellerSatz: 70, satzAusJahr: JAHR, vorschlag: 61.32, differenzEuro: -8.68, differenzProzent: -12.4, zuNiedrig: false },
        ],
        anzahlZuNiedrig: 2,
    };
}

/** Rechnet nach einer Änderung grob neu, damit die Zusammenfassung sichtbar wechselt. */
function neuRechnen(stand: ReturnType<typeof grundstand>) {
    stand.gemeinkostenGesamt = stand.gemeinkostenZeilen.reduce((s, z) => s + z.betrag, 0);
    stand.zusatzkostenGesamt = stand.zusatzkosten.reduce((s, z) => s + z.betragJahr, 0);
    const kosten = stand.lohnsummeGesamt + stand.gemeinkostenGesamt + stand.zusatzkostenGesamt;
    stand.selbstkostenProStunde = Math.round(kosten / stand.verkaeuflicheStundenGesamt * 100) / 100;
    stand.wagnisEuroProStunde = Math.round(stand.selbstkostenProStunde * 3) / 100;
    stand.gewinnEuroProStunde = Math.round(stand.selbstkostenProStunde * 20) / 100;
    stand.verkaufspreisProStunde = Math.round((stand.selbstkostenProStunde + stand.wagnisEuroProStunde + stand.gewinnEuroProStunde) * 100) / 100;
}

async function stubbeRechner(page: Page) {
    const stand = grundstand();
    const aufrufe: string[] = [];
    const uebernommen: unknown[] = [];
    await page.route('**/api/**', route => {
        const url = new URL(route.request().url());
        const pfad = url.pathname;
        const methode = route.request().method();
        aufrufe.push(`${methode} ${pfad}`);
        if (pfad === '/api/auth/me') return json(route, ADMIN);
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/verrechnungslohn' && methode === 'GET') return json(route, stand);
        const gemeinkosten = pfad.match(/^\/api\/verrechnungslohn\/\d+\/gemeinkosten\/(.+)$/);
        if (gemeinkosten && methode === 'PUT') {
            const zeile = stand.gemeinkostenZeilen.find(z => z.schluessel === decodeURIComponent(gemeinkosten[1]))!;
            const { betragJahr } = route.request().postDataJSON() as { betragJahr: number | null };
            Object.assign(zeile, betragJahr === null
                ? { betragEigen: null, betrag: zeile.betragAutomatisch, quelle: 'BWA' }
                : { betragEigen: betragJahr, betrag: betragJahr, quelle: 'EIGEN' });
            neuRechnen(stand);
            return json(route, stand);
        }
        if (pfad === `/api/verrechnungslohn/${JAHR}/zusatzkosten` && methode === 'POST') {
            stand.zusatzkosten.push({ id: 1, ...(route.request().postDataJSON() as { bezeichnung: string; betragJahr: number }) });
            neuRechnen(stand);
            return json(route, stand);
        }
        if (pfad === '/api/verrechnungslohn/uebernehmen') {
            uebernommen.push(route.request().postDataJSON());
            return json(route, { aktualisierteArbeitsgaenge: 14, jahr: JAHR, satz: stand.verkaufspreisProStunde });
        }
        return json(route, []);
    });
    return { stand, aufrufe, uebernommen };
}

test('Stundensatz-Rechner: Betrag überschreiben, Zusatzkosten anlegen, Satz übernehmen', async ({ page }, testInfo) => {
    const { aufrufe, uebernommen } = await stubbeRechner(page);
    await page.goto('/arbeitsgaenge');
    await page.getByRole('button', { name: 'Was muss meine Stunde kosten?' }).click();
    await expect(page).toHaveURL(new RegExp(`/stundensatz-rechner\\?jahr=${JAHR}`));

    // Schritt 1: Leute, Datenlücke mit „Beheben“.
    await expect(page.getByRole('heading', { name: 'Lohnkosten pro Jahr' })).toBeVisible();
    await expect(page.getByRole('complementary', { name: 'Zusammenfassung' })).toContainText('2 Sätze zu niedrig');
    await expect(page.getByRole('link', { name: 'Beheben: Lohnabrechnungen ansehen' })).toBeVisible();
    await expect(page.getByRole('row', { name: /Erika Musterfrau/ })).toContainText('aus 8 Lohnabrechnungen hochgerechnet');
    await page.getByRole('button', { name: 'Mehr zu: Woher kommt der Lohn?' }).click();
    await expect(page.getByRole('dialog', { name: 'Woher kommt der Lohn?' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-leute-woher-info');
    await page.keyboard.press('Escape');
    const weiter = page.getByRole('button', { name: /Weiter: Laufende Kosten/ });
    await designPruefung(page, testInfo, 'stundensatz-schritt-leute', { primaerAktion: weiter });

    // Schritt 2: Quelle BWA, Info offen.
    await weiter.click();
    await expect(page).toHaveURL(/schritt=kosten/);
    await expect(page.getByText(`Aus der Summen- und Saldenliste September ${JAHR}, aufs Jahr hochgerechnet (× 12/9).`)).toBeVisible();
    await expect(page.getByRole('row', { name: 'Werbung' }).getByText('Fehlt hier was?')).toBeVisible();

    // Abschreibung fehlt: Hinweis über der Tabelle, Zeile selbst ohne zweite Warnung.
    const abschreibungHinweis = page.getByRole('status').filter({ hasText: 'Abschreibungen fehlen noch.' });
    await expect(abschreibungHinweis).toBeVisible();
    await expect(page.getByRole('row', { name: 'Abschreibungen (große Anschaffungen)' }).getByText('Fehlt hier was?')).toHaveCount(0);
    const betragEintragen = abschreibungHinweis.getByRole('button', { name: 'Betrag eintragen' });
    await designPruefung(page, testInfo, 'stundensatz-schritt-kosten-abschreibung', { primaerAktion: betragEintragen });
    await abschreibungHinweis.getByRole('button', { name: 'Mehr zu: Abschreibungen' }).click();
    await expect(page.getByRole('dialog', { name: 'Abschreibungen' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-kosten-abschreibung-info');
    await page.keyboard.press('Escape');
    await betragEintragen.click();
    const abschreibungFeld = page.getByRole('textbox', { name: 'Betrag pro Jahr für Abschreibungen (große Anschaffungen)' });
    await expect(abschreibungFeld).toBeFocused();
    await expect(abschreibungFeld).toBeInViewport();
    await designPruefung(page, testInfo, 'stundensatz-schritt-kosten-abschreibung-feld');
    await abschreibungFeld.press('Escape');

    // Privatanteil an der Fahrzeug-Zeile erklärt.
    await page.getByRole('row', { name: 'Fahrzeuge' }).getByRole('button', { name: 'Mehr zu: Privatanteil' }).click();
    await expect(page.getByRole('dialog', { name: 'Privatanteil' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-kosten-privatanteil-info');
    await page.keyboard.press('Escape');

    await page.getByRole('button', { name: 'Mehr zu: Laufende Kosten' }).click();
    await expect(page.getByRole('dialog', { name: 'Laufende Kosten' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-kosten-info');
    await page.keyboard.press('Escape');

    // Betrag überschreiben (Enter übernimmt).
    const fahrzeuge = page.getByRole('textbox', { name: 'Betrag pro Jahr für Fahrzeuge' });
    await fahrzeuge.fill('12000');
    await fahrzeuge.press('Enter');
    await expect(page.getByRole('row', { name: 'Fahrzeuge' }).getByText('selbst eingetragen')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Automatischen Wert nehmen für Fahrzeuge' })).toBeVisible();

    // Zusätzliche Kosten anlegen.
    await page.getByRole('button', { name: 'Kosten hinzufügen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Zusätzliche Kosten eintragen' });
    await dialog.getByLabel('Bezeichnung').fill('Versicherung, privat bezahlt');
    await dialog.getByLabel('Betrag pro Jahr in €').fill('480');
    await dialog.getByRole('button', { name: 'Kosten speichern' }).click();
    await expect(dialog).toBeHidden();
    await expect(page.getByRole('row', { name: 'Versicherung, privat bezahlt' })).toBeVisible();
    const zusammenfassung = page.getByRole('complementary', { name: 'Zusammenfassung' });
    await expect(zusammenfassung).toContainText('50,84');
    await designPruefung(page, testInfo, 'stundensatz-schritt-kosten', { ganzeSeite: true });

    // Schritte 3 und 4 mit geöffneten Info-Knöpfen.
    await page.getByRole('button', { name: /Weiter: Verkaufbare Stunden/ }).click();
    await page.getByRole('button', { name: 'Mehr zu: Interne Stunden' }).click();
    await expect(page.getByRole('dialog', { name: 'Interne Stunden' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-stunden-info');
    await page.keyboard.press('Escape');

    // Geschäftsführer: Stunden aus der eigenen Wochenangabe, gepflegt im Mitarbeiter-Editor.
    const chefZeile = page.getByRole('row', { name: /Max Mustermann/ });
    await expect(chefZeile).toContainText('aus deiner Angabe: 30 Std./Woche');
    await expect(chefZeile.getByRole('link', { name: 'Stunden pro Woche bearbeiten für Max Mustermann' }))
        .toHaveAttribute('href', '/mitarbeiter?mitarbeiterId=1&feld=produktive-stunden');
    await expect(page.getByRole('row', { name: /Erika Musterfrau/ })).not.toContainText('Std./Woche');
    await expect(page.getByRole('row', { name: /Erika Musterfrau/ })).toContainText('aus Zeitbuchungen: 5,9 %');
    await expect(chefZeile).not.toContainText('aus Zeitbuchungen');
    await chefZeile.getByRole('button', { name: 'Mehr zu: Produktive Stunden pro Woche' }).click();
    await expect(page.getByRole('dialog', { name: 'Produktive Stunden pro Woche' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-stunden-chef-info');
    await page.keyboard.press('Escape');
    await page.getByRole('button', { name: /Weiter: Gewinn & Wagnis/ }).click();
    await page.getByRole('button', { name: 'Mehr zu: Wagnis' }).click();
    await expect(page.getByRole('dialog', { name: 'Wagnis' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-gewinn-info');
    await page.keyboard.press('Escape');

    // Schritt 5: Ergebnis und Übernahme.
    await page.getByRole('button', { name: 'Schritt 5: Ergebnis' }).click();
    const uebernehmen = page.getByRole('button', { name: `Auf alle Arbeitsgänge für ${JAHR} übernehmen` });
    const nurErhoehen = page.getByRole('button', { name: 'Nur zu niedrige Sätze erhöhen' });
    await expect(page.getByRole('list', { name: 'Rechenweg' })).toContainText('147.240,00');
    await expect(page.getByText('2 Sätze liegen unter dem, was eine Stunde kosten muss.')).toBeVisible();
    await expect(page.getByRole('row', { name: /Aufmaß/ })).toContainText('noch keiner');
    await expect(page.getByRole('row', { name: /Geländer montieren/ })).toContainText(`aus ${JAHR - 1}`);
    await expect(page.getByRole('row', { name: /Schweißen/ })).not.toContainText('zu niedrig');
    await expect(page.getByRole('complementary', { name: 'Zusammenfassung' })).not.toContainText('zu niedrig');
    await designPruefung(page, testInfo, 'stundensatz-schritt-ergebnis', { primaerAktion: nurErhoehen, ganzeSeite: true });
    await page.getByRole('button', { name: 'Mehr zu: Deine Sätze im Vergleich' }).click();
    await expect(page.getByRole('dialog', { name: 'Deine Sätze im Vergleich' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-ergebnis-vergleich-info');
    await page.keyboard.press('Escape');
    await nurErhoehen.click();
    await expect(page.getByRole('dialog', { name: 'Zu niedrige Sätze erhöhen' })).toContainText('2 Arbeitsgänge bekommen');
    await page.getByRole('button', { name: 'Abbrechen' }).click();
    await page.getByRole('button', { name: 'Mehr zu: Auf alle Arbeitsgänge übernehmen' }).click();
    await expect(page.getByRole('dialog', { name: 'Auf alle Arbeitsgänge übernehmen' })).toBeVisible();
    await designPruefung(page, testInfo, 'stundensatz-schritt-ergebnis-info');
    await page.keyboard.press('Escape');
    await uebernehmen.click();
    await page.getByRole('button', { name: 'Stundensatz übernehmen' }).click();
    await expect(page.getByText(`Stundensatz 62,54 € für 14 Arbeitsgänge in ${JAHR} eingetragen.`)).toBeVisible();
    expect(uebernommen).toEqual([{ jahr: JAHR }]);

    // Zurück im Browser führt zum vorherigen Schritt.
    await page.goBack();
    await expect(page).toHaveURL(/schritt=gewinn/);
    expect(aufrufe.filter(a => a.startsWith('PUT /api/verrechnungslohn/'))).toHaveLength(1);
});

const BWA = {
    id: 7, jahr: JAHR, monat: 9, typ: 'MONATLICH', dokumentArt: 'SUMMEN_SALDEN', zaehltFuerStundensatz: true,
    leseStatus: 'GELESEN', leseQuelle: 'LOKAL', kontenrahmen: 'SKR03', originalDateiname: 'SuSa 09.pdf', pdfUrl: '/api/bwa/7/pdf',
    uploadDatum: `${JAHR}-10-12T08:14:00`, herkunft: 'HOCHGELADEN', steuerberaterName: null, summeKosten: 3150, anzahlZeilen: 2,
    positionen: [
        { id: 11, kontonummer: '4360', bezeichnung: 'Versicherungen', betragMonat: 300, betragKumuliert: 2700, kostengruppe: 'VERSICHERUNG_BEITRAG', kostengruppeName: 'Versicherungen & Beiträge', quelle: 'LOKAL', manuellGeaendert: false },
        { id: 12, kontonummer: '4510', bezeichnung: 'Kfz-Steuer', betragMonat: 50, betragKumuliert: 450, kostengruppe: 'SONSTIGES', kostengruppeName: 'Sonstige Kosten', quelle: 'LOKAL', manuellGeaendert: false },
    ],
};

test('BWA: hochladen, Zeile einer Gruppe zuordnen, Info ansehen', async ({ page }, testInfo) => {
    const bwa = structuredClone(BWA);
    const liste: typeof BWA[] = [];
    const positionsAenderungen: unknown[] = [];
    await page.route('**/api/**', route => {
        const pfad = new URL(route.request().url()).pathname;
        const methode = route.request().method();
        if (pfad === '/api/auth/me') return json(route, ADMIN);
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma') return json(route, { id: 1, firmenname: 'Mustermann Metallbau GmbH' });
        if (pfad === '/api/lohnabrechnungen/jahre' || pfad === '/api/bwa/jahre') return json(route, [JAHR]);
        if (pfad === `/api/bwa/jahr/${JAHR}`) return json(route, liste.map(b => ({ ...b, positionen: [] })));
        if (pfad === '/api/bwa/hochladen' && methode === 'POST') { liste.push(bwa); return json(route, bwa, 201); }
        if (pfad === '/api/bwa/7/positionen/12' && methode === 'PUT') {
            const body = route.request().postDataJSON() as { kostengruppe: string };
            positionsAenderungen.push(body);
            Object.assign(bwa.positionen[1], body, { kostengruppeName: 'Fahrzeuge', quelle: 'LOKAL', manuellGeaendert: true });
            return json(route, bwa.positionen[1]);
        }
        if (pfad === '/api/bwa/7') return json(route, bwa);
        return json(route, []);
    });
    await page.goto('/firma?reiter=steuerberater&unterreiter=bwa');
    await expect(page.getByText(`Für ${JAHR} ist noch keine BWA abgelegt.`)).toBeVisible();

    await page.getByLabel('PDF-Datei der BWA auswählen').setInputFiles({ name: 'SuSa 09.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 Test') });
    await expect(page.getByText(`BWA September ${JAHR} hochgeladen, 2 Kostenzeilen gelesen.`)).toBeVisible();
    const dialog = page.getByRole('dialog', { name: `BWA September ${JAHR}` });
    await expect(dialog.getByRole('row', { name: '4510 Kfz-Steuer' })).toBeVisible();

    await dialog.getByRole('combobox', { name: 'Kostengruppe für 4510 Kfz-Steuer' }).click();
    await page.getByRole('option', { name: 'Fahrzeuge' }).click();
    await expect(dialog.getByRole('row', { name: '4510 Kfz-Steuer' }).getByText('von Hand geändert')).toBeVisible();
    expect(positionsAenderungen).toEqual([{ kontonummer: '4510', bezeichnung: 'Kfz-Steuer', betragMonat: 50, betragKumuliert: 450, kostengruppe: 'FAHRZEUG' }]);

    await dialog.getByRole('button', { name: 'Mehr zu: Was wird beim Lesen weggelassen?' }).click();
    await expect(page.getByRole('dialog', { name: 'Was wird beim Lesen weggelassen?' })).toBeVisible();
    await designPruefung(page, testInfo, 'bwa-zeilen-dialog-info');
    await page.keyboard.press('Escape');
    await designPruefung(page, testInfo, 'bwa-zeilen-dialog', { primaerAktion: dialog.getByRole('button', { name: 'Schließen', exact: true }) });

    await dialog.getByRole('button', { name: 'Schließen', exact: true }).click();
    const karte = page.getByRole('button', { name: new RegExp(`BWA September ${JAHR}`) });
    await expect(karte).toContainText('Summen & Salden · zählt für den Stundensatz');
    await page.getByRole('button', { name: 'Mehr zu: BWA und Auswertungen' }).click();
    await designPruefung(page, testInfo, 'bwa-liste-info');
});
