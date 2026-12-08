/**
 * Erfolgsrechnung der Erfolgsanalyse: nur echtes Geld.
 * Gewinn = bezahlte Kundenrechnungen (netto) − Eingangsrechnungen − gezahlte Löhne − feste Kosten.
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
    /** Feste Kosten ohne Rechnung; `null` = nicht sichtbar (zählt dann wie 0). */
    festeKosten: number | null;
    ausgaben: number | null;
    gewinn: number | null;
}

const nettoVon = (m: MonatsumsatzDto) => (m.diesesJahr || 0) / MWST_FAKTOR;
const festeKostenVon = (m: MonatsumsatzDto) => m.festeKosten ?? 0;

/**
 * Bis zu welchem Monat ein Jahr zählt: im laufenden Jahr der aktuelle Monat, in früheren
 * Jahren alle zwölf, in künftigen keiner. Sonst zögen feste Kosten künftiger Monate
 * den Gewinn schon heute nach unten.
 */
export function letzterGezaehlterMonat(jahr: number, heute: Date = new Date()): number {
    if (jahr < heute.getFullYear()) return 12;
    if (jahr > heute.getFullYear()) return 0;
    return heute.getMonth() + 1;
}

/** Summen für das Jahr bis `letzterMonat` (`monat` = null) oder genau einen Monat. */
export function berechneErfolg(monate: MonatsumsatzDto[], monat: number | null, letzterMonat = 12): ErfolgsSumme {
    const relevant = monat == null ? monate.filter(m => m.monat <= letzterMonat) : monate.filter(m => m.monat === monat);

    const brutto = relevant.reduce((s, m) => s + (m.diesesJahr || 0), 0);
    const netto = relevant.reduce((s, m) => s + nettoVon(m), 0);
    const einkauf = relevant.reduce((s, m) => s + (m.lieferantenkosten || 0), 0);
    const loehne = relevant.some(m => m.lohnkosten === null)
        ? null
        : relevant.reduce((s, m) => s + (m.lohnkosten ?? 0), 0);
    const festeKostenSumme = relevant.reduce((s, m) => s + festeKostenVon(m), 0);
    const festeKosten = relevant.some(m => m.festeKosten == null) ? null : festeKostenSumme;
    const ausgaben = loehne === null ? null : einkauf + loehne + festeKostenSumme;

    return {
        brutto,
        netto,
        mwst: brutto - netto,
        einkauf,
        loehne,
        festeKosten,
        ausgaben,
        gewinn: ausgaben === null ? null : netto - ausgaben,
    };
}

/**
 * Gewinn je Monat in der Reihenfolge der Eingabe; `null`, wo die Lohnzahl fehlt
 * oder der Monat nach `letzterMonat` liegt (noch nicht gelaufen).
 */
export function gewinnJeMonat(monate: MonatsumsatzDto[], letzterMonat = 12): (number | null)[] {
    return monate.map(m => (m.lohnkosten === null || m.monat > letzterMonat
        ? null
        : nettoVon(m) - (m.lieferantenkosten || 0) - m.lohnkosten - festeKostenVon(m)));
}
