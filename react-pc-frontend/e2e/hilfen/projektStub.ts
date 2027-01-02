import type { Page, Route } from '@playwright/test';
import { KEINE_ZEUGNISSE } from './api';

/**
 * Gestubbte /api fuer die Projekt-Detailseite (Deep-Link `/projekte?projektId=5`),
 * ausgelagert aus e2e/projekt-detail-layout.spec.ts. Genutzt von dort und von
 * e2e/baustellenblatt.spec.ts. Nur Fantasienamen (DSGVO).
 */

export const PROJEKT_ID = 5;
export const BAUVORHABEN = 'Treppenanlage mit Podest und Absturzsicherung Bürogebäude Beispielstraße';
export const KUNDE = 'Wohnungsbaugesellschaft Beispielstadt Nord mbH und Co. Verwaltungs KG';
export const LIEFERANT = 'Stahlhandel Beispiel GmbH und Co. KG';

export function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

// Nacharbeit Abschnitt 4, Punkt 1 (Code-Review-Befund 4 aus Abschnitt 3): drei
// der vier truncate-Stellen ohne title brauchen realistisch LANGE Werte, um auf
// den tatsaechlichen Spaltenbreiten wirklich zu ueberlaufen -- kurze Dummy-Werte
// waeren faelschlich gruen gewesen, obwohl die Stelle im Code als "truncate"
// markiert war. Lieferantenname bleibt exakt die Spec-Vorgabe (LIEFERANT-Konstante,
// Global Constraints), Betreff und Dateiname sind frei waehlbar und deshalb bewusst
// so lang gewaehlt, wie ein echter Handwerksbetrieb sie eintragen wuerde.
export const EMAIL_BETREFF_LANG = 'Rechnung RE-2026-0501 zur Treppenanlage mit Podest und Absturzsicherung Bürogebäude Beispielstraße — Zahlungsziel 14 Tage netto, Skonto entfällt';
export const EINGANGSRECHNUNG_DATEINAME_LANG = 'eingangsrechnung-stahlhandel-beispiel-gmbh-und-co-kg-fuer-treppenanlage-mit-podest-und-absturzsicherung-buerogebaeude-beispielstrasse-projekt-a-2026-0005-rechnung-er-2026-0601-gescannt-2026-02-05.pdf';
export const KUNDEN_EMAIL_LANG = 'verwaltung.rechnungswesen@wohnungsbaugesellschaft-beispielstadt-nord-immobilienverwaltung.example';

export const DUMMY_AUSGANGSDOKUMENT = {
    id: 501,
    dokumentNummer: 'RE-2026-0501',
    typ: 'RECHNUNG' as const,
    datum: '2026-02-01',
    betreff: EMAIL_BETREFF_LANG,
    betragNetto: 4200,
    betragBrutto: 4998,
    gebucht: false,
    storniert: false,
    bearbeitbar: true,
    projektId: PROJEKT_ID,
};

export const DUMMY_EINGANGSRECHNUNG = {
    id: 601,
    dokumentId: 601,
    geschaeftsdokumentId: 601,
    dokumentNummer: 'ER-2026-0601',
    dateiname: EINGANGSRECHNUNG_DATEINAME_LANG,
    dokumentDatum: '2026-02-05',
    gesamtbetrag: 1500,
    prozent: 100,
    berechneterBetrag: 1500,
    beschreibung: 'Material für Treppenanlage',
    lieferantId: 21,
    lieferantName: LIEFERANT,
    pdfUrl: '/dummy-lieferantenrechnung.pdf',
};

// Bewusst OHNE strasse/plz/ort: sonst rendert GoogleMapsEmbed ein echtes
// <iframe src="https://www.google.com/maps?..."> -- ein Netzwerkzugriff, den
// dieser rein gestubbte Test nicht braucht und nicht ausloesen soll.
export const DUMMY_PROJEKT = {
    id: PROJEKT_ID,
    bauvorhaben: BAUVORHABEN,
    kunde: KUNDE,
    kundenId: 3,
    kundennummer: 'K-1003',
    auftragsnummer: 'A-2026-0005',
    anlegedatum: '2026-01-15',
    bruttoPreis: 125000, nettoPreis: 105042.02,
    bezahlt: false,
    abgeschlossen: false,
    kundenEmails: [KUNDEN_EMAIL_LANG],
    materialkosten: [],
    artikel: [],
    produktkategorien: [],
    zeiten: [],
    emailAnzahl: 0,
};

/**
 * Nachkalkulation vom Server. Die Zahlen gehen absichtlich nicht aus DUMMY_PROJEKT und der
 * Eingangsrechnung hervor: Zeigt der Kopf etwas anderes, rechnet der Browser wieder selbst.
 */
export const DUMMY_NACHKALKULATION = { netto: 105042.02, arbeitskosten: 61000, material: 40042.02, kundenabzuege: 0, ergebnis: 4000 };

/** Stubbt alle /api-Routen fuer den Deep-Link auf die Projekt-Detailseite (Vorbild: Task 2). */
export async function stubProjektApi(page: Page) {
    await page.route('**/api/**', (route) => {
        const request = route.request();
        const pfad = new URL(request.url()).pathname;
        const methode = request.method();

        if (pfad === '/api/auth/me') {
            return json(route, {
                id: 1, username: 'anna.buero', displayName: 'Anna Büro',
                active: true, roles: ['USER'], admin: false, requiresInitialSetup: false,
            });
        }
        if (pfad === '/api/notifications/summary') {
            return json(route, { totalCount: 0, categories: [], recentItems: [] });
        }
        if (/^\/api\/last-accessed\/PROJEKT(\/\d+)?$/.test(pfad)) {
            if (methode === 'POST') return route.fulfill({ status: 204, body: '' });
            return json(route, {});
        }
        if (pfad === '/api/projekte' && methode === 'GET') {
            return json(route, { projekte: [], gesamt: 0 });
        }
        if (pfad === '/api/projekte/jahre') return json(route, []);
        if (pfad === '/api/projekte/freigabe-status') return json(route, {});
        if (pfad === `/api/projekte/${PROJEKT_ID}`) return json(route, DUMMY_PROJEKT);
        if (pfad === `/api/projekte/${PROJEKT_ID}/nachkalkulation`) return json(route, DUMMY_NACHKALKULATION);
        if (pfad === `/api/projekte/${PROJEKT_ID}/notizen`) return json(route, []);
        if (pfad === `/api/projekte/${PROJEKT_ID}/dokumente`) return json(route, []);
        if (pfad.startsWith('/api/werkstoffzeugnisse/projekt/')) return json(route, KEINE_ZEUGNISSE);
        if (pfad === `/api/projekte/${PROJEKT_ID}/eingangsrechnungen`) return json(route, [DUMMY_EINGANGSRECHNUNG]);
        if (pfad === `/api/ausgangs-dokumente/projekt/${PROJEKT_ID}`) return json(route, [DUMMY_AUSGANGSDOKUMENT]);
        if (pfad === '/api/ausgangs-dokumente/freigabe-status') return json(route, {});

        // Standardantwort fuer alles Weitere: leere Liste statt 404 -- fuer
        // diesen Ablauf irrelevante Endpunkte sollen die Seite nicht mit
        // einem Fehlerzustand fuellen.
        return json(route, []);
    });
}
