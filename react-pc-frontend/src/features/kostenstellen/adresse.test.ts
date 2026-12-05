import { describe, expect, it } from 'vitest';
import {
    BUCHUNGEN_FILTER_LEER, hatBuchungenFilter, detailAdresse, detailParameter, leseDetailFilter, leseUebersichtFilter, uebersichtAdresse, uebersichtParameter,
} from './adresse';

const lese = (text: string) => leseUebersichtFilter(new URLSearchParams(text), 2026);
const leseDetail = (text: string) => leseDetailFilter(new URLSearchParams(text), 2026);

describe('Adresse der Übersicht', () => {
    it('nimmt ohne Angaben das laufende Jahr und die Standardwerte', () => {
        expect(lese('')).toEqual({ jahr: 2026, monat: null, suche: '', art: 'ALLE', sortierung: 'KOSTEN' });
    });

    it('liest alle Angaben', () => {
        expect(lese('jahr=2025&monat=3&suche=Reifen&art=LAGER&sortierung=anstieg'))
            .toEqual({ jahr: 2025, monat: 3, suche: 'Reifen', art: 'LAGER', sortierung: 'ANSTIEG' });
    });

    it('ersetzt Unsinn durch die Standardwerte', () => {
        expect(lese('jahr=abc&monat=13&art=<script>&sortierung=x'))
            .toEqual({ jahr: 2026, monat: null, suche: '', art: 'ALLE', sortierung: 'KOSTEN' });
        expect(lese('jahr=1800&monat=0').jahr).toBe(2026);
        expect(lese('monat=2.5').monat).toBeNull();
    });

    it('schreibt Standardwerte nicht in die Adresse', () => {
        expect(uebersichtParameter({ jahr: 2026, monat: null, suche: ' ', art: 'ALLE', sortierung: 'KOSTEN' }, 2026).toString()).toBe('');
        expect(uebersichtParameter({ jahr: 2025, monat: 3, suche: 'Öl & Co', art: 'LAGER', sortierung: 'NAME' }, 2026).toString())
            .toBe('jahr=2025&monat=3&suche=%C3%96l+%26+Co&art=LAGER&sortierung=name');
    });

    it('baut die Adresse zurück zur Übersicht mit demselben Zeitraum', () => {
        expect(uebersichtAdresse({ jahr: 2026, monat: null }, 2026)).toBe('/kostenstellen');
        expect(uebersichtAdresse({ jahr: 2025, monat: 3 }, 2026)).toBe('/kostenstellen?jahr=2025&monat=3');
        expect(uebersichtAdresse({ jahr: null, monat: null }, 2026)).toBe('/kostenstellen');
    });
});

describe('Adresse der Detailseite', () => {
    it('nimmt ohne Angaben das laufende Jahr und die Standardwerte', () => {
        expect(leseDetail('')).toEqual({ jahr: 2026, monat: null, suche: '', lieferant: null, quelle: 'ALLE', sortierung: 'DATUM_AB' });
    });

    it('liest alle Angaben', () => {
        expect(leseDetail('jahr=2025&monat=3&suche=Reifen&lieferant=5&quelle=BELEG&sortierung=BETRAG_AUF'))
            .toEqual({ jahr: 2025, monat: 3, suche: 'Reifen', lieferant: 5, quelle: 'BELEG', sortierung: 'BETRAG_AUF' });
    });

    it('kennt „alle Jahre“ und lässt dann keinen Monat zu', () => {
        expect(leseDetail('jahr=alle&monat=3')).toMatchObject({ jahr: null, monat: null });
    });

    it('ersetzt Unsinn durch die Standardwerte', () => {
        expect(leseDetail('lieferant=-1&quelle=x&sortierung=y')).toMatchObject({ lieferant: null, quelle: 'ALLE', sortierung: 'DATUM_AB' });
        expect(leseDetail('lieferant=1e3').lieferant).toBeNull();
    });

    it('schreibt Standardwerte nicht in die Adresse', () => {
        expect(detailParameter({ jahr: 2026, monat: null, suche: '', lieferant: null, quelle: 'ALLE', sortierung: 'DATUM_AB' }, 2026).toString()).toBe('');
        expect(detailParameter({ jahr: null, monat: 3, suche: 'Reifen', lieferant: 5, quelle: 'LIEFERANTENRECHNUNG', sortierung: 'BETRAG_AB' }, 2026).toString())
            .toBe('jahr=alle&suche=Reifen&lieferant=5&quelle=LIEFERANTENRECHNUNG&sortierung=BETRAG_AB');
    });

    it('baut die Adresse zur Detailseite mit Jahr und Monat der Übersicht', () => {
        expect(detailAdresse(12, { jahr: 2026, monat: null }, 2026)).toBe('/kostenstellen/12');
        expect(detailAdresse(12, { jahr: 2025, monat: 3 }, 2026)).toBe('/kostenstellen/12?jahr=2025&monat=3');
    });
});

describe('hatBuchungenFilter', () => {
    const basis = leseDetail('');

    it('zählt Suche, Lieferant und Art, aber weder Zeitraum noch Sortierung', () => {
        expect(hatBuchungenFilter(basis)).toBe(false);
        expect(hatBuchungenFilter({ ...basis, jahr: null, monat: 3, sortierung: 'BETRAG_AB' })).toBe(false);
        expect(hatBuchungenFilter({ ...basis, suche: 'Reifen' })).toBe(true);
        expect(hatBuchungenFilter({ ...basis, lieferant: 5 })).toBe(true);
        expect(hatBuchungenFilter({ ...basis, quelle: 'BELEG' })).toBe(true);
    });

    it('ist nach dem Zurücksetzen wieder leer', () => {
        expect(hatBuchungenFilter({ ...basis, suche: 'x', lieferant: 5, quelle: 'BELEG', ...BUCHUNGEN_FILTER_LEER })).toBe(false);
    });
});
