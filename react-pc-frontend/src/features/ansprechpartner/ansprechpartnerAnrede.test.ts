import { describe, expect, it } from 'vitest';
import { anredeAn, auswahlText, moeglicheAnreden, vollerName } from './ansprechpartnerAnrede';

/** Nur Dummy-Daten. */
const ERIKA = { anrede: 'FRAU', vorname: 'Erika', nachname: 'Musterfrau', aufgabe: 'Bauleitung' };

describe('ansprechpartnerAnrede', () => {
    it('setzt Name, Auswahltext und Anrede zusammen', () => {
        expect(vollerName(ERIKA)).toBe('Erika Musterfrau');
        expect(auswahlText(ERIKA)).toBe('Erika Musterfrau · Bauleitung');
        expect(auswahlText({ ...ERIKA, vorname: null, aufgabe: ' ' })).toBe('Musterfrau');
        expect(anredeAn(ERIKA)).toBe('Sehr geehrte Frau Erika Musterfrau');
        expect(anredeAn({ ...ERIKA, anrede: null })).toBe('Sehr geehrte Damen und Herren');
    });

    it('kennt auch Anreden, die aus dem Kundennamen gebildet wurden, ohne Doppelte', () => {
        const anreden = moeglicheAnreden([ERIKA], 'Max Mustermann');
        expect(anreden).toEqual(expect.arrayContaining(['Sehr geehrte Damen und Herren', 'Sehr geehrte Frau Musterfrau', 'Sehr geehrter Herr Max Mustermann']));
        expect(new Set(anreden).size).toBe(anreden.length);
    });
});
