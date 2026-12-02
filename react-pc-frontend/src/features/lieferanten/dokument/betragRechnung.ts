import { rundeAufCent } from '../../../lib/dezimalZahl';

/**
 * Beträge einer Lieferantenrechnung: Netto, Brutto und MwSt aus EINER Eingabe.
 * Reine Funktionen ohne React, damit die Rechenregeln einzeln testbar sind.
 */

/** Auswahl im Dialog: fester Satz in Prozent oder „gemischt“ (mehrere Sätze auf einer Rechnung). */
export type MwstAuswahl = '19' | '7' | '0' | 'gemischt';
export type BetragArt = 'netto' | 'brutto';

export const FESTE_SAETZE = ['19', '7', '0'] as const;

/** Toleranz beim Erkennen eines Satzes: Rechnungen runden je Position, ein Cent Abweichung ist normal. */
const TOLERANZ = 0.0101;

export interface Betraege {
    netto: number;
    brutto: number;
    mwst: number;
}

/** Aus einem Betrag (netto oder brutto) und dem Satz in Prozent die anderen beiden Werte. */
export function betraegeAusEingabe(satzProzent: number, art: BetragArt, betrag: number): Betraege {
    const faktor = 1 + satzProzent / 100;
    const netto = art === 'netto' ? rundeAufCent(betrag) : rundeAufCent(betrag / faktor);
    const brutto = art === 'brutto' ? rundeAufCent(betrag) : rundeAufCent(betrag * faktor);
    return { netto, brutto, mwst: rundeAufCent(brutto - netto) };
}

/**
 * Welcher Satz passt zu den gespeicherten Beträgen? Passen Netto und Brutto zu
 * keinem Standardsatz, stehen mehrere Sätze auf der Rechnung („gemischt“).
 * Ohne beide Beträge zählt der gespeicherte Satz (Bruchteil, z. B. 0.19), sonst 19 %.
 */
export function erkenneMwst(netto: number | null | undefined, brutto: number | null | undefined, satzBruchteil: number | null | undefined): MwstAuswahl {
    if (netto != null && brutto != null) {
        const passend = FESTE_SAETZE.find(satz => Math.abs(rundeAufCent(netto * (1 + Number(satz) / 100)) - brutto) <= TOLERANZ);
        return passend ?? 'gemischt';
    }
    if (satzBruchteil != null) {
        const prozent = String(rundeAufCent(satzBruchteil * 100));
        const fest = FESTE_SAETZE.find(satz => satz === prozent);
        if (fest) return fest;
    }
    return '19';
}
