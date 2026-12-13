import { describe, expect, it } from 'vitest';
import { fehlendeAngabenVon, formatDate, formatEuro, zeilenHintergrund, zuPruefenAnzahl } from './eingangsrechnung';

const offen = { bezahlt: false, ueberfaellig: false, fehlendeAngaben: [] as string[] };

describe('fehlendeAngabenVon', () => {
    it('liefert die Gründe einer offenen Rechnung in der Reihenfolge vom Server', () => {
        expect(fehlendeAngabenVon({ ...offen, fehlendeAngaben: ['Rechnungsdatum fehlt', 'Zahlungsziel fehlt'] }))
            .toEqual(['Rechnungsdatum fehlt', 'Zahlungsziel fehlt']);
    });

    it('behandelt ein fehlendes Feld (alte Antwort) wie „alles da“', () => {
        expect(fehlendeAngabenVon({ bezahlt: false })).toEqual([]);
        expect(fehlendeAngabenVon({ bezahlt: false, fehlendeAngaben: null })).toEqual([]);
    });

    it('markiert bezahlte Rechnungen nie', () => {
        expect(fehlendeAngabenVon({ bezahlt: true, fehlendeAngaben: ['Zahlungsziel fehlt'] })).toEqual([]);
    });
});

describe('zuPruefenAnzahl', () => {
    it('zählt nur offene Rechnungen mit Gründen', () => {
        expect(zuPruefenAnzahl([
            { ...offen, fehlendeAngaben: ['Betrag fehlt'] },
            { ...offen, fehlendeAngaben: ['Zahlungsziel fehlt', 'Rechnungsnummer fehlt'] },
            { ...offen },
            { bezahlt: true, fehlendeAngaben: ['Betrag fehlt'] },
            { bezahlt: false },
        ])).toBe(2);
    });
});

describe('zeilenHintergrund', () => {
    it('färbt zu prüfende Zeilen gelb', () => {
        expect(zeilenHintergrund({ ...offen, fehlendeAngaben: ['Zahlungsziel fehlt'] })).toContain('bg-amber-50');
    });

    it('lässt überfällige Zeilen rot, auch wenn sie zu prüfen sind', () => {
        const klasse = zeilenHintergrund({ ...offen, ueberfaellig: true, fehlendeAngaben: ['Betrag fehlt'] });
        expect(klasse).toContain('bg-red-50');
        expect(klasse).not.toContain('amber');
    });

    it('lässt bezahlte Zeilen grün und unauffällige weiß', () => {
        expect(zeilenHintergrund({ ...offen, bezahlt: true, fehlendeAngaben: ['Betrag fehlt'] })).toContain('bg-green-50');
        expect(zeilenHintergrund(offen)).toContain('bg-white');
    });

    it('setzt Gutschriften nur im Normalfall grau ab und lässt Zustandsfarben stehen', () => {
        expect(zeilenHintergrund(offen, true)).toContain('bg-slate-50/30');
        expect(zeilenHintergrund({ ...offen, fehlendeAngaben: ['Betrag fehlt'] }, true)).not.toContain('slate');
        expect(zeilenHintergrund({ ...offen, ueberfaellig: true }, true)).toContain('bg-red-50');
        expect(zeilenHintergrund({ ...offen, bezahlt: true }, true)).toContain('bg-green-50');
    });
});

describe('formatDate und formatEuro', () => {
    it('formatiert deutsch und zeigt „–“ ohne gültigen Wert', () => {
        expect(formatDate('2026-10-31')).toBe('31.10.2026');
        expect(formatDate(null)).toBe('–');
        expect(formatDate('kein Datum')).toBe('–');
        expect(formatEuro(1234.5)).toBe('1.234,50');
        expect(formatEuro(null)).toBe('–');
        expect(formatEuro(Number.NaN)).toBe('–');
    });
});
