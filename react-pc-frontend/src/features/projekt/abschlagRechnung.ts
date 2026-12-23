import { nettoAusBrutto } from '../../lib/umsatzsteuer';

export type AbschlagModus = 'netto' | 'brutto' | 'prozent';

/**
 * Nettobetrag einer Abschlagsrechnung aus der Eingabe; 0, solange nichts Gültiges dasteht.
 *
 * @param steuersatz Satz der nächsten Rechnung laut Server (Anteil). Ohne ihn lässt sich ein
 *        Bruttobetrag nicht umrechnen: Dann kommt 0 heraus statt eines geratenen Werts.
 */
export function abschlagNetto(modus: AbschlagModus, eingabe: string, auftragNetto: number, steuersatz: number | undefined): number {
    const wert = parseFloat(eingabe);
    if (isNaN(wert) || wert <= 0) return 0;
    if (modus === 'prozent') return auftragNetto * (wert / 100);
    if (modus === 'netto') return wert;
    return steuersatz === undefined ? 0 : nettoAusBrutto(wert, steuersatz);
}
