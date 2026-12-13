import { act, renderHook, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import type { EmailItem } from './emailCenterModel';
import { useAbsenderSperren } from './useAbsenderSperren';

const wrapper = ({ children }: { children: ReactNode }) => <ConfirmProvider><ToastProvider>{children}</ToastProvider></ConfirmProvider>;
const ok = () => new Response('Absender gesperrt', { status: 200 });
const fehler = (status: number, message?: string) => new Response(message ? JSON.stringify({ message }) : '', { status });

const mail = (id: number, fromAddress: string): EmailItem => ({ id, type: 'EMAIL', direction: 'IN', subject: `Mail ${id}`, fromAddress });

function starte(antwort: (url: string) => Response = ok) {
    const fetchMock = vi.fn((url: string) => Promise.resolve(antwort(url)));
    vi.stubGlobal('fetch', fetchMock);
    const fertig = vi.fn();
    const hook = renderHook(() => useAbsenderSperren({ fertig }), { wrapper });
    return { ...hook, fetchMock, fertig };
}

/** Startet das Sperren, bestätigt die Rückfrage mit „Absender sperren“ und wartet auf das Ende. */
async function sperreMitBestaetigung(sperren: (mails: EmailItem[]) => Promise<void>, mails: EmailItem[]) {
    const user = userEvent.setup();
    let ende!: Promise<void>;
    act(() => { ende = sperren(mails); });
    const dialog = await screen.findByRole('dialog');
    await user.click(screen.getByRole('button', { name: 'Absender sperren' }));
    await act(async () => { await ende; });
    return dialog;
}

describe('useAbsenderSperren', () => {
    afterEach(() => { vi.unstubAllGlobals(); });

    it('sagt in der Rückfrage, dass nichts gelöscht wird, und meldet danach den Spam-Ordner', async () => {
        const { result, fetchMock, fertig } = starte();
        const dialog = await sperreMitBestaetigung(result.current.sperren, [mail(7, 'Max Mustermann <max@example.com>')]);

        expect(dialog).toHaveTextContent('Absender sperren?');
        expect(dialog).toHaveTextContent('Alle E-Mails von „max@example.com“ landen ab jetzt im Spam-Ordner, auch die bereits vorhandenen. '
            + 'Es wird nichts gelöscht. E-Mails, die du einem Projekt, einer Anfrage oder einem Lieferanten zugeordnet hast, bleiben, wo sie sind.');
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/7/block-sender', { method: 'POST' });
        expect(await screen.findByText('Absender gesperrt. Seine E-Mails liegen jetzt im Spam-Ordner.')).toBeInTheDocument();
        expect(fertig).toHaveBeenCalledTimes(1);
    });

    it('ist keine Gefahren-Rückfrage, weil nichts verloren geht', async () => {
        const { result } = starte();
        act(() => { void result.current.sperren([mail(7, 'max@example.com')]); });
        const knopf = await screen.findByRole('button', { name: 'Absender sperren' });
        expect(knopf.className).not.toMatch(/red-/);
    });

    it('sperrt jeden Absender nur einmal und nennt bei mehreren die Anzahl', async () => {
        const { result, fetchMock } = starte();
        const dialog = await sperreMitBestaetigung(result.current.sperren, [
            mail(1, 'max@example.com'), mail(2, 'Max Mustermann <max@example.com>'), mail(3, 'erika@example.com'),
        ]);
        expect(dialog).toHaveTextContent('Alle E-Mails dieser 2 Absender landen ab jetzt im Spam-Ordner');
        expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/emails/1/block-sender', '/api/emails/3/block-sender']);
        expect(await screen.findByText('2 Absender gesperrt. Ihre E-Mails liegen jetzt im Spam-Ordner.')).toBeInTheDocument();
    });

    it('tut bei „Abbrechen“ nichts', async () => {
        const user = userEvent.setup();
        const { result, fetchMock, fertig } = starte();
        let ende!: Promise<void>;
        act(() => { ende = result.current.sperren([mail(7, 'max@example.com')]); });
        await user.click(await screen.findByRole('button', { name: 'Abbrechen' }));
        await act(async () => { await ende; });
        expect(fetchMock).not.toHaveBeenCalled();
        expect(fertig).not.toHaveBeenCalled();
    });

    it('zeigt den Grund vom Server, wenn das Sperren scheitert', async () => {
        const { result, fertig } = starte(() => fehler(404, 'E-Mail nicht gefunden.'));
        await sperreMitBestaetigung(result.current.sperren, [mail(7, 'max@example.com')]);
        expect(await screen.findByText('E-Mail nicht gefunden.')).toBeInTheDocument();
        expect(screen.queryByText(/Absender gesperrt/)).toBeNull();
        expect(fertig).toHaveBeenCalledTimes(1);
    });

    it('meldet „n von m“, wenn ein Teil scheitert', async () => {
        const { result } = starte(url => (url.includes('/3/') ? fehler(500) : ok()));
        await sperreMitBestaetigung(result.current.sperren, [mail(1, 'max@example.com'), mail(3, 'erika@example.com')]);
        expect(await screen.findByText('1 von 2 Absendern konnte nicht gesperrt werden.')).toBeInTheDocument();
        expect(screen.getByText('Absender gesperrt. Seine E-Mails liegen jetzt im Spam-Ordner.')).toBeInTheDocument();
    });

    it('meldet ohne Verbindung, dass nicht gesperrt wurde', async () => {
        vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new TypeError('Failed to fetch'))));
        const { result } = renderHook(() => useAbsenderSperren({ fertig: vi.fn() }), { wrapper });
        await sperreMitBestaetigung(result.current.sperren, [mail(7, 'max@example.com')]);
        expect(await screen.findByText('Absender konnte nicht gesperrt werden.')).toBeInTheDocument();
    });

    it('tut ohne Auswahl nichts', async () => {
        const { result, fetchMock } = starte();
        await act(async () => { await result.current.sperren([]); });
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(fetchMock).not.toHaveBeenCalled();
    });
});
