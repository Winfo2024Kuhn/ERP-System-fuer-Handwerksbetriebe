import { describe, expect, it } from 'vitest';
import { lohnWerteFuerSpeichern, ohneLohnFelder } from './lohnSpeichern';

describe('ohneLohnFelder', () => {
    it('lässt alle Lohnfelder weg und den Rest stehen', () => {
        const ohne = ohneLohnFelder({
            vorname: 'Max', jahresUrlaub: '30', stundenlohn: '20', festerMonatslohn: '', monatslohnAktuell: null,
            kalkulatorischerLohnMonat: '5000', geldwertVorteilMonat: '', produktiveStundenProWoche: '30', lohnart: null, keineVerkaufbarenStunden: false,
        });
        expect(ohne).toEqual({ vorname: 'Max', jahresUrlaub: '30' });
    });
});

describe('lohnWerteFuerSpeichern', () => {
    const gf = { istGeschaeftsfuehrer: true, lohnart: null, stundenlohn: '', festerMonatslohn: '', kalkulatorischerLohnMonat: '5000', geldwertVorteilMonat: '', produktiveStundenProWoche: '30,5', keineVerkaufbarenStunden: false, beschaeftigungsart: null };

    it('wandelt die Entwürfe in Zahlen um', () => {
        expect(lohnWerteFuerSpeichern(gf)).toEqual({ ok: true, werte: expect.objectContaining({
            kalkulatorischerLohnMonat: 5000, geldwertVorteilMonat: null, produktiveStundenProWoche: 30.5, stundenlohn: null, keineVerkaufbarenStunden: false,
        }) });
    });

    it('verlangt beim Geschäftsführer den Wunschlohn', () => {
        expect(lohnWerteFuerSpeichern({ ...gf, kalkulatorischerLohnMonat: '' })).toEqual({ ok: false, meldung: 'Bitte Wunschlohn pro Monat eingeben.' });
    });

    it('meldet zu viele Wochenstunden', () => {
        expect(lohnWerteFuerSpeichern({ ...gf, produktiveStundenProWoche: '81' })).toEqual({ ok: false, meldung: 'Die Stunden pro Woche müssen zwischen 0 und 80 liegen.' });
    });

    it('speichert Wochenstunden nur beim Geschäftsführer', () => {
        const ergebnis = lohnWerteFuerSpeichern({ ...gf, istGeschaeftsfuehrer: false, kalkulatorischerLohnMonat: '', produktiveStundenProWoche: '30', stundenlohn: '20' });
        expect(ergebnis).toMatchObject({ ok: true, werte: { produktiveStundenProWoche: null, stundenlohn: 20 } });
    });
});
