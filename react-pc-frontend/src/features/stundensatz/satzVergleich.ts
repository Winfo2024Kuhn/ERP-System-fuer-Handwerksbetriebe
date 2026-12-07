import { formatEur, formatProzent } from '../../lib/dezimalZahl';
import { pluralWort } from './stundensatzFormat';
import type { SatzVergleichZeile } from './stundensatzTypen';

/** Texte des Satz-Vergleichs (Regel 13). Ohne React, einzeln getestet. */

const mitVorzeichen = (wert: number, text: string) => (wert > 0 ? `+${text}` : text);

/** „+11,63 € / +16,2 %“; ohne bisherigen Satz „–“. */
export function differenzText(z: SatzVergleichZeile): string {
    if (z.differenzEuro === null || z.differenzProzent === null) return '–';
    return `${mitVorzeichen(z.differenzEuro, formatEur(z.differenzEuro))} / ${mitVorzeichen(z.differenzProzent, formatProzent(z.differenzProzent))}`;
}

/** Satz über der Tabelle, nach der Zahl zu niedriger Sätze. */
export function vergleichUeberschrift(anzahlZuNiedrig: number): string {
    if (anzahlZuNiedrig === 0) return 'Alle Sätze passen.';
    return anzahlZuNiedrig === 1
        ? '1 Satz liegt unter dem, was eine Stunde kosten muss.'
        : `${anzahlZuNiedrig} Sätze liegen unter dem, was eine Stunde kosten muss.`;
}

/** „3 Sätze zu niedrig“ für die Zusammenfassung. */
export const zuNiedrigKurz = (anzahl: number): string => `${anzahl} ${pluralWort(anzahl, 'Satz', 'Sätze')} zu niedrig`;
