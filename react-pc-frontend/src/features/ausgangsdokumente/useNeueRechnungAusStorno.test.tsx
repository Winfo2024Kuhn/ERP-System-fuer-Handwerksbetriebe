import { act, renderHook, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import type { EditorKontext } from '../../components/dokument/staende/standFormat';
import { useNeueRechnungAusStorno } from './useNeueRechnungAusStorno';

// Nur Dummy-Daten: Belegnummern, keine Personen.

const mitToasts = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

const antwort = (status: number, body?: unknown) =>
    new Response(body === undefined ? null : JSON.stringify(body), {
        status, headers: { 'Content-Type': 'application/json' },
    });

const STORNIERT = { id: 14 };
const ENTWURF = { id: 20, dokumentNummer: 'RE-2026-020', typ: 'RECHNUNG' };

let fetchMock: ReturnType<typeof vi.fn>;
let openMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
    fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    openMock = vi.fn(() => ({}) as Window);
    vi.spyOn(window, 'open').mockImplementation(openMock as unknown as typeof window.open);
});

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

function zeigeHook(kontext: EditorKontext = { projektId: 7 }) {
    const neuLaden = vi.fn();
    const hook = renderHook(() => useNeueRechnungAusStorno({ kontext, neuLaden }), { wrapper: mitToasts });
    return { neuLaden, ...hook };
}

describe('useNeueRechnungAusStorno', () => {
    it('legt den Entwurf an, meldet ihn, öffnet ihn im Editor und lädt die Liste neu', async () => {
        fetchMock.mockResolvedValue(antwort(200, ENTWURF));
        const { result, neuLaden } = zeigeHook();

        await act(() => result.current.anlegen(STORNIERT));

        expect(fetchMock).toHaveBeenCalledWith('/api/ausgangs-dokumente/14/neu-aus-storno', { method: 'POST' });
        expect(await screen.findByText('Neue Rechnung RE-2026-020 als Entwurf angelegt.')).toBeInTheDocument();
        expect(openMock).toHaveBeenCalledWith('/dokument-editor?projektId=7&dokumentId=20', '_blank');
        expect(neuLaden).toHaveBeenCalledTimes(1);
        expect(result.current.laeuftFuer).toBeNull();
    });

    it('bietet „Rechnung öffnen“ an, wenn der Browser den neuen Tab blockt', async () => {
        fetchMock.mockResolvedValue(antwort(200, ENTWURF));
        openMock.mockReturnValueOnce(null);
        const { result } = zeigeHook({ anfrageId: 3 });

        await act(() => result.current.anlegen(STORNIERT));

        const knopf = await screen.findByRole('button', { name: 'Rechnung öffnen' });
        await act(async () => { knopf.click(); });
        expect(openMock).toHaveBeenLastCalledWith('/dokument-editor?anfrageId=3&dokumentId=20', '_blank');
    });

    it('zeigt bei 400 die Meldung des Servers und öffnet nichts', async () => {
        fetchMock.mockResolvedValue(antwort(400, { message: 'Der Kunde ist gesperrt.' }));
        const { result, neuLaden } = zeigeHook();

        await act(() => result.current.anlegen(STORNIERT));

        expect(await screen.findByText('Der Kunde ist gesperrt.')).toBeInTheDocument();
        expect(openMock).not.toHaveBeenCalled();
        expect(neuLaden).not.toHaveBeenCalled();
    });

    it('zeigt bei 409 die Meldung und lädt die Liste neu, damit der Ersatz erscheint', async () => {
        const meldung = 'Zu dieser Rechnung gibt es schon die neue Rechnung RE-2026-020. Bitte diese öffnen.';
        fetchMock.mockResolvedValue(antwort(409, { message: meldung }));
        const { result, neuLaden } = zeigeHook();

        await act(() => result.current.anlegen(STORNIERT));

        expect(await screen.findByText(meldung)).toBeInTheDocument();
        expect(neuLaden).toHaveBeenCalledTimes(1);
        expect(openMock).not.toHaveBeenCalled();
    });

    it('nimmt bei 404 ohne lesbare Meldung den Ersatztext', async () => {
        fetchMock.mockResolvedValue(new Response('kaputt', { status: 404 }));
        const { result } = zeigeHook();

        await act(() => result.current.anlegen(STORNIERT));

        expect(await screen.findByText('Die neue Rechnung konnte nicht angelegt werden.')).toBeInTheDocument();
    });

    it('meldet, wenn der Server nicht erreichbar ist', async () => {
        fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
        const { result } = zeigeHook();

        await act(() => result.current.anlegen(STORNIERT));

        expect(await screen.findByText(/Keine Verbindung zum Server/)).toBeInTheDocument();
        expect(result.current.laeuftFuer).toBeNull();
    });

    it('sperrt Doppelklicks: ein zweiter Aufruf während des ersten sendet nichts', async () => {
        let freigeben: (r: Response) => void = () => {};
        fetchMock.mockReturnValue(new Promise<Response>(r => { freigeben = r; }));
        const { result } = zeigeHook();

        let erster: Promise<void> = Promise.resolve();
        act(() => { erster = result.current.anlegen(STORNIERT); });
        expect(result.current.laeuftFuer).toBe(14);
        await act(() => result.current.anlegen(STORNIERT));
        expect(fetchMock).toHaveBeenCalledTimes(1);

        await act(async () => { freigeben(antwort(200, ENTWURF)); await erster; });
        expect(result.current.laeuftFuer).toBeNull();
        expect(openMock).toHaveBeenCalledTimes(1);
    });
});
