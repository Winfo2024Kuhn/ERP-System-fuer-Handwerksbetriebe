import { describe, expect, it } from 'vitest';
import {
    entwurfAus,
    leererEntwurf,
    pruefeEntwurf,
    quelleText,
    sortiereBankverbindungen,
    zuAnfrage,
    type LieferantBankverbindung,
} from './bankverbindung';

const basis: LieferantBankverbindung = {
    id: 1, iban: 'DE02120300000000202051', bic: 'BYLADEM1001', kontoinhaber: 'Muster GmbH', bankName: 'Musterbank',
    bestaetigt: true, bestaetigtAm: '2026-12-20T10:15:00', bestaetigtVon: 'Max Mustermann', zuletztGesehenAm: '2026-12-18',
    quelle: 'HAND', aktiv: true, standard: true, erstelltAm: '2026-12-01T08:00:00',
};

describe('pruefeEntwurf', () => {
    it('verlangt eine gültige IBAN', () => {
        expect(pruefeEntwurf(leererEntwurf())).toEqual({ feld: 'iban', meldung: 'Bitte gib die IBAN ein.' });
        expect(pruefeEntwurf({ ...leererEntwurf(), iban: 'DE03 1203 0000 0000 2020 51' })?.feld).toBe('iban');
    });
    it('prüft den BIC, wenn er da ist', () => {
        expect(pruefeEntwurf({ ...leererEntwurf(), iban: 'DE02120300000000202051', bic: 'ABC' }))
            .toEqual({ feld: 'bic', meldung: 'Der BIC ist ungültig (8 oder 11 Zeichen).' });
        expect(pruefeEntwurf({ ...leererEntwurf(), iban: 'DE02120300000000202051' })).toBeNull();
    });
});

describe('zuAnfrage', () => {
    it('schickt die IBAN ohne Leerzeichen, BIC groß und leere Felder als null', () => {
        expect(zuAnfrage({ iban: 'de02 1203 0000 0000 2020 51', bic: ' byladem1001 ', kontoinhaber: '  ', bankName: 'Musterbank ', standard: true }))
            .toEqual({ iban: 'DE02120300000000202051', bic: 'BYLADEM1001', kontoinhaber: null, bankName: 'Musterbank', standard: true });
    });
});

describe('entwurfAus', () => {
    it('zeigt die IBAN in Vierergruppen und leere Felder als leeren Text', () => {
        expect(entwurfAus({ ...basis, bic: null, kontoinhaber: null })).toEqual({
            iban: 'DE02 1203 0000 0000 2020 51', bic: '', kontoinhaber: '', bankName: 'Musterbank', standard: true,
        });
    });
});

describe('sortiereBankverbindungen', () => {
    it('stellt aktive vor deaktivierte, darin Standard zuerst, dann nach Nummer', () => {
        const liste = [
            { ...basis, id: 3, standard: false },
            { ...basis, id: 1, standard: true, aktiv: false },
            { ...basis, id: 2, standard: true },
            { ...basis, id: 4, standard: false, aktiv: false },
        ];
        expect(sortiereBankverbindungen(liste).map(b => b.id)).toEqual([2, 3, 1, 4]);
    });
});

describe('quelleText', () => {
    it('übersetzt die Quelle', () => {
        expect(quelleText('HAND')).toBe('von Hand');
        expect(quelleText('KI')).toBe('aus KI-Auslesung');
        expect(quelleText('ZUGFERD')).toBe('aus E-Rechnung');
        expect(quelleText('XRECHNUNG')).toBe('aus E-Rechnung');
        expect(quelleText('ANDERS')).toBe('ANDERS');
    });
});
