/** Dummy-Antworten der fünf Abrufe der Erfolgsanalyse (`/analyse`). */

export const STATISTIKEN = {
    kategorien: [
        { kategorie: 'Geländer', letztesJahr: 40, diesesJahr: 55, verrechnungseinheit: 'm' },
        { kategorie: '', letztesJahr: 3, diesesJahr: 7 },
    ],
    monatsUmsaetze: [
        { monat: 2, letztesJahr: 9_000, diesesJahr: 12_500, lieferantenkosten: 3_000, lieferantenkostenVorjahr: 2_000, belegausgaben: 80, belegausgabenVorjahr: 60, kundenabzuege: 0, kundenabzuegeVorjahr: 0, lohnkosten: 4_000, lohnkostenVorjahr: 3_500, festeKosten: null, festeKostenVorjahr: null },
        { monat: 1, letztesJahr: 8_000, diesesJahr: 10_000, lieferantenkosten: 2_000, lieferantenkostenVorjahr: 1_500, belegausgaben: 120, belegausgabenVorjahr: 0, kundenabzuege: 0, kundenabzuegeVorjahr: 0, lohnkosten: 3_000, lohnkostenVorjahr: 2_500, festeKosten: null, festeKostenVorjahr: null },
    ],
    konversion: { jahr: 2026, anfragenGesamt: 40, anfragenZuProjekt: 25, conversionRate: 62.54 },
    ortHeatmap: Array.from({ length: 11 }, (_, i) => ({
        ort: i === 1 ? '' : `Musterort ${i + 1}`, plz: i === 1 ? '12345' : '', projekte: 20 - i, umsatz: 1_000, anteil: 5,
    })),
    topKunden: [
        { kundenId: 1, kundenName: 'Max Mustermann', umsatzNetto: 20_000, projektAnzahl: 2, ergebnisNachkalkulation: -1_250 },
        { kundenId: 2, kundenName: 'Erika Mustermann', umsatzNetto: 10_000, projektAnzahl: 1, ergebnisNachkalkulation: 2_400 },
    ],
    fehlendeLohnabrechnungen: [{ mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', jahr: 2026, monat: 4 }],
    keineLohnabrechnungenImJahr: false,
    offeneKundenrechnungen: { anzahl: 2, summeBrutto: 5_950 },
    bwaAbgleich: null,
};

export const LIEFERANTENKOSTEN = [
    { jahr: 2026, bestellungen: 30, netto: 52_000 },
    { jahr: 2024, bestellungen: 18, netto: 31_000 },
    { jahr: 2025, bestellungen: 24, netto: 44_000 },
];

/** Zwölf Lieferanten, Platz 11 und 12 stehen nicht in der Top 10. */
export const LIEFERANTEN = Array.from({ length: 12 }, (_, i) => ({
    name: `Muster-Lieferant ${i + 1}`, bestellungen: 12 - i, netto: 12_000 - i * 1_000,
}));

export const KOSTENSTELLEN = [
    { id: 1, bezeichnung: 'Büro', typ: 'GEMEINKOSTEN', summeDiesesJahr: 1_000, summeVorjahr: 1_500, anzahlDiesesJahr: 3 },
    { id: 2, bezeichnung: 'Fuhrpark', typ: 'GEMEINKOSTEN', summeDiesesJahr: 4_000, summeVorjahr: 0, anzahlDiesesJahr: 9 },
    { id: 3, bezeichnung: 'Leer', typ: 'GEMEINKOSTEN', summeDiesesJahr: 0, summeVorjahr: 0, anzahlDiesesJahr: 0 },
];

export const WEBSITE = {
    schemaVersion: 1,
    snapshotDate: '2026-11-14',
    generatedAt: '2026-11-14T02:00:00Z',
    receivedAt: '2026-11-14T02:00:05Z',
    totals: { visitors: 12_345, pageviews: 30_000, leadsPhone: 1_111, leadsMail: 222, submissions: 33 },
    visitorsToday: 41,
    visitorsYesterday: 57,
    conversion: 2.5,
    funnel: [
        { name: 'start', label: 'Formular geöffnet', count: 400 },
        { name: 'kontakt', label: '', count: 120 },
        { name: 'gesendet', label: 'Gesendet', count: 33 },
    ],
    topPages: [{ path: '', count: 5_000 }, ...Array.from({ length: 8 }, (_, i) => ({ path: `/leistung-${i + 1}`, count: 900 - i }))],
    devices: [{ device: 'Handy', count: 800 }, { device: '', count: 300 }],
    browsers: [{ browser: 'Firefox', count: 1_200 }, { browser: '', count: 7 }],
    cities: [{ city: 'Musterstadt', country: 'DE', count: 640 }, { city: '', country: '', count: 12 }],
};
