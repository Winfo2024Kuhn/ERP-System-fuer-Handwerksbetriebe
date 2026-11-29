import { validateNumberDrafts } from '../../lib/numberDrafts';
import { formatDecimalInput } from '../../lib/numberInput';

/**
 * Produktive Stunden pro Woche des Geschäftsführers (Regel 11 in
 * docs/stundensatz-rechner-api.md). Gepflegt nur im Mitarbeiter-Editor, der
 * Stundensatz-Rechner zeigt sie an und verlinkt hierher.
 */

/** Wert für `?feld=` im Link auf den Mitarbeiter-Editor. */
export const PRODUKTIVE_STUNDEN_FELD = 'produktive-stunden';

const MELDUNG_BEREICH = 'Die Stunden pro Woche müssen zwischen 0 und 80 liegen.';
const REGEL = { label: 'Produktive Stunden pro Woche', required: false, maxDecimalPlaces: 2 } as const;

/** Prüft die Eingabe wie der Server: leer = keine Angabe, sonst 0–80 mit höchstens zwei Nachkommastellen. */
export function pruefeProduktiveStunden(entwurf: string): { gueltig: true; wert: number | null } | { gueltig: false; meldung: string } {
    const pruefung = validateNumberDrafts({ stunden: entwurf }, { stunden: REGEL });
    if (!pruefung.valid) return { gueltig: false, meldung: pruefung.message };
    const wert = pruefung.values.stunden;
    if (wert !== null && (wert < 0 || wert > 80)) return { gueltig: false, meldung: MELDUNG_BEREICH };
    return { gueltig: true, wert };
}

/** „30 Std./Woche“ mit geschütztem Leerzeichen. */
export const wochenstundenText = (stunden: number): string => `${formatDecimalInput(stunden)}\u00a0Std./Woche`;

/** Öffnet die Person im Mitarbeiter-Editor und springt zum Feld. */
export const produktiveStundenLink = (mitarbeiterId: number): string =>
    `/mitarbeiter?${new URLSearchParams({ mitarbeiterId: String(mitarbeiterId), feld: PRODUKTIVE_STUNDEN_FELD }).toString()}`;
