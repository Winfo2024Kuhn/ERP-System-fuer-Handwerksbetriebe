import type { Locator, Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { MAHNVERFAHREN } from './hilfen/einstellungen';
import { inhalt } from './hilfen/seite';
import { json } from './hilfen/postfaecher';
import { KEIN_SKONTO } from './hilfen/skonto';

/**
 * System-Einstellungen › „Nummern & Belege“: Format wählen, Vorschau prüfen,
 * speichern, Protokoll. Backend gestubbt, nur Dummy-Daten (DSGVO).
 */

type Regel = Record<string, unknown> & { bereich: string; format: string; muster: string; zaehltJe: string; naechsteNummer: number | null };

const PRAEFIXE = [
    ['ANGEBOT', 'Angebot', 'AG-'], ['NACHTRAGSANGEBOT', 'Nachtragsangebot', 'NA-'], ['AUFTRAGSBESTAETIGUNG', 'Auftragsbestätigung', 'AB-'],
    ['RECHNUNG', 'Rechnung', 'RE-'], ['TEILRECHNUNG', 'Teilrechnung', 'TR-'], ['ABSCHLAGSRECHNUNG', 'Abschlagsrechnung', 'AR-'],
    ['SCHLUSSRECHNUNG', 'Schlussrechnung', 'SR-'], ['GUTSCHRIFT', 'Gutschrift', 'GU-'], ['STORNO', 'Stornorechnung', 'ST-'],
].map(([typ, bezeichnung, praefix]) => ({ typ, bezeichnung, praefix }));

const regel = (bereich: string, teil: Partial<Regel> = {}): Regel => ({
    bereich, format: 'STANDARD', muster: '', praefix: '', suffix: '', zaehltNeu: 'NIE', zaehltJe: 'BETRIEB', ersteZahl: 1,
    naechsteNummer: null, folgedokumenteUebernehmen: false, dokumentPraefixe: [], version: 0, ...teil,
});

function vorschau(entwurf: Regel) {
    if (entwurf.format === 'MUSTER' && !entwurf.muster.includes('{NR')) {
        return { gueltig: false, meldung: 'Im Muster fehlt die laufende Zahl.', naechsteNummer: null, zaehlerErklaerung: null, beispiele: [] };
    }
    if (entwurf.bereich === 'DOKUMENT') {
        return {
            gueltig: true, meldung: null, naechsteNummer: entwurf.naechsteNummer ?? 43,
            zaehlerErklaerung: 'Zählt jedes Jahr neu bei 1, gemeinsam für den ganzen Betrieb.',
            beispiele: [
                { bezeichnung: 'Angebot', nummer: 'AG-2026-0043' },
                { bezeichnung: 'Auftragsbestätigung', nummer: 'AB-2026-0043' },
                { bezeichnung: 'Rechnung', nummer: 'RE-2026-0043' },
                // Längste erlaubte Nummer: 60 Zeichen dürfen die Karte nicht sprengen.
                { bezeichnung: 'Zweite Teilrechnung', nummer: 'TR-2026-0043'.padEnd(58, 'X') + '-2' },
            ],
        };
    }
    return {
        gueltig: true, meldung: null, naechsteNummer: null, zaehlerErklaerung: 'Jeder Kunde behält seine Zahl das ganze Jahr, dahinter zählen seine Aufträge ab 00.',
        beispiele: [
            { bezeichnung: 'Erster Auftrag eines Kunden', nummer: '2026/12/09600' },
            { bezeichnung: 'Zweiter Auftrag desselben Kunden', nummer: '2026/12/09601' },
            { bezeichnung: 'Erster Auftrag eines anderen Kunden', nummer: '2026/12/09700' },
        ],
    };
}

async function stubbe(page: Page) {
    const stand = {
        regeln: [
            regel('AUFTRAG'),
            regel('DOKUMENT', { format: 'MUSTER', muster: '{JJJJ}/{MM}/{NR:5}', zaehltNeu: 'MONAT', naechsteNummer: 43, dokumentPraefixe: PRAEFIXE }),
            regel('ANFRAGE'),
        ],
        protokoll: [] as Record<string, unknown>[],
        gespeichert: [] as Regel[],
        skonto: KEIN_SKONTO,
        mahnungen: { ...MAHNVERFAHREN, aktiv: false },
    };
    await page.route('**/api/**', async (route) => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.admin', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        }
        if (pfad === '/api/firma/skonto') {
            if (anfrage.method() === 'PUT') stand.skonto = anfrage.postDataJSON() as typeof KEIN_SKONTO;
            return json(route, stand.skonto);
        }
        if (pfad === '/api/firma/mahnverfahren') {
            if (anfrage.method() === 'PUT') stand.mahnungen = anfrage.postDataJSON() as typeof MAHNVERFAHREN;
            return json(route, stand.mahnungen);
        }
        if (pfad === '/api/settings/nummern') return json(route, { regeln: stand.regeln });
        if (pfad === '/api/settings/nummern/protokoll') {
            return json(route, { eintraege: stand.protokoll, page: 0, size: 10, gesamt: stand.protokoll.length });
        }
        if (pfad.startsWith('/api/settings/nummern/')) {
            const body = anfrage.postDataJSON() as Regel;
            if (pfad.endsWith('/vorschau')) return json(route, vorschau(body));
            stand.gespeichert.push(body);
            const neu = { ...body, naechsteNummer: body.zaehltJe === 'KUNDE' ? null : body.naechsteNummer ?? 43, version: 1 };
            stand.regeln = stand.regeln.map((r) => (r.bereich === body.bereich ? neu : r));
            stand.protokoll = [{
                id: 1, zeitpunkt: '2026-12-23T10:15:00', benutzer: 'Max Mustermann', bereich: body.bereich,
                beschreibung: 'Muster: {JJJJ}/{MM}/{NR:5} → {JJJJ}-{NR:4}. Zählt neu: jeden Monat → jedes Jahr. Folgedokumente übernehmen die Nummer: nein → ja.',
            }];
            return json(route, neu);
        }
        return json(route, pfad.startsWith('/api/settings') ? {} : []);
    });
    return stand;
}

/** Pos1/Ende bewegen die Schreibmarke nicht auf jedem System, darum direkt setzen. */
const setzeMarke = (feld: Locator, wohin: 'anfang' | 'ende') => feld.evaluate((el, ziel) => {
    const eingabe = el as HTMLInputElement;
    const marke = ziel === 'ende' ? eingabe.value.length : 0;
    eingabe.focus();
    eingabe.setSelectionRange(marke, marke);
}, wohin);

test('Format für Dokumente wählen, Vorschau sehen, speichern und im Protokoll wiederfinden', async ({ page }, info) => {
    const stand = await stubbe(page);
    await page.goto('/einstellungen#nummern');
    const main = inhalt(page);
    const speichern = main.getByRole('button', { name: 'Speichern' });
    await expect(main.getByText('2026/12/09601')).toBeVisible();
    await expect(speichern).toBeDisabled();
    await designPruefung(page, info, 'nummern-auftraege', { primaerAktion: speichern });

    await main.getByRole('link', { name: 'Dokumente' }).click();
    await main.getByRole('combobox', { name: 'Format' }).click();
    await page.getByRole('option', { name: /^Mit Jahr \(/ }).click();
    await expect(main.getByRole('switch', { name: 'Folgedokumente übernehmen die Nummer' })).toBeChecked();
    await expect(main.getByText('AG-2026-0043')).toBeVisible();
    await expect(speichern).toBeEnabled();
    await designPruefung(page, info, 'nummern-dokumente', { primaerAktion: speichern });

    await speichern.click();
    const frage = page.getByRole('dialog', { name: 'Nummern für Dokumente speichern?' });
    await expect(frage).toContainText('Gilt nur für neue Belege. Bestehende bleiben unverändert.');
    await frage.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('Nummern für Dokumente gespeichert.')).toBeVisible();
    await expect(speichern).toBeDisabled();
    expect(stand.gespeichert).toHaveLength(1);
    expect(stand.gespeichert[0]).toMatchObject({ bereich: 'DOKUMENT', muster: '{JJJJ}-{NR:4}', zaehltNeu: 'JAHR', folgedokumenteUebernehmen: true });
    await main.getByRole('link', { name: /Protokoll der Änderungen/ }).click();
    await expect(main.getByRole('region', { name: 'Letzte Änderungen' }).getByText(/jeden Monat → jedes Jahr/)).toBeVisible();
    await designPruefung(page, info, 'nummern-gespeichert');
});

test('Eigenes Muster: Bausteine an der Schreibmarke, ungültig sperrt Speichern mit Grund', async ({ page }, info) => {
    await stubbe(page);
    await page.goto('/einstellungen#nummern');
    const main = inhalt(page);
    const speichern = main.getByRole('button', { name: 'Speichern' });
    await main.getByRole('button', { name: 'Als eigenes Muster anpassen' }).click();
    const muster = main.getByLabel('Muster', { exact: true });
    await expect(muster).toHaveValue('{JJJJ}/{MM}/{KJ:3}{NR:2}');
    await expect(speichern).toBeEnabled();
    await designPruefung(page, info, 'nummern-eigenes-muster', { primaerAktion: speichern });

    // Rücktaste löscht einen ganzen Baustein, danach weiter an derselben Stelle.
    await setzeMarke(muster, 'ende');
    await muster.press('Backspace');
    await expect(muster).toHaveValue('{JJJJ}/{MM}/{KJ:3}');
    await expect(main.getByText('Im Muster fehlt die laufende Zahl.', { exact: true })).toBeVisible();
    await expect(speichern).toBeDisabled();
    await expect(speichern).toHaveAttribute('title', 'Im Muster fehlt die laufende Zahl.');
    await designPruefung(page, info, 'nummern-ungueltig');

    await main.getByRole('button', { name: '- einfügen' }).click();
    await main.getByRole('button', { name: 'Laufende Zahl 0001 einfügen' }).click();
    await expect(muster).toHaveValue('{JJJJ}/{MM}/{KJ:3}-{NR:4}');
    await setzeMarke(muster, 'anfang');
    await main.getByRole('button', { name: 'Kundennummer einfügen' }).click();
    await main.getByRole('button', { name: '. einfügen' }).click();
    await expect(muster).toHaveValue('{KN}.{JJJJ}/{MM}/{KJ:3}-{NR:4}');
    await expect(speichern).toBeEnabled();
});

test('Skonto: ab Werk aus, für alle gleich einschalten, auf „Je Kunde“ umstellen', async ({ page }, info) => {
    const stand = await stubbe(page);
    await page.goto('/einstellungen#nummern/skonto');
    const main = inhalt(page);
    const speichern = main.getByRole('button', { name: 'Speichern' });
    const wahl = (name: RegExp) => main.getByRole('radio', { name });
    await expect(wahl(/^Kein Skonto/)).toBeChecked();
    await expect(main.getByLabel('Skonto in Prozent')).toHaveCount(0);
    await expect(speichern).toBeDisabled();
    await designPruefung(page, info, 'skonto-einstellung-aus', { primaerAktion: speichern });

    await wahl(/^Für alle Kunden gleich/).click();
    await expect(speichern).toBeDisabled();
    await main.getByLabel('Skonto in Prozent').fill('2');
    await main.getByLabel('Tage für Skonto').fill('10');
    await speichern.click();
    await expect(page.getByText('Skonto gespeichert.')).toBeVisible();
    expect(stand.skonto).toEqual({ modus: 'FUER_ALLE', prozent: 2, tage: 10 });
    await expect(main.getByRole('link', { name: /Skonto/ })).toContainText(/Für alle: 2\s% in 10\sTagen/);

    await wahl(/^Je Kunde einstellbar/).click();
    await expect(main.getByRole('switch', { name: 'Skonto für alle, die nichts Eigenes haben' })).toBeVisible();
    await expect(speichern).toBeEnabled();
    await designPruefung(page, info, 'skonto-einstellung-je-kunde', { primaerAktion: speichern });
});

test('Mahnungen: einschalten, Tage ändern, das Beispiel rechnet mit, falsche Zahl sperrt mit Grund', async ({ page }, info) => {
    const stand = await stubbe(page);
    await page.goto('/einstellungen#nummern/mahnungen');
    const main = inhalt(page);
    const speichern = main.getByRole('button', { name: 'Speichern' });
    const ablauf = main.getByRole('list', { name: 'Ablauf der Mahnungen' });
    const frist = ablauf.getByRole('textbox', { name: 'Tage Zeit zum Zahlen nach der Zahlungserinnerung' });
    await expect(ablauf.getByText('am 20.3., zahlbar bis 27.3.')).toBeVisible();
    await expect(speichern).toBeDisabled();
    await designPruefung(page, info, 'mahnungen-einstellung', { primaerAktion: speichern });

    // Auf anderen Rechnern laeuft die Systemschrift breiter: Die Spalten muessen das aushalten.
    const breit = await page.addStyleTag({ content: '[aria-label="Ablauf der Mahnungen"] * { letter-spacing: 0.1em !important; }' });
    await designPruefung(page, info, 'mahnungen-breite-schrift', { primaerAktion: speichern });
    await breit.evaluate(stil => (stil as HTMLStyleElement).remove());

    await main.getByRole('switch', { name: 'Automatisch mahnen' }).click();
    await frist.fill('0');
    await expect(speichern).toHaveAttribute('title', 'Trag bei jedem Schritt 1 bis 365 Tage ein.');
    await expect(speichern).toBeDisabled();
    await expect(ablauf.getByText(/–$/)).toHaveCount(2);
    await designPruefung(page, info, 'mahnungen-falsche-zahl');

    await frist.fill('10');
    await expect(ablauf.getByText('am 23.3., zahlbar bis 30.3.')).toBeVisible();
    await speichern.click();
    await expect(page.getByText('Einstellung für Mahnungen gespeichert.')).toBeVisible();
    expect(stand.mahnungen).toEqual({ ...MAHNVERFAHREN, fristZahlungserinnerung: 10 });
    await expect(main.getByRole('link', { name: /^Mahnungen/ })).toContainText('eingeschaltet');

    await main.getByRole('button', { name: 'Mehr zu: Mahnungen' }).click();
    await expect(page.getByRole('dialog', { name: 'Mahnungen' })).toContainText('Bei Briefen läuft die Frist erst ab dem Tag, an dem du sie gedruckt hast.');
    await designPruefung(page, info, 'mahnungen-info');
});
