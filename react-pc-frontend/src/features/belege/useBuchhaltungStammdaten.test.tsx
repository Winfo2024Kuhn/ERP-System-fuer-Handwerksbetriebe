import { render, renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useBuchhaltungStammdaten } from './useBuchhaltungStammdaten';

afterEach(() => vi.unstubAllGlobals());

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

describe('useBuchhaltungStammdaten', () => {
    it('lädt aktive Sachkonten und Zahlungsarten', async () => {
        const fetchMock = vi.fn(async (url: RequestInfo | URL) => (String(url).includes('sachkonten')
            ? json([{ id: 1, nummer: '4930', bezeichnung: 'Bürobedarf' }])
            : json([{ id: 2, bezeichnung: 'Bar' }])));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useBuchhaltungStammdaten(), { wrapper: huelle });
        await waitFor(() => expect(result.current.sachkonten).toHaveLength(1));
        await waitFor(() => expect(result.current.zahlungsarten).toHaveLength(1));
        const adressen = fetchMock.mock.calls.map(([u]) => String(u));
        expect(adressen).toContain('/api/buchhaltung/sachkonten?nurAktive=true');
        expect(adressen).toContain('/api/buchhaltung/zahlungsarten?nurAktive=true');
    });

    it('meldet einen Ladefehler als Toast statt still in der Konsole', async () => {
        vi.stubGlobal('fetch', vi.fn(async (url: RequestInfo | URL) => (String(url).includes('sachkonten')
            ? json({ message: 'Sachkonten sind gerade nicht erreichbar.' }, 500)
            : json([]))));
        function Probe() {
            useBuchhaltungStammdaten();
            return null;
        }
        render(<ToastProvider><Probe /></ToastProvider>);
        expect(await screen.findByText('Sachkonten sind gerade nicht erreichbar.')).toBeInTheDocument();
    });
});
