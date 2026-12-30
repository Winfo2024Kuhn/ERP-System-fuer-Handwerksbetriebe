/** Wörter und Wege der Vorschläge an einer Bestellung. Reine Funktionen. */
import { istOffenerBeleg } from '../belegLeisteLogik';
import type { DokumentenKette, GutschriftOption, KetteDokument } from '../ketteTypen';
import { dokumentBezeichnung } from '../kettenVorschlag';

export const hatVorschlaege = ({ fassungsVorschlaege, gutschriftVorschlaege }: DokumentenKette) =>
    (fassungsVorschlaege?.length ?? 0) + (gutschriftVorschlaege?.length ?? 0) > 0;

/** „AB 1184“, „RE-4711“. Steht die Art schon vorne in der Nummer, nicht doppelt. */
export function belegKurz(dok: KetteDokument): string {
    const nummer = dok.dokumentNummer;
    if (nummer && (dok.typ === 'RECHNUNG' || /^AB(?![a-zäöü])/i.test(nummer))) return nummer;
    return dokumentBezeichnung(dok);
}

/** Ende des Satzes „AB 1201 ist vermutlich die neue Version von AB 1184: gleiche Artikel.“ */
export const unterschiedeText = (unterschiede: readonly string[]) => (unterschiede.length > 0 ? `: ${unterschiede.join(', ')}.` : '.');

/**
 * Was mit einer gewählten Rechnung geht: gleich zuordnen, erst die Rechnung zuordnen (sie ist
 * selbst noch offen), oder nur von Hand.
 */
export function gutschriftWeg(option: GutschriftOption): 'zuordnen' | 'rechnung-zuerst' | 'selbst' {
    if (option.aufteilung.length > 0) return 'zuordnen';
    return istOffenerBeleg(option.rechnung) ? 'rechnung-zuerst' : 'selbst';
}
