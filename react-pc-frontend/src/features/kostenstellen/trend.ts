import { formatEur, rundeAufCent } from '../../lib/dezimalZahl';

/** Wie sich die Kosten zum Vorjahr entwickelt haben. `neu` = im Vorjahr gab es keine Kosten. */
export type TrendRichtung = 'hoch' | 'runter' | 'gleich' | 'neu';

export interface Trend {
    richtung: TrendRichtung;
    /** Kosten minus Vorjahr, auf Cent gerundet. */
    differenz: number;
    /** Veränderung in Prozent des Vorjahrs, gerundet; `null` ohne Vorjahreskosten. */
    prozent: number | null;
    /** Klartext, z. B. „+1.200,00 € zum Vorjahr (+18 %)“. */
    text: string;
}

const zahl = (wert: number) => (Number.isFinite(wert) ? wert : 0);
const ganzzahlFormat = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 0 });
const vorzeichen = (wert: number) => (wert < 0 ? '−' : '+');

/** „+1.200,00 €“ bzw. „−300,00 €“ (echtes Minuszeichen). */
export function formatDifferenz(differenz: number): string {
    return `${vorzeichen(differenz)}${formatEur(Math.abs(differenz))}`;
}

/** „+18 %“ bzw. „−30 %“ mit geschütztem Leerzeichen. */
export function formatProzentDifferenz(prozent: number): string {
    return `${vorzeichen(prozent)}${ganzzahlFormat.format(Math.abs(prozent))}\u00a0%`;
}

/**
 * Vergleich mit demselben Zeitraum im Vorjahr als Richtung und Klartext.
 * Die Richtung steht nie nur in der Farbe: Aufrufer zeigen Pfeil und Text.
 */
export function berechneTrend(summe: number, summeVorjahr: number): Trend {
    const vorjahr = zahl(summeVorjahr);
    const differenz = rundeAufCent(zahl(summe) - vorjahr);
    if (differenz === 0) return { richtung: 'gleich', differenz: 0, prozent: 0, text: 'wie im Vorjahr' };
    if (rundeAufCent(vorjahr) === 0) return { richtung: 'neu', differenz, prozent: null, text: 'im Vorjahr keine Kosten' };

    const prozent = Math.round((differenz / Math.abs(vorjahr)) * 100);
    return {
        richtung: differenz > 0 ? 'hoch' : 'runter',
        differenz,
        prozent,
        text: `${formatDifferenz(differenz)} zum Vorjahr (${formatProzentDifferenz(prozent)})`,
    };
}
