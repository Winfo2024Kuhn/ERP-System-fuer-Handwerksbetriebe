import { describe, expect, it } from 'vitest';
import { LEERES_MATERIAL, materialAnfrage, materialEntwurf, materialSperrgrund } from './materialEntwurf';
import { zeile } from './zeugnisTestdaten';

describe('Material von Hand', () => {
    it('füllt das Formular aus einer Zeile, Menge mit Komma', () => {
        expect(materialEntwurf(zeile({ menge: 12.5, charge: null }))).toEqual({
            bezeichnung: 'Flachstahl 50x5', werkstoff: 'S235JR', abmessung: '50 x 5', charge: '', artikelnummer: '', menge: '12,5', einheit: 'Stk',
        });
        expect(materialEntwurf(null)).toEqual(LEERES_MATERIAL);
    });

    it('schickt leere Felder als null und die Menge als Zahl', () => {
        expect(materialAnfrage({ ...LEERES_MATERIAL, bezeichnung: '  Flachstahl ', menge: '2,125', einheit: 'm' })).toEqual({
            bezeichnung: 'Flachstahl', werkstoff: null, abmessung: null, charge: null, artikelnummer: null, menge: 2.125, einheit: 'm',
        });
    });

    it.each([
        ['', '', 'Bitte eine Bezeichnung eingeben.'],
        ['Flachstahl', '12.5', 'Bitte Menge als vollständige Zahl mit Dezimalkomma eingeben (z. B. 12,5).'],
        ['Flachstahl', '0', 'Die Menge muss größer als 0 sein.'],
        ['Flachstahl', '-2', 'Die Menge muss größer als 0 sein.'],
        ['Flachstahl', '1,2345', 'Die Menge darf höchstens drei Stellen hinter dem Komma haben.'],
        ['Flachstahl', '', null],
        ['Flachstahl', '12,5', null],
    ])('sperrt „Speichern“ mit Grund: „%s“, „%s“', (bezeichnung, menge, grund) => {
        expect(materialSperrgrund({ ...LEERES_MATERIAL, bezeichnung, menge })).toBe(grund);
    });
});
