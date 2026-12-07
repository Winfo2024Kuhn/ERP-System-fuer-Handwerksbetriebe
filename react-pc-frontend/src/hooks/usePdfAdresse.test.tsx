import { renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { usePdfAdresse } from './usePdfAdresse';

let zaehler = 0;
const erzeugt: Blob[] = [];
const freigegeben: string[] = [];

beforeEach(() => {
    zaehler = 0;
    erzeugt.length = 0;
    freigegeben.length = 0;
    URL.createObjectURL = vi.fn((blob: Blob) => { erzeugt.push(blob); return `blob:http://localhost/${++zaehler}`; });
    URL.revokeObjectURL = vi.fn((url: string) => { freigegeben.push(url); });
    global.fetch = vi.fn((url: string) => Promise.resolve(url.endsWith('/fehlt')
        ? { ok: false, status: 404 }
        : { ok: true, status: 200, blob: () => Promise.resolve(new Blob(['%PDF-server'])) })) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const pdf = (name: string) => new File(['%PDF'], name, { type: 'application/pdf' });

describe('usePdfAdresse', () => {
    it('macht aus einer gewählten Datei eine Blob-Adresse und gibt sie beim Wechsel frei', async () => {
        const erste = pdf('a.pdf');
        const { result, rerender } = renderHook(({ quelle }) => usePdfAdresse(quelle), { initialProps: { quelle: erste as File | null } });
        await waitFor(() => expect(result.current.url).toBe('blob:http://localhost/1'));
        expect(erzeugt[0].type).toBe('application/pdf');
        expect(erzeugt[0].size).toBe(erste.size);

        rerender({ quelle: pdf('b.pdf') });
        await waitFor(() => expect(result.current.url).toBe('blob:http://localhost/2'));
        expect(freigegeben).toContain('blob:http://localhost/1');

        rerender({ quelle: null });
        expect(result.current.url).toBeNull();
        await waitFor(() => expect(freigegeben).toContain('blob:http://localhost/2'));
    });

    it('lädt eine Server-Adresse als Blob', async () => {
        const { result, unmount } = renderHook(() => usePdfAdresse('/api/lohnabrechnungen/5/download'));
        expect(result.current.laedt).toBe(true);
        await waitFor(() => expect(result.current.url).toBe('blob:http://localhost/1'));
        expect(global.fetch).toHaveBeenCalledWith('/api/lohnabrechnungen/5/download', expect.objectContaining({ signal: expect.any(AbortSignal) }));
        expect(result.current.laedt).toBe(false);
        // Der Server liefert den Typ nicht immer mit; ohne „application/pdf“ zeigt der Browser keine Vorschau.
        expect(erzeugt.at(-1)?.type).toBe('application/pdf');
        unmount();
        expect(freigegeben).toContain('blob:http://localhost/1');
    });

    it('meldet, wenn die Datei auf dem Server fehlt', async () => {
        const { result } = renderHook(() => usePdfAdresse('/api/lohnabrechnungen/5/fehlt'));
        await waitFor(() => expect(result.current.fehler).toBe('Die PDF konnte nicht geladen werden.'));
        expect(result.current.url).toBeNull();
    });

    it('bettet nur Adressen der eigenen Seite ein', () => {
        const { result } = renderHook(() => usePdfAdresse('https://fremd.invalid/x.pdf'));
        expect(global.fetch).not.toHaveBeenCalled();
        expect(result.current.url).toBeNull();
        expect(result.current.fehler).toBe('Die PDF konnte nicht geladen werden.');
    });
});
