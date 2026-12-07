import { describe, expect, it } from 'vitest';
import { formatiereBetrag, jahreZusammenfuehren, leseFirmaReiter, leseUnterreiter, lohnabrechnungenAdresse, meldungAusFehlertext, trefferText } from './firmaHilfen';

describe('jahreZusammenfuehren', () => {
    it('nimmt das aktuelle Jahr immer mit und sortiert absteigend ohne Doppelte', () => {
        expect(jahreZusammenfuehren(2026, [2024, 2025], [2025, 2023])).toEqual([2026, 2025, 2024, 2023]);
    });

    it('übergeht Antworten, die keine Liste sind', () => {
        expect(jahreZusammenfuehren(2026, null, { jahre: [2020] })).toEqual([2026]);
    });
});

describe('lohnabrechnungenAdresse', () => {
    it('fragt ohne Filter alle Abrechnungen des Jahres seitenweise ab', () => {
        expect(lohnabrechnungenAdresse('ALL', 2026, 'alle', 0)).toBe('/api/lohnabrechnungen/suche?jahr=2026&seite=0&groesse=25');
    });

    it('schickt Monat, Steuerberater und Seite mit', () => {
        expect(lohnabrechnungenAdresse('3', 2026, '5', 2))
            .toBe('/api/lohnabrechnungen/suche?jahr=2026&monat=5&steuerberaterId=3&seite=2&groesse=25');
    });
});

describe('formatiereBetrag', () => {
    it('zeigt Beträge mit zwei Nachkommastellen im deutschen Format', () => {
        expect(formatiereBetrag(12345.6)).toBe('12.345,60');
        expect(formatiereBetrag(0)).toBe('0,00');
    });
});

describe('meldungAusFehlertext', () => {
    it('nimmt die Meldung aus der JSON-Antwort', () => {
        expect(meldungAusFehlertext('{"message":"Name fehlt."}', 'Ersatz', () => 'kein JSON')).toBe('Name fehlt.');
    });

    it('nimmt den Ersatztext, wenn das JSON keine Meldung hat', () => {
        expect(meldungAusFehlertext('{}', 'Ersatz', () => 'kein JSON')).toBe('Ersatz');
        expect(meldungAusFehlertext('{"message":""}', 'Ersatz', () => 'kein JSON')).toBe('Ersatz');
    });

    it('nimmt den Text für Nicht-JSON, auch bei null', () => {
        expect(meldungAusFehlertext('Serverfehler', 'Ersatz', text => `Fehler: ${text}`)).toBe('Fehler: Serverfehler');
        expect(meldungAusFehlertext('null', 'Ersatz', () => 'kein JSON')).toBe('kein JSON');
    });
});

describe('trefferText', () => {
    it('nimmt bei genau einem Treffer die Einzahl', () => {
        expect(trefferText(1, 'Dokument', 'Dokumente')).toBe('1 Dokument gefunden');
        expect(trefferText(1, 'Auswertung', 'Auswertungen')).toBe('1 Auswertung gefunden');
    });

    it('nimmt bei null und mehreren Treffern die Mehrzahl', () => {
        expect(trefferText(0, 'Dokument', 'Dokumente')).toBe('0 Dokumente gefunden');
        expect(trefferText(12, 'Auswertung', 'Auswertungen')).toBe('12 Auswertungen gefunden');
    });
});

describe('leseFirmaReiter / leseUnterreiter', () => {
    it('nimmt bekannte Reiter aus der Adresse und fällt sonst auf den ersten zurück', () => {
        expect(leseFirmaReiter('steuerberater')).toBe('steuerberater');
        expect(leseFirmaReiter('<script>')).toBe('firma');
        expect(leseFirmaReiter(null)).toBe('firma');
        expect(leseUnterreiter('bwa')).toBe('bwa');
        expect(leseUnterreiter('quatsch')).toBe('kontakte');
    });
});
