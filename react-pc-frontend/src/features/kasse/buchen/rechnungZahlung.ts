import { rundeAufCent } from '../../../lib/dezimalZahl';
import type { Forderung } from '../../offenePosten/ausgang/kundenzahlung';
import type { OffeneAusgangsrechnung } from '../kasseTypen';

export const rechnungName = (r: OffeneAusgangsrechnung): string => r.dokumentNummer || `Rechnung ${r.id}`;

/** Was nach Gutschriften noch offen ist. */
export const offenVon = (r: OffeneAusgangsrechnung): number | null => r.offenerBetrag ?? r.bruttoBetrag;

/** Rechnung aus der Kassenliste für dieselbe Rechnung wie in den Offenen Posten. */
export function forderungAus(r: OffeneAusgangsrechnung): Forderung {
    const offen = offenVon(r);
    return {
        offenerBetrag: offen,
        gutgeschrieben: offen !== null && r.bruttoBetrag !== null ? Math.max(0, rundeAufCent(r.bruttoBetrag - offen)) : 0,
        skontoProzent: r.skontoProzent,
        skontoFrist: r.skontoFrist,
        betragMitSkonto: offen !== null && r.skontoBetrag != null ? rundeAufCent(offen - r.skontoBetrag) : null,
    };
}
