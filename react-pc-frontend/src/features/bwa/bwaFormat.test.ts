import { describe, expect, it } from 'vitest';
import { KOSTENGRUPPEN, bwaTitel, jahrOptionen, dokumentArtText, leseQuelleText, monatJahrText, zeilenQuelleText } from './bwaFormat';

describe('monatJahrText', () => {
    it('schreibt den Monat aus', () => {
        expect(monatJahrText(9, 2026)).toBe('September 2026');
        expect(monatJahrText(null, 2025)).toBe('2025');
    });
});

describe('bwaTitel', () => {
    it('nennt Monat oder ganzes Jahr', () => {
        expect(bwaTitel({ monat: 3, jahr: 2026 })).toBe('BWA März 2026');
        expect(bwaTitel({ monat: null, jahr: 2025 })).toBe('BWA 2025 (ganzes Jahr)');
    });
});

describe('Texte für Chips', () => {
    it('sagt bei der Dokumentart, ob sie für den Stundensatz zählt', () => {
        expect(dokumentArtText('SUMMEN_SALDEN')).toBe('Summen & Salden · zählt für den Stundensatz');
        expect(dokumentArtText('AUSWERTUNG')).toBe('Auswertung · nur abgelegt');
        expect(dokumentArtText('UNBEKANNT')).toBe('Unbekannt · zählt nicht');
    });

    it('sagt, wer die BWA gelesen hat', () => {
        expect(leseQuelleText('LOKAL')).toBe('vom Server gelesen');
        expect(leseQuelleText('KI')).toBe('von KI gelesen');
        expect(leseQuelleText('HAND')).toBe('von Hand');
        expect(leseQuelleText(null)).toBe('noch nicht gelesen');
    });

    it('sagt je Zeile, woher sie stammt', () => {
        expect(zeilenQuelleText('LOKAL')).toBe('gelesen');
        expect(zeilenQuelleText('KI')).toBe('von KI gelesen');
        expect(zeilenQuelleText('HAND')).toBe('von Hand');
    });
});

describe('KOSTENGRUPPEN', () => {
    it('enthält alle elf Gruppen mit den Namen aus dem Vertrag', () => {
        expect(KOSTENGRUPPEN).toHaveLength(11);
        expect(KOSTENGRUPPEN[0]).toEqual({ value: 'RAUM', label: 'Miete, Strom & Werkstatt' });
        expect(KOSTENGRUPPEN.at(-1)).toEqual({ value: 'SONSTIGES', label: 'Sonstige Kosten' });
    });
});

describe('jahrOptionen', () => {
    it('bietet sechs Jahre zurück bis eins voraus und immer das Jahr der BWA', () => {
        expect(jahrOptionen(2026, 2026).map(o => o.value)).toEqual(['2027', '2026', '2025', '2024', '2023', '2022', '2021', '2020']);
        expect(jahrOptionen(2010, 2026).at(-1)).toEqual({ value: '2010', label: '2010' });
    });
});
