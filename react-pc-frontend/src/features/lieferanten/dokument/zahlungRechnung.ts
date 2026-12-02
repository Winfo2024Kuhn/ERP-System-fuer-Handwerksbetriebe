/**
 * Zahlungsziel, Skonto und gezahlter Betrag einer Lieferantenrechnung.
 * Reine Funktionen ohne React; Datumswerte als `YYYY-MM-DD` in lokaler Zeit.
 */
import { isoDatum, parseIsoDatum } from '../../../lib/datum';
import { rundeAufCent } from '../../../lib/dezimalZahl';

const TAG_MS = 24 * 60 * 60 * 1000;

/** Datum + Tage, z. B. Rechnungsdatum + Zahlungsziel; `null` ohne gültiges Datum. */
export function plusTage(datum: string, tage: number): string | null {
    const start = parseIsoDatum(datum);
    if (!start) return null;
    start.setDate(start.getDate() + tage);
    return isoDatum(start);
}

/** Tage von `von` bis `bis` (Kalendertage, ohne Versatz durch die Zeitumstellung). */
export function tageZwischen(von: string, bis: string): number | null {
    const a = parseIsoDatum(von);
    const b = parseIsoDatum(bis);
    if (!a || !b) return null;
    const utc = (d: Date) => Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
    return Math.round((utc(b) - utc(a)) / TAG_MS);
}

/** Skonto in Euro, gerechnet vom Bruttobetrag. */
export function skontoBetrag(brutto: number, prozent: number): number {
    return rundeAufCent(brutto * prozent / 100);
}

/** Was tatsächlich überwiesen wurde: Brutto, bei Zahlung mit Skonto abzüglich Skonto. */
export function gezahlterBetrag(brutto: number | null, skontoProzent: number | null, mitSkonto: boolean): number | null {
    if (brutto == null) return null;
    if (!mitSkonto || skontoProzent == null) return rundeAufCent(brutto);
    return rundeAufCent(brutto - skontoBetrag(brutto, skontoProzent));
}
