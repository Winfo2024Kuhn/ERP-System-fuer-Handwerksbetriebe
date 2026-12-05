/**
 * Vitest-Suite fuer useLeistungOrdnerWahl: Lade-Fehler der Ordner.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderHook, waitFor } from '@testing-library/react';
import { ToastProvider } from '../../ui/toast';
import { useLeistungOrdnerWahl } from './useLeistungOrdnerWahl';

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

afterEach(() => vi.unstubAllGlobals());

describe('useLeistungOrdnerWahl Ladefehler', () => {
    it('setzt den Ladefehler zurueck, sobald die Ordner beim naechsten Oeffnen laden', async () => {
        const fetchMock = vi.fn()
            .mockResolvedValueOnce(new Response('kaputt', { status: 500 }))
            .mockResolvedValueOnce(new Response(JSON.stringify([
                { id: 1, bezeichnung: 'Geländer', isLeaf: true },
            ]), { status: 200, headers: { 'Content-Type': 'application/json' } }));
        vi.stubGlobal('fetch', fetchMock);

        const { result, rerender } = renderHook(
            ({ aktiv }) => useLeistungOrdnerWahl(null, aktiv),
            { initialProps: { aktiv: true }, wrapper: huelle },
        );
        await waitFor(() => expect(result.current.ladeFehler).toBe(true));

        rerender({ aktiv: false });
        rerender({ aktiv: true });

        await waitFor(() => expect(result.current.wurzeln).toHaveLength(1));
        expect(result.current.ladeFehler).toBe(false);
    });
});
