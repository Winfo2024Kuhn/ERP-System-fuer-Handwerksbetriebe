/**
 * BG-Satz (Berufsgenossenschaft) mit Herkunft, wie ihn der Server liefert: als „Satz für die Kalkulation“
 * unter Firma → Unfallversicherung und als `bgSatz` im Stundensatz-Rechner. Ohne React, einzeln getestet.
 */
import { formatProzent } from './dezimalZahl';

export type BgSatzQuelle = 'BESCHEID' | 'EIGENER_SATZ' | 'GEWERK' | 'KEINER';

export interface BgSatzInfo {
    prozent: number;
    quelle: BgSatzQuelle;
    /** Nur bei `BESCHEID`. */
    bescheidJahr: number | null;
    /** Nur bei `GEWERK`. */
    gewerkName: string | null;
}

const KEIN_SATZ = 'noch kein Satz: bitte Gewerk wählen oder Bescheid eintragen';

/** Woher der Satz kommt, in Worten: „aus Ihrem Bescheid für 2025“. */
export function bgSatzQuelleText(satz: BgSatzInfo): string {
    switch (satz.quelle) {
        case 'BESCHEID':
            return satz.bescheidJahr != null ? `aus deinem Bescheid für ${satz.bescheidJahr}` : 'aus deinem Bescheid';
        case 'GEWERK':
            return `${satz.gewerkName ? `Standard für ${satz.gewerkName}` : 'Standard deines Gewerks'}, noch kein Bescheid eingetragen`;
        case 'EIGENER_SATZ':
            return 'von dir eingetragen';
        default:
            return KEIN_SATZ;
    }
}

/** Eine Zeile für den Stundensatz-Rechner: „BG-Satz 2,14 % aus Ihrem Bescheid für 2025“. */
export function bgSatzZeile(satz: BgSatzInfo): string {
    if (satz.quelle === 'KEINER') return 'Noch kein BG-Satz: bitte Gewerk wählen oder Bescheid eintragen';
    return `BG-Satz ${formatProzent(satz.prozent)} ${bgSatzQuelleText(satz)}`;
}
