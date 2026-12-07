import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import type { Beleg } from '../../types';
import { useBelegListe } from './useBelegListe';
import { belegSeite, beleg, stubbeBelege } from './belegTestdaten';

afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers(); });

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

const listenAbfragen = (mock: ReturnType<typeof stubbeBelege>) => mock.mock.calls
    .map(([eingabe]) => new URL(String(eingabe), 'http://localhost'))
    .filter((url) => url.pathname === '/api/buchhaltung/belege');

describe('useBelegListe', () => {
    it('lädt die erste Seite der Ansicht, die Eingang-Zahl und hängt beim Nachladen an', async () => {
        const fetchMock = stubbeBelege({
            liste: (url) => (url.searchParams.get('seite') === '1'
                ? belegSeite([beleg({ id: 51 })], 51, 1)
                : belegSeite(Array.from({ length: 50 }, (_, i) => beleg({ id: i + 1 })), 51, 0)),
            eingang: 7,
        });
        const { result } = renderHook(() => useBelegListe('eingang', ''), { wrapper: huelle });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(50));
        expect(result.current.gesamt).toBe(51);
        await waitFor(() => expect(result.current.eingangAnzahl).toBe(7));
        const erste = listenAbfragen(fetchMock)[0].searchParams;
        expect(erste.get('ansicht')).toBe('eingang');
        expect(erste.get('seite')).toBe('0');
        expect(erste.get('groesse')).toBe('50');
        expect(erste.has('suche')).toBe(false);

        act(() => result.current.mehrLaden());
        await waitFor(() => expect(result.current.eintraege).toHaveLength(51));
        expect(listenAbfragen(fetchMock).at(-1)!.searchParams.get('seite')).toBe('1');
    });

    it('springt bei anderem Reiter oder anderer Suche auf Seite 1 und fragt den Server', async () => {
        const fetchMock = stubbeBelege({ liste: () => belegSeite([beleg({ id: 1 })], 80) });
        const { result, rerender } = renderHook(({ ansicht, suche }: { ansicht: 'eingang' | 'alle'; suche: string }) => useBelegListe(ansicht, suche),
            { wrapper: huelle, initialProps: { ansicht: 'eingang', suche: '' } });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(1));
        act(() => result.current.mehrLaden());
        await waitFor(() => expect(listenAbfragen(fetchMock)).toHaveLength(2));

        rerender({ ansicht: 'alle', suche: '' });
        await waitFor(() => expect(listenAbfragen(fetchMock)).toHaveLength(3));
        expect(listenAbfragen(fetchMock)[2].searchParams.get('ansicht')).toBe('alle');
        expect(listenAbfragen(fetchMock)[2].searchParams.get('seite')).toBe('0');

        rerender({ ansicht: 'alle', suche: 'Mustermann' });
        await waitFor(() => expect(listenAbfragen(fetchMock)).toHaveLength(4));
        expect(listenAbfragen(fetchMock)[3].searchParams.get('suche')).toBe('Mustermann');
        expect(listenAbfragen(fetchMock)[3].searchParams.get('seite')).toBe('0');
    });

    it('lädt ohne Ansicht (Kassenbuch, Auswertung) keine Liste, aber die Eingang-Zahl', async () => {
        const fetchMock = stubbeBelege({ liste: () => belegSeite([]), eingang: 2 });
        const { result } = renderHook(() => useBelegListe(null, ''), { wrapper: huelle });
        await waitFor(() => expect(result.current.eingangAnzahl).toBe(2));
        expect(listenAbfragen(fetchMock)).toHaveLength(0);
        expect(result.current.laedt).toBe(false);
    });

    it('meldet fehlendes Recht als eigenen Zustand', async () => {
        stubbeBelege({ liste: () => new Response('', { status: 403 }) });
        const { result } = renderHook(() => useBelegListe('alle', ''), { wrapper: huelle });
        await waitFor(() => expect(result.current.keinRecht).toBe(true));
        expect(result.current.fehler).not.toBeNull();
    });

    it('lädt nach „aktualisieren“ die erste Seite und die Eingang-Zahl neu', async () => {
        let eingang = 3;
        const fetchMock = stubbeBelege({ liste: () => belegSeite([beleg({ id: 1 })]), eingang: () => eingang });
        const { result } = renderHook(() => useBelegListe('eingang', ''), { wrapper: huelle });
        await waitFor(() => expect(result.current.eingangAnzahl).toBe(3));
        eingang = 2;
        act(() => result.current.aktualisieren());
        await waitFor(() => expect(result.current.eingangAnzahl).toBe(2));
        expect(listenAbfragen(fetchMock)).toHaveLength(2);
    });

    it('aktualisiert bei laufender KI nur diese Belege an Ort und Stelle, angehängte Seiten bleiben', async () => {
        let status: Beleg['kiAnalyseStatus'] = 'LAEUFT';
        const seite0 = Array.from({ length: 50 }, (_, i) => beleg({ id: i + 1 }));
        const seite1 = Array.from({ length: 10 }, (_, i) => beleg({ id: 51 + i, kiAnalyseStatus: i === 4 ? 'LAEUFT' : 'DONE' }));
        const fetchMock = stubbeBelege({
            liste: (url) => (url.searchParams.get('seite') === '1' ? belegSeite(seite1, 60, 1) : belegSeite(seite0, 60, 0)),
            sonst: (url) => (url.pathname === '/api/buchhaltung/belege/55'
                ? new Response(JSON.stringify(beleg({ id: 55, kiAnalyseStatus: status })), { status: 200, headers: { 'Content-Type': 'application/json' } })
                : undefined),
        });
        const { result } = renderHook(() => useBelegListe('eingang', ''), { wrapper: huelle });
        await waitFor(() => expect(result.current.eintraege).toHaveLength(50));
        act(() => result.current.mehrLaden());
        await waitFor(() => expect(result.current.eintraege).toHaveLength(60));
        const einzelAbfragen = () => fetchMock.mock.calls.filter(([e]) => new URL(String(e), 'http://localhost').pathname === '/api/buchhaltung/belege/55').length;
        await waitFor(() => expect(einzelAbfragen()).toBe(2), { timeout: 9000 });
        expect(result.current.eintraege).toHaveLength(60);
        status = 'DONE';
        await waitFor(() => expect(result.current.eintraege.find((b) => b.id === 55)?.kiAnalyseStatus).toBe('DONE'), { timeout: 5000 });
        expect(result.current.eintraege).toHaveLength(60);
        expect(result.current.eintraege[54].id).toBe(55);
        expect(listenAbfragen(fetchMock)).toHaveLength(2);
        expect(einzelAbfragen()).toBe(3);
    }, 20000);
});
