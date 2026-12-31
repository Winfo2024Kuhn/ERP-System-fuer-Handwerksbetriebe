import type { Beleg } from '../../types';

/** Wer oder was auf dem Beleg steht: Lieferant, gelesener Name, Zweck, zuletzt der Dateiname. */
export function belegName(beleg: Beleg): string {
    return beleg.lieferantName || beleg.gegenpartei || beleg.kiVorgeschlagenerLieferant || beleg.beschreibung || beleg.originalDateiname || `Beleg ${beleg.id}`;
}

export const kiLiest = (beleg: Beleg) => beleg.kiAnalyseStatus === 'PENDING' || beleg.kiAnalyseStatus === 'LAEUFT';

/** Betrag, der für die Firma zählt: bei gemischten Bons nur der Firmenanteil. */
export function belegBetrag(beleg: Beleg): number | null {
    if (beleg.aufteilungsModus === 'TEILWEISE' && beleg.betragFirmaBrutto != null) return beleg.betragFirmaBrutto;
    return beleg.betragBrutto ?? null;
}
