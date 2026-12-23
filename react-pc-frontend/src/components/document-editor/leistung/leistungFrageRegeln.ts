import type { AusgangsGeschaeftsDokumentTyp } from '../../../types';
import type { DocBlock } from '../types';
import { KEINE_LEISTUNGSZEIT, entwurfAus, pruefeEntwurf, type LeistungEntwurf, type Leistungszeit } from './leistungszeit';

/**
 * Regeln für „Wann wurde die Arbeit ausgeführt?“ vor dem Buchen und für den
 * Hinweis, dass das Leistungsdatum nur in der E-Rechnung steht. Reine Funktionen.
 */

const IMMER_FRAGEN: readonly AusgangsGeschaeftsDokumentTyp[] = ['RECHNUNG', 'TEILRECHNUNG', 'SCHLUSSRECHNUNG'];
const IN_SUMMENZEILE: readonly AusgangsGeschaeftsDokumentTyp[] = [...IMMER_FRAGEN, 'ABSCHLAGSRECHNUNG', 'GUTSCHRIFT', 'STORNO'];

/** Belege, bei denen das Leistungsdatum unten in der Summenzeile steht. */
export function zeigtLeistungsdatum(dokumentTyp: AusgangsGeschaeftsDokumentTyp): boolean {
    return IN_SUMMENZEILE.includes(dokumentTyp);
}

function textEnthaelt(blocks: readonly DocBlock[], muster: RegExp): boolean {
    return blocks.some(b => muster.test(b.content ?? '') || muster.test(b.description ?? '')
        || textEnthaelt(b.children ?? [], muster));
}

const PLATZHALTER = /\{\{\s*LEISTUNGSDATUM\s*\}\}/i;

export function hatLeistungPlatzhalter(blocks: readonly DocBlock[]): boolean {
    return textEnthaelt(blocks, PLATZHALTER);
}

/** Steht der Platzhalter in den Textfeldern der Briefvorlage? */
export function vorlageHatLeistungPlatzhalter(felder: readonly { content?: string }[]): boolean {
    return felder.some(f => PLATZHALTER.test(f.content ?? ''));
}

export interface LeistungFrageLage {
    dokumentTyp: AusgangsGeschaeftsDokumentTyp;
    leistung: Leistungszeit;
    blocks: readonly DocBlock[];
    /** Hat die Briefvorlage den Platzhalter? null = Vorlage nicht bekannt. */
    vorlage: boolean | null;
    /** Gebucht, angenommen, storniert oder nur lesend geöffnet. */
    gesperrt: boolean;
    /** Entwurf mit Wasserzeichen: fragt nie. */
    entwurf: boolean;
}

function brauchtLeistungsdatum({ dokumentTyp, blocks, vorlage, gesperrt, entwurf }: LeistungFrageLage): boolean {
    if (gesperrt || entwurf) return false;
    // Abschlag: Oft ist noch gar nicht gearbeitet. Nur mit Platzhalter stünde sonst eine Lücke im PDF.
    return IMMER_FRAGEN.includes(dokumentTyp)
        || (dokumentTyp === 'ABSCHLAGSRECHNUNG' && (vorlage === true || hatLeistungPlatzhalter(blocks)));
}

/** Landet das Leistungsdatum nur in der E-Rechnung und nicht im PDF? */
export function nurInERechnung({ dokumentTyp, leistung, blocks, gesperrt, vorlage, entwurf }: LeistungFrageLage): boolean {
    if (gesperrt || entwurf) return false;
    const betroffen = IMMER_FRAGEN.includes(dokumentTyp) || (dokumentTyp === 'ABSCHLAGSRECHNUNG' && !!leistung.von);
    if (!betroffen || hatLeistungPlatzhalter(blocks)) return false;
    // Ohne Kenntnis der Vorlage lieber schweigen, wenn der Text das Datum schon von Hand nennt.
    return vorlage === null ? !textEnthaelt(blocks, /leistungsdatum/i) : !vorlage;
}

export interface LeistungWahl {
    art: 'rechnungsdatum' | 'eintragen';
    /** Nur für `eintragen`. */
    entwurf: LeistungEntwurf;
}

/** Vorauswahl beim Öffnen des Dialogs: Rechnungsdatum. */
export const LEISTUNG_WAHL_START: LeistungWahl = { art: 'rechnungsdatum', entwurf: entwurfAus(KEINE_LEISTUNGSZEIT) };

/** Woher das eingetragene Leistungsdatum kommt; entscheidet, ob trotzdem gefragt wird. */
export interface LeistungHerkunft {
    /** Letzte Antwort auf die Rückfrage in dieser Sitzung und der Wert daraus. */
    antwort: { wahl: LeistungWahl; wert: Leistungszeit } | null;
    /** Der Nutzer hat den Wert in dieser Sitzung selbst über Chip oder Summenzeile gesetzt. */
    bewusst: boolean;
    /** Bisheriges Datum oben, wenn im selben Dialog danach gefragt wird; sonst null. */
    bisherigesDatum: string | null;
}

/**
 * Womit die Rückfrage beginnt; null = nicht fragen. Gefragt wird ohne Eintrag und
 * wenn der Eintrag nur aus einem Versand stammt, der nicht bis zum Buchen kam.
 * Sonst bliebe Tage später still das alte Datum stehen.
 */
export function vorauswahlDerFrage(lage: LeistungFrageLage, { antwort, bewusst, bisherigesDatum }: LeistungHerkunft): LeistungWahl | null {
    if (!brauchtLeistungsdatum(lage)) return null;
    const { leistung } = lage;
    if (!leistung.von) return LEISTUNG_WAHL_START;
    // Vergleich per Identität: Jede Änderung legt ein neues Objekt an, auch mit gleichem Datum.
    if (antwort?.wert === leistung) return antwort.wahl;
    // Nach dem Neuladen ist nicht mehr zu erkennen, ob der Tag aus „Rechnungsdatum nehmen“
    // stammt. Deshalb fragen, aber den gespeicherten Tag vorbelegen.
    const wieRechnungsdatum = leistung.von === bisherigesDatum && !leistung.bis;
    return wieRechnungsdatum && !bewusst ? { art: 'eintragen', entwurf: entwurfAus(leistung) } : null;
}

/** Grund, warum mit dieser Wahl nicht weitergemacht werden kann, sonst null. */
export function fehlerDerLeistungWahl(wahl: LeistungWahl): string | null {
    return wahl.art === 'eintragen' ? pruefeEntwurf(wahl.entwurf).problem?.text ?? null : null;
}

/** @param rechnungsdatum Datum, das nach der Wahl im selben Dialog oben auf dem Dokument steht. */
export function gewaehlteLeistungszeit(wahl: LeistungWahl, rechnungsdatum: string): Leistungszeit | null {
    return wahl.art === 'eintragen' ? pruefeEntwurf(wahl.entwurf).wert : { von: rechnungsdatum, bis: null };
}
