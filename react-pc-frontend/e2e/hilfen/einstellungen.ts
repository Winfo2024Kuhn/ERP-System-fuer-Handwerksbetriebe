import type { Page, Route } from '@playwright/test';
import { geminiAnbieter, mistralAnbieter, stubbeKiEinstellungen } from './ki';
import { stubbeTelefonApi } from './telefon';

/**
 * Ein gewöhnlich eingerichteter Betrieb: alle Reiter der System-Einstellungen
 * mit üblichen Daten, für Aufbau- und Layout-Prüfungen. Nur Dummy-Daten (DSGVO).
 */

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

const KATEGORIEN = ['ARBEIT', 'FEIERTAG', 'URLAUB', 'KRANKHEIT', 'FORTBILDUNG', 'ZEITAUSGLEICH', 'KRANKENGELD', 'WIEDEREINGLIEDERUNG'];
const SICHTREGELN = ['URLAUB', 'KRANKHEIT', 'FORTBILDUNG_ZEITAUSGLEICH', 'GEBURTSTAG_MITARBEITER', 'GEBURTSTAG_KONTAKTE'];
const DOKUMENTTYPEN = ['ANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'LIEFERSCHEIN', 'WERKSTOFFZEUGNIS', 'RECHNUNG', 'GUTSCHRIFT', 'SONSTIG', 'BELEG'];
const DOKUMENTE = [
    ['ANGEBOT', 'Angebot', 'AG-'], ['NACHTRAGSANGEBOT', 'Nachtragsangebot', 'NA-'], ['AUFTRAGSBESTAETIGUNG', 'Auftragsbestätigung', 'AB-'],
    ['RECHNUNG', 'Rechnung', 'RE-'], ['TEILRECHNUNG', 'Teilrechnung', 'TR-'], ['ABSCHLAGSRECHNUNG', 'Abschlagsrechnung', 'AR-'],
    ['SCHLUSSRECHNUNG', 'Schlussrechnung', 'SR-'], ['GUTSCHRIFT', 'Gutschrift', 'GU-'], ['STORNO', 'Stornorechnung', 'ST-'],
];

const abteilungRechte = (id: number, name: string) => ({
    abteilungId: id, abteilungName: name, darfZeiterfassungSehen: true, darfTelefonSehen: id === 1,
    berechtigungen: DOKUMENTTYPEN.map((typ) => ({ typ, darfSehen: id === 1, darfScannen: id === 1 })),
});

/** Wie ausgeliefert: Dokumente zählen nach Muster, Aufträge und Anfragen laufen über das feste Format. */
const nummernRegel = (bereich: string) => ({
    bereich, praefix: '', suffix: '', zaehltJe: 'BETRIEB', ersteZahl: 1,
    ...(bereich === 'DOKUMENT'
        ? { format: 'MUSTER', muster: '{JJJJ}/{MM}/{NR:5}', zaehltNeu: 'MONAT', naechsteNummer: 43 }
        : { format: 'STANDARD', muster: '', zaehltNeu: 'NIE', naechsteNummer: null }),
    folgedokumenteUebernehmen: false, version: 0,
    dokumentPraefixe: bereich === 'DOKUMENT' ? DOKUMENTE.map(([typ, bezeichnung, praefix]) => ({ typ, bezeichnung, praefix })) : [],
});

const postfach = (id: number, emailAdresse: string, anzeigename: string | null, teil: object = {}) => ({
    id, emailAdresse, anzeigename, aktiv: true, sortierung: id, hauptpostfach: false, fuerGeschaeftsdokumente: false, benutzername: emailAdresse,
    passwortGesetzt: true, smtpHost: 'mail.musterbetrieb.example', smtpPort: 465, imapHost: 'mail.musterbetrieb.example', imapPort: 993,
    abrufAktiv: true, letzterAbrufAm: null, letzterAbrufFehler: null, zugewieseneBenutzer: [], sichtbarFuerAlle: true, sichtbarFuerAbteilungen: [],
    sichtbarFuerBenutzer: [], ...teil,
});

/** Automatische Mahnungen eingeschaltet, mit 3 Tagen Warten und je 7 Tagen Frist (ausgeliefert: aus, überall 7). */
export const MAHNVERFAHREN = { aktiv: true, tageBisZahlungserinnerung: 3, fristZahlungserinnerung: 7, fristErsteMahnung: 7, fristZweiteMahnung: 7 };

export const UEBLICHE_ABTEILUNGEN = ['Büro', 'Montage', 'Werkstatt'];

export interface EinstellungenStub {
    /** Alle Schreibaufrufe außer Telefon und KI. */
    geschrieben: { pfad: string; body: unknown }[];
}

export async function stubbeEinstellungen(page: Page, optionen: { abteilungen?: string[]; ersteinrichtung?: boolean } = {}): Promise<EinstellungenStub> {
    const abteilungen = (optionen.abteilungen ?? UEBLICHE_ABTEILUNGEN).map((name, i) => ({ id: i + 1, name }));
    const stub: EinstellungenStub = { geschrieben: [] };
    const antworten: Record<string, unknown> = {
        '/api/abteilungen': abteilungen,
        '/api/abteilungen/berechtigungen': abteilungen.map((a) => abteilungRechte(a.id, a.name)),
        '/api/frontend-users': [{ id: 7, displayName: 'Max Mustermann', active: true }, { id: 8, displayName: 'Erika Mustermann', active: true }],
        '/api/postfaecher': [
            postfach(3, 'info@musterbetrieb.example', 'Musterbetrieb', { hauptpostfach: true }),
            postfach(4, 'rechnungen@musterbetrieb.example', null, { fuerGeschaeftsdokumente: true }),
            postfach(5, 'max@musterbetrieb.example', 'Max Mustermann', { zugewieseneBenutzer: [{ id: 7, displayName: 'Max Mustermann' }] }),
        ],
        '/api/mitarbeiter': [{ id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true }, { id: 2, vorname: 'Erika', nachname: 'Mustermann', aktiv: true }],
        '/api/settings/smtp': { host: 'mail.musterbetrieb.example', username: 'info@musterbetrieb.example', passwordSet: true, configured: true },
        '/api/settings/zeiterfassung': { eingefuehrtAm: '2025-03-01' },
        '/api/settings/urlaubsverfall': { verfaellt: true, tag: 31, monat: 3 },
        '/api/settings/urlaub-eintrittsjahr': { mehrurlaubAnteilig: false },
        '/api/einstellungen/wareneingang': { erweitert: false },
        '/api/settings/zeitkorrekturen': { nachtraeglichErlaubt: false },
        '/api/settings/steuerberater-stundenart': { stundenart: null },
        '/api/settings/zeiterfassung-zugang': { funnelFreigegeben: false, adresse: 'https://erp.example.test' },
        '/api/settings/datev': {
            version: 1, ziel: 'LODAS', beraterNr: '001234', mandantenNr: '0012', stundenart: 'IST', personalnummern: [],
            zuordnungen: KATEGORIEN.map((kategorie) => ({ kategorie, ausgeschlossen: false, lohnart: '0200' })),
        },
        '/api/kalender/einstellungen': {
            anfrageFrist: { aktiv: true, vonWerktage: 3, bisWerktage: 4 },
            sichtregeln: SICHTREGELN.map((art) => ({ art, nurAbteilungen: art === 'KRANKHEIT', abteilungIds: art === 'KRANKHEIT' ? [1] : [] })),
        },
        '/api/kalender/anfrage-frist/vorschau': { beispielDatum: '2026-12-18' },
        '/api/settings/nummern': { regeln: ['AUFTRAG', 'DOKUMENT', 'ANFRAGE'].map(nummernRegel) },
        '/api/settings/nummern/protokoll': { eintraege: [], page: 0, size: 10, gesamt: 0 },
        '/api/firma/mahnverfahren': MAHNVERFAHREN,
        '/api/ids/einstellungen': {
            aktiv: true, verschluesselungEingerichtet: true, zugaenge: [{
                lieferantId: 9, lieferantName: 'Muster Großhandel GmbH', aktiv: true, protokoll: 'IDS_CONNECT_2_5', kundennummer: '4711',
                shopUrl: 'https://ids.muster-grosshandel.example/einstieg', benutzername: 'max.mustermann', passwortGesetzt: true, geaendertAm: '2026-10-31T09:00:00Z',
            }],
        },
        '/api/settings/datei-ordner': {
            pfad: 'C:\\Zeichnungen', networkUrl: '\\\\server\\zeichnungen', konfiguriert: true, containerFreigabe: null, containerFreigabePfad: null, windowsServer: true,
        },
        '/api/settings/anfrage-funnel-spamfilter': { aktiv: true },
    };

    // Auffangnetz samt Anmeldung kommt vom Telefon-Stub, danach die gezielten Antworten.
    await stubbeTelefonApi(page);
    if (optionen.ersteinrichtung) {
        await page.route('**/api/auth/me', (route) => json(route, {
            id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: true, kiAktiv: true,
        }));
    }
    await page.route((url) => url.pathname in antworten, (route) => {
        const pfad = new URL(route.request().url()).pathname;
        if (route.request().method() === 'GET') return json(route, antworten[pfad]);
        const body: unknown = route.request().postDataJSON();
        stub.geschrieben.push({ pfad, body });
        antworten[pfad] = body;
        return json(route, body);
    });
    await page.route('**/api/settings/nummern/*/vorschau', (route) => json(route, {
        gueltig: true, meldung: null, naechsteNummer: null, zaehlerErklaerung: 'Zählt jedes Jahr neu bei 1, gemeinsam für den ganzen Betrieb.',
        beispiele: [{ bezeichnung: 'Erstes Beispiel', nummer: '2026/12/00001' }, { bezeichnung: 'Zweites Beispiel', nummer: '2026/12/00002' }],
    }));
    await stubbeKiEinstellungen(page, { anbieterListe: [mistralAnbieter(), geminiAnbieter(true)] });
    return stub;
}

/** Fehlende Höhe des Themas gegenüber dem sichtbaren Bereich in px, 0 = passt ohne Scrollen. */
export const scrollweg = (page: Page) => page.evaluate(() => {
    const scroller = document.querySelector('main') ?? document.documentElement;
    return scroller.scrollHeight - scroller.clientHeight;
});

/** Abstand der Unterkante der Speichern-Leiste zur Unterkante des sichtbaren Bereichs in px. */
export const abstandFusszeileUnten = (page: Page) => page.evaluate(() => {
    const knopf = [...document.querySelectorAll('main button, body button')].find((b) => b.textContent?.trim() === 'Speichern');
    const leiste = knopf?.closest('.sticky');
    if (!leiste) throw new Error('Keine Fußzeile mit „Speichern“ gefunden');
    const unten = document.querySelector('main')?.getBoundingClientRect().bottom ?? window.innerHeight;
    return Math.round(unten - leiste.getBoundingClientRect().bottom);
});
