import { describe, expect, it } from 'vitest';
import { ehegattengehaltBetrag, ehegattengehaltOptionen, pruefeEhegattengehalt } from './ehegattengehaltRegeln';

const LEUTE = [
    { id: 7, name: 'Erika Musterfrau', monatslohnAktuell: 603 },
    { id: 3, name: 'Max Mustermann', monatslohnAktuell: null },
];

describe('pruefeEhegattengehalt', () => {
    it('lässt eine abgeschaltete Automatik ohne Person durch', () => {
        expect(pruefeEhegattengehalt({ aktiv: false, mitarbeiterId: null, mitarbeiter: LEUTE })).toBeNull();
    });

    it('verlangt bei eingeschalteter Automatik eine Person', () => {
        expect(pruefeEhegattengehalt({ aktiv: true, mitarbeiterId: null, mitarbeiter: LEUTE }))
            .toBe('Ehegattengehalt: Bitte die Person wählen, die das Gehalt bekommt.');
    });

    it('verlangt einen festen Monatslohn bei der Person', () => {
        expect(pruefeEhegattengehalt({ aktiv: true, mitarbeiterId: 3, mitarbeiter: LEUTE }))
            .toBe('Ehegattengehalt: Bei Max Mustermann ist kein fester Monatslohn hinterlegt. Bitte unter Mitarbeiter → Lohn eintragen.');
        expect(pruefeEhegattengehalt({ aktiv: true, mitarbeiterId: 7, mitarbeiter: LEUTE })).toBeNull();
    });

    it('überlässt Personen, die nicht in der Liste stehen, der Prüfung des Servers', () => {
        expect(pruefeEhegattengehalt({ aktiv: true, mitarbeiterId: 99, mitarbeiter: LEUTE })).toBeNull();
    });
});

describe('ehegattengehaltOptionen', () => {
    it('listet aktive Mitarbeiter und hängt eine nicht mehr aktive gespeicherte Person an', () => {
        expect(ehegattengehaltOptionen(LEUTE, { id: 5, name: 'Erika Beispiel' })).toEqual([
            { value: '', label: '– bitte wählen –' },
            { value: '7', label: 'Erika Musterfrau' },
            { value: '3', label: 'Max Mustermann' },
            { value: '5', label: 'Erika Beispiel (nicht mehr aktiv)' },
        ]);
        expect(ehegattengehaltOptionen(LEUTE, { id: 7, name: 'Erika Musterfrau' })).toHaveLength(3);
    });
});

describe('ehegattengehaltBetrag', () => {
    it('nimmt den Monatslohn der gewählten Person, sonst den gespeicherten Betrag', () => {
        expect(ehegattengehaltBetrag(7, LEUTE, { mitarbeiterId: 3, betrag: 999 })).toBe(603);
        expect(ehegattengehaltBetrag(3, LEUTE, { mitarbeiterId: 3, betrag: 999 })).toBeNull();
        expect(ehegattengehaltBetrag(5, LEUTE, { mitarbeiterId: 5, betrag: 450 })).toBe(450);
        expect(ehegattengehaltBetrag(null, LEUTE, { mitarbeiterId: 5, betrag: 450 })).toBeNull();
    });
});
