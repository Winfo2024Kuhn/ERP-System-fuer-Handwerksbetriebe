/** Dummy-Daten für die Tests der Werkstoffzeugnisse (nur Fantasienamen). */
import type { PositionRef, ProjektZeugnis, Teil, Zeile, Zeugnis, Zuordnung } from './zeugnisTypen';

export const positionRef = (extra: Partial<PositionRef> = {}): PositionRef => ({
    positionId: 31, dokumentId: 11, dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-2026-100', positionNr: 1,
    bezeichnung: 'Flachstahl 50x5', artikelnummer: 'FL-505', werkstoff: 'S235JR', abmessung: '50 x 5', charge: '123456', menge: 12, einheit: 'Stk', ...extra,
});

export const zuordnung = (extra: Partial<Zuordnung> = {}): Zuordnung => ({
    stand: 'OFFEN', herkunft: null, von: null, am: null, positionen: [], vorschlaege: [], ...extra,
});

export const zeile = (extra: Partial<Zeile> = {}): Zeile => ({
    id: 101, bezeichnung: 'Flachstahl 50x5', werkstoff: 'S235JR', charge: '123456', abmessung: '50 x 5',
    artikelnummer: null, menge: 12, einheit: 'Stk', vonHand: false, platzhalter: false, zuordnung: zuordnung(), ...extra,
});

export const teil = (extra: Partial<Teil> = {}): Teil => ({
    id: 1, nr: 1, seiten: '1', bezeichnung: 'Flachstahl S235JR', art: '3.1', unsicher: false,
    pdfUrl: '/api/werkstoffzeugnisse/teile/1/pdf', zeilen: [zeile()], ...extra,
});

export const zeugnis = (extra: Partial<Zeugnis> = {}): Zeugnis => ({
    dokumentId: 42, version: 3, seitenGesamt: 4, stand: 'AUFGETEILT', vonHand: false, bearbeitetVon: null, bearbeitetAm: null,
    aufteilbar: true, nichtAufteilbarGrund: null, offeneSeiten: [], originalUrl: '/api/werkstoffzeugnisse/42/pdf', darfBearbeiten: true,
    teile: [teil(), teil({ id: 2, nr: 2, seiten: '2-3', bezeichnung: 'Rundstahl S355J2', pdfUrl: '/api/werkstoffzeugnisse/teile/2/pdf', zeilen: [zeile({ id: 102, bezeichnung: 'Rundstahl 20', charge: '777', abmessung: '20' })] })],
    ...extra,
});

export const projektZeugnis = (extra: Partial<ProjektZeugnis> = {}): ProjektZeugnis => ({
    teilId: 1, dokumentId: 42, material: 'Flachstahl 50x5', werkstoff: 'S235JR', charge: '123456', abmessung: '50 x 5', art: '3.1',
    lieferantId: 7, lieferantName: 'Musterstahl GmbH', lieferschein: { id: 21, nummer: 'LS-77' }, rechnung: { id: 11, nummer: 'RE-2026-100' },
    datum: '2026-11-02', vonHandHinzugefuegt: false, hinzugefuegtVon: null, hinzugefuegtAm: null, pdfUrl: '/api/werkstoffzeugnisse/teile/1/pdf', ...extra,
});
