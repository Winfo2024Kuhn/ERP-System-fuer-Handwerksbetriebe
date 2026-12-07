import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useMitarbeiterSeite } from './useMitarbeiterSeite';

let geladen: string[];
let gesamt: number;

beforeEach(() => {
    geladen = [];
    gesamt = 57;
    global.fetch = vi.fn((url: string) => {
        geladen.push(url);
        const seite = Number(new URL(url, 'http://localhost').searchParams.get('seite'));
        return Promise.resolve(new Response(JSON.stringify({
            eintraege: [{ id: seite + 1, vorname: 'Max', nachname: `Mustermann ${seite}` }], gesamt, seite, seitenGroesse: 24,
        }), { status: 200 }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

function zeichne(adresse = '/mitarbeiter') {
    const ort = { aktuell: '' };
    function Ort() { ort.aktuell = useLocation().search; return null; }
    const wrapper = ({ children }: { children: ReactNode }) => (
        <ToastProvider><MemoryRouter initialEntries={[adresse]}>{children}<Ort /></MemoryRouter></ToastProvider>
    );
    return { ...renderHook(() => useMitarbeiterSeite(), { wrapper }), ort };
}

describe('useMitarbeiterSeite', () => {
    it('lädt die Seite aus der Adresse und liefert Einträge und Gesamtzahl', async () => {
        const { result } = zeichne('/mitarbeiter?seite=2&suche=Max');
        expect(result.current.laedt).toBe(true);
        await waitFor(() => expect(result.current.laedt).toBe(false));
        expect(geladen).toEqual(['/api/mitarbeiter/seite?suche=Max&seite=1&groesse=24']);
        expect(result.current).toMatchObject({ seite: 1, suche: 'Max', gesamt: 57, fehler: null });
        expect(result.current.eintraege.map(m => m.id)).toEqual([2]);
    });

    it('blättert über die Adresse und springt bei neuer Suche auf Seite 1', async () => {
        const { result, ort } = zeichne();
        await waitFor(() => expect(result.current.laedt).toBe(false));
        act(() => result.current.setzeSeite(2));
        await waitFor(() => expect(ort.aktuell).toBe('?seite=3'));
        await waitFor(() => expect(result.current.eintraege.map(m => m.id)).toEqual([3]));

        act(() => result.current.setzeSuche('Muster'));
        await waitFor(() => expect(ort.aktuell).toBe('?suche=Muster'));
        await waitFor(() => expect(geladen.at(-1)).toBe('/api/mitarbeiter/seite?suche=Muster&seite=0&groesse=24'));
    });

    it('springt auf die letzte vorhandene Seite, wenn die gewählte nicht mehr existiert', async () => {
        gesamt = 10;
        const { result, ort } = zeichne('/mitarbeiter?seite=5');
        await waitFor(() => expect(ort.aktuell).toBe(''));
        await waitFor(() => expect(result.current.seite).toBe(0));
    });

    it('meldet einen Ladefehler als Zustand', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response(null, { status: 500 }))) as unknown as typeof fetch;
        const { result } = zeichne();
        await waitFor(() => expect(result.current.fehler).toBe('Mitarbeiter konnten nicht geladen werden.'));
        expect(result.current.eintraege).toEqual([]);
    });
});
