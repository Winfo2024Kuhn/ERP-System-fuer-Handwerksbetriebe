import { parseIsoDatum } from './bestellungenListe';
import { ablaufStufe, type LinienDokument } from './kettenLinieLogik';

/** So viele Belege zeigt eine geschlossene Karte; der Rest steht hinter „N weitere Belege“. */
export const SICHTBARE_BELEGE = 2;

const datum = (dok: LinienDokument): number =>
    (parseIsoDatum(dok.dokumentDatum) ?? parseIsoDatum(dok.eingangsDatum))?.getTime() ?? Number.NEGATIVE_INFINITY;

/** Belege einer Karte: neuester oben, am selben Tag der spätere Schritt zuerst, ohne Datum zuletzt. */
export function neuesteZuerst<D extends LinienDokument>(dokumente: readonly D[]): D[] {
    // Beide ohne Datum: -Infinity - -Infinity ergibt NaN (falsy), dann entscheidet der Schritt
    return [...dokumente].sort((a, b) => (datum(b) - datum(a)) || (ablaufStufe(b.typ) - ablaufStufe(a.typ)) || (b.id - a.id));
}
