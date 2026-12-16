import { describe, expect, it } from 'vitest';
import { projektAnzeige } from './projektAnzeige';

describe('projektAnzeige', () => {
    it('setzt Nummer, Bauvorhaben und Kunde zusammen', () => {
        expect(projektAnzeige({ auftragsnummer: '2026/11/09600', bauvorhaben: 'Handlauf Außenbereich', kunde: 'Max Mustermann' }))
            .toBe('2026/11/09600 – Handlauf Außenbereich (Max Mustermann)');
    });

    it('lässt fehlende Teile ohne Strich und ohne leere Klammern weg', () => {
        expect(projektAnzeige({ bauvorhaben: 'Handlauf', kunde: 'Max Mustermann' })).toBe('Handlauf (Max Mustermann)');
        expect(projektAnzeige({ auftragsnummer: '2026/11/09600', bauvorhaben: 'Handlauf' })).toBe('2026/11/09600 – Handlauf');
        expect(projektAnzeige({ auftragsnummer: '2026/11/09600', kunde: 'Max Mustermann' })).toBe('2026/11/09600 (Max Mustermann)');
        expect(projektAnzeige({ bauvorhaben: 'Handlauf' })).toBe('Handlauf');
        expect(projektAnzeige({ kunde: 'Max Mustermann' })).toBe('Max Mustermann');
    });

    it('behandelt null, Leerzeichen und leere Werte wie fehlend', () => {
        expect(projektAnzeige({ auftragsnummer: '  ', bauvorhaben: ' Handlauf ', kunde: null })).toBe('Handlauf');
        expect(projektAnzeige({ auftragsnummer: null, bauvorhaben: null, kunde: '' })).toBe('');
        expect(projektAnzeige({})).toBe('');
    });
});
