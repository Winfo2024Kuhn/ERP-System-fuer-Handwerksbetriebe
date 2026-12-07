/**
 * Euro-Anzeige (`formatEur`, `formatBetrag`) und tolerantes Lesen getippter Zahlen (Artikel, Gutschrift).
 * Neue Eingabefelder prüfen stattdessen mit `validateDecimalInput` aus
 * `numberInput.ts`.
 *
 * Bewusst ohne React, damit die Regeln einzeln testbar sind.
 */

const eur = new Intl.NumberFormat('de-DE', {
    style: 'currency',
    currency: 'EUR',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
});

const betrag = new Intl.NumberFormat('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/** Einziger Euro-Formatierer der App: „1.234,50 €“; nicht endliche Werte als 0,00 €. */
export const formatEur = (v: number): string => eur.format(Number.isFinite(v) ? v : 0);

/** Betrag ohne Euro-Zeichen für Spalten mit „€“ im Kopf: „1.234,50“; fehlt der Wert, „–“. */
export const formatBetrag = (v: number | null | undefined): string =>
    v == null || !Number.isFinite(v) ? '–' : betrag.format(v);

const prozent = new Intl.NumberFormat('de-DE', { minimumFractionDigits: 0, maximumFractionDigits: 2 });

/** Prozent mit Dezimalkomma, höchstens zwei Stellen, geschütztes Leerzeichen vor „%“: „2,14 %“, „20 %“. */
export const formatProzent = (v: number): string => `${prozent.format(Number.isFinite(v) ? v : 0)}\u00a0%`;

/** Kaufmännisch auf Cent runden, auch bei negativen Beträgen (Gutschrift) symmetrisch; ohne Binärfehler (1,005 → 1,01). */
export function rundeAufCent(wert: number): number {
    const vorzeichen = wert < 0 ? -1 : 1;
    return vorzeichen * Math.round(Number((Math.abs(wert) * 100).toFixed(6))) / 100;
}

/** "1.234" bzw. "1.234.567" – Punkte als Tausendertrenner, ohne Nachkommastelle. */
const NUR_TAUSENDERPUNKTE = /^-?\d{1,3}(\.\d{3})+$/;

/**
 * Liest eine vom Nutzer getippte Zahl. Akzeptiert deutsche Schreibweise
 * ("1.234,56"), englische ("1234.56") und reine Ziffern.
 *
 * Wichtig: Punkte dürfen nur dann als Tausendertrenner entfernt werden, wenn
 * sie auch welche sind. Vorher wurde jeder Punkt gelöscht – dadurch machte
 * schon Reinklicken und Rausklicken aus "1.234,56" den Wert 123456.
 *
 * @returns die Zahl oder null, wenn die Eingabe unbrauchbar ist
 */
export const parseDecimal = (raw: string): number | null => {
    const roh = raw.trim();
    if (!roh) return null;

    let normalisiert: string;
    if (roh.includes(',')) {
        // Deutsches Format: Komma ist das Dezimalzeichen, Punkte sind Trenner.
        normalisiert = roh.replace(/\./g, '').replace(',', '.');
    } else if (NUR_TAUSENDERPUNKTE.test(roh)) {
        // "1.234" bzw. "1.234.567" – hier sind die Punkte Tausendertrenner.
        normalisiert = roh.replace(/\./g, '');
    } else {
        // "1234", "1234.56" – unverändert übernehmen.
        normalisiert = roh;
    }

    if (!/^-?\d*\.?\d*$/.test(normalisiert) || !/\d/.test(normalisiert)) return null;
    const n = Number(normalisiert);
    return Number.isFinite(n) ? n : null;
};
