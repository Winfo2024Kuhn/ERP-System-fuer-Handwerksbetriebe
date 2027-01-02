import { act, renderHook, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ReactNode } from 'react';
import { ToastProvider } from '../../components/ui/toast';
import { useNachkalkulation, type Nachkalkulation } from './useNachkalkulation';

const ZAHLEN: Nachkalkulation = { netto: 10_000, arbeitskosten: 2_000, material: 4_000, kundenabzuege: 0, ergebnis: 4_000 };

/** Offene Abfragen; der Test bestimmt, wann welche Antwort kommt. */
let offen: { url: string; antworten: (body: unknown, status?: number) => void }[];

beforeEach(() => {
    offen = [];
    vi.stubGlobal('fetch', vi.fn((url: string) => new Promise<Response>((loesen) => {
        offen.push({ url, antworten: (body, status = 200) => loesen(new Response(JSON.stringify(body), { status })) });
    })));
});
afterEach(() => vi.unstubAllGlobals());

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const starte = (id = 5) => renderHook(({ projekt }) => useNachkalkulation(projekt), { wrapper: huelle, initialProps: { projekt: { id } } });
const antworte = (nr: number, body: unknown, status?: number) => act(async () => { offen[nr].antworten(body, status); });

describe('useNachkalkulation', () => {
    it('lädt die Zahlen vom Server, vorher gibt es keine', async () => {
        const { result } = starte();
        expect(result.current).toEqual({ daten: null, laedt: true });
        expect(offen.map(a => a.url)).toEqual(['/api/projekte/5/nachkalkulation']);

        await antworte(0, ZAHLEN);
        expect(result.current).toEqual({ daten: ZAHLEN, laedt: false });
    });

    it('lädt genau einmal neu, sobald das Projekt neu geladen wurde, und zeigt solange die bisherigen Zahlen', async () => {
        const { result, rerender } = starte();
        await antworte(0, ZAHLEN);

        const neuGeladen = { id: 5 };
        rerender({ projekt: neuGeladen });
        rerender({ projekt: neuGeladen });
        expect(offen).toHaveLength(2);
        expect(result.current).toEqual({ daten: ZAHLEN, laedt: true });

        await antworte(1, { ...ZAHLEN, material: 5_000, kundenabzuege: 0, ergebnis: 3_000 });
        expect(result.current.daten?.ergebnis).toBe(3_000);
    });

    it('verwirft die späte Antwort einer alten Abfrage', async () => {
        const { result, rerender } = starte();
        rerender({ projekt: { id: 5 } });
        await antworte(1, { ...ZAHLEN, ergebnis: 3_000 });
        await antworte(0, ZAHLEN);
        expect(result.current.daten?.ergebnis).toBe(3_000);
    });

    it('zeigt beim Wechsel auf ein anderes Projekt nie die Zahlen des vorigen', async () => {
        const { result, rerender } = starte();
        await antworte(0, ZAHLEN);
        rerender({ projekt: { id: 6 } });
        expect(result.current).toEqual({ daten: null, laedt: true });
        expect(offen[1].url).toBe('/api/projekte/6/nachkalkulation');
    });

    it('meldet einen Fehler per Toast und zeigt dann keine veralteten Zahlen', async () => {
        const { result, rerender } = starte();
        await antworte(0, ZAHLEN);
        rerender({ projekt: { id: 5 } });
        await antworte(1, { message: 'Projekt nicht gefunden.' }, 404);
        expect(result.current).toEqual({ daten: null, laedt: false });
        expect(screen.getByText('Projekt nicht gefunden.')).toBeInTheDocument();
    });

    it('reicht null durch, wenn der Benutzer keine Rechnungen sehen darf', async () => {
        const { result } = starte();
        await antworte(0, { ...ZAHLEN, material: null, ergebnis: null });
        expect(result.current.daten).toMatchObject({ arbeitskosten: 2_000, material: null, ergebnis: null });
    });
});
