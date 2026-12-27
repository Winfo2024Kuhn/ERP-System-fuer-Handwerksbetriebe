import { parseRecipientList } from '../../../lib/emailAddress';

/**
 * Worum es in der Mail geht. Das Backend sucht damit die bekannten Namen, Adressen und
 * Nummern heraus und tauscht sie aus, bevor der Text an die KI geht.
 */
export interface KiBezug {
    projektId?: number;
    anfrageId?: number;
    kundeId?: number;
    lieferantId?: number;
    adressen?: string[];
}

const MAX_ADRESSEN = 50;
const MAX_ZEICHEN = 320;

/** Baut den `bezug` aus dem, was da ist: ohne leere Angaben und Doppelte, in den Grenzen des Backends. */
export function baueKiBezug({ adressen = [], ...ids }: KiBezug): KiBezug | undefined {
    const eindeutig = new Map<string, string>();
    adressen.flatMap(liste => parseRecipientList(liste)).forEach(({ raw }) => {
        if (raw.length <= MAX_ZEICHEN && !eindeutig.has(raw.toLowerCase())) eindeutig.set(raw.toLowerCase(), raw);
    });
    const bezug: KiBezug = Object.fromEntries(Object.entries(ids).filter(([, id]) => id));
    if (eindeutig.size) bezug.adressen = [...eindeutig.values()].slice(0, MAX_ADRESSEN);
    return Object.keys(bezug).length ? bezug : undefined;
}
