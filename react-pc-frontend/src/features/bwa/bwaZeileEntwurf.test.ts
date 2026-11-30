import { describe, expect, it } from 'vitest';
import { leererZeilenEntwurf, pruefeZeile, zeilenEntwurfAus } from './bwaZeileEntwurf';
import { testPosition } from './bwaTestdaten';

describe('bwaZeileEntwurf', () => {
    it('macht aus einer Zeile Feldtexte mit Dezimalkomma und leere Felder für fehlende Beträge', () => {
        expect(zeilenEntwurfAus(testPosition({ betragMonat: null, betragKumuliert: 2700.5 }))).toEqual({
            kontonummer: '4360', bezeichnung: 'Versicherungen', betragMonat: '', betragKumuliert: '2700,5', kostengruppe: 'VERSICHERUNG_BEITRAG',
        });
        expect(leererZeilenEntwurf().kostengruppe).toBe('SONSTIGES');
    });

    it('baut die Anfrage mit getrimmten Texten und Zahlen', () => {
        expect(pruefeZeile({ kontonummer: ' 4360 ', bezeichnung: ' Kammer ', betragMonat: '-12,5', betragKumuliert: '', kostengruppe: 'VERSICHERUNG_BEITRAG' }))
            .toEqual({ gueltig: true, anfrage: { kontonummer: '4360', bezeichnung: 'Kammer', betragMonat: -12.5, betragKumuliert: null, kostengruppe: 'VERSICHERUNG_BEITRAG' } });
    });

    it('lehnt fehlende Bezeichnung, fehlende Beträge und zu lange Kontonummern ab', () => {
        const basis = { ...leererZeilenEntwurf(), bezeichnung: 'Kammer', betragMonat: '10' };
        expect(pruefeZeile({ ...basis, bezeichnung: '  ' })).toEqual({ gueltig: false, meldung: 'Bitte eine Bezeichnung eintragen.' });
        expect(pruefeZeile({ ...basis, betragMonat: '' })).toEqual({ gueltig: false, meldung: 'Bitte einen Betrag eintragen.' });
        expect(pruefeZeile({ ...basis, kontonummer: '12345678901' })).toEqual({ gueltig: false, meldung: 'Die Kontonummer darf höchstens 10 Zeichen haben.' });
        expect(pruefeZeile({ ...basis, bezeichnung: 'x'.repeat(201) })).toEqual({ gueltig: false, meldung: 'Die Bezeichnung darf höchstens 200 Zeichen haben.' });
    });

    it('hält die Betragsgrenzen des Servers ein', () => {
        const basis = { ...leererZeilenEntwurf(), bezeichnung: 'Kammer' };
        expect(pruefeZeile({ ...basis, betragKumuliert: '10000001' })).toMatchObject({ gueltig: false, meldung: 'Betrag bis Monat darf höchstens 10000000 sein.' });
        expect(pruefeZeile({ ...basis, betragMonat: '1,234' })).toMatchObject({ gueltig: false, meldung: 'Betrag im Monat: Bitte höchstens 2 Nachkommastellen eingeben.' });
    });
});
