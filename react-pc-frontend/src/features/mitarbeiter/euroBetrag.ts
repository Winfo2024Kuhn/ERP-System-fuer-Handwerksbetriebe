import { validateDecimalInput } from '../../lib/numberInput';

/**
 * Prüft einen Euro-Entwurf, der über 0 € liegen muss (Monatslohn, Minijob-Grenze):
 * vollständige Zahl mit Dezimalkomma, höchstens zwei Nachkommastellen.
 */
export function pruefeEuroUeberNull(entwurf: string, meldungen: { zuKlein: string; name: string }):
    { ok: true; betrag: number } | { ok: false; meldung: string } {
    const geprueft = validateDecimalInput(entwurf, { label: meldungen.name, required: false });
    if (!geprueft.valid) return { ok: false, meldung: geprueft.message };
    if (geprueft.value == null || geprueft.value <= 0) return { ok: false, meldung: meldungen.zuKlein };
    if (/,\d{3,}$/.test(entwurf.trim())) {
        return { ok: false, meldung: `Bitte ${meldungen.name} mit höchstens zwei Nachkommastellen eingeben.` };
    }
    return { ok: true, betrag: geprueft.value };
}
