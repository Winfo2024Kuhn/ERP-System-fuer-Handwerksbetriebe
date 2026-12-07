import { act, renderHook, screen, waitFor, render } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useBelegOeffnen } from './useBelegOeffnen';
import { beleg, belegSeite, stubbeBelege } from './belegTestdaten';

afterEach(() => { vi.unstubAllGlobals(); window.history.replaceState(null, '', '/'); });

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });

describe('useBelegOeffnen', () => {
    it('öffnet einen Beleg über seine Nummer vom Server', async () => {
        stubbeBelege({ liste: () => belegSeite([]), sonst: (url) => (url.pathname === '/api/buchhaltung/belege/5' ? json(beleg({ id: 5, belegNummer: 'RE-5' })) : undefined) });
        const { result } = renderHook(() => useBelegOeffnen(), { wrapper: huelle });
        expect(result.current.offen).toBeNull();
        act(() => result.current.oeffne(5));
        await waitFor(() => expect(result.current.offen?.belegNummer).toBe('RE-5'));
        act(() => result.current.schliesse());
        expect(result.current.offen).toBeNull();
    });

    it('öffnet den Beleg aus ?belegId= einmal und nimmt den Parameter aus der Adresse', async () => {
        window.history.replaceState(null, '', '/belege-kasse?belegId=9');
        const fetchMock = stubbeBelege({ liste: () => belegSeite([]), sonst: (url) => (url.pathname === '/api/buchhaltung/belege/9' ? json(beleg({ id: 9 })) : undefined) });
        const { result } = renderHook(() => useBelegOeffnen(), { wrapper: huelle });
        await waitFor(() => expect(result.current.offen?.id).toBe(9));
        expect(window.location.search).toBe('');
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('nimmt nur belegId aus der Adresse, andere Parameter und der Anker bleiben', async () => {
        window.history.replaceState(null, '', '/belege-kasse?quelle=paket&belegId=9&jahr=2026#offen');
        stubbeBelege({ liste: () => belegSeite([]), sonst: (url) => (url.pathname === '/api/buchhaltung/belege/9' ? json(beleg({ id: 9 })) : undefined) });
        const { result } = renderHook(() => useBelegOeffnen(), { wrapper: huelle });
        await waitFor(() => expect(result.current.offen?.id).toBe(9));
        expect(window.location.pathname).toBe('/belege-kasse');
        expect(window.location.search).toBe('?quelle=paket&jahr=2026');
        expect(window.location.hash).toBe('#offen');
    });

    it('meldet einen Beleg, der sich nicht öffnen lässt, als Toast', async () => {
        stubbeBelege({ liste: () => belegSeite([]), sonst: () => json({ message: 'Beleg nicht gefunden.' }, 404) });
        function Probe() {
            const { oeffne } = useBelegOeffnen();
            return <button type="button" onClick={() => oeffne(77)}>öffnen</button>;
        }
        render(<ToastProvider><Probe /></ToastProvider>);
        act(() => screen.getByRole('button', { name: 'öffnen' }).click());
        expect(await screen.findByText('Beleg nicht gefunden.')).toBeInTheDocument();
    });
});
