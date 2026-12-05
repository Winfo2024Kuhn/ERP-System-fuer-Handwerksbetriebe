import { act, renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useKostenstelleBuchungen } from './useKostenstelleBuchungen';
import { jsonAntwort, testBuchung, testFilter, testSeite } from './testDaten';
import type { BuchungenSeite } from './auswertungApi';

/** fetch, dessen Antworten der Test selbst auslöst. */
function steuerbaresFetch() {
    const offen: { url: string; antworte: (seite: BuchungenSeite | Response) => void }[] = [];
    vi.stubGlobal('fetch', vi.fn((url: string) => new Promise<Response>((loesen) => {
        offen.push({ url, antworte: (s) => loesen(s instanceof Response ? s : jsonAntwort(s)) });
    })));
    return offen;
}

beforeEach(() => vi.unstubAllGlobals());

describe('useKostenstelleBuchungen', () => {
    it('lädt die erste Seite mit den Filtern und liefert Anzahl, Summe und Lieferantennamen aller Treffer', async () => {
        const offen = steuerbaresFetch();
        const { result } = renderHook(() => useKostenstelleBuchungen(12, testFilter({ lieferant: 5 }), vi.fn()));
        expect(result.current.laedt).toBe(true);
        expect(offen[0].url).toBe('/api/kostenstellen-auswertung/12/buchungen?jahr=2026&lieferantId=5&sortierung=DATUM_AB&page=0&size=25');
        await act(async () => { offen[0].antworte(testSeite([testBuchung()], { gesamt: 140, summe: 12345.67, lieferantName: 'Muster GmbH' })); });
        expect(result.current).toMatchObject({ laedt: false, gesamt: 140, summe: 12345.67, lieferantName: 'Muster GmbH' });
        expect(result.current.eintraege).toHaveLength(1);
    });

    it('hängt beim Nachladen die nächste Seite an', async () => {
        const offen = steuerbaresFetch();
        const { result } = renderHook(() => useKostenstelleBuchungen(12, testFilter(), vi.fn()));
        await act(async () => { offen[0].antworte(testSeite([testBuchung()], { gesamt: 2 })); });
        act(() => result.current.mehrLaden());
        expect(offen[1].url).toContain('page=1&size=25');
        await act(async () => { offen[1].antworte(testSeite([testBuchung({ schluessel: 'BELEG_DIREKT-812' })], { gesamt: 2 })); });
        expect(result.current.eintraege.map(b => b.schluessel)).toEqual(['LIEFERANT_DOKUMENT-812', 'BELEG_DIREKT-812']);
    });

    it('beginnt bei geändertem Filter leer und verwirft die späte Antwort des alten Filters', async () => {
        const offen = steuerbaresFetch();
        const { result, rerender } = renderHook(({ suche }) => useKostenstelleBuchungen(12, testFilter({ suche }), vi.fn()), { initialProps: { suche: '' } });
        await act(async () => { offen[0].antworte(testSeite([testBuchung()], { gesamt: 1, summe: 300 })); });

        rerender({ suche: 'Reifen' });
        expect(result.current).toMatchObject({ eintraege: [], laedt: true, summe: 0, lieferantName: null });
        rerender({ suche: 'Reifen 205' });
        await act(async () => { offen[1].antworte(testSeite([testBuchung({ schluessel: 'ALT-1' })], { summe: 1 })); });
        expect(result.current.eintraege).toEqual([]);
        await act(async () => { offen[2].antworte(testSeite([testBuchung({ schluessel: 'NEU-1' })], { summe: 55 })); });
        expect(result.current.eintraege.map(b => b.schluessel)).toEqual(['NEU-1']);
        expect(result.current.summe).toBe(55);
    });

    it('lädt nicht neu, wenn sich nur die Suche unter zwei Zeichen ändert', async () => {
        const offen = steuerbaresFetch();
        const { rerender } = renderHook(({ suche }) => useKostenstelleBuchungen(12, testFilter({ suche }), vi.fn()), { initialProps: { suche: '' } });
        await act(async () => { offen[0].antworte(testSeite([])); });
        rerender({ suche: 'R' });
        expect(offen).toHaveLength(1);
    });

    it('meldet die Fehlermeldung des Servers und zeigt sie als Fehler-Zustand', async () => {
        const offen = steuerbaresFetch();
        const melde = vi.fn();
        const { result } = renderHook(() => useKostenstelleBuchungen(12, testFilter(), melde));
        await act(async () => { offen[0].antworte(jsonAntwort({ message: 'Diese Kostenstelle gibt es nicht mehr.' }, 404)); });
        await waitFor(() => expect(result.current.fehler).toBe('Diese Kostenstelle gibt es nicht mehr.'));
        expect(melde).toHaveBeenCalledWith('Diese Kostenstelle gibt es nicht mehr.');
    });
});
