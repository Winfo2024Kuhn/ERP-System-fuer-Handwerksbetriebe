import { formatDecimalInput, validateDecimalInput } from '../../lib/numberInput';
import type { FirmenEntwurf, FirmenPruefFeld, Firmeninformation } from './firmaTypen';

/** Formularstand aus den gespeicherten Firmendaten: Der BG-Satz wird zum Eingabetext. */
export const firmenEntwurf = (firma: Firmeninformation): FirmenEntwurf => ({
    ...firma,
    bgSatzOverride: firma.bgSatzOverride == null ? '' : formatDecimalInput(firma.bgSatzOverride),
});

const FIRMENFARBE = /^#(?:[0-9a-f]{3}|[0-9a-f]{6})$/i;

export type FirmenPruefung =
    | { ok: true; payload: Partial<Firmeninformation> }
    | { ok: false; feld: FirmenPruefFeld; meldung: string };

/**
 * Prüft den Entwurf vor dem Speichern (erst den BG-Satz, dann die Firmenfarbe) und baut daraus die Daten
 * für `PUT /api/firma`. Eigener BG-Satz (solange kein Bescheid eingetragen ist): optional, 0 bis 100, leer = null.
 */
export function pruefeFirmenEntwurf(entwurf: FirmenEntwurf): FirmenPruefung {
    const bgSatz = validateDecimalInput(entwurf.bgSatzOverride, { label: 'Eigener BG-Satz', min: 0, max: 100 });
    if (!bgSatz.valid) return { ok: false, feld: 'bgSatzOverride', meldung: bgSatz.message };
    if (entwurf.firmenfarbe && !FIRMENFARBE.test(entwurf.firmenfarbe)) {
        return { ok: false, feld: 'firmenfarbe', meldung: 'Bitte eine gültige Firmenfarbe eingeben, z. B. #500010.' };
    }
    return { ok: true, payload: { ...entwurf, bgSatzOverride: bgSatz.value } };
}

/** Nur zur Anzeige aus dem Gewerk abgeleitet, keine eigene Eingabe. */
const ABGELEITET: ReadonlySet<string> = new Set<keyof FirmenEntwurf>(['gewerkName', 'bgName', 'bgSatzVorschlag']);

/** Weicht der Entwurf vom gespeicherten Stand ab? Fehlend, null, leer und ausgeschaltet gelten als gleich. */
export function istGeaendert(entwurf: FirmenEntwurf, gespeichert: FirmenEntwurf): boolean {
    const felder = new Set([...Object.keys(entwurf), ...Object.keys(gespeichert)]) as Set<keyof FirmenEntwurf>;
    return [...felder].some(feld => !ABGELEITET.has(feld) && (entwurf[feld] || '') !== (gespeichert[feld] || ''));
}
