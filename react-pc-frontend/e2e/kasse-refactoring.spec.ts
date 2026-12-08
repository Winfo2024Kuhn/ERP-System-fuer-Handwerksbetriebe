import type { Page, Route } from '@playwright/test';
import { listenSeite, stubbeFinanzenSichtbarkeit } from './hilfen/api';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';

/**
 * Task 9 (Plan "Kasse & Belege", Abschnitt 1): reines Refactoring von
 * BelegeKasseEditor.tsx und KasseShortcuts.tsx in einzelne Komponenten-
 * Dateien. Diese Spec sichert die weiterhin bedienbaren Ablaeufe nach der
 * Aufteilung. Task 11 ersetzt die zweigeteilte Kontodarstellung durch ein
 * chronologisches Journal; die entsprechenden Erwartungen sind mitgezogen.
 *
 * Gestubbt nach dem Muster aus monatsabschluss-task9.spec.ts (ein
 * Catch-all `page.route('**\/api/**')` mit Pfad-Weiche, Default-Antwort
 * `[]`), kein Backend. Nur Dummy-Daten (DSGVO).
 */

const BELEG_ID = 501;

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const SACHKONTEN = [
    { id: 1, nummer: '4930', bezeichnung: 'Bürobedarf', kontoTyp: 'AUFWAND', beschreibung: null, aktiv: true, sortierung: 1 },
    { id: 2, nummer: '8400', bezeichnung: 'Erlöse Leistungen', kontoTyp: 'ERTRAG', beschreibung: null, aktiv: true, sortierung: 1 },
    { id: 3, nummer: '1890', bezeichnung: 'Privatentnahme', kontoTyp: 'PRIVAT', beschreibung: null, aktiv: true, sortierung: 1 },
];

const ZAHLUNGSARTEN = [
    { id: 1, bezeichnung: 'Bar', aktiv: true, sortierung: 1 },
    { id: 2, bezeichnung: 'EC-Karte', aktiv: true, sortierung: 2 },
];

const BELEG = {
    id: BELEG_ID,
    belegKategorie: 'KASSE_AUSGABE',
    dokumentTyp: null,
    istUmbuchung: false,
    status: 'NEU',
    kiAnalyseStatus: 'DONE',
    belegDatum: '2026-09-01',
    belegNummer: null,
    beschreibung: 'Werkzeugkauf Baumarkt',
    betragNetto: 42.02,
    betragBrutto: 50.00,
    mwstSatz: 19,
    zahlungsart: 'Bar',
    lieferantId: null,
    lieferantName: null,
    sachkontoId: null,
    sachkontoBezeichnung: null,
    sachkontoNummer: null,
    sachkontoTyp: null,
    kiVorgeschlagenerLieferant: null,
    kiConfidence: null,
    kiVorgeschlagenerKostenstelleId: null,
    kiVorgeschlagenerKostenstelleBezeichnung: null,
    kiVorgeschlagenerSachkontoId: null,
    kiVorgeschlagenerSachkontoBezeichnung: null,
    kiKostenkontoConfidence: null,
    kiKostenkontoBegruendung: null,
    kiFehlerText: null,
    originalDateiname: 'quittung-baumarkt.jpg',
    mimeType: 'image/jpeg',
    uploadDatum: '2026-09-01T08:00:00',
    uploadedByName: 'Max Mustermann',
    validiertAm: null,
    validiertVonName: null,
    notiz: null,
    eingangsrechnungId: null,
    aufteilungsModus: null,
    betragFirmaNetto: null,
    betragFirmaBrutto: null,
    betragFirmaMwst: null,
    positionen: null,
    kostenstellenSplits: null,
    laufendeNummer: null,
    festgeschrieben: false,
    festgeschriebenAm: null,
    stornoFuerBelegId: null,
    storniertDurchBelegId: null,
    storniertAm: null,
    stornoGrund: null,
};

const KASSENBUCH = {
    saldoStart: 100.00,
    saldoEnde: 250.00,
    summeEinnahmen: 200.00,
    summeAusgaben: 50.00,
    summePrivatentnahmen: 0,
    summePrivateinlagen: 0,
    bewegungen: [
        {
            belegId: 601, datum: '2026-09-02', kategorie: 'KASSE_EINNAHME',
            beschreibung: 'Kleinverkauf Material', lieferantName: null,
            betrag: 200.00, saldoNachher: 300.00, laufendeNummer: null, festgeschrieben: false,
            sachkontoNummer: '8400', sachkontoBezeichnung: 'Erlöse Leistungen',
            zahlungsart: 'Bar', mwstSatz: 19, mwstBetrag: 31.93,
            stornoFuerBelegId: null, storniertDurchBelegId: null,
        },
        {
            belegId: BELEG_ID, datum: '2026-09-01', kategorie: 'KASSE_AUSGABE',
            beschreibung: 'Werkzeugkauf Baumarkt', lieferantName: null,
            betrag: -50.00, saldoNachher: 250.00, laufendeNummer: null, festgeschrieben: false,
            sachkontoNummer: null, sachkontoBezeichnung: null,
            zahlungsart: 'Bar', mwstSatz: 19, mwstBetrag: 7.98,
            stornoFuerBelegId: null, storniertDurchBelegId: null,
        },
    ],
    letzterAbschluss: null,
    offeneBewegungen: 2,
};

const KASSE_EINSTELLUNG = {
    id: 1,
    mindestbestand: 50.00,
    ehegattengehaltAktiv: false,
    ehegattengehaltBetrag: null,
    ehegattengehaltTag: null,
    ehegattengehaltMitarbeiterId: null,
    ehegattengehaltMitarbeiterName: null,
    privateinlageSachkontoId: null,
};

async function stub(page: Page) {
    await page.route('**/api/**', async route => {
        const url = new URL(route.request().url());
        const path = url.pathname;
        const method = route.request().method();

        if (path === '/api/auth/me') {
            return json(route, {
                id: 1, username: 'max.mustermann', displayName: 'Max Mustermann',
                active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false,
            });
        }
        if (path === '/api/notifications/summary') {
            return json(route, { totalCount: 0, categories: [], recentItems: [] });
        }
        if (path === '/api/buchhaltung/belege' && method === 'GET') {
            return json(route, listenSeite([BELEG], route.request().url()));
        }
        if (path === `/api/buchhaltung/belege/${BELEG_ID}`) {
            return json(route, BELEG);
        }
        if (path === '/api/buchhaltung/sachkonten') {
            return json(route, SACHKONTEN);
        }
        if (path === '/api/buchhaltung/zahlungsarten') {
            return json(route, ZAHLUNGSARTEN);
        }
        if (path === '/api/buchhaltung/kassenbuch') {
            return json(route, KASSENBUCH);
        }
        if (path === '/api/buchhaltung/kasse/saldo') {
            return json(route, { saldo: 250.00, mindestbestand: 50.00 });
        }
        if (path === '/api/buchhaltung/kasse/einstellung') {
            return json(route, KASSE_EINSTELLUNG);
        }
        return json(route, []);
    });
}

test('Belege & Kasse: vier Tabs, Journal, Pruefen-Dialog und Shortcuts bleiben bedienbar', async ({ page }, info) => {
    await stub(page);
    await stubbeFinanzenSichtbarkeit(page);
    await page.goto('/belege-kasse');

    // PageLayout stellt den Titel per CSS (uppercase) dar -- Chromium
    // berechnet den Accessible Name danach, siehe z.B.
    // mitarbeiter-layout.spec.ts ("MITARBEITER").
    await expect(page.getByRole('heading', { name: 'BELEGE & KASSE' })).toBeVisible();

    // Die vier Tabs sind da -- gleiche Beschriftung wie vor der Verschiebung.
    const tabEingang = page.getByRole('tab', { name: /Eingang \(Validierung\)/ });
    const tabAlle = page.getByRole('tab', { name: 'Alle Belege', exact: true });
    const tabKasse = page.getByRole('tab', { name: 'Kassenbuch', exact: true });
    const tabAuswertung = page.getByRole('tab', { name: 'Auswertung', exact: true });
    await expect(tabEingang).toBeVisible();
    await expect(tabAlle).toBeVisible();
    await expect(tabKasse).toBeVisible();
    await expect(tabAuswertung).toBeVisible();

    // BelegRow zeigt als Titel Beleg-Nummer/KI-Lieferant/Dateiname (in dieser
    // Reihenfolge) -- bei unserem Dummy-Beleg den Dateinamen, nicht die
    // Beschreibung (die erscheint erst im Kassenbuch-Journal, siehe unten).
    const hochladenButton = page.getByRole('button', { name: 'Beleg hochladen' });
    await expect(page.getByRole('button', { name: /quittung-baumarkt\.jpg/ })).toBeVisible();
    await designPruefung(page, info, 'kasse-refactoring-eingang', { primaerAktion: hochladenButton });

    // Kassenbuch-Tab: seit Task 11 als chronologisches Journal mit Beständen.
    await tabKasse.click();
    await expect(page.getByRole('columnheader', { name: 'Einnahme', exact: true })).toBeVisible();
    await expect(page.getByRole('columnheader', { name: 'Ausgabe', exact: true })).toBeVisible();
    await expect(page.getByText('Bestand am Ende')).toBeVisible();
    await expect(page.getByText('250,00 €').first()).toBeVisible();

    // Die bisherigen Einzelaktionen sind im zentralen Buchungsdialog. Das
    // Ehegattengehalt wird seit Task 14 aus den Kassen-Einstellungen geöffnet.
    await expect(page.getByRole('button', { name: 'Neue Buchung', exact: true })).toBeVisible();
    await expect(page.getByRole('button', { name: /Ehegattengehalt/ })).toHaveCount(0);
    await designPruefung(page, info, 'kasse-refactoring-kassenbuch', { primaerAktion: hochladenButton });

    // Prüfen-Dialog: oeffnet sich per Klick auf eine Belegzeile im Kassenbuch-
    // Journal und zeigt denselben Titel wie vorher.
    await page.getByRole('button', { name: /Werkzeugkauf Baumarkt/ }).first().click();
    const modalTitel = page.getByRole('heading', { name: 'Beleg prüfen & validieren', exact: true });
    await expect(modalTitel).toBeVisible();
    const uebernehmenButton = page.getByRole('button', { name: 'Prüfen & Übernehmen' });
    await expect(uebernehmenButton).toBeVisible();

    // Nachbesserung (Orchestrator, nach Task 9): BelegDetailModal.tsx traegt
    // jetzt role="dialog" + aria-modal="true" auf dem Panel (Vorbild:
    // KassenbuchAbschlussLeiste.tsx). Damit blendet keineUeberschneidungen()
    // den verdeckten Hintergrund korrekt aus und designPruefung() kann hier
    // wieder als Ganzes laufen statt nur in Einzelteilen.
    await designPruefung(page, info, 'kasse-refactoring-beleg-modal', { primaerAktion: uebernehmenButton });
});
