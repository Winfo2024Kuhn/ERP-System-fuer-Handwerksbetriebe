/** Laden, Ein-/Ausschalten, Herunterladen und Wiederherstellen früherer Stände. DSGVO: nur Dummy-Daten. */
import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { DateiStaende } from './dateiStaende';
import { useDateiStaende } from './useDateiStaende';

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn(), schliessen: vi.fn() }));
vi.mock('../../ui/toast', () => ({ useToast: () => toast }));
const bestaetigen = vi.hoisted(() => vi.fn());
vi.mock('../../ui/confirm-dialog', () => ({ useConfirm: () => bestaetigen }));
const starteDownload = vi.hoisted(() => vi.fn());
vi.mock('../../../lib/herunterladen', () => ({ starteDownload }));

const AUS: DateiStaende = { aktiv: false, maxStaende: 5, dateigroesse: 100, zusatzSpeicherMax: 500, belegterSpeicher: 0, staende: [] };
const STAND = { id: 12, gespeichertAm: '2026-12-29T14:30:00', dateigroesse: 100, aktuell: false, anlass: 'GEAENDERT' };
const AN: DateiStaende = { ...AUS, aktiv: true, belegterSpeicher: 100, staende: [STAND] };
const PFAD = '/api/datei-staende/a%20b.xlsx';

const antwort = (daten: unknown, status = 200) => new Response(JSON.stringify(daten), { status });
let fetchMock: ReturnType<typeof vi.fn>;
const onAktiv = vi.fn();
const starte = () => renderHook(() => useDateiStaende({ dokumentId: 3, dateiname: 'a b.xlsx', anzeigeName: 'Tor.xlsx', onAktiv }));

beforeEach(() => {
    vi.clearAllMocks();
    fetchMock = vi.fn(async () => antwort(AN));
    vi.stubGlobal('fetch', fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe('useDateiStaende', () => {
    it('lädt mit kodiertem Dateinamen und meldet, ob Stände eingeschaltet sind', async () => {
        const { result } = starte();
        await waitFor(() => expect(result.current.daten).toEqual(AN));
        expect(fetchMock.mock.calls[0][0]).toBe(PFAD);
        expect(onAktiv).toHaveBeenCalledWith(3, true);
    });

    it('zeigt einen Ladefehler und lädt auf Wunsch erneut', async () => {
        fetchMock.mockImplementationOnce(async () => antwort({ message: 'Datei nicht gefunden.' }, 404));
        const { result } = starte();
        await waitFor(() => expect(result.current.fehler).toBe('Datei nicht gefunden.'));
        expect(toast.error).toHaveBeenCalledWith('Datei nicht gefunden.');
        await act(() => result.current.neuLaden());
        expect(result.current.fehler).toBeNull();
        expect(result.current.daten).toEqual(AN);
    });

    it('verwirft eine späte Antwort, wenn inzwischen neu geladen wurde', async () => {
        let spaet: (r: Response) => void = () => {};
        fetchMock.mockImplementationOnce(() => new Promise<Response>(r => { spaet = r; }));
        const { result } = starte();
        await act(() => result.current.neuLaden());
        expect(result.current.daten).toEqual(AN);
        await act(async () => { spaet(antwort(AUS)); });
        expect(result.current.daten).toEqual(AN);
    });

    it('schaltet ein, sperrt solange und übernimmt die Antwort', async () => {
        fetchMock.mockImplementation(async () => antwort(AUS));
        const { result } = starte();
        await waitFor(() => expect(result.current.daten).toEqual(AUS));
        let fertig: (r: Response) => void = () => {};
        fetchMock.mockImplementationOnce(() => new Promise<Response>(r => { fertig = r; }));
        let lauf = Promise.resolve();
        act(() => { lauf = result.current.einschalten(); });
        expect(result.current.vorgang).toEqual({ art: 'einschalten' });
        await act(async () => { fertig(antwort(AN)); await lauf; });
        expect(fetchMock).toHaveBeenLastCalledWith(PFAD, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: '{"aktiv":true}' });
        expect(result.current.daten).toEqual(AN);
        expect(result.current.vorgang).toBeNull();
        expect(onAktiv).toHaveBeenLastCalledWith(3, true);
    });

    it('schaltet erst nach Rückfrage aus', async () => {
        const { result } = starte();
        await waitFor(() => expect(result.current.daten).toEqual(AN));
        bestaetigen.mockResolvedValueOnce(false);
        await act(() => result.current.ausschalten());
        expect(fetchMock).toHaveBeenCalledTimes(1);

        bestaetigen.mockResolvedValueOnce(true);
        fetchMock.mockImplementation(async () => antwort(AUS));
        await act(() => result.current.ausschalten());
        expect(bestaetigen).toHaveBeenLastCalledWith(expect.objectContaining({ variant: 'danger' }));
        expect(fetchMock.mock.calls.at(-1)![1].body).toBe('{"aktiv":false}');
        expect(onAktiv).toHaveBeenLastCalledWith(3, false);
    });

    it('stellt nach Rückfrage wieder her', async () => {
        const { result } = starte();
        await waitFor(() => expect(result.current.daten).toEqual(AN));
        bestaetigen.mockResolvedValueOnce(true);
        await act(() => result.current.wiederherstellen(STAND));
        expect(fetchMock).toHaveBeenLastCalledWith(`${PFAD}/12/wiederherstellen`, { method: 'POST' });
        expect(toast.success).toHaveBeenCalledWith('Stand vom 29.12.2026, 14:30 Uhr wiederhergestellt.');
    });

    it('zeigt die Meldung des Servers bei 409, behält die Liste und lädt still neu', async () => {
        const { result } = starte();
        await waitFor(() => expect(result.current.daten).toEqual(AN));
        bestaetigen.mockResolvedValueOnce(true);
        fetchMock.mockImplementationOnce(async () => antwort({ message: 'Die Datei ist gerade in Excel geöffnet.' }, 409));
        fetchMock.mockImplementationOnce(async () => antwort({}, 500));
        await act(() => result.current.wiederherstellen(STAND));
        expect(toast.error).toHaveBeenCalledTimes(1);
        expect(toast.error).toHaveBeenCalledWith('Die Datei ist gerade in Excel geöffnet.', expect.anything());
        expect(result.current.daten).toEqual(AN);
        expect(result.current.fehler).toBeNull();
        expect(fetchMock).toHaveBeenCalledTimes(3);
        expect(result.current.vorgang).toBeNull();

        // Neuer Versuch: Die alte Fehlermeldung verschwindet, statt neben dem Erfolg zu stehen.
        const { schluessel } = toast.error.mock.calls[0][1];
        toast.schliessen.mockClear();
        bestaetigen.mockResolvedValueOnce(true);
        await act(() => result.current.wiederherstellen(STAND));
        expect(toast.schliessen).toHaveBeenCalledWith(schluessel);
    });

    it('lädt einen Stand herunter und meldet einen Fehler', async () => {
        vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:x', revokeObjectURL: () => {} }));
        const { result } = starte();
        await waitFor(() => expect(result.current.daten).toEqual(AN));
        fetchMock.mockImplementationOnce(async () => new Response('x', { headers: { 'Content-Disposition': 'attachment; filename="Tor (Stand 2026-12-29 14-30).xlsx"' } }));
        await act(() => result.current.herunterladen(STAND));
        expect(fetchMock.mock.calls.at(-1)![0]).toBe(`${PFAD}/12/download`);
        expect(starteDownload).toHaveBeenCalledWith('blob:x', 'Tor (Stand 2026-12-29 14-30).xlsx');

        fetchMock.mockImplementationOnce(async () => antwort({}, 404));
        await act(() => result.current.herunterladen(STAND));
        expect(toast.error).toHaveBeenCalledWith('Der Stand konnte nicht heruntergeladen werden.');
    });
});
