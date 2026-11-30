import { describe, expect, it } from 'vitest';
import { pruefeJahresbetrag, pruefeZusatzkosten } from './kostenEntwurf';

describe('pruefeZusatzkosten', () => {
    it('baut die Anfrage mit getrimmter Bezeichnung', () => {
        expect(pruefeZusatzkosten(' Rundfunkbeitrag ', '220,32'))
            .toEqual({ gueltig: true, anfrage: { bezeichnung: 'Rundfunkbeitrag', betragJahr: 220.32 } });
    });

    it('verlangt eine Bezeichnung bis 120 Zeichen', () => {
        expect(pruefeZusatzkosten('  ', '10')).toEqual({ gueltig: false, meldung: 'Bitte eine Bezeichnung eintragen.' });
        expect(pruefeZusatzkosten('x'.repeat(121), '10')).toEqual({ gueltig: false, meldung: 'Die Bezeichnung darf höchstens 120 Zeichen haben.' });
    });

    it('verlangt einen Betrag über 0 € bis 10 Mio. €', () => {
        expect(pruefeZusatzkosten('Kammer', '')).toEqual({ gueltig: false, meldung: 'Bitte Betrag pro Jahr eingeben.' });
        expect(pruefeZusatzkosten('Kammer', '0')).toEqual({ gueltig: false, meldung: 'Der Betrag muss größer als 0 € sein.' });
        expect(pruefeZusatzkosten('Kammer', '10000000,01')).toMatchObject({ gueltig: false });
    });
});

describe('pruefeJahresbetrag', () => {
    it('nimmt 0 bis 10 Mio. € mit höchstens zwei Stellen', () => {
        expect(pruefeJahresbetrag('5100,5')).toEqual({ gueltig: true, wert: 5100.5 });
        expect(pruefeJahresbetrag('0')).toEqual({ gueltig: true, wert: 0 });
        expect(pruefeJahresbetrag('-1')).toEqual({ gueltig: false, meldung: 'Betrag pro Jahr muss mindestens 0 sein.' });
        expect(pruefeJahresbetrag('')).toEqual({ gueltig: false, meldung: 'Bitte Betrag pro Jahr eingeben.' });
        expect(pruefeJahresbetrag('1,234')).toEqual({ gueltig: false, meldung: 'Betrag pro Jahr: Bitte höchstens 2 Nachkommastellen eingeben.' });
    });
});
