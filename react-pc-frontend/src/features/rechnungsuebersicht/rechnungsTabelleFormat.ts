import { cn } from '../../lib/utils';

/** Datum „12.03.2025“; fehlt oder ungültig: „–“. */
export const formatDatum = (isoText: string | undefined | null): string => {
    if (!isoText) return '–';
    const date = new Date(isoText);
    return Number.isNaN(date.getTime()) ? '–' : date.toLocaleDateString('de-DE');
};

/** Klassen eines Spaltenkopfs der Rechnungstabellen. */
export const KOPF = 'px-4 py-2.5 text-xs font-semibold uppercase tracking-wide text-slate-500';

/** Bezahlte Zeilen leicht grün hinterlegt. */
export const zeilenKlasse = (bezahlt: boolean | null) => cn(
    'align-top transition-colors',
    bezahlt ? 'bg-green-50/50 hover:bg-green-50/80' : 'bg-white hover:bg-slate-50/80',
);
