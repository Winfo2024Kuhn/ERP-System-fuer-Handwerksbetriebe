/**
 * Dokumente eines Projekts bzw. einer Anfrage: Laden, Hochladen je Gruppe,
 * Löschen mit Rückfrage. DSGVO: nur Dummy-Daten.
 */
import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ProjektDokument } from '../../types';
import { useProjektDokumente } from './useProjektDokumente';

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn() }));
vi.mock('../ui/toast', () => ({ useToast: () => toast }));
const bestaetigen = vi.hoisted(() => vi.fn());
vi.mock('../ui/confirm-dialog', () => ({ useConfirm: () => bestaetigen }));

const dok = (teil: Partial<ProjektDokument>) => ({
    id: 1, originalDateiname: 'Aufmass.pdf', url: '/api/dokumente/1', dokumentGruppe: 'DIVERSE_DOKUMENTE', ...teil,
}) as ProjektDokument;

const json = (daten: unknown, ok = true) => Promise.resolve({ ok, status: ok ? 200 : 500, json: () => Promise.resolve(daten) } as Response);

let fetchMock: ReturnType<typeof vi.fn>;
beforeEach(() => {
    vi.clearAllMocks();
    fetchMock = vi.fn((_url: string, init?: RequestInit) => json(init?.method ? {} : [dok({})]));
    vi.stubGlobal('fetch', fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe('useProjektDokumente', () => {
    it('lädt die Dokumente des Projekts bzw. der Anfrage', async () => {
        const { result } = renderHook(() => useProjektDokumente({ projektId: 5 }));
        expect(result.current.loading).toBe(true);
        await waitFor(() => expect(result.current.loading).toBe(false));
        expect(fetchMock).toHaveBeenCalledWith('/api/projekte/5/dokumente');
        expect(result.current.documents.map(d => d.id)).toEqual([1]);

        renderHook(() => useProjektDokumente({ anfrageId: 8 }));
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/anfragen/8/dokumente'));
    });

    it('lädt ohne Bezug nichts', () => {
        const { result } = renderHook(() => useProjektDokumente({}));
        expect(result.current.loading).toBe(false);
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('lädt Dateien in die Gruppe hoch, zeigt sie sofort und sperrt die Gruppe solange', async () => {
        const { result } = renderHook(() => useProjektDokumente({ projektId: 5 }));
        await waitFor(() => expect(result.current.loading).toBe(false));
        const foto = dok({ id: 2, originalDateiname: 'Foto.png', dokumentGruppe: 'BILDER' });
        // Wie der Server: danach enthält auch die Liste die neue Datei.
        fetchMock.mockImplementation((_url: string, init?: RequestInit) =>
            json(init?.method === 'POST' ? [foto] : [foto, dok({})]));

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.hochladen([new File(['a'], 'Foto.png')], 'BILDER'); });
        expect(result.current.uploadingGroups.has('BILDER')).toBe(true);
        await act(() => lauf);

        const [url, init] = fetchMock.mock.calls.find(([, i]) => (i as RequestInit | undefined)?.method === 'POST')!;
        expect(url).toBe('/api/projekte/5/dokumente?gruppe=BILDER');
        expect((init as RequestInit).body).toBeInstanceOf(FormData);
        expect(result.current.documents.map(d => d.id)).toContain(2);
        expect(result.current.uploadingGroups.has('BILDER')).toBe(false);
    });

    it('meldet einen gescheiterten Upload und schickt ohne Dateien nichts', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        const { result } = renderHook(() => useProjektDokumente({ projektId: 5 }));
        await waitFor(() => expect(result.current.loading).toBe(false));

        await act(() => result.current.hochladen([], 'BILDER'));
        expect(fetchMock).toHaveBeenCalledTimes(1);

        fetchMock.mockImplementation(() => json({}, false));
        await act(() => result.current.hochladen([new File(['a'], 'Foto.png')], 'BILDER'));
        expect(toast.error).toHaveBeenCalledWith('Fehler beim Hochladen der Dateien');
    });

    it('löscht nach Rückfrage und nimmt die Datei aus der Liste', async () => {
        const { result } = renderHook(() => useProjektDokumente({ projektId: 5 }));
        await waitFor(() => expect(result.current.loading).toBe(false));

        bestaetigen.mockResolvedValueOnce(false);
        await act(() => result.current.loeschen(result.current.documents[0]));
        expect(fetchMock.mock.calls.some(([, i]) => (i as RequestInit | undefined)?.method === 'DELETE')).toBe(false);

        bestaetigen.mockResolvedValueOnce(true);
        await act(() => result.current.loeschen(result.current.documents[0]));
        expect(bestaetigen).toHaveBeenLastCalledWith(expect.objectContaining({ variant: 'danger', message: 'Willst du "Aufmass.pdf" wirklich löschen?' }));
        expect(fetchMock).toHaveBeenCalledWith('/api/projekte/5/dokumente/1', { method: 'DELETE' });
        expect(result.current.documents).toEqual([]);
        expect(result.current.deletingIds.size).toBe(0);
    });

    it('sagt vor dem Löschen, dass aufgehobene Stände mitgelöscht werden', async () => {
        fetchMock.mockImplementation(() => json([dok({ originalDateiname: 'Tor.sza', staendeAktiv: true })]));
        const { result } = renderHook(() => useProjektDokumente({ projektId: 5 }));
        await waitFor(() => expect(result.current.loading).toBe(false));
        bestaetigen.mockResolvedValueOnce(false);
        await act(() => result.current.loeschen(result.current.documents[0]));
        expect(bestaetigen).toHaveBeenLastCalledWith(expect.objectContaining({ message: expect.stringContaining('Die aufgehobenen früheren Stände werden mitgelöscht.') }));
    });

    it('meldet einen gescheiterten Löschversuch und behält die Datei', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        const { result } = renderHook(() => useProjektDokumente({ anfrageId: 8 }));
        await waitFor(() => expect(result.current.loading).toBe(false));
        bestaetigen.mockResolvedValueOnce(true);
        fetchMock.mockImplementation(() => json({}, false));

        await act(() => result.current.loeschen(result.current.documents[0]));
        expect(fetchMock).toHaveBeenCalledWith('/api/anfragen/8/dokumente/1', { method: 'DELETE' });
        expect(toast.error).toHaveBeenCalledWith('Fehler beim Löschen der Datei');
        expect(result.current.documents).toHaveLength(1);
    });

    it('zeigt beim Löschen die Meldung des Servers, z. B. wenn gerade Stände gesichert werden', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        const { result } = renderHook(() => useProjektDokumente({ projektId: 5 }));
        await waitFor(() => expect(result.current.loading).toBe(false));
        bestaetigen.mockResolvedValueOnce(true);
        fetchMock.mockImplementation(() => json({ message: 'Die Stände werden gerade gesichert. Versuch es gleich noch einmal.' }, false));

        await act(() => result.current.loeschen(result.current.documents[0]));
        expect(toast.error).toHaveBeenCalledWith('Die Stände werden gerade gesichert. Versuch es gleich noch einmal.');
        expect(result.current.documents).toHaveLength(1);
        expect(result.current.deletingIds.size).toBe(0);
    });

    it('meldet einen Ladefehler, zeigt den Fehlerzustand und lädt auf Wunsch neu', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        fetchMock.mockImplementationOnce(() => json({}, false));
        const { result } = renderHook(() => useProjektDokumente({ projektId: 5 }));
        await waitFor(() => expect(result.current.loading).toBe(false));
        expect(result.current.fehler).toBe(true);
        expect(toast.error).toHaveBeenCalledWith('Dokumente konnten nicht geladen werden.');

        await act(() => result.current.neuLaden());
        expect(result.current.fehler).toBe(false);
        expect(result.current.documents.map(d => d.id)).toEqual([1]);
    });
});
