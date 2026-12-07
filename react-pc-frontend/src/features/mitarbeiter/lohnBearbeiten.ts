/** Reine Regel für „Lohnabrechnung bearbeiten“: Gibt es überhaupt etwas zu speichern? */
import { parseDecimal, rundeAufCent } from '../../lib/dezimalZahl';

/**
 * `true`, wenn eine neue PDF gewählt ist oder der Betrag vom gespeicherten abweicht.
 * Ein unlesbarer oder leerer Betrag zählt als Änderung, damit „Speichern“ die Meldung am Feld zeigt.
 */
export function bearbeitenGeaendert(gespeichert: number | null, entwurf: string, datei: File | null): boolean {
    if (datei) return true;
    const wert = parseDecimal(entwurf);
    if (wert === null || gespeichert === null) return true;
    return rundeAufCent(wert) !== rundeAufCent(gespeichert);
}
