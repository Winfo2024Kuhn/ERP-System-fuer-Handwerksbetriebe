import type { ReactNode } from 'react';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { useSammelueberweisung } from './useSammelueberweisung';
import type { VorschauPosten } from './sammelRechnung';

const starteDownload = vi.fn();
vi.mock('../../../lib/herunterladen', () => ({ starteDownload: (...args: unknown[]) => starteDownload(...args) }));

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

const posten = (id: number, teil: Partial<VorschauPosten> = {}): VorschauPosten => ({
    id, lieferantName: 'Muster GmbH', dokumentNummer: `RE-${id}`, betrag: 100, betragBrutto: 100,
    skontoBetrag: null, skontoProzent: null, skontoFrist: null, mitSkonto: false,
    iban: 'DE02120300000000202051', kontoinhaber: 'Muster GmbH', verwendungszweck: `RE-${id}`, sperrgrund: null, ...teil,
});

function vorschau(liste: VorschauPosten[]) {
    return { posten: liste, anzahl: liste.length, summe: 0, auftraggeberName: 'Mustermann Metallbau', auftraggeberIban: 'DE02120300000000202051', auftraggeberFehler: null };
}

function json(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body), headers: new Headers() } as Response;
}

let fetchMock: ReturnType<typeof vi.fn>;
let sammelAntwort: { anzahl: number; uebersprungen: number };

beforeEach(() => {
    sammelAntwort = { anzahl: 2, uebersprungen: 0 };
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:datei'), revokeObjectURL: vi.fn() }));
    fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
        const body = JSON.parse(String(init?.body ?? '{}'));
        if (url.endsWith('/vorschau')) {
            // Bis 28.12. mit Skonto, danach voller Betrag.
            const mitSkonto = body.ausfuehrungsdatum <= '2026-12-28';
            return json(vorschau([posten(1, { betrag: mitSkonto ? 98 : 100, betragBrutto: 100, skontoBetrag: 98, skontoProzent: 2 }), posten(2)]));
        }
        if (url.endsWith('/sammelueberweisung')) {
            return {
                ok: true, status: 200,
                headers: new Headers({ 'Content-Disposition': 'attachment; filename="Sammelueberweisung_2026-12-22.xml"' }),
                blob: () => Promise.resolve(new Blob(['<xml/>'])),
            } as unknown as Response;
        }
        if (url.endsWith('/bezahlt-sammel')) return json(sammelAntwort);
        return json({}, 404);
    });
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    vi.unstubAllGlobals();
    starteDownload.mockReset();
});

describe('useSammelueberweisung', () => {
    it('lädt die Übersicht, belegt die Beträge vor und rechnet die Summe', async () => {
        const { result } = renderHook(() => useSammelueberweisung([1, 2], '2026-12-22', false, vi.fn()), { wrapper });
        await waitFor(() => expect(result.current.vorschau).not.toBeNull());
        const anfrage = JSON.parse(fetchMock.mock.calls[0][1].body);
        expect(anfrage).toEqual({ ids: [1, 2], ausfuehrungsdatum: '2026-12-22' });
        expect(result.current.entwuerfe[1].text).toBe('98,00');
        expect(result.current.pruefung.summe).toBe(198);
        expect(result.current.sperrgrund).toBeNull();
    });

    it('lädt beim neuen Datum neu und behält eigene Eingaben', async () => {
        const { result } = renderHook(() => useSammelueberweisung([1, 2], '2026-12-22', false, vi.fn()), { wrapper });
        await waitFor(() => expect(result.current.vorschau).not.toBeNull());
        act(() => result.current.setzeBetrag(2, '80,00'));
        act(() => result.current.setzeDatum('2027-01-05'));
        expect(result.current.sperrgrund).toMatch(/neue Datum/);
        await waitFor(() => expect(result.current.entwuerfe[1].text).toBe('100,00'));
        expect(result.current.entwuerfe[2].text).toBe('80,00');
        expect(result.current.pruefung.summe).toBe(180);
    });

    it('lädt die Datei mit den eingetragenen Beträgen und markiert danach als bezahlt', async () => {
        const onFertig = vi.fn();
        const { result } = renderHook(() => useSammelueberweisung([1, 2], '2026-12-22', false, onFertig), { wrapper });
        await waitFor(() => expect(result.current.sperrgrund).toBeNull());
        act(() => result.current.setzeBetrag(1, '97,50'));

        await act(async () => { await result.current.herunterladen(); });
        const datei = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/sammelueberweisung'));
        expect(JSON.parse(datei?.[1].body)).toEqual({ ausfuehrungsdatum: '2026-12-22', posten: [{ id: 1, betrag: 97.5 }, { id: 2, betrag: 100 }] });
        expect(starteDownload).toHaveBeenCalledWith('blob:datei', 'Sammelueberweisung_2026-12-22.xml');
        expect(result.current.export?.dateiname).toBe('Sammelueberweisung_2026-12-22.xml');

        await act(async () => { await result.current.alsBezahltMarkieren(); });
        const bezahlt = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/bezahlt-sammel'));
        expect(JSON.parse(bezahlt?.[1].body)).toEqual({
            bezahltAm: '2026-12-22', posten: [{ id: 1, gezahltBrutto: 97.5 }, { id: 2, gezahltBrutto: 100 }],
        });
        expect(onFertig).toHaveBeenCalled();
        expect(await screen.findByText('2 Rechnungen als bezahlt markiert.')).toBeVisible();
        expect(screen.queryByText(/übersprungen/)).not.toBeInTheDocument();
    });

    it('nennt Rechnungen, die der Server beim Bezahlt-Markieren übersprungen hat', async () => {
        sammelAntwort = { anzahl: 1, uebersprungen: 1 };
        const { result } = renderHook(() => useSammelueberweisung([1, 2], '2026-12-22', false, vi.fn()), { wrapper });
        await waitFor(() => expect(result.current.sperrgrund).toBeNull());
        await act(async () => { await result.current.herunterladen(); });
        await act(async () => { await result.current.alsBezahltMarkieren(); });
        expect(await screen.findByText('1 Rechnung als bezahlt markiert.')).toBeVisible();
        expect(screen.getByText('1 übersprungen, weil sie inzwischen nicht mehr überweisbar ist.')).toBeVisible();
    });

    it('meldet einen Fehler beim Erstellen der Datei und bleibt im ersten Schritt', async () => {
        const { result } = renderHook(() => useSammelueberweisung([1, 2], '2026-12-22', false, vi.fn()), { wrapper });
        await waitFor(() => expect(result.current.sperrgrund).toBeNull());
        fetchMock.mockImplementationOnce(async () => json({ message: 'In den Firmendaten fehlt die eigene IBAN.' }, 400));
        await act(async () => { await result.current.herunterladen(); });
        expect(result.current.export).toBeNull();
        expect(await screen.findByText('In den Firmendaten fehlt die eigene IBAN.')).toBeVisible();
    });
});
