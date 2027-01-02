import { afterEach, describe, expect, it, vi } from 'vitest';
import type { DokumentPosition, PositionsUebersicht } from './positionen';
import { ladeZuordnung } from './zuordnungApi';

/** Startmodus und Ziele beim Öffnen des Zuordnungsfensters. Nur Dummy-Daten. */

const json = (body: unknown) => new Response(JSON.stringify(body), { status: 200 });
const HALLE = { projektId: 10, projektName: 'Halle Mustermann', prozentanteil: null, betrag: 190 };
const HINWEIS = 'Die Rechnung wurde neu ausgelesen. Eine Position ließ sich nicht sicher wiedererkennen.';

const ware = (id: number, ziel: Partial<DokumentPosition> = {}): DokumentPosition => ({
    id, positionNr: id, positionsArt: 'WARE', externeArtikelnummer: null, bezeichnung: 'Flachstahl', menge: 2, mengeneinheit: 'm', einzelpreis: 10,
    preiseinheit: null, gesamtpreisNetto: 20, projektId: null, projektName: null, kostenstelleId: null, kostenstelleName: null, ...ziel,
});

const uebersicht = (extra: Partial<PositionsUebersicht> = {}): PositionsUebersicht => ({
    geschaeftsdokumentId: 1, dokumentTyp: 'RECHNUNG', auslesbar: true, betragNetto: 190, betragBrutto: 226.1, summePositionen: 190,
    abweichung: 0, abweichungAuffaellig: false, nachPositionenAufgeteilt: false, positionen: [ware(1)], ...extra,
});

const lade = (positionen: PositionsUebersicht) => {
    vi.stubGlobal('fetch', vi.fn(async (url: string) => json(url.includes('/zuordnungen/') ? [HALLE] : { id: 1, dokumentTyp: 'RECHNUNG', betragNetto: 190 })));
    return ladeZuordnung({ id: 1, istBeleg: false }, Promise.resolve(positionen));
};

afterEach(() => vi.unstubAllGlobals());

describe('Nach dem erneuten Auslesen neu aufteilen', () => {
    it('startet nach Positionen, auch wenn keine Position mehr ein Projekt hat, und hält die gebuchten Projekte bereit', async () => {
        const geladen = await lade(uebersicht({ neuAufteilenHinweis: HINWEIS }));
        expect(geladen.modus).toBe('positionen');
        expect(geladen.anteile).toEqual([expect.objectContaining({ projektId: 10, betrag: 190 })]);
    });

    it('nimmt die Ziele der wiedererkannten Positionen dazu', async () => {
        const geladen = await lade(uebersicht({ neuAufteilenHinweis: HINWEIS, positionen: [ware(1), ware(2, { projektId: 20, projektName: 'Carport Musterfrau' })] }));
        expect(geladen.anteile.map(a => a.projektId)).toEqual([10, 20]);
    });

    it('bleibt ohne Positionen beim gespeicherten Modus', async () => {
        expect((await lade(uebersicht({ neuAufteilenHinweis: HINWEIS, positionen: [] }))).modus).toBe('absolut');
    });

    it.each([undefined, null, ''])('startet ohne Hinweis (%s) wie bisher', async (neuAufteilenHinweis) => {
        expect((await lade(uebersicht({ neuAufteilenHinweis }))).modus).toBe('absolut');
    });
});
