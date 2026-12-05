/**
 * Erfolgsrechnung der Erfolgsanalyse: nur echtes Geld.
 * Gewinn = bezahlte Kundenrechnungen (netto) − Eingangsrechnungen − gezahlte Löhne.
 * Stunden × Stundensatz zählt hier nicht (das ist die Nachkalkulation je Projekt).
 */
import type { MonatsumsatzDto } from './erfolgsanalyseTypen';

/** Wie bisher: Brutto-Umsatz pauschal mit 19 % Umsatzsteuer zurückgerechnet. */
const MWST_FAKTOR = 1.19;

export interface ErfolgsSumme {
    brutto: number;
    netto: number;
    mwst: number;
    /** Eingangsrechnungen netto. */
    einkauf: number;
    /** `null`, wenn die Lohnzahlen nicht sichtbar sind (kein Admin). */
    loehne: number | null;
    ausgaben: number | null;
    gewinn: number | null;
}

const nettoVon = (m: MonatsumsatzDto) => (m.diesesJahr || 0) / MWST_FAKTOR;

/** Summen für das ganze Jahr (`monat` = null) oder einen Monat. */
export function berechneErfolg(monate: MonatsumsatzDto[], monat: number | null): ErfolgsSumme {
    const relevant = monat == null ? monate : monate.filter(m => m.monat === monat);

    const brutto = relevant.reduce((s, m) => s + (m.diesesJahr || 0), 0);
    const netto = relevant.reduce((s, m) => s + nettoVon(m), 0);
    const einkauf = relevant.reduce((s, m) => s + (m.lieferantenkosten || 0), 0);
    const loehne = relevant.some(m => m.lohnkosten === null)
        ? null
        : relevant.reduce((s, m) => s + (m.lohnkosten ?? 0), 0);
    const ausgaben = loehne === null ? null : einkauf + loehne;

    return {
        brutto,
        netto,
        mwst: brutto - netto,
        einkauf,
        loehne,
        ausgaben,
        gewinn: ausgaben === null ? null : netto - ausgaben,
    };
}

/** Gewinn je Monat in der Reihenfolge der Eingabe; `null`, wo die Lohnzahl fehlt. */
export function gewinnJeMonat(monate: MonatsumsatzDto[]): (number | null)[] {
    return monate.map(m => (m.lohnkosten === null
        ? null
        : nettoVon(m) - (m.lieferantenkosten || 0) - m.lohnkosten));
}
