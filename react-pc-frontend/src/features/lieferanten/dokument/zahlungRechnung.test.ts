import { describe, expect, it } from 'vitest';
import { gezahlterBetrag, plusTage, skontoBetrag, tageZwischen } from './zahlungRechnung';

describe('plusTage', () => {
    it('zählt Tage zum Rechnungsdatum', () => {
        expect(plusTage('2026-09-02', 30)).toBe('2026-10-02');
        expect(plusTage('2026-12-20', 14)).toBe('2027-01-03');
        expect(plusTage('2026-09-02', 0)).toBe('2026-09-02');
    });

    it('liefert null ohne gültiges Datum', () => {
        expect(plusTage('', 30)).toBeNull();
        expect(plusTage('2026-02-31', 30)).toBeNull();
    });

    it('rechnet über die Zeitumstellung ohne Versatz', () => {
        expect(plusTage('2026-10-20', 14)).toBe('2026-11-03');
        expect(plusTage('2026-03-20', 14)).toBe('2026-04-03');
    });
});

describe('tageZwischen', () => {
    it('zählt die Tage vom Rechnungsdatum bis zum Zahlungsziel', () => {
        expect(tageZwischen('2026-09-02', '2026-10-02')).toBe(30);
        expect(tageZwischen('2026-10-20', '2026-11-03')).toBe(14);
    });

    it('liefert null bei fehlendem oder kaputtem Datum', () => {
        expect(tageZwischen('', '2026-10-02')).toBeNull();
        expect(tageZwischen('2026-09-02', 'kaputt')).toBeNull();
    });
});

describe('skontoBetrag', () => {
    it('rechnet den Skonto vom Brutto auf den Cent', () => {
        expect(skontoBetrag(35.9, 2)).toBe(0.72);
        expect(skontoBetrag(1190, 3)).toBe(35.7);
    });
});

describe('gezahlterBetrag', () => {
    it('ist der Bruttobetrag ohne Skonto', () => {
        expect(gezahlterBetrag(35.9, null, false)).toBe(35.9);
        expect(gezahlterBetrag(35.9, 2, false)).toBe(35.9);
    });

    it('zieht den Skonto ab, wenn mit Skonto bezahlt wurde', () => {
        expect(gezahlterBetrag(35.9, 2, true)).toBe(35.18);
    });

    it('ist ohne Bruttobetrag unbekannt', () => {
        expect(gezahlterBetrag(null, 2, true)).toBeNull();
    });
});
