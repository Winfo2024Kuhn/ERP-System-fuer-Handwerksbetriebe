import { monatsName } from '../../../lib/datum';
import { berechneErfolg, letzterGezaehlterMonat, type ErfolgsSumme } from '../erfolgsRechnung';
import type { MonatsumsatzDto } from '../erfolgsanalyseTypen';

/** Die zwei Spalten von „So stehst du gerade“: ein Monat und das Jahr bis heute. */
export interface StandSpalten {
    monatTitel: string;
    jahrTitel: string;
    monat: ErfolgsSumme;
    bisHeute: ErfolgsSumme;
}

interface Zeitraum {
    jahr: number;
    /** Gewählter Monat (1–12) oder `null` = kein Monat gewählt. */
    monat: number | null;
    heute?: Date;
}

/**
 * Rechnet die Übersicht „So stehst du gerade“. Ohne Monatswahl zeigt die erste Spalte
 * den aktuellen Monat (in abgeschlossenen Jahren den Dezember). Die zweite Spalte zählt
 * das Jahr bis zum aktuellen Monat, damit feste Kosten künftiger Monate nicht mitzählen.
 */
export function standUebersicht(monate: MonatsumsatzDto[], { jahr, monat, heute = new Date() }: Zeitraum): StandSpalten {
    const letzter = letzterGezaehlterMonat(jahr, heute);
    const monatSpalte = monat ?? Math.max(letzter, 1);
    const abgeschlossen = jahr < heute.getFullYear();
    return {
        monatTitel: monatsName(monatSpalte),
        jahrTitel: abgeschlossen ? `ganzes Jahr (${jahr})` : `bis heute (${jahr})`,
        monat: berechneErfolg(monate, monatSpalte),
        bisHeute: berechneErfolg(monate, null, letzter),
    };
}

/**
 * „Bleibt übrig“ laut Programm von Januar bis `bisMonat`: derselbe Zeitraum wie die Auswertung des
 * Steuerberaters, damit der Vergleich passt. `null` ohne Lohnrecht.
 */
export function bleibtUebrigBisMonat(monate: MonatsumsatzDto[], bisMonat: number): number | null {
    return berechneErfolg(monate, null, bisMonat).bleibtUebrig;
}
