import { describe, expect, it } from 'vitest';
import { formularAus, skontoStand, vorgabeAus, type SkontoFormular } from './skontoFormular';

const formular = (teil: Partial<SkontoFormular> = {}): SkontoFormular => ({ modus: 'JE_KUNDE', standardAn: true, prozent: '2', tage: '10', ...teil });

it('liest die Vorgabe vom Server', () => {
    expect(formularAus({ modus: 'FUER_ALLE', prozent: 2.5, tage: 10 })).toEqual({ modus: 'FUER_ALLE', standardAn: true, prozent: '2,5', tage: '10' });
    expect(formularAus({ modus: 'AUS', prozent: null, tage: null })).toEqual({ modus: 'AUS', standardAn: false, prozent: '', tage: '' });
});

describe('vorgabeAus', () => {
    it('verlangt bei „Für alle“ Prozent und Tage', () => {
        expect(vorgabeAus(formular({ modus: 'FUER_ALLE' }))).toEqual({ modus: 'FUER_ALLE', prozent: 2, tage: 10 });
        expect(vorgabeAus(formular({ modus: 'FUER_ALLE', standardAn: false, prozent: '' }))).toBeNull();
    });

    it('speichert „Je Kunde“ ohne Vorgabe leer', () => {
        expect(vorgabeAus(formular({ standardAn: false }))).toEqual({ modus: 'JE_KUNDE', prozent: null, tage: null });
        expect(vorgabeAus(formular({ tage: '0' }))).toBeNull();
    });

    it('behält bei „Kein Skonto“ gültige Werte fürs spätere Einschalten und wirft halbe weg', () => {
        expect(vorgabeAus(formular({ modus: 'AUS' }))).toEqual({ modus: 'AUS', prozent: 2, tage: 10 });
        expect(vorgabeAus(formular({ modus: 'AUS', prozent: '99' }))).toEqual({ modus: 'AUS', prozent: null, tage: null });
    });
});

it('nennt den Stand fürs Themen-Verzeichnis', () => {
    expect(skontoStand(formular({ modus: 'AUS' }))).toBe('Kein Skonto');
    expect(skontoStand(formular({ modus: 'FUER_ALLE' }))).toBe('Für alle: 2\u00a0% in 10\u00a0Tagen');
    expect(skontoStand(formular())).toBe('Je Kunde');
    expect(skontoStand(null)).toBeUndefined();
});
