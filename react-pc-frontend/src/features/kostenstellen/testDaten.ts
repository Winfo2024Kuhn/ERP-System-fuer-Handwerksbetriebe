import type { Buchung, BuchungenSeite, Kennzahlen } from './auswertungApi';
import type { DetailFilter } from './adresse';

/** Dummy-Daten für die Tests der Kostenstellen-Auswertung (keine echten Personen oder Firmen). */

export const testFilter = (teil: Partial<DetailFilter> = {}): DetailFilter => ({
    jahr: 2026, monat: null, suche: '', lieferant: null, quelle: 'ALLE', sortierung: 'DATUM_AB', ...teil,
});

export const testBuchung = (teil: Partial<Buchung> = {}): Buchung => ({
    schluessel: 'LIEFERANT_DOKUMENT-812', quelle: 'LIEFERANT_DOKUMENT', datum: '2026-03-14',
    lieferantId: 5, lieferantName: 'Muster GmbH', nummer: 'RE-4711', beschreibung: 'Winterreifen',
    betrag: 300, betragImZeitraum: 300, prozent: 100, streckungJahre: null, streckungStartJahr: null,
    dokumentTyp: 'RECHNUNG', dokumentId: 812, belegId: null,
    dateiUrl: '/api/lieferant-dokumente/812/download', dateiName: 'rechnung.pdf', mimeType: 'application/pdf', ...teil,
});

export const testSeite = (eintraege: Buchung[], teil: Partial<BuchungenSeite> = {}): BuchungenSeite => ({
    eintraege, gesamt: eintraege.length, summe: eintraege.reduce((s, b) => s + b.betragImZeitraum, 0),
    seite: 0, seitenGroesse: 25, lieferantName: null, ...teil,
});

export const testKennzahlen = (teil: Partial<Kennzahlen> = {}): Kennzahlen => ({
    kostenstelle: { id: 12, bezeichnung: 'Fuhrpark', typ: 'GEMEINKOSTEN', beschreibung: 'Autos, Reifen und Sprit', aktiv: true },
    jahr: 2026, monat: null, summe: 1234.5, summeVorjahr: 980, anzahl: 14, anzahlOhneDatum: 0,
    monate: Array.from({ length: 12 }, (_, i) => ({ monat: i + 1, summe: (i + 1) * 100, summeVorjahr: (i + 1) * 80 })),
    lieferanten: [
        { lieferantId: 5, name: 'Muster GmbH', summe: 800, anzahl: 6 },
        { lieferantId: null, name: null, summe: 200, anzahl: 2 },
    ],
    ...teil,
});

export const jsonAntwort = (daten: unknown, status = 200, kopf: Record<string, string> = {}) =>
    new Response(JSON.stringify(daten), { status, headers: { 'Content-Type': 'application/json', ...kopf } });
