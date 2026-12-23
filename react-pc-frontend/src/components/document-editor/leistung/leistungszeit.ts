import { formatDatum } from '../../../lib/datum';

/**
 * Leistungsdatum eines Dokuments: ein Tag oder ein Zeitraum. Reine Funktionen,
 * alle Daten als `YYYY-MM-DD` in lokaler Zeit (siehe `lib/datum.ts`).
 */
export interface Leistungszeit {
    /** Tag der Arbeit bzw. Beginn; null = nichts eingetragen. */
    von: string | null;
    /** Ende des Zeitraums; null = ein einzelner Tag. */
    bis: string | null;
}

export const KEINE_LEISTUNGSZEIT: Leistungszeit = { von: null, bis: null };

/** So heißen die beiden Werte in Dokument, Stand und Speichern-Anfrage. */
export interface LeistungFelder {
    leistungsdatum?: string | null;
    leistungsdatumBis?: string | null;
}

/** Wie der Server: gleicher Beginn und Ende ist ein einzelner Tag. */
function normalisiert(von: string, bis: string): Leistungszeit {
    return { von: von || null, bis: von && bis && bis !== von ? bis : null };
}

export function leistungszeitAus(felder: LeistungFelder): Leistungszeit {
    return normalisiert(felder.leistungsdatum ?? '', felder.leistungsdatumBis ?? '');
}

/** Immer beide Felder: `null` löscht den Wert auf dem Server. */
export function leistungszeitFelder({ von, bis }: Leistungszeit): Required<LeistungFelder> {
    return { leistungsdatum: von, leistungsdatumBis: bis };
}

/** „15.12.2026“ bzw. „01.12.2026 bis 15.12.2026“; ohne Eintrag leer. */
export function leistungszeitText({ von, bis }: Leistungszeit): string {
    return bis ? `${formatDatum(von)} bis ${formatDatum(bis)}` : formatDatum(von);
}

/** Beschriftung von Chip und Summenzeile, solange nichts eingetragen ist. */
export const LEISTUNGSDATUM_WAEHLEN = 'Datum wählen';

/** Text statt des Datums, wenn nichts eingetragen und nichts mehr zu ändern ist. */
export const LEISTUNGSDATUM_FEHLT = 'nicht eingetragen';

export type LeistungArt = 'tag' | 'zeitraum';

/** Was gerade in den Feldern steht, auch halb ausgefüllt; leer = ''. */
export interface LeistungEntwurf {
    art: LeistungArt;
    von: string;
    /** Bleibt beim Wechsel auf „Ein Tag“ stehen, zählt dort aber nicht. */
    bis: string;
}

export function entwurfAus({ von, bis }: Leistungszeit): LeistungEntwurf {
    return { art: bis ? 'zeitraum' : 'tag', von: von ?? '', bis: bis ?? '' };
}

export interface LeistungProblem {
    feld: 'von' | 'bis';
    text: string;
    /** Noch nicht fertig ausgefüllt, also kein Fehler des Anwenders. */
    unvollstaendig: boolean;
}

/** Genau eines von beiden ist gesetzt: der fertige Wert oder das, was noch fehlt. */
export type LeistungPruefung =
    | { wert: Leistungszeit; problem: null }
    | { wert: null; problem: LeistungProblem };

const problem = (feld: LeistungProblem['feld'], text: string, unvollstaendig: boolean): LeistungPruefung =>
    ({ wert: null, problem: { feld, text, unvollstaendig } });

export function pruefeEntwurf({ art, von, bis }: LeistungEntwurf): LeistungPruefung {
    if (art === 'zeitraum') {
        if (!von && bis) return problem('von', 'Bitte auch den Beginn der Arbeiten eintragen.', false);
        if (von && !bis) return problem('bis', 'Bitte auch das Ende der Arbeiten eintragen.', true);
        if (von && bis < von) return problem('bis', 'Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.', false);
    }
    if (!von) return problem('von', 'Bitte ein Datum auswählen.', true);
    return { wert: normalisiert(von, art === 'zeitraum' ? bis : ''), problem: null };
}
