/** Daten der Bestellungen-Seite, wie sie `/api/bestellungen-uebersicht` und `/vergangene` liefern. */
import type { KettenVerbindung } from './kettenLinieLogik';
import type { KettenBeleg, RechnungsVorschlag } from './rechnungsVorschlag';

/** Beleg einer Bestellung. Felder mit `?` fehlen bei älteren Antworten und gelten dann als „nein“. */
export type KetteDokument = KettenBeleg;

/** Womit eine vergangene Bestellung erledigt wurde. Bezahlt und zugeordnet können zusammen auftreten. */
export type Abschluss = 'BEZAHLT' | 'ZUGEORDNET' | 'ABGELEGT';

export const ABSCHLUSS_TEXT: Record<Abschluss, string> = {
    BEZAHLT: 'Bezahlt',
    ZUGEORDNET: 'Zugeordnet',
    ABGELEGT: 'Abgelegt',
};

export interface DokumentenKette {
    /** Bleibt über Aufrufe gleich: kleinste Dokument-ID der Bestellung. */
    id: string;
    lieferantId: number | null;
    lieferantName: string | null;
    dokumente: KetteDokument[];
    /** Kanten innerhalb der Kette (Nachfolger → Vorgänger), z. B. Rechnung → Lieferschein. */
    verbindungen?: KettenVerbindung[];
    /** Nur bei „Bestellt“ gefüllt: die wahrscheinlichste Rechnung. */
    rechnungsVorschlag?: RechnungsVorschlag | null;
    /** Nur bei „Vergangene“ gefüllt. */
    abschluesse?: Abschluss[];
}

/** Wo eine Karte steht. Davon hängt ab, was als Nächstes zu tun ist. */
export type KartenOrt = 'angebote' | 'bestellt' | 'zuordnen' | 'vergangene';

/**
 * Bringt „Zurückholen“ etwas? Nur, wenn jemand mindestens einen Beleg von Hand abgelegt hat. Sind alle
 * Rechnungen zugeordnet, ordnet der Server die Bestellung ohnehin wieder unter „Vergangene“ ein.
 */
export function istZurueckholbar({ dokumente, abschluesse }: Pick<DokumentenKette, 'dokumente' | 'abschluesse'>): boolean {
    return dokumente.some(d => d.ausgeblendet === true) && !abschluesse?.includes('ZUGEORDNET');
}
