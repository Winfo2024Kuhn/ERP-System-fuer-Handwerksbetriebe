import { describe, expect, it } from 'vitest';
import { beleg } from '../belegTestdaten';
import { aktueller, blaettere, haengeAn, neuerStapel, nachSpeichern, offeneImStapel } from './stapel';

const b = (id: number, betragBrutto = 10) => beleg({ id, betragBrutto });

describe('Stapel', () => {
    it('beginnt beim angeklickten Beleg', () => {
        expect(aktueller(neuerStapel([b(1), b(2), b(3)], 3, 2))?.id).toBe(2);
        expect(aktueller(neuerStapel([b(1)], 1))?.id).toBe(1);
    });
    it('nach dem Speichern kommt der nächste offene, Anzahl und Summe zählen mit', () => {
        let s = neuerStapel([b(1), b(2), b(3)], 3);
        s = nachSpeichern(s, b(1, 12.5));
        expect(aktueller(s)?.id).toBe(2);
        s = blaettere(s, 1);
        expect(aktueller(s)?.id).toBe(3);
        s = nachSpeichern(s, b(3, 7.5));
        expect(s.erledigt).toEqual([1, 3]);
        expect(s.summe).toBe(20);
    });
    it('am Ende kommt ein übersprungener noch einmal dran', () => {
        let s = neuerStapel([b(1), b(2)], 2);
        s = blaettere(s, 1);
        s = nachSpeichern(s, b(2));
        expect(aktueller(s)?.id).toBe(1);
        s = nachSpeichern(s, b(1));
        expect(aktueller(s)).toBeNull();
        expect(offeneImStapel(s)).toBe(0);
    });
    it('blättert nur zu offenen Belegen und im Kreis', () => {
        let s = neuerStapel([b(1), b(2), b(3)], 3);
        s = nachSpeichern(s, b(1));
        s = blaettere(s, 1);
        expect(aktueller(s)?.id).toBe(3);
        s = blaettere(s, 1);
        expect(aktueller(s)?.id).toBe(2);
        s = blaettere(s, -1);
        expect(aktueller(s)?.id).toBe(3);
    });
    it('hängt nachgeladene an, ohne doppelte', () => {
        const s = haengeAn(neuerStapel([b(1)], 3), [b(1), b(2)]);
        expect(s.belege.map(x => x.id)).toEqual([1, 2]);
        expect(offeneImStapel(s)).toBe(3);
    });
    it('verworfen zählt als erledigt, aber nicht zur Summe', () => {
        const s = nachSpeichern(neuerStapel([b(1), b(2)], 2), b(1), false);
        expect(s.erledigt).toEqual([1]);
        expect(s.summe).toBe(0);
    });
});
