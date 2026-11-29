import type { LohnQuelle } from './stundensatzTypen';

/** Anzeige-Formate des Stundensatz-Rechners. Ohne React, einzeln getestet. */

const stunden = new Intl.NumberFormat('de-DE', { minimumFractionDigits: 0, maximumFractionDigits: 1 });
const prozent = new Intl.NumberFormat('de-DE', { minimumFractionDigits: 0, maximumFractionDigits: 2 });
const satz = new Intl.NumberFormat('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

const endlich = (v: number) => (Number.isFinite(v) ? v : 0);

/** Betrag ohne Euro-Zeichen, z. B. für „Stundensatz 79,13 € …“ in Sätzen. */
export const formatSatz = (v: number): string => satz.format(endlich(v));

/** Geschütztes Leerzeichen zwischen Zahl und Einheit, damit „Std.“ nie allein umbricht. */
const NBSP = '\u00a0';

export const formatStunden = (v: number): string => `${stunden.format(endlich(v))}${NBSP}Std.`;

export const formatProzent = (v: number): string => `${prozent.format(endlich(v))}${NBSP}%`;

/** Einzahl nur bei genau 1 („1 Tag“, „3 Tage“, „0 Tage“). */
export const pluralWort = (anzahl: number, einzahl: string, mehrzahl: string): string => (anzahl === 1 ? einzahl : mehrzahl);

const LOHN_QUELLEN: Record<LohnQuelle, string> = {
    LOHNABRECHNUNG: 'aus Lohnabrechnungen',
    LOHNABRECHNUNG_HOCHGERECHNET: 'aus Lohnabrechnungen hochgerechnet',
    KALKULATORISCH: 'Unternehmerlohn',
    STUNDENLOHN_HOCHRECHNUNG: 'Stundenlohn hochgerechnet',
    STAMMSTUNDENLOHN: 'Stundenlohn aus Stammdaten',
    FESTER_MONATSLOHN: 'Fester Monatslohn',
    MINIJOB_GRENZE: 'Minijob-Grenze',
};

/** `monate` zählt nur bei `LOHNABRECHNUNG_HOCHGERECHNET` („aus 10 Lohnabrechnungen hochgerechnet“). */
export function lohnQuelleText(quelle: LohnQuelle, monate = 0): string {
    if (quelle === 'LOHNABRECHNUNG_HOCHGERECHNET' && monate > 0) {
        return `aus ${monate} ${pluralWort(monate, 'Lohnabrechnung', 'Lohnabrechnungen')} hochgerechnet`;
    }
    return LOHN_QUELLEN[quelle] ?? quelle;
}
