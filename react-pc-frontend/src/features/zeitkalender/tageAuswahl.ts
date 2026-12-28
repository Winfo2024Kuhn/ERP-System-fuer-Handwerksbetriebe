/** Regeln der Mehrtages-Markierung im Monatsraster (rein, ohne React). Datum immer `yyyy-MM-dd`. */
import type { KalenderTag } from './kalenderTypen';

export interface TageZeitraum {
    von: string;
    bis: string;
}

/** Markierter Zeitraum, egal ob vorwärts oder rückwärts gezogen. */
export function zeitraumAus(start: string | null, ende: string | null): TageZeitraum | null {
    if (!start || !ende) return null;
    return start <= ende ? { von: start, bis: ende } : { von: ende, bis: start };
}

export const liegtImZeitraum = (datum: string, zeitraum: TageZeitraum | null): boolean =>
    !!zeitraum && datum >= zeitraum.von && datum <= zeitraum.bis;

/**
 * Buchbare Tage im markierten Zeitraum: alle Tage mit Soll-Stunden, keine Feiertage.
 * Maßgeblich ist allein das Soll aus dem Arbeitszeitmodell – ein Samstag mit Soll
 * (z. B. Samstagsdienst) wird mitgebucht, ein freier Samstag oder Sonntag nicht.
 */
export function arbeitstageImZeitraum(tage: KalenderTag[], zeitraum: TageZeitraum | null): string[] {
    return tage
        .filter(tag => liegtImZeitraum(tag.datum, zeitraum) && !tag.istFeiertag && tag.sollStunden > 0)
        .map(tag => tag.datum);
}
