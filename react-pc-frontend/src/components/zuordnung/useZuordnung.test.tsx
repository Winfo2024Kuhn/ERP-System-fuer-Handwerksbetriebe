import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useZuordnung } from './useZuordnung';

const toast = vi.hoisted(() => ({ error: vi.fn(), info: vi.fn() }));
vi.mock('../ui/toast', () => ({ useToast: () => toast }));

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

afterEach(() => { vi.unstubAllGlobals(); vi.clearAllMocks(); });

describe.each([['Beleg', true], ['Lieferanten-Dokument', false]])('Ziel hinzufügen am %s', (_, istBeleg) => {
    it('nimmt dasselbe Projekt und dieselbe Kostenstelle nur einmal und sagt das', async () => {
        vi.stubGlobal('fetch', vi.fn(async (url: string) => json(url.includes('/zuordnungen/') ? [] : { id: 1, betragNetto: 100 })));
        const { result } = renderHook(() => useZuordnung({ id: 1, istBeleg, onGespeichert: vi.fn() }));
        await waitFor(() => expect(result.current.laedt).toBe(false));
        const projekt = { projektId: 5, projektName: 'Musterhaus' };
        const kostenstelle = { kostenstelleId: 5, kostenstelleName: 'Fuhrpark' };
        act(() => result.current.zielHinzufuegen(projekt));
        act(() => result.current.zielHinzufuegen(kostenstelle));
        expect(toast.info).not.toHaveBeenCalled();
        act(() => result.current.zielHinzufuegen(projekt));
        act(() => result.current.zielHinzufuegen(kostenstelle));
        expect(result.current.anteile).toHaveLength(2);
        expect(toast.info.mock.calls).toEqual([['Musterhaus ist schon dabei.'], ['Fuhrpark ist schon dabei.']]);
    });
});

describe('Der Server lehnt die Zuordnung ab', () => {
    it.each(['Prüf die Rechnung zuerst unter Belege.', 'Prüf die Rechnung zuerst in der Kasse.'])('zeigt seinen Satz: %s', async (satz) => {
        const onGespeichert = vi.fn();
        vi.stubGlobal('fetch', vi.fn(async (url: string) => url.endsWith('/beleg-zuordnen') ? json({ error: satz }, 400) : json(url.includes('/beleg-zuordnungen/') ? [] : { id: 1, betragNetto: 100 })));
        const { result } = renderHook(() => useZuordnung({ id: 1, istBeleg: true, onGespeichert }));
        await waitFor(() => expect(result.current.laedt).toBe(false));
        act(() => result.current.zielHinzufuegen({ projektId: 5, projektName: 'Musterhaus' }));
        await act(() => result.current.speichern());
        expect(toast.error.mock.calls).toEqual([[satz]]);
        expect(onGespeichert).not.toHaveBeenCalled();
        expect(result.current.anteile).toHaveLength(1);
    });
});

describe('Rechnung neu ausgelesen: nichts raten', () => {
    const ware = (id: number, ziel: object = {}) => ({ id, positionNr: id, positionsArt: 'WARE', bezeichnung: 'Flachstahl', menge: 6, gesamtpreisNetto: 50, projektId: null, kostenstelleId: null, ...ziel });
    const HALLE = { projektId: 10, projektName: 'Halle Mustermann' };
    const HINWEIS = 'Ordne sie neu zu und speichere.';

    async function starte({ hinweis, zuordnungen = [], positionen = [ware(1), ware(2)], ausgelesen }: { hinweis?: string; zuordnungen?: unknown[]; positionen?: unknown[]; ausgelesen?: object }) {
        const uebersicht = { geschaeftsdokumentId: 1, dokumentTyp: 'RECHNUNG', auslesbar: true, nachPositionenAufgeteilt: false, positionen, neuAufteilenHinweis: hinweis };
        vi.stubGlobal('fetch', vi.fn(async (url: string) => {
            if (url.endsWith('/auslesen')) return json({ ...uebersicht, ...ausgelesen });
            if (url.endsWith('/vorschau')) return json({ ziele: [], speicherbar: false });
            if (url.includes('/positionen/')) return json(uebersicht);
            return json(url.includes('/zuordnungen/') ? zuordnungen : { id: 1, betragNetto: 100 });
        }));
        const { result } = renderHook(() => useZuordnung({ id: 1, istBeleg: false, onGespeichert: vi.fn() }));
        await waitFor(() => expect(result.current.laedt).toBe(false));
        return result;
    }

    it('gibt offenen Positionen auch beim einzigen Ziel keines, egal auf welchem Weg', async () => {
        const result = await starte({ hinweis: HINWEIS, zuordnungen: [{ ...HALLE, prozentanteil: 100, betrag: 100 }] });
        expect(result.current.modus).toBe('positionen');
        act(() => result.current.wechsleModus('prozent'));
        act(() => result.current.wechsleModus('positionen'));
        expect(result.current.positionen.anzahlOffen).toBe(2);
        act(() => result.current.entfernen(0));
        act(() => result.current.zielHinzufuegen(HALLE));
        expect(result.current.positionen.anzahlOffen).toBe(2);
    });

    it('belegt ohne Hinweis beim ersten Ziel weiter alles vor', async () => {
        const result = await starte({});
        act(() => result.current.wechsleModus('positionen'));
        act(() => result.current.zielHinzufuegen(HALLE));
        expect(result.current.positionen.anzahlOffen).toBe(0);
    });

    it('behält nach dem Auslesen im Fenster Projekte und Teilmengen und lässt Unklares trotz Vorbelegung offen', async () => {
        const teile = [{ projektId: 10, menge: 4 }, { projektId: 20, menge: 2 }];
        const result = await starte({
            positionen: [],
            ausgelesen: { neuAufteilenHinweis: HINWEIS, positionen: [ware(1, { projektId: 20 }), ware(2, { aufteilung: teile }), ware(3)] },
        });
        await act(async () => { await result.current.positionen.auslesen('p:10'); });
        expect(result.current.positionen.zuweisungen).toEqual({ 1: 'p:20' });
        expect(result.current.positionen.aufteilungen[2].map(t => [t.ziel, t.menge])).toEqual([['p:10', 4], ['p:20', 2]]);
        expect(result.current.positionen.anzahlOffen).toBe(1);
        expect(result.current.neuAufteilenHinweis).toBe(HINWEIS);
        // Die übernommenen Projekte stehen auch als Zielkarten da.
        expect(result.current.anteile.map(a => a.projektId)).toEqual([20, 10]);
    });
});
