import { act, renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useMitarbeiterSeite } from './useMitarbeiterSeite';

let geladen: string[];
let gesamt: number;
/** Gesamtzahl je Status-Parameter (`aktiv=true|false|fehlt`), falls ein Test sie braucht. */
let gesamtJeAktiv: Record<string, number> | null;

beforeEach(() => {
    geladen = [];
    gesamt = 57;
    gesamtJeAktiv = null;
    global.fetch = vi.fn((url: string) => {
        geladen.push(url);
        const params = new URL(url, 'http://localhost').searchParams;
        const seite = Number(params.get('seite'));
        const anzahl = gesamtJeAktiv ? gesamtJeAktiv[params.get('aktiv') ?? 'fehlt'] ?? 0 : gesamt;
        return Promise.resolve(new Response(JSON.stringify({
            eintraege: anzahl ? [{ id: seite + 1, vorname: 'Max', nachname: `Mustermann ${seite}` }] : [], gesamt: anzahl, seite, seitenGroesse: 24,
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
        expect(geladen).toEqual(['/api/mitarbeiter/seite?suche=Max&aktiv=true&seite=1&groesse=24']);
        expect(result.current).toMatchObject({ seite: 1, suche: 'Max', abteilungId: null, status: 'aktiv', gesamt: 57, fehler: null });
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
        await waitFor(() => expect(geladen.at(-1)).toBe('/api/mitarbeiter/seite?suche=Muster&aktiv=true&seite=0&groesse=24'));
    });

    it('liest Abteilung und Status aus der Adresse und schickt sie an den Server', async () => {
        const { result } = zeichne('/mitarbeiter?abteilung=2&status=nicht-aktiv&suche=must');
        await waitFor(() => expect(result.current.laedt).toBe(false));
        expect(geladen).toEqual(['/api/mitarbeiter/seite?suche=must&abteilungId=2&aktiv=false&seite=0&groesse=24']);
        expect(result.current).toMatchObject({ abteilungId: 2, status: 'nicht-aktiv', filterGesetzt: true });
    });

    it('springt bei Filterwechsel auf Seite 1, behält die Suche und setzt mit „Filter zurücksetzen“ alles auf Standard', async () => {
        const { result, ort } = zeichne('/mitarbeiter?seite=3&suche=must');
        await waitFor(() => expect(result.current.laedt).toBe(false));

        act(() => result.current.setzeFilter({ abteilungId: 2 }));
        await waitFor(() => expect(ort.aktuell).toBe('?suche=must&abteilung=2'));
        act(() => result.current.setzeFilter({ status: 'alle' }));
        await waitFor(() => expect(ort.aktuell).toBe('?suche=must&abteilung=2&status=alle'));
        await waitFor(() => expect(geladen.at(-1)).toBe('/api/mitarbeiter/seite?suche=must&abteilungId=2&seite=0&groesse=24'));

        act(() => result.current.filterZuruecksetzen());
        await waitFor(() => expect(ort.aktuell).toBe(''));
        await waitFor(() => expect(geladen.at(-1)).toBe('/api/mitarbeiter/seite?aktiv=true&seite=0&groesse=24'));
        expect(result.current.filterGesetzt).toBe(false);
    });

    it('erkennt, dass es ohne Filter keine aktiven, aber nicht aktive Mitarbeiter gibt', async () => {
        gesamtJeAktiv = { true: 0, fehlt: 3 };
        const { result } = zeichne();
        await waitFor(() => expect(result.current.nurNichtAktive).toBe(true));
        expect(geladen).toEqual([
            '/api/mitarbeiter/seite?aktiv=true&seite=0&groesse=24',
            '/api/mitarbeiter/seite?seite=0&groesse=1',
        ]);
    });

    it('meldet, solange die Prüfung auf nicht aktive läuft, damit kein falscher Leer-Zustand aufblitzt', async () => {
        let antworte: (r: Response) => void = () => {};
        global.fetch = vi.fn((url: string) => {
            geladen.push(url);
            if (url.endsWith('groesse=1')) return new Promise<Response>(fertig => { antworte = fertig; });
            return Promise.resolve(new Response(JSON.stringify({ eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 24 }), { status: 200 }));
        }) as unknown as typeof fetch;
        const { result } = zeichne();
        await waitFor(() => expect(result.current.prueftNichtAktive).toBe(true));
        expect(result.current.nurNichtAktive).toBe(false);
        await act(async () => antworte(new Response(JSON.stringify({ eintraege: [{ id: 1 }], gesamt: 1, seite: 0, seitenGroesse: 1 }), { status: 200 })));
        await waitFor(() => expect(result.current.prueftNichtAktive).toBe(false));
        expect(result.current.nurNichtAktive).toBe(true);
    });

    it('fällt still auf „keine Mitarbeiter“ zurück, wenn die Prüfung auf nicht aktive scheitert', async () => {
        global.fetch = vi.fn((url: string) => {
            geladen.push(url);
            if (url.endsWith('groesse=1')) return Promise.resolve(new Response(null, { status: 500 }));
            return Promise.resolve(new Response(JSON.stringify({ eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 24 }), { status: 200 }));
        }) as unknown as typeof fetch;
        const { result } = zeichne();
        await waitFor(() => expect(geladen).toContain('/api/mitarbeiter/seite?seite=0&groesse=1'));
        await waitFor(() => expect(result.current.prueftNichtAktive).toBe(false));
        expect(result.current).toMatchObject({ nurNichtAktive: false, fehler: null });
        expect(screen.queryByText('Mitarbeiter konnten nicht geladen werden.')).toBeNull();
    });

    it('fragt nicht nach nicht aktiven, wenn es aktive gibt oder ohnehin gefiltert wird', async () => {
        const { result } = zeichne();
        await waitFor(() => expect(result.current.laedt).toBe(false));
        gesamtJeAktiv = { false: 0 };
        const { result: gefiltert } = zeichne('/mitarbeiter?status=nicht-aktiv');
        await waitFor(() => expect(gefiltert.current.laedt).toBe(false));
        expect(geladen.some(url => url.includes('groesse=1&'))).toBe(false);
        expect(geladen.some(url => url.endsWith('groesse=1'))).toBe(false);
        expect(result.current.nurNichtAktive).toBe(false);
        expect(gefiltert.current.nurNichtAktive).toBe(false);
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
