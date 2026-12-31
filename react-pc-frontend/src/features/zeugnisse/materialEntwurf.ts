/** Reine Regeln für „Material hinzufügen“ und „Material bearbeiten“. */
import { formatDecimalInput, validateDecimalInput } from '../../lib/numberInput';
import type { MaterialAnfrage, Zeile } from './zeugnisTypen';

export type MaterialEntwurf = Record<keyof MaterialAnfrage, string>;

export const LEERES_MATERIAL: MaterialEntwurf = { bezeichnung: '', werkstoff: '', abmessung: '', charge: '', artikelnummer: '', menge: '', einheit: '' };

export function materialEntwurf(zeile: Zeile | null): MaterialEntwurf {
    if (!zeile) return LEERES_MATERIAL;
    return {
        bezeichnung: zeile.bezeichnung, werkstoff: zeile.werkstoff ?? '', abmessung: zeile.abmessung ?? '', charge: zeile.charge ?? '',
        artikelnummer: zeile.artikelnummer ?? '', menge: zeile.menge == null ? '' : formatDecimalInput(zeile.menge), einheit: zeile.einheit ?? '',
    };
}

const leseMenge = (text: string) => validateDecimalInput(text, { label: 'Menge' });

/** Warum „Speichern“ noch gesperrt ist, sonst `null`. */
export function materialSperrgrund({ bezeichnung, menge }: MaterialEntwurf): string | null {
    if (!bezeichnung.trim()) return 'Bitte eine Bezeichnung eingeben.';
    const gelesen = leseMenge(menge);
    if (!gelesen.valid) return gelesen.message;
    if (gelesen.value !== null && gelesen.value <= 0) return 'Die Menge muss größer als 0 sein.';
    return /,\d{4,}/.test(menge) ? 'Die Menge darf höchstens drei Stellen hinter dem Komma haben.' : null;
}

export function materialAnfrage(entwurf: MaterialEntwurf): MaterialAnfrage {
    const text = (feld: keyof MaterialEntwurf) => entwurf[feld].trim() || null;
    const menge = leseMenge(entwurf.menge);
    return {
        bezeichnung: entwurf.bezeichnung.trim(), werkstoff: text('werkstoff'), abmessung: text('abmessung'), charge: text('charge'),
        artikelnummer: text('artikelnummer'), menge: menge.valid ? menge.value : null, einheit: text('einheit'),
    };
}
