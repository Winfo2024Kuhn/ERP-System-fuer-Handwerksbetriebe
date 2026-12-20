import type { ReactNode } from 'react';
import { act, renderHook, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import type { Eingangsrechnung } from '../eingangsrechnung';
import { useBezahltDialog } from './useBezahltDialog';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const rechnung = { id: 11, dokumentNummer: 'ER-2026-011', lieferantName: 'Musterstahl GmbH', betragBrutto: 1190 } as Eingangsrechnung;

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

afterEach(() => vi.unstubAllGlobals());

describe('useBezahltDialog', () => {
    it('setzt den Haken mit Betrag per PUT, meldet es und lädt neu', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort({ ...rechnung, bezahlt: true }));
        vi.stubGlobal('fetch', fetchMock);
        const neuLaden = vi.fn().mockResolvedValue(undefined);
        const { result } = renderHook(() => useBezahltDialog(neuLaden), { wrapper });

        act(() => result.current.oeffnen(rechnung, 'bezahlt'));
        expect(result.current.offen?.modus).toBe('bezahlt');
        let ok = false;
        await act(async () => { ok = await result.current.speichern(1166.2); });

        expect(ok).toBe(true);
        expect(fetchMock.mock.calls[0][0]).toBe('/api/offene-posten/eingang/11/bezahlt');
        expect(fetchMock.mock.calls[0][1].method).toBe('PUT');
        expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ bezahlt: true, gezahltBrutto: 1166.2 });
        expect(neuLaden).toHaveBeenCalled();
        expect(await screen.findByText('Rechnung ER-2026-011 als bezahlt markiert (1.166,20 €).')).toBeVisible();
    });

    it('ändert den Betrag einer bezahlten Rechnung per PATCH', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(rechnung));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useBezahltDialog(vi.fn().mockResolvedValue(undefined)), { wrapper });
        act(() => result.current.oeffnen(rechnung, 'aendern'));
        await act(async () => { await result.current.speichern(1100); });
        expect(fetchMock.mock.calls[0][0]).toBe('/api/offene-posten/eingang/11/gezahlt');
        expect(fetchMock.mock.calls[0][1].method).toBe('PATCH');
        expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ gezahltBrutto: 1100 });
    });

    it('zeigt die Meldung des Servers und lässt den Dialog offen', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({ message: 'Bitte gib einen Betrag über 0 € ein.' }, 400)));
        const neuLaden = vi.fn();
        const { result } = renderHook(() => useBezahltDialog(neuLaden), { wrapper });
        act(() => result.current.oeffnen(rechnung, 'bezahlt'));
        let ok = true;
        await act(async () => { ok = await result.current.speichern(5); });
        expect(ok).toBe(false);
        expect(neuLaden).not.toHaveBeenCalled();
        expect(result.current.offen).not.toBeNull();
        expect(await screen.findByText('Bitte gib einen Betrag über 0 € ein.')).toBeVisible();
    });
});
