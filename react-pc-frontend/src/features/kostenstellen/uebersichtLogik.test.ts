import { describe, expect, it } from 'vitest';
import { anteilProzent, artZaehler, filtereNachArt, filtereNachSuche, sortiere, summiere } from './uebersichtLogik';
import type { KostenstelleAuswertung } from './kostenstellenTypen';

const ks = (teil: Partial<KostenstelleAuswertung>): KostenstelleAuswertung => ({
    id: 1, bezeichnung: 'Werkstatt', typ: 'GEMEINKOSTEN', beschreibung: null, istFixkosten: true, istInvestition: false,
    summeDiesesJahr: 0, summeVorjahr: 0, anzahlDiesesJahr: 0, ...teil,
});

const fuhrpark = ks({ id: 1, bezeichnung: 'Fuhrpark', beschreibung: 'Reifen und Sprit', summeDiesesJahr: 500, summeVorjahr: 100 });
const lager = ks({ id: 2, bezeichnung: 'Musterlager', typ: 'LAGER', summeDiesesJahr: 900, summeVorjahr: 950 });
const aerger = ks({ id: 3, bezeichnung: 'Ärger', typ: 'SONSTIG', summeDiesesJahr: 500, summeVorjahr: 0 });
const alle = [fuhrpark, lager, aerger];

describe('filtereNachSuche', () => {
    it('findet in Name, Beschreibung und Art, ohne auf Groß- und Kleinschreibung zu achten', () => {
        expect(filtereNachSuche(alle, 'fuhr')).toEqual([fuhrpark]);
        expect(filtereNachSuche(alle, ' REIFEN ')).toEqual([fuhrpark]);
        expect(filtereNachSuche(alle, 'lager')).toEqual([lager]);
        expect(filtereNachSuche(alle, 'sonstige')).toEqual([aerger]);
    });

    it('gibt bei leerer Suche alles zurück', () => {
        expect(filtereNachSuche(alle, '  ')).toEqual(alle);
    });
});

describe('artZaehler', () => {
    it('zählt nur Arten, die vorkommen, und stellt „Alle“ voran', () => {
        expect(artZaehler(alle)).toEqual([
            { art: 'ALLE', anzahl: 3 },
            { art: 'GEMEINKOSTEN', anzahl: 1 },
            { art: 'LAGER', anzahl: 1 },
            { art: 'SONSTIG', anzahl: 1 },
        ]);
    });

    it('liefert bei leerer Liste nur „Alle“', () => {
        expect(artZaehler([])).toEqual([{ art: 'ALLE', anzahl: 0 }]);
    });
});

describe('filtereNachArt', () => {
    it('lässt bei „Alle“ alles durch und filtert sonst auf die Art', () => {
        expect(filtereNachArt(alle, 'ALLE')).toEqual(alle);
        expect(filtereNachArt(alle, 'LAGER')).toEqual([lager]);
    });
});

describe('sortiere', () => {
    it('sortiert nach höchsten Kosten, bei Gleichstand nach Name', () => {
        expect(sortiere(alle, 'KOSTEN').map(k => k.bezeichnung)).toEqual(['Musterlager', 'Ärger', 'Fuhrpark']);
    });

    it('sortiert nach größtem Anstieg zum Vorjahr', () => {
        expect(sortiere(alle, 'ANSTIEG').map(k => k.bezeichnung)).toEqual(['Ärger', 'Fuhrpark', 'Musterlager']);
    });

    it('sortiert nach Name mit Umlauten an der richtigen Stelle und ändert die Eingabe nicht', () => {
        const kopie = [...alle];
        expect(sortiere(alle, 'NAME').map(k => k.bezeichnung)).toEqual(['Ärger', 'Fuhrpark', 'Musterlager']);
        expect(alle).toEqual(kopie);
    });
});

describe('summiere', () => {
    it('addiert Kosten und Vorjahr und rundet auf Cent', () => {
        expect(summiere([ks({ summeDiesesJahr: 0.1, summeVorjahr: 1 }), ks({ summeDiesesJahr: 0.2, summeVorjahr: 2 })]))
            .toEqual({ summe: 0.3, vorjahr: 3 });
    });
});

describe('anteilProzent', () => {
    it('rechnet den Anteil an den Gesamtkosten', () => {
        expect(anteilProzent(250, 1000)).toBe(25);
    });

    it('bleibt zwischen 0 und 100, auch bei Gutschriften oder fehlenden Gesamtkosten', () => {
        expect(anteilProzent(-50, 1000)).toBe(0);
        expect(anteilProzent(50, 0)).toBe(0);
        expect(anteilProzent(1500, 1000)).toBe(100);
    });
});
