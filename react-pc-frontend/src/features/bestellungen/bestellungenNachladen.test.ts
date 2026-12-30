import { describe, expect, it } from 'vitest';
import type { KettenDokument } from './bestellungenListe';
import {
    gesamtJeGruppe,
    ladeStand,
    normalisiereUebersicht,
    ohneAbgelegte,
    uebersichtUrl,
    wirksameSuche,
    type UebersichtListen,
} from './bestellungenNachladen';

const HEUTE = new Date(2026, 9, 5);

interface TestKette { id: string; lieferantName: string | null; dokumente: KettenDokument[] }

function kette(id: string, datum: string | null = '2026-10-01'): TestKette {
    return {
        id, lieferantName: 'Max Mustermann GmbH',
        dokumente: [{ typ: 'ANGEBOT', dokumentNummer: id, dokumentDatum: datum, betragBrutto: null, dateiname: `${id}.pdf` }],
    };
}

function daten(teil: Partial<UebersichtListen<TestKette>> = {}): UebersichtListen<TestKette> {
    return { offeneAnfragen: [], laufendeBestellungen: [], abgeschlossen: [], ...teil };
}

describe('uebersichtUrl', () => {
    it('schickt immer die Anzahl, die Suche nur, wenn etwas drinsteht', () => {
        expect(uebersichtUrl({ anzahl: 25, suche: '' })).toBe('/api/bestellungen-uebersicht?anzahl=25');
        expect(uebersichtUrl({ anzahl: 50, suche: '   ' })).toBe('/api/bestellungen-uebersicht?anzahl=50');
        // ein Zeichen gilt wie keine Suche
        expect(uebersichtUrl({ anzahl: 25, suche: ' a ' })).toBe('/api/bestellungen-uebersicht?anzahl=25');
    });

    it('wirksameSuche trimmt und verwirft zu Kurzes', () => {
        expect(wirksameSuche('  x ')).toBe('');
        expect(wirksameSuche(' ab ')).toBe('ab');
    });

    it('kodiert den Suchbegriff und schneidet Leerzeichen ab', () => {
        const url = new URL(uebersichtUrl({ anzahl: 25, suche: ' Müller & Söhne 1.234,50 € ' }), 'http://localhost');
        expect(url.searchParams.get('suche')).toBe('Müller & Söhne 1.234,50 €');
        expect(url.searchParams.get('anzahl')).toBe('25');
    });
});

describe('normalisiereUebersicht', () => {
    it('macht aus fehlenden oder kaputten Listen leere Listen', () => {
        expect(normalisiereUebersicht(null)).toEqual(daten({ gesamt: null }));
        expect(normalisiereUebersicht({ offeneAnfragen: 'kaputt', gesamt: 3 })).toEqual(daten({ gesamt: null }));
    });

    it('übernimmt Listen und gesamt', () => {
        const gesamt = { offeneAnfragen: 1, offeneAnfragenAktuell: 1, laufendeBestellungen: 0, laufendeBestellungenAktuell: 0, abgeschlossen: 0 };
        const ergebnis = normalisiereUebersicht<TestKette>({ offeneAnfragen: [kette('a')], gesamt });
        expect(ergebnis.offeneAnfragen).toHaveLength(1);
        expect(ergebnis.gesamt).toEqual(gesamt);
    });
});

describe('gesamtJeGruppe', () => {
    it('nimmt die Zahlen vom Server', () => {
        const gesamt = { offeneAnfragen: 40, offeneAnfragenAktuell: 12, laufendeBestellungen: 140, laufendeBestellungenAktuell: 140, abgeschlossen: 3 };
        expect(gesamtJeGruppe(daten({ gesamt }), HEUTE)).toEqual(gesamt);
    });

    it('zählt selbst, wenn der Server nichts oder Unsinn schickt', () => {
        expect(gesamtJeGruppe(daten({ laufendeBestellungen: [kette('l1')] }), HEUTE).laufendeBestellungen).toBe(1);
        const d = daten({
            offeneAnfragen: [kette('neu'), kette('alt', '2025-01-01'), kette('ohne', null)],
            gesamt: { offeneAnfragen: -1, offeneAnfragenAktuell: Number.NaN } as never,
        });
        expect(gesamtJeGruppe(d, HEUTE)).toEqual({
            offeneAnfragen: 3, offeneAnfragenAktuell: 2, laufendeBestellungen: 0, laufendeBestellungenAktuell: 0, abgeschlossen: 0,
        });
    });
});

describe('ladeStand', () => {
    const aktuell = (n: number) => Array.from({ length: n }, (_, i) => kette(`a${i}`));
    const alt = (n: number) => Array.from({ length: n }, (_, i) => kette(`x${i}`, '2025-01-01'));
    const gesamt = (laufend: number, laufendAktuell: number, abgeschlossen = 0) => ({
        offeneAnfragen: 0, offeneAnfragenAktuell: 0, laufendeBestellungen: laufend, laufendeBestellungenAktuell: laufendAktuell,
        abgeschlossen,
    });

    it('einteilige Gruppen: vollständig, sobald alles geladen ist', () => {
        expect(ladeStand(daten({ abgeschlossen: aktuell(25), gesamt: gesamt(0, 0, 40) }), 'abgeschlossen', HEUTE))
            .toEqual({ geladen: 25, gesamt: 40, vollstaendig: false, alt: null });
        expect(ladeStand(daten({ abgeschlossen: aktuell(3), gesamt: gesamt(0, 0, 3) }), 'abgeschlossen', HEUTE).vollstaendig).toBe(true);
    });

    it('laufende Bestellungen: fehlt nur bei den alten etwas, ist trotzdem mehr zu laden', () => {
        const stand = ladeStand(daten({ laufendeBestellungen: [...aktuell(10), ...alt(25)], gesamt: gesamt(70, 10) }), 'laufendeBestellungen', HEUTE);
        expect(stand).toEqual({ geladen: 35, gesamt: 70, vollstaendig: false, alt: { geladen: 25, gesamt: 60 } });
    });

    it('fehlt nur bei den aktuellen etwas, ist ebenfalls mehr zu laden', () => {
        const stand = ladeStand(daten({ offeneAnfragen: [...aktuell(25), ...alt(2)], gesamt: { ...gesamt(0, 0), offeneAnfragen: 32, offeneAnfragenAktuell: 30 } }), 'offeneAnfragen', HEUTE);
        expect(stand.vollstaendig).toBe(false);
        expect(stand.alt).toEqual({ geladen: 2, gesamt: 2 });
    });

    it('ist vollständig, wenn beide Teile ganz da sind (auch ohne gesamt vom Server)', () => {
        expect(ladeStand(daten({ laufendeBestellungen: [...aktuell(3), ...alt(2)] }), 'laufendeBestellungen', HEUTE))
            .toEqual({ geladen: 5, gesamt: 5, vollstaendig: true, alt: { geladen: 2, gesamt: 2 } });
    });
});

describe('ohneAbgelegte', () => {
    const gesamt = { offeneAnfragen: 50, offeneAnfragenAktuell: 20, laufendeBestellungen: 10, laufendeBestellungenAktuell: 4, abgeschlossen: 1 };

    it('nimmt abgelegte Ketten sofort heraus und zieht die Zähler mit', () => {
        const d = daten({
            offeneAnfragen: [kette('a1'), kette('a2', '2025-01-01'), kette('a3')],
            laufendeBestellungen: [kette('l1'), kette('l2', '2025-01-01')], abgeschlossen: [kette('r1')], gesamt,
        });
        const neu = ohneAbgelegte(d, new Set(['a1', 'a2', 'l1', 'l2']), HEUTE);
        expect(neu.offeneAnfragen.map(k => k.id)).toEqual(['a3']);
        expect(neu.laufendeBestellungen).toEqual([]);
        expect(neu.abgeschlossen.map(k => k.id)).toEqual(['r1']);
        expect(neu.gesamt).toEqual({ offeneAnfragen: 48, offeneAnfragenAktuell: 19, laufendeBestellungen: 8, laufendeBestellungenAktuell: 3, abgeschlossen: 1 });
    });

    it('geht nie unter null und lässt Fremdes in Ruhe', () => {
        const d = daten({ abgeschlossen: [kette('r1')], gesamt: { ...gesamt, abgeschlossen: 0 } });
        expect(ohneAbgelegte(d, new Set(['r1']), HEUTE).gesamt?.abgeschlossen).toBe(0);
        expect(ohneAbgelegte(d, new Set(['x']), HEUTE).abgeschlossen).toHaveLength(1);
    });
});
