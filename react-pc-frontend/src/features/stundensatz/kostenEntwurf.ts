import { validateNumberDrafts } from '../../lib/numberDrafts';
import type { ZusatzkostenAnfrage } from './stundensatzTypen';

/** Prüfregeln für Beträge in Schritt 2, gleiche Grenzen wie der Server. */

const MAX = 10_000_000;
const REGEL = { label: 'Betrag pro Jahr', required: true, min: 0, max: MAX, maxDecimalPlaces: 2 } as const;

export function pruefeJahresbetrag(entwurf: string): { gueltig: true; wert: number } | { gueltig: false; meldung: string } {
    const pruefung = validateNumberDrafts({ betrag: entwurf }, { betrag: REGEL });
    return pruefung.valid ? { gueltig: true, wert: pruefung.values.betrag as number } : { gueltig: false, meldung: pruefung.message };
}

export function pruefeZusatzkosten(bezeichnung: string, betrag: string):
    { gueltig: true; anfrage: ZusatzkostenAnfrage } | { gueltig: false; meldung: string } {
    const text = bezeichnung.trim();
    if (!text) return { gueltig: false, meldung: 'Bitte eine Bezeichnung eintragen.' };
    if (text.length > 120) return { gueltig: false, meldung: 'Die Bezeichnung darf höchstens 120 Zeichen haben.' };
    const wert = pruefeJahresbetrag(betrag);
    if (!wert.gueltig) return wert;
    if (wert.wert <= 0) return { gueltig: false, meldung: 'Der Betrag muss größer als 0 € sein.' };
    return { gueltig: true, anfrage: { bezeichnung: text, betragJahr: wert.wert } };
}
