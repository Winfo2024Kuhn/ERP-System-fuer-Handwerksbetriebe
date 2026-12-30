import { describe, expect, it } from 'vitest';
import {
    aktualisiereAnteil,
    anteileAusZuordnungen,
    anteileFuerSpeichern,
    aufNettoAnpassen,
    mitRest,
    ohneMinus,
    neuesZiel,
    zuordnungsSumme,
    zielAnzeige,
    type ProjektAnteil,
} from './zuordnungAnteile';

const fuhrpark = (prozent: number | null, betrag: number): ProjektAnteil => ({
    kostenstelleId: 3, kostenstelleName: 'Fuhrpark', prozentanteil: prozent, betrag, beschreibung: '', streckungJahre: 1,
});
const garage = (prozent: number | null, betrag: number): ProjektAnteil => ({
    projektId: 30, projektName: 'Garage Musterweg', prozentanteil: prozent, betrag, beschreibung: '',
});

describe('anteileAusZuordnungen', () => {
    it('rechnet prozentuale Anteile aus dem Netto neu', () => {
        const { anteile, absolut } = anteileAusZuordnungen([{ kostenstelleId: 3, kostenstelleName: 'Fuhrpark', prozentanteil: 100, betrag: 35.9 }], 29.51);
        expect(absolut).toBe(false);
        expect(anteile[0]).toMatchObject({ kostenstelleId: 3, prozentanteil: 100, betrag: 29.51, streckungJahre: 1 });
    });

    it('erkennt absolute Zuordnungen und behält ihren Betrag', () => {
        const { anteile, absolut } = anteileAusZuordnungen([{ projektId: 30, projektName: 'Garage', prozentanteil: null, betrag: 50 }], 200);
        expect(absolut).toBe(true);
        expect(anteile[0]).toMatchObject({ betrag: 50, prozentanteil: 25 });
    });
});

describe('ohneMinus', () => {
    it('dreht eine negativ gespeicherte Gutschrift um; ein einzelner Gegenposten behält sein Verhältnis', () => {
        const betraege = (...werte: number[]) => ohneMinus(werte.map(betrag => ({ betrag }))).map(z => z.betrag);
        expect(betraege(-120, -80)).toEqual([120, 80]);
        expect(betraege(-120, 20)).toEqual([120, -20]);
        expect(betraege(50, 30)).toEqual([50, 30]);
        expect(betraege(-10, 0)).toEqual([10, 0]);
        expect(ohneMinus([{ prozentanteil: 100 }])).toEqual([{ prozentanteil: 100 }]);
    });
});

describe('mitRest und zuordnungsSumme', () => {
    it('gibt dem letzten Eintrag den Rest auf 100 %', () => {
        const liste = mitRest([garage(60, 60), fuhrpark(10, 10)], 100);
        expect(liste[1]).toMatchObject({ prozentanteil: 40, betrag: 40 });
        expect(zuordnungsSumme(liste, 100)).toEqual({ betrag: 100, prozent: 100, rest: 0 });
    });

    it('lässt einen einzelnen Eintrag unverändert', () => {
        expect(mitRest([fuhrpark(100, 29.51)], 29.51)).toEqual([fuhrpark(100, 29.51)]);
    });
});

describe('aufNettoAnpassen', () => {
    it('rechnet prozentuale Beträge bei geändertem Netto neu', () => {
        expect(aufNettoAnpassen([fuhrpark(100, 10)], 'prozent', 29.51)[0].betrag).toBe(29.51);
    });

    it('lässt absolute Beträge stehen und rechnet nur den Prozentwert', () => {
        expect(aufNettoAnpassen([garage(null, 50)], 'absolut', 200)[0]).toMatchObject({ betrag: 50, prozentanteil: 25 });
    });
});

describe('neuesZiel', () => {
    it('gibt dem ersten Ziel 100 % und allen weiteren 0 %', () => {
        const erste = neuesZiel([], { kostenstelleId: 3, kostenstelleName: 'Fuhrpark' }, 'prozent', 29.51);
        expect(erste?.[0]).toMatchObject({ kostenstelleId: 3, prozentanteil: 100, betrag: 29.51, streckungJahre: 1 });
        const zweite = neuesZiel(erste ?? [], { projektId: 30, projektName: 'Garage' }, 'prozent', 29.51);
        expect(zweite?.[1]).toMatchObject({ projektId: 30, prozentanteil: 0, betrag: 0 });
    });

    it('nimmt dasselbe Ziel nicht doppelt auf', () => {
        expect(neuesZiel([fuhrpark(100, 1)], { kostenstelleId: 3, kostenstelleName: 'Fuhrpark' }, 'prozent', 1)).toBeNull();
    });
});

describe('aktualisiereAnteil', () => {
    it('rechnet im Prozent-Modus den Betrag mit', () => {
        expect(aktualisiereAnteil(garage(0, 0), 'prozentanteil', 25, 'prozent', 200)).toMatchObject({ prozentanteil: 25, betrag: 50 });
    });

    it('rechnet im Betrags-Modus den Prozentwert mit', () => {
        expect(aktualisiereAnteil(garage(0, 0), 'betrag', 50, 'absolut', 200)).toMatchObject({ betrag: 50, prozentanteil: 25 });
    });
});

describe('anteileFuerSpeichern', () => {
    it('schickt im Prozent-Modus nur Prozente, beim letzten den Rest', () => {
        expect(anteileFuerSpeichern([garage(60, 60), fuhrpark(10, 10)], 'prozent', 100)).toEqual([
            { projektId: 30, kostenstelleId: undefined, betrag: null, prozentanteil: 60, beschreibung: '', streckungJahre: undefined },
            { projektId: undefined, kostenstelleId: 3, betrag: null, prozentanteil: 40, beschreibung: '', streckungJahre: 1 },
        ]);
    });

    it('schickt im Betrags-Modus nur Beträge', () => {
        expect(anteileFuerSpeichern([garage(null, 50), fuhrpark(null, 0)], 'absolut', 200).map(a => [a.betrag, a.prozentanteil]))
            .toEqual([[50, null], [150, null]]);
    });
});

describe('Projektnummer und Kunde', () => {
    it('reicht Nummer und Kunde aus den gespeicherten Zuordnungen durch', () => {
        const { anteile } = anteileAusZuordnungen([{ projektId: 30, projektName: 'Garage', projektAuftragsnummer: '2026/11/09600', projektKunde: 'Max Mustermann', prozentanteil: 100 }], 100);
        expect(anteile[0]).toMatchObject({ projektAuftragsnummer: '2026/11/09600', projektKunde: 'Max Mustermann' });
    });

    it('beschriftet Projekte mit Nummer, Bauvorhaben und Kunde, Kostenstellen mit ihrem Namen', () => {
        expect(zielAnzeige({ projektId: 30, projektName: 'Garage', projektAuftragsnummer: '2026/11/09600', projektKunde: 'Max Mustermann' }))
            .toBe('2026/11/09600 – Garage (Max Mustermann)');
        expect(zielAnzeige({ projektId: 30, projektName: 'Garage', projektAuftragsnummer: null, projektKunde: null })).toBe('Garage');
        expect(zielAnzeige({ kostenstelleId: 3, kostenstelleName: 'Fuhrpark' })).toBe('Fuhrpark');
        expect(zielAnzeige({ projektId: 30 })).toBe('Projekt 30');
        expect(zielAnzeige({})).toBe('–');
    });
});
