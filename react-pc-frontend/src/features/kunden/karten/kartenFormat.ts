import { formatDatum } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';

/** Datum auf den Karten der Kundenakte: „02.03.2026“, ohne Wert „-“. */
export const kartenDatum = (iso?: string | null): string => formatDatum(iso) || '-';

/** Betrag auf den Karten der Kundenakte: „1.234,50 €“, ohne Wert „0,00 €“. */
export const kartenBetrag = (wert?: number | null): string => formatEur(wert ?? 0);
