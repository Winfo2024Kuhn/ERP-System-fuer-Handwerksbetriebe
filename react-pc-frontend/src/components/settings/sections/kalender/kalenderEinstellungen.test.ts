import { describe, expect, it } from 'vitest';
import { beispielText, bereinigeEinstellungen, fristText, pruefeFrist, SICHT_ARTEN } from './kalenderEinstellungen';

describe('pruefeFrist', () => {
    it('nimmt ganze Werktage von 1 bis 30 mit „Von“ nicht größer als „Bis“', () => {
        expect(pruefeFrist('3', '4')).toBeNull();
        expect(pruefeFrist('1', '1')).toBeNull();
        expect(pruefeFrist('30', '30')).toBeNull();
    });

    it('meldet leere, krumme und zu große Werte wie der Server', () => {
        const meldung = 'Die Frist muss zwischen 1 und 30 Werktagen liegen.';
        expect(pruefeFrist('', '4')).toBe(meldung);
        expect(pruefeFrist('0', '4')).toBe(meldung);
        expect(pruefeFrist('3', '31')).toBe(meldung);
        expect(pruefeFrist('2,5', '4')).toBe(meldung);
        expect(pruefeFrist('abc', '4')).toBe(meldung);
    });

    it('„Von“ darf nicht größer als „Bis“ sein', () => {
        expect(pruefeFrist('5', '4')).toBe('‚Von‘ darf nicht größer als ‚Bis‘ sein.');
    });
});

describe('Texte', () => {
    it('fristText wie im Mailtext-Platzhalter', () => {
        expect(fristText(3, 4)).toBe('3–4 Werktage');
        expect(fristText(3, 3)).toBe('3 Werktage');
        expect(fristText(1, 1)).toBe('1 Werktag');
    });

    it('beispielText nennt Wochentag und Tag ohne Jahr', () => {
        expect(beispielText('2026-12-18')).toBe('Kommt heute eine Anfrage, steht der Termin am Freitag, 18.12.');
    });
});

describe('bereinigeEinstellungen', () => {
    it('liefert alle fünf Arten in fester Reihenfolge, fehlende als „Alle“', () => {
        const e = bereinigeEinstellungen({
            anfrageFrist: { aktiv: true, vonWerktage: 3, bisWerktage: 4 },
            sichtregeln: [{ art: 'KRANKHEIT', nurAbteilungen: true, abteilungIds: [2, 5] }],
        });
        expect(e.sichtregeln.map(r => r.art)).toEqual(SICHT_ARTEN.map(a => a.art));
        expect(e.sichtregeln[1]).toEqual({ art: 'KRANKHEIT', nurAbteilungen: true, abteilungIds: [2, 5] });
        expect(e.sichtregeln[0]).toEqual({ art: 'URLAUB', nurAbteilungen: false, abteilungIds: [] });
    });

    it('fällt bei kaputter Antwort auf die Startwerte zurück', () => {
        const e = bereinigeEinstellungen(null);
        expect(e.anfrageFrist).toEqual({ aktiv: true, vonWerktage: 3, bisWerktage: 4 });
        expect(e.sichtregeln).toHaveLength(5);
    });
});
