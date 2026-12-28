import type { Page } from '@playwright/test';
import { BAUVORHABEN, KUNDE, json } from './projektStub';

/**
 * Gestubbte /api fuer die Anfrage-Detailseite (Deep-Link `/anfragen?anfrageId=9`)
 * und die Anfragen-Uebersicht, ausgelagert aus e2e/anfrage-layout.spec.ts.
 * Genutzt von dort und von e2e/baustellenblatt.spec.ts. Nur Fantasienamen (DSGVO).
 */

export const ANFRAGE_ID = 9;

// Nachbesserung 1 (Design-Review, 🟡): eine lange E-Mail-Adresse, damit die
// "Kunden-E-Mails"-Zeile im Seitenbereich (AnfrageEditor.tsx, vormals
// "truncate" ohne title) tatsaechlich auf die Probe gestellt wird. Genau
// dieselbe Kuerzung wurde im Projekt-Editor in Abschnitt 4 behoben, blieb hier
// aber unentdeckt, weil kundenEmails: [] gesetzt war -- die Stelle wurde nie
// gerendert.
export const KUNDEN_EMAIL_LANG = 'verwaltung.rechnungswesen@wohnungsbaugesellschaft-beispielstadt-nord-immobilienverwaltung.example';

export const DUMMY_ANFRAGE_DETAIL = {
    id: ANFRAGE_ID,
    kundenId: 3,
    kundenName: KUNDE,
    bauvorhaben: BAUVORHABEN,
    kundennummer: 'K-1003',
    anfragesnummer: 'AG-2026/09/00009',
    betrag: 84500,
    betragNetto: 71008.4,
    // Adresse bleibt bewusst leer: sonst rendert GoogleMapsEmbed ein echtes
    // <iframe src="https://www.google.com/maps?..."> -- ein Netzwerkzugriff,
    // den dieser rein gestubbte Test nicht braucht (siehe gleicher Kommentar
    // in e2e/rahmen-detailseite.spec.ts). GoogleMapsEmbed haengt nur an
    // Strasse/PLZ/Ort, nicht an kundenEmails -- die duerfen gefuellt sein.
    kundenEmails: [KUNDEN_EMAIL_LANG] as string[],
    anlegedatum: '2026-02-01',
    abgeschlossen: false,
    emailAnzahl: 0,
    dokumente: [] as unknown[],
};

/**
 * Stubbt alle /api-Routen, die das Oeffnen der Anfrage-Detailseite (Deep-Link
 * ueber ?anfrageId=&tab=) bzw. der Anfragen-Uebersicht anfasst. Catch-all
 * zuerst, gezielte Overrides fuer die im Plan gelisteten Routen danach.
 */
export async function stubAnfrageApi(page: Page, optionen: { uebersicht?: Record<string, unknown>[]; notizen?: Record<string, unknown>[] } = {}) {
    const uebersicht = optionen.uebersicht ?? [];
    const notizen = optionen.notizen ?? [];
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
        if (/^\/api\/last-accessed\/ANFRAGE(\/\d+)?$/.test(pfad)) {
            if (methode === 'POST') return route.fulfill({ status: 204, body: '' });
            return json(route, {});
        }
        if (pfad === '/api/anfragen' && methode === 'GET') {
            return json(route, { anfragen: uebersicht, gesamt: uebersicht.length });
        }
        if (pfad === '/api/anfragen/jahre') return json(route, []);
        if (pfad === '/api/anfragen/freigabe-status') return json(route, {});
        if (pfad === `/api/anfragen/${ANFRAGE_ID}`) return json(route, DUMMY_ANFRAGE_DETAIL);
        if (pfad === `/api/anfragen/${ANFRAGE_ID}/notizen`) return json(route, notizen);
        if (pfad === `/api/anfragen/${ANFRAGE_ID}/dokumente`) return json(route, []);
        // Ab Werk aus: ohne Einrichtung zeigt der Kopf nichts zum Zugang (Ablauf in e2e/anfrage-zugang.spec.ts).
        if (pfad === `/api/anfragen/${ANFRAGE_ID}/zugang`) {
            return json(route, { sichtbar: false, bezeichnung: null, stoerung: null, zugaenge: [], mailVerschickt: null });
        }
        if (pfad === `/api/ausgangs-dokumente/anfrage/${ANFRAGE_ID}`) return json(route, []);
        if (pfad === `/api/emails/reiter/anfrage/${ANFRAGE_ID}`) return json(route, { eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 25 });

        // Standardantwort fuer alles Weitere: leere Liste statt 404 -- fuer
        // diesen Ablauf irrelevante Endpunkte sollen die Seite nicht mit
        // einem Fehlerzustand fuellen.
        return json(route, []);
    });
}
