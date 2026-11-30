import { describe, expect, it } from 'vitest';
import { entwuerfeAus, pruefeEinstellungen } from './einstellungenEntwurf';
import { testErgebnis } from './stundensatzTestdaten';

describe('entwuerfeAus', () => {
    it('macht aus den gespeicherten Werten Feldtexte mit Dezimalkomma', () => {
        const ergebnis = testErgebnis({ einstellungen: { interneQuoteProzent: 7.5, gewinnProzent: 20, wagnisProzent: 0, gespeichert: true } });
        expect(entwuerfeAus(ergebnis)).toEqual({ interne: '7,5', gewinn: '20', wagnis: '0', aufschlaege: { 2: '4,5' } });
    });
});

describe('pruefeEinstellungen', () => {
    const ergebnis = testErgebnis();
    const gueltig = { interne: '5', gewinn: '20', wagnis: '3', aufschlaege: { 2: '-2,25' } };

    it('baut aus gültigen Entwürfen die vollständige Anfrage', () => {
        expect(pruefeEinstellungen(gueltig, ergebnis)).toEqual({
            gueltig: true,
            anfrage: { interneQuoteProzent: 5, gewinnProzent: 20, wagnisProzent: 3, abteilungAufschlaege: [{ abteilungId: 2, aufschlagEuro: -2.25 }] },
            unveraendert: false,
        });
    });

    it('erkennt, wenn sich gegenüber dem Server nichts geändert hat', () => {
        const ergebnisPruefung = pruefeEinstellungen({ ...gueltig, aufschlaege: { 2: '4,50' } }, ergebnis);
        expect(ergebnisPruefung).toMatchObject({ gueltig: true, unveraendert: true });
    });

    it('lehnt leere und unvollständige Werte mit eigener Meldung ab', () => {
        expect(pruefeEinstellungen({ ...gueltig, interne: '' }, ergebnis)).toEqual({ gueltig: false, meldung: 'Bitte Interne Stunden eingeben.' });
        expect(pruefeEinstellungen({ ...gueltig, gewinn: '20,' }, ergebnis))
            .toEqual({ gueltig: false, meldung: 'Bitte Gewinn als vollständige Zahl mit Dezimalkomma eingeben (z. B. 12,5).' });
    });

    it('hält die Grenzen des Servers ein', () => {
        expect(pruefeEinstellungen({ ...gueltig, interne: '101' }, ergebnis)).toMatchObject({ gueltig: false, meldung: 'Interne Stunden darf höchstens 100 sein.' });
        expect(pruefeEinstellungen({ ...gueltig, wagnis: '51' }, ergebnis)).toMatchObject({ gueltig: false, meldung: 'Wagnis darf höchstens 50 sein.' });
        expect(pruefeEinstellungen({ ...gueltig, aufschlaege: { 2: '-1001' } }, ergebnis))
            .toMatchObject({ gueltig: false, meldung: 'Aufschlag für Montage muss mindestens -1000 sein.' });
        expect(pruefeEinstellungen({ ...gueltig, gewinn: '20,123' }, ergebnis))
            .toMatchObject({ gueltig: false, meldung: 'Gewinn: Bitte höchstens 2 Nachkommastellen eingeben.' });
    });
});
