import { describe, expect, it } from 'vitest';
import { buchungenUrl, exportUrl, kennzahlenUrl } from './auswertungApi';
import type { DetailFilter } from './adresse';

const filter = (teil: Partial<DetailFilter> = {}): DetailFilter => ({
    jahr: 2026, monat: null, suche: '', lieferant: null, quelle: 'ALLE', sortierung: 'DATUM_AB', ...teil,
});

describe('Adressen der Kostenstellen-Auswertung', () => {
    it('fragt Kennzahlen mit Jahr und Monat ab, bei „alle Jahre“ ohne beides', () => {
        expect(kennzahlenUrl(12, 2026, 3)).toBe('/api/kostenstellen-auswertung/12/kennzahlen?jahr=2026&monat=3');
        expect(kennzahlenUrl(12, 2026, null)).toBe('/api/kostenstellen-auswertung/12/kennzahlen?jahr=2026');
        expect(kennzahlenUrl(12, null, null)).toBe('/api/kostenstellen-auswertung/12/kennzahlen');
    });

    it('fragt Buchungen seitenweise mit 25 je Seite ab', () => {
        expect(buchungenUrl(12, filter(), 2)).toBe('/api/kostenstellen-auswertung/12/buchungen?jahr=2026&sortierung=DATUM_AB&page=2&size=25');
    });

    it('gibt alle Filter weiter und kodiert die Suche', () => {
        expect(buchungenUrl(12, filter({ monat: 3, suche: ' Öl & Co ', lieferant: 5, quelle: 'BELEG', sortierung: 'BETRAG_AUF' }), 0))
            .toBe('/api/kostenstellen-auswertung/12/buchungen?jahr=2026&monat=3&suche=%C3%96l+%26+Co&lieferantId=5&quelle=BELEG&sortierung=BETRAG_AUF&page=0&size=25');
    });

    it('lässt eine Suche unter zwei Zeichen und bei „alle Jahre“ Jahr und Monat weg', () => {
        expect(buchungenUrl(12, filter({ jahr: null, monat: 3, suche: 'R' }), 0))
            .toBe('/api/kostenstellen-auswertung/12/buchungen?sortierung=DATUM_AB&page=0&size=25');
    });

    it('baut den Export mit denselben Filtern, ohne Seite', () => {
        expect(exportUrl(12, filter({ suche: 'Reifen', lieferant: 5 })))
            .toBe('/api/kostenstellen-auswertung/12/buchungen/export?jahr=2026&suche=Reifen&lieferantId=5&sortierung=DATUM_AB');
    });
});
