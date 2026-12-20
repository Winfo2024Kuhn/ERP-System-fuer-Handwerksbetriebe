import type { ReactNode } from 'react';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { useOffeneArtikelnummern } from './useOffeneArtikelnummern';
import type { OffeneArtikelnummer } from './offeneArtikelnummern';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider><ConfirmProvider>{children}</ConfirmProvider></ToastProvider>;

const eintrag = (nummer: string): OffeneArtikelnummer => ({
    externeArtikelnummer: nummer, bezeichnung: `Schraube ${nummer}`, einzelpreis: 12.34, preiseinheit: null,
    mengeneinheit: 'Stk', belegnummer: 'RE-1', belegDatum: '2026-11-03', dokumentId: 1, anzahlBelege: 1, vorschlag: null,
});

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

const seite = (eintraege: OffeneArtikelnummer[], gesamt = eintraege.length) => antwort({ eintraege, gesamt, seite: 0, seitenGroesse: 25 });

afterEach(() => vi.unstubAllGlobals());

describe('useOffeneArtikelnummern', () => {
    it('lädt die erste Seite des Lieferanten', async () => {
        const fetchMock = vi.fn().mockResolvedValue(seite([eintrag('A1')], 3));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.laedt).toBe(false));
        expect(result.current.eintraege.map(e => e.externeArtikelnummer)).toEqual(['A1']);
        expect(result.current.gesamt).toBe(3);
        expect(fetchMock.mock.calls[0][0]).toBe('/api/lieferanten/7/offene-artikelnummern?seite=0&groesse=25');
    });

    it('zeigt Ladefehler als Toast und im Zustand', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({ message: 'Lieferant nicht gefunden.' }, 404)));
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.fehler).toBe('Lieferant nicht gefunden.'));
        expect(await screen.findByText('Lieferant nicht gefunden.')).toBeVisible();
    });

    it('nimmt die Zeile nach dem Zuordnen weg, meldet den Preis und lädt neu', async () => {
        let geladen = 0;
        const fetchMock = vi.fn().mockImplementation(async (url: string, init?: RequestInit) => {
            if (init?.method === 'POST') return antwort({ zugeordnet: true, preisUebernommen: true, neuerPreis: 12.34, hinweis: null });
            geladen += 1;
            return geladen === 1 ? seite([eintrag('A1'), eintrag('B2')]) : seite([eintrag('B2')]);
        });
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(2));

        let ok = false;
        await act(async () => { ok = await result.current.zuordnen(eintrag('A1'), 4); });

        expect(ok).toBe(true);
        expect(result.current.eintraege.map(e => e.externeArtikelnummer)).toEqual(['B2']);
        expect(await screen.findByText(/Zugeordnet\. Neuer Preis: 12,34/)).toBeVisible();
        await waitFor(() => expect(geladen).toBe(2));
        expect(result.current.gesamt).toBe(1);
    });

    it('lässt die Zeile stehen und zeigt den Hinweis, wenn der Server nicht zugeordnet hat', async () => {
        let geladen = 0;
        vi.stubGlobal('fetch', vi.fn().mockImplementation(async (_url: string, init?: RequestInit) => {
            if (init?.method === 'POST') {
                return antwort({ zugeordnet: false, preisUebernommen: false, neuerPreis: null, hinweis: 'Die Rechnung nennt einen Stückpreis, bitte einen passenden Artikel wählen.' });
            }
            geladen += 1;
            return seite([eintrag('A1')]);
        }));
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(1));

        let ok = false;
        await act(async () => { ok = await result.current.zuordnen(eintrag('A1'), 4); });

        expect(ok).toBe(true);
        expect(result.current.eintraege.map(e => e.externeArtikelnummer)).toEqual(['A1']);
        expect(await screen.findByText('Die Rechnung nennt einen Stückpreis, bitte einen passenden Artikel wählen.')).toBeVisible();
        expect(screen.queryByText(/^Zugeordnet/)).toBeNull();
        await waitFor(() => expect(geladen).toBe(2));
    });

    it('blendet ohne Recht auf Belege alles aus, ohne Fehler-Toast', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({}, 401)));
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.keinRecht).toBe(true));
        expect(result.current.fehler).toBeNull();
        expect(result.current.eintraege).toEqual([]);
        expect(result.current.gesamt).toBe(0);
        expect(screen.queryByRole('alert')).toBeNull();
        expect(document.querySelector('[data-pc-toasts]')?.textContent ?? '').toBe('');
    });

    it('lässt die Zeile stehen und zeigt die Meldung des Servers, wenn das Zuordnen scheitert', async () => {
        vi.stubGlobal('fetch', vi.fn().mockImplementation(async (_url: string, init?: RequestInit) =>
            init?.method === 'POST' ? antwort({ message: 'Artikel nicht gefunden.' }, 404) : seite([eintrag('A1')])));
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(1));

        let ok = true;
        await act(async () => { ok = await result.current.zuordnen(eintrag('A1'), 4); });

        expect(ok).toBe(false);
        expect(result.current.eintraege).toHaveLength(1);
        expect(result.current.sendet).toBeNull();
        expect(await screen.findByText('Artikel nicht gefunden.')).toBeVisible();
    });

    it('sperrt die Zeile während des Sendens', async () => {
        let loese: (r: Response) => void = () => {};
        vi.stubGlobal('fetch', vi.fn().mockImplementation((_url: string, init?: RequestInit) =>
            init?.method === 'POST' ? new Promise<Response>(r => { loese = r; }) : Promise.resolve(seite([eintrag('A1')]))));
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(1));

        let laufend: Promise<boolean> = Promise.resolve(false);
        act(() => { laufend = result.current.zuordnen(eintrag('A1'), 4); });
        expect(result.current.sendet).toBe('A1');
        await act(async () => {
            loese(antwort({ zugeordnet: true, preisUebernommen: false, neuerPreis: null, hinweis: null }));
            await laufend;
        });
        expect(result.current.sendet).toBeNull();
    });

    it('fragt vor dem Ignorieren nach und blendet die Nummer danach aus', async () => {
        const user = userEvent.setup();
        const fetchMock = vi.fn().mockImplementation(async (_url: string, init?: RequestInit) =>
            init?.method === 'POST' ? antwort(undefined, 204) : seite([eintrag('A1')]));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(1));

        let laufend: Promise<void> = Promise.resolve();
        act(() => { laufend = result.current.ignorieren(eintrag('A1')); });
        expect(await screen.findByText('Diese Artikelnummer ausblenden? Sie wird bei diesem Lieferanten nicht mehr angezeigt. Das lässt sich nicht rückgängig machen.')).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Ausblenden' }));
        await act(async () => { await laufend; });

        expect(result.current.eintraege).toHaveLength(0);
        const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
        expect(post?.[0]).toBe('/api/lieferanten/7/offene-artikelnummern/ignorieren');
    });

    it('schickt nichts, wenn die Rückfrage abgebrochen wird', async () => {
        const user = userEvent.setup();
        const fetchMock = vi.fn().mockResolvedValue(seite([eintrag('A1')]));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useOffeneArtikelnummern(7), { wrapper });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(1));

        let laufend: Promise<void> = Promise.resolve();
        act(() => { laufend = result.current.ignorieren(eintrag('A1')); });
        await user.click(await screen.findByRole('button', { name: 'Abbrechen' }));
        await act(async () => { await laufend; });

        expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false);
        expect(result.current.eintraege).toHaveLength(1);
    });
});
