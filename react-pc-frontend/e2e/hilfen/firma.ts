import type { Page, Route } from '@playwright/test';

// Dummy-Daten und Server-Antworten für die Seite „Firma“ (DSGVO: Mustermann Metallbau).

export const JAHR = new Date().getFullYear();

export const FIRMA = {
    id: 1, firmenname: 'Mustermann Metallbau GmbH', geschaeftsfuehrer: 'Max Mustermann',
    strasse: 'Musterstraße 1', plz: '97070', ort: 'Würzburg', bundesland: 'BY',
    telefon: '0931 123456', email: 'info@example.org', website: 'www.example.org',
    steuernummer: '123/456/78901', ustIdNr: 'DE123456789', bankName: 'Musterbank', iban: 'DE00 0000 0000 0000 0000 00', bic: 'MUSTDEFFXXX',
    firmenfarbe: '#500010', logoDateiname: '', mahnverfahrenAktiv: true,
    tageBisZahlungserinnerung: 7, tageBisErsteMahnung: 14, tageBisZweiteMahnung: 14, mahnverfahrenNeuesZahlungszielTage: 7,
    gewerkId: 4, gewerkName: 'Metallbau', bgName: 'BGHM', bgSatzVorschlag: 3.6, bgSatzOverride: null,
};

export const STEUERBERATER = [{
    id: 3, name: 'Kanzlei Mustermann', email: 'kanzlei@example.org', telefon: '0931 654321', ansprechpartner: 'Erika Musterfrau',
    autoProcessEmails: true, aktiv: true, notizen: '', gueltigAb: `${JAHR}-01-01`, gueltigBis: null,
    weitereEmails: ['lohn@example.org'],
    ansprechpartnerListe: [{ id: 1, anrede: 'FRAU', vorname: 'Erika', nachname: 'Musterfrau', email: 'erika@example.org', telefon: '', istLohnAnsprechpartner: true }],
}];

export const LOHNABRECHNUNGEN = [{
    id: 9, mitarbeiterId: 1, mitarbeiterName: 'Max Mustermann', steuerberaterId: 3, steuerberaterName: 'Kanzlei Mustermann',
    jahr: JAHR, monat: 3, originalDateiname: 'lohn.pdf', downloadUrl: '/api/lohnabrechnungen/9/download',
    bruttolohn: 3200, nettolohn: 2100.5, importDatum: `${JAHR}-04-02`, status: 'NEU', hatPdf: true,
}];

export const BWA = [{
    id: 5, typ: 'MONATLICH', jahr: JAHR, monat: 2, dokumentArt: 'SUMMEN_SALDEN', zaehltFuerStundensatz: true,
    leseStatus: 'GELESEN', leseQuelle: 'LOKAL', kontenrahmen: 'SKR03', originalDateiname: 'bwa.pdf', pdfUrl: '/api/bwa/5/pdf',
    uploadDatum: `${JAHR}-03-10T08:00:00`, herkunft: 'EMAIL', steuerberaterName: 'Kanzlei Mustermann',
    summeKosten: 12345.67, anzahlZeilen: 14, positionen: [],
}];

/** Eintrag im Inhaltsverzeichnis links. */
export const firmaThema = (page: Page, name: string | RegExp) => page.getByRole('navigation', { name: /^Themen: / }).getByRole('link', { name });

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const KRANKENKASSEN = [
    { id: 1, name: 'Musterkasse Nord', kuerzel: 'MKN', zusatzbeitragProzent: 2.45, gueltigAb: `${JAHR}-01-01`, aktiv: true },
    { id: 2, name: 'Betriebskrankenkasse Musterstadt und Umgebung', kuerzel: 'BKK', zusatzbeitragProzent: 3.2, gueltigAb: `${JAHR}-01-01`, aktiv: false },
];
const SV_SAETZE = ['KV_GESAMT', 'PV_GESAMT', 'PV_KINDERLOS_AN_ZUSCHLAG', 'RV_GESAMT', 'AV_GESAMT', 'MINIJOB_AG_KV', 'MINIJOB_AG_RV', 'MINIJOB_AG_PAUSCHALSTEUER', 'U1_UMLAGE', 'U2_UMLAGE', 'INSOLVENZGELDUMLAGE']
    .map((satzTyp, i) => ({ id: i + 1, satzTyp, prozent: 14.6 / (i + 1), gueltigAb: `${JAHR}-01-01`, beschreibung: 'Bundeseinheitlicher Satz' }));

export interface FirmaServer {
    /** „GET /api/firma“ usw. in der Reihenfolge der Aufrufe. */
    aufrufe: string[];
    /** Suchteil der Abfragen der Lohnabrechnungen. */
    lohnSuchen: string[];
    /** Gesendete Firmendaten (PUT /api/firma). */
    gespeichert: Record<string, unknown>[];
}

/** Beantwortet alles, was die Seite „Firma“ abfragt; Gespeichertes und das Logo bleiben erhalten. */
export async function stubbeFirma(page: Page, abweichend: Record<string, unknown> = {}): Promise<FirmaServer> {
    const server: FirmaServer = { aufrufe: [], lohnSuchen: [], gespeichert: [] };
    let firma: Record<string, unknown> = { ...FIRMA, ...abweichend };
    await page.route('**/api/**', route => {
        const adresse = new URL(route.request().url());
        const pfad = adresse.pathname;
        const methode = route.request().method();
        server.aufrufe.push(`${methode} ${pfad}`);
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'test', displayName: 'Test Büro', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/firma') {
            if (methode === 'PUT') {
                server.gespeichert.push(route.request().postDataJSON() as Record<string, unknown>);
                firma = { ...firma, ...server.gespeichert.at(-1) };
            }
            return json(route, firma);
        }
        if (pfad === '/api/firma/logo') {
            if (methode === 'GET') {
                return route.fulfill({ status: 200, contentType: 'image/svg+xml', body: '<svg xmlns="http://www.w3.org/2000/svg" width="320" height="120"><rect width="320" height="120" fill="#500010"/><text x="24" y="72" font-size="32" fill="#fff" font-family="sans-serif">Mustermann</text></svg>' });
            }
            firma = { ...firma, logoDateiname: 'logo.png' };
            return json(route, firma);
        }
        if (pfad === '/api/firma/feiertage-vorschau') {
            return json(route, { vorgeschlagenesBundesland: 'BY', bundesland: 'BY', bundeslandName: 'Bayern', jahr: JAHR, hinweise: [],
                feiertage: Array.from({ length: 13 }, (_, i) => ({ datum: `${JAHR}-0${(i % 9) + 1}-0${(i % 7) + 1}`, bezeichnung: `Feiertag ${i + 1}` })) });
        }
        if (pfad === '/api/firma/steuerberater' && methode === 'POST') return json(route, { ...STEUERBERATER[0], id: 4, name: 'Kanzlei Musterfrau' });
        if (pfad === '/api/firma/steuerberater') return json(route, STEUERBERATER);
        if (pfad === '/api/firma/bg-satz') return json(route, { prozent: 3.6, quelle: 'GEWERK', bescheidJahr: null, gewerkName: 'Metallbau' });
        if (pfad === '/api/firma/bg-beitraege') {
            return json(route, { gesamt: 2, seite: 0, seitenGroesse: 10,
                eintraege: [JAHR, JAHR - 1].map(jahr => ({ jahr, lohnsummeErp: 38400, hochgerechnetProzent: 3.6, hochgerechnetBeitrag: 1382.4, bescheid: null })) });
        }
        if (pfad === '/api/lohn-stammdaten/gewerke') return json(route, [{ id: 4, name: 'Metallbau', bgName: 'BGHM', bgSatzProzent: 3.6, aktiv: true }]);
        if (pfad === '/api/lohn-stammdaten/krankenkassen') return json(route, KRANKENKASSEN);
        if (pfad === '/api/lohn-stammdaten/sv-saetze') return json(route, SV_SAETZE);
        if (pfad === '/api/lohn-stammdaten/minijob-grenzen') return json(route, [{ id: 1, gueltigAb: `${JAHR}-01-01`, betragMonat: 603 }]);
        if (pfad === '/api/lohnabrechnungen/jahre' || pfad === '/api/bwa/jahre') return json(route, [JAHR]);
        if (pfad === '/api/lohnabrechnungen/suche') {
            server.lohnSuchen.push(adresse.search);
            return json(route, { eintraege: LOHNABRECHNUNGEN, gesamt: LOHNABRECHNUNGEN.length, seite: 0, seitenGroesse: 25 });
        }
        if (pfad === `/api/bwa/jahr/${JAHR}`) return json(route, BWA);
        if (pfad === '/api/ausgangs-dokumente/audit/anzahl') return json(route, 1248);
        if (pfad === '/api/ausgangs-dokumente/audit/verify') return json(route, { intakt: true, gesamtAnzahl: 1248, letzterChainIndex: 1248, letzterEntryHash: 'a1b2c3d4'.repeat(8), fehler: [] });
        return json(route, []);
    });
    return server;
}
