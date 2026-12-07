import { renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { useLesefassungVorschau } from './useLesefassungVorschau';

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const xml = (name = 'rechnung-musterlieferant.xml') => new File(['<Invoice />'], name, { type: 'text/xml' });
const pdfAntwort = () => new Response('%PDF-1.4', { status: 200, headers: { 'Content-Type': 'application/pdf' } });

let erzeugt: ReturnType<typeof vi.spyOn>;
let freigegeben: ReturnType<typeof vi.spyOn>;

beforeEach(() => {
    let nr = 0;
    erzeugt = vi.spyOn(URL, 'createObjectURL').mockImplementation(() => `blob:lesefassung-${++nr}`);
    freigegeben = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
});

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('useLesefassungVorschau', () => {
    it('fragt ohne XML-Datei nichts', () => {
        const fetchMock = vi.fn();
        vi.stubGlobal('fetch', fetchMock);
        const pdf = new File(['%PDF'], 'rechnung.pdf', { type: 'application/pdf' });
        const { result, rerender } = renderHook(({ datei }) => useLesefassungVorschau(7, datei), { wrapper: huelle, initialProps: { datei: null as File | null } });
        expect(result.current).toEqual({ aktiv: false, laedt: false, url: null, fehler: null });
        rerender({ datei: pdf });
        expect(result.current.aktiv).toBe(false);
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('holt die Lesefassung der XML als PDF und gibt die Adresse beim Schließen frei', async () => {
        const fetchMock = vi.fn<(url: string, init?: RequestInit) => Promise<Response>>(async () => pdfAntwort());
        vi.stubGlobal('fetch', fetchMock);
        const datei = xml();
        const { result, unmount } = renderHook(() => useLesefassungVorschau('7', datei), { wrapper: huelle });
        expect(result.current).toMatchObject({ aktiv: true, laedt: true, url: null, fehler: null });

        await waitFor(() => expect(result.current.url).toBe('blob:lesefassung-1'));
        expect(result.current).toMatchObject({ aktiv: true, laedt: false, fehler: null });
        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('/api/lieferanten/7/dokumente/lesefassung');
        expect(init?.method).toBe('POST');
        expect((init?.body as FormData).get('datei')).toBe(datei);
        expect((erzeugt.mock.calls[0][0] as Blob).type).toBe('application/pdf');

        unmount();
        expect(freigegeben).toHaveBeenCalledWith('blob:lesefassung-1');
    });

    it('bricht bei einer neuen Datei ab, verwirft die späte Antwort und gibt die alte Adresse frei', async () => {
        const offen: { signal: AbortSignal; antworte: (r: Response) => void }[] = [];
        vi.stubGlobal('fetch', vi.fn((_url: string, init?: RequestInit) => new Promise<Response>(antworte => {
            offen.push({ signal: init!.signal!, antworte });
        })));
        const { result, rerender } = renderHook(({ datei }) => useLesefassungVorschau(7, datei), { wrapper: huelle, initialProps: { datei: xml('a.xml') as File | null } });
        rerender({ datei: xml('b.xml') });
        expect(offen[0].signal.aborted).toBe(true);
        offen[0].antworte(pdfAntwort());
        offen[1].antworte(pdfAntwort());
        await waitFor(() => expect(result.current.url).not.toBeNull());
        expect(erzeugt).toHaveBeenCalledTimes(1);
        const ersteAdresse = result.current.url;

        rerender({ datei: xml('c.xml') });
        expect(result.current).toMatchObject({ laedt: true, url: null });
        expect(freigegeben).toHaveBeenCalledWith(ersteAdresse);

        rerender({ datei: null });
        expect(offen[2].signal.aborted).toBe(true);
        expect(result.current.aktiv).toBe(false);
    });

    it('meldet die Fehlermeldung des Servers als Toast und in „fehler“', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ message: 'Die Datei ist keine lesbare E-Rechnung.' }),
            { status: 400, headers: { 'Content-Type': 'application/json' } })));
        const datei = xml();
        const { result } = renderHook(() => useLesefassungVorschau(7, datei), { wrapper: huelle });
        await waitFor(() => expect(result.current.fehler).toBe('Die Datei ist keine lesbare E-Rechnung.'));
        expect(result.current).toMatchObject({ aktiv: true, laedt: false, url: null });
        expect(await screen.findByText('Die Datei ist keine lesbare E-Rechnung.')).toBeInTheDocument();
        expect(erzeugt).not.toHaveBeenCalled();
    });
});
