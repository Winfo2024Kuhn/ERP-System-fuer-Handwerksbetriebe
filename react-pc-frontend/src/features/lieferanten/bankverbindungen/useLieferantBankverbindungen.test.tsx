import type { ReactNode } from 'react';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import { leererEntwurf, type LieferantBankverbindung } from './bankverbindung';
import { useLieferantBankverbindungen } from './useLieferantBankverbindungen';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider><ConfirmProvider>{children}</ConfirmProvider></ToastProvider>;

const BANK: LieferantBankverbindung = {
    id: 1, iban: 'DE02120300000000202051', bic: null, kontoinhaber: 'Muster GmbH', bankName: null,
    bestaetigt: false, bestaetigtAm: null, bestaetigtVon: null, zuletztGesehenAm: '2026-12-18',
    quelle: 'KI', aktiv: true, standard: false, erstelltAm: '2026-12-01T08:00:00',
};

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

afterEach(() => vi.unstubAllGlobals());

describe('useLieferantBankverbindungen', () => {
    it('lädt die Liste samt Recht zum Bestätigen', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort({ eintraege: [BANK], darfBestaetigen: true }));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useLieferantBankverbindungen(7), { wrapper });
        await waitFor(() => expect(result.current.liste).toEqual([BANK]));
        expect(result.current.darfBestaetigen).toBe(true);
        expect(fetchMock.mock.calls[0][0]).toBe('/api/lieferanten/7/bankverbindungen');
    });

    it('zeigt den Fehlerzustand und einen Toast, wenn das Laden scheitert', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({ message: 'Lieferant nicht gefunden.' }, 404)));
        const { result } = renderHook(() => useLieferantBankverbindungen(7), { wrapper });
        await waitFor(() => expect(result.current.fehler).toBe(true));
        expect(await screen.findByText('Lieferant nicht gefunden.')).toBeVisible();
    });

    it('legt an und lädt danach neu, damit der Standard überall stimmt', async () => {
        const neu = { ...BANK, id: 2, quelle: 'HAND', standard: true, bestaetigt: true };
        let liste = [BANK];
        const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
            if (init?.method === 'POST') { liste = [neu, { ...BANK }]; return antwort(neu, 201); }
            return antwort({ eintraege: liste, darfBestaetigen: true });
        });
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useLieferantBankverbindungen(7), { wrapper });
        await waitFor(() => expect(result.current.liste).toBeDefined());
        let ok = false;
        await act(async () => { ok = await result.current.speichern({ ...leererEntwurf(), iban: 'DE02 1203 0000 0000 2020 51', standard: true }, null); });
        expect(ok).toBe(true);
        const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
        expect(JSON.parse(String(post?.[1]?.body))).toEqual({ iban: 'DE02120300000000202051', bic: null, kontoinhaber: null, bankName: null, standard: true });
        await waitFor(() => expect(result.current.liste?.map(b => b.id)).toEqual([2, 1]));
        expect(await screen.findByText('Bankverbindung DE02 1203 0000 0000 2020 51 gespeichert.')).toBeVisible();
    });

    it('meldet das Ändern einer Bankverbindung', async () => {
        vi.stubGlobal('fetch', vi.fn(async (_url: string, init?: RequestInit) => init?.method === 'PUT'
            ? antwort({ ...BANK, bic: 'BYLADEM1001' })
            : antwort({ eintraege: [BANK], darfBestaetigen: true })));
        const { result } = renderHook(() => useLieferantBankverbindungen(7), { wrapper });
        await waitFor(() => expect(result.current.liste).toBeDefined());
        await act(async () => { await result.current.speichern({ ...leererEntwurf(), iban: BANK.iban, bic: 'BYLADEM1001' }, 1); });
        expect(await screen.findByText('Bankverbindung DE02 1203 0000 0000 2020 51 gespeichert.')).toBeVisible();
    });

    it('bestätigt erst nach der Rückfrage zum Telefonat', async () => {
        const fetchMock = vi.fn(async (url: string, init?: RequestInit) => init?.method === 'POST'
            ? antwort({ ...BANK, bestaetigt: true, bestaetigtVon: 'Max Mustermann' })
            : antwort({ eintraege: [BANK], darfBestaetigen: true }));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useLieferantBankverbindungen(7), { wrapper });
        await waitFor(() => expect(result.current.liste).toBeDefined());

        let laeuft: Promise<void> = Promise.resolve();
        act(() => { laeuft = result.current.bestaetigen(BANK); });
        expect(await screen.findByText(/Ruf dafür die bekannte Nummer an, nicht die auf der Rechnung/)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Ja, telefonisch geprüft' }));
        await act(async () => { await laeuft; });

        expect(fetchMock.mock.calls.some(([url]) => url === '/api/lieferanten/7/bankverbindungen/1/bestaetigen')).toBe(true);
        expect(result.current.liste?.[0].bestaetigt).toBe(true);
        expect(await screen.findByText('DE02 1203 0000 0000 2020 51 bestätigt. Sie kommt jetzt in Überweisungen.')).toBeVisible();
    });

    it('warnt ohne Recht vor dem Reaktivieren einer bestätigten Verbindung, dass die Bestätigung verfällt', async () => {
        const inaktiv = { ...BANK, bestaetigt: true, aktiv: false };
        const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => init?.method === 'PATCH'
            ? antwort({ ...inaktiv, aktiv: true, bestaetigt: false })
            : antwort({ eintraege: [inaktiv], darfBestaetigen: false }));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useLieferantBankverbindungen(7), { wrapper });
        await waitFor(() => expect(result.current.liste).toBeDefined());

        let laeuft: Promise<void> = Promise.resolve();
        act(() => { laeuft = result.current.aktivSetzen(inaktiv, true); });
        expect(await screen.findByText(/Danach ist die Bankverbindung wieder nicht bestätigt und kommt erst nach erneuter Bestätigung in Überweisungen\./)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Trotzdem aktivieren' }));
        await act(async () => { await laeuft; });

        expect(fetchMock.mock.calls.filter(([, init]) => init?.method === 'PATCH')).toHaveLength(1);
        expect(await screen.findByText('DE02 1203 0000 0000 2020 51 ist wieder aktiv (nicht bestätigt).')).toBeVisible();
    });

    it('reaktiviert mit Recht ohne Rückfrage', async () => {
        const inaktiv = { ...BANK, bestaetigt: true, aktiv: false };
        const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => init?.method === 'PATCH'
            ? antwort({ ...inaktiv, aktiv: true })
            : antwort({ eintraege: [inaktiv], darfBestaetigen: true }));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useLieferantBankverbindungen(7), { wrapper });
        await waitFor(() => expect(result.current.liste).toBeDefined());
        await act(async () => { await result.current.aktivSetzen(inaktiv, true); });
        expect(fetchMock.mock.calls.filter(([, init]) => init?.method === 'PATCH')).toHaveLength(1);
        expect(screen.queryByText(/wieder nicht bestätigt/)).not.toBeInTheDocument();
        expect(await screen.findByText('DE02 1203 0000 0000 2020 51 ist wieder aktiv.')).toBeVisible();
    });

    it('deaktiviert per PATCH und bietet „Wieder aktivieren“ an', async () => {
        const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
            if (init?.method === 'PATCH') return antwort({ ...BANK, aktiv: JSON.parse(String(init.body)).aktiv });
            return antwort({ eintraege: [BANK], darfBestaetigen: false });
        });
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useLieferantBankverbindungen(7), { wrapper });
        await waitFor(() => expect(result.current.liste).toBeDefined());
        await act(async () => { await result.current.aktivSetzen(BANK, false); });
        expect(result.current.liste?.[0].aktiv).toBe(false);
        await userEvent.click(await screen.findByRole('button', { name: 'Wieder aktivieren' }));
        await waitFor(() => expect(result.current.liste?.[0].aktiv).toBe(true));
        const patches = fetchMock.mock.calls.filter(([, init]) => init?.method === 'PATCH');
        expect(patches.map(([url, init]) => [url, JSON.parse(String(init?.body))])).toEqual([
            ['/api/lieferanten/7/bankverbindungen/1/aktiv', { aktiv: false }],
            ['/api/lieferanten/7/bankverbindungen/1/aktiv', { aktiv: true }],
        ]);
    });
});
