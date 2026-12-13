import { act, renderHook, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useSpamAktionen } from './useSpamAktionen';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const ok = (body: unknown = {}) => new Response(JSON.stringify(body), { status: 200 });
const fehler = (status: number, message?: string) => new Response(message ? JSON.stringify({ message }) : '', { status });

function starte(antwort: (url: string) => Response | Promise<Response> = () => ok()) {
    const fetchMock = vi.fn((url: string) => Promise.resolve(antwort(url)));
    vi.stubGlobal('fetch', fetchMock);
    const ausblenden = vi.fn();
    const fertig = vi.fn();
    const hinweisWeg = vi.fn();
    const hook = renderHook(() => useSpamAktionen({ ausblenden, fertig, hinweisWeg }), { wrapper });
    return { ...hook, fetchMock, ausblenden, fertig, hinweisWeg };
}

describe('useSpamAktionen – Hinweis „Vielleicht Spam“ verwerfen', () => {
    afterEach(() => { vi.unstubAllGlobals(); });

    it('lässt die Mail in der Liste und nimmt nach Erfolg nur den Hinweis weg', async () => {
        const { result, fetchMock, ausblenden, fertig, hinweisWeg } = starte();
        await act(() => result.current.einordnen('verdachtVerwerfen', [7]));

        expect(ausblenden).not.toHaveBeenCalled();
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/7/mark-not-spam', { method: 'POST' });
        expect(hinweisWeg).toHaveBeenCalledWith([7]);
        expect(await screen.findByText('Hinweis entfernt. Die E-Mail bleibt im Posteingang.')).toBeInTheDocument();
        expect(fertig).toHaveBeenCalledWith({ freigeben: [], neuLaden: false });
    });

    it('behält den Hinweis bei einem Fehler und zeigt die Meldung des Servers', async () => {
        const { result, hinweisWeg, fertig } = starte(() => fehler(400, 'Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.'));
        await act(() => result.current.einordnen('verdachtVerwerfen', [7]));

        expect(hinweisWeg).not.toHaveBeenCalled();
        expect(await screen.findByText('Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.')).toBeInTheDocument();
        expect(fertig).toHaveBeenCalledWith({ freigeben: [], neuLaden: false });
    });

    it('nimmt bei Teilfehlern den Hinweis nur an den gelungenen Mails weg', async () => {
        const { result, hinweisWeg } = starte(url => (url.includes('/2/') ? fehler(500) : ok()));
        await act(() => result.current.einordnen('verdachtVerwerfen', [1, 2]));

        expect(hinweisWeg).toHaveBeenCalledWith([1]);
        expect(await screen.findByText('Bei 1 von 2 E-Mails konnte der Hinweis nicht entfernt werden. Bitte noch einmal versuchen.')).toBeInTheDocument();
    });
});

describe('useSpamAktionen – Einordnen', () => {
    afterEach(() => { vi.unstubAllGlobals(); });

    it('blendet sofort aus, ruft je Mail den Endpunkt und meldet den Erfolg', async () => {
        const { result, fetchMock, ausblenden, fertig } = starte();
        await act(() => result.current.einordnen('keinSpam', [4, 5]));

        expect(ausblenden).toHaveBeenCalledWith([4, 5]);
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/4/mark-not-spam', { method: 'POST' });
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/5/mark-not-spam', { method: 'POST' });
        expect(await screen.findByText('2 E-Mails liegen wieder im Posteingang.')).toBeInTheDocument();
        expect(fertig).toHaveBeenCalledWith({ freigeben: [], neuLaden: false });
    });

    it('zeigt bei einer Mail die Meldung des Servers und gibt sie zum Neuladen frei', async () => {
        const { result, fertig } = starte(() => fehler(400, 'Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.'));
        await act(() => result.current.einordnen('spam', [9]));

        expect(await screen.findByText('Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.')).toBeInTheDocument();
        expect(screen.queryByText(/als Spam markiert\./i)).toBeNull();
        expect(fertig).toHaveBeenCalledWith({ freigeben: [9], neuLaden: true });
    });

    it('meldet Teilfehler als „n von m“ und Erfolg nur für die gelungenen', async () => {
        const { result, fertig } = starte(url => (url.includes('/2/') ? fehler(500) : ok()));
        await act(() => result.current.einordnen('newsletterBestaetigen', [1, 2, 3]));

        expect(await screen.findByText('2 Newsletter bestätigt.')).toBeInTheDocument();
        expect(screen.getByText('1 von 3 Newsletter konnten nicht bestätigt werden. Bitte noch einmal versuchen.')).toBeInTheDocument();
        expect(fertig).toHaveBeenCalledWith({ freigeben: [2], neuLaden: true });
    });

    it('meldet nie „0 E-Mails …“, wenn alles scheitert, auch ohne Verbindung', async () => {
        const { result } = starte(() => Promise.reject(new TypeError('offline')));
        await act(() => result.current.einordnen('keinNewsletter', [1, 2]));

        expect(await screen.findByText('2 von 2 E-Mails konnten nicht zurück in den Posteingang gelegt werden. Bitte noch einmal versuchen.')).toBeInTheDocument();
        expect(screen.queryByText(/^0 /)).toBeNull();
    });

    it('tut bei leerer Auswahl nichts', async () => {
        const { result, fetchMock, ausblenden, fertig } = starte();
        await act(() => result.current.einordnen('spam', []));
        expect(fetchMock).not.toHaveBeenCalled();
        expect(ausblenden).not.toHaveBeenCalled();
        expect(fertig).not.toHaveBeenCalled();
    });
});

describe('useSpamAktionen – Verschieben', () => {
    afterEach(() => { vi.unstubAllGlobals(); });

    it('verschiebt alle IDs in einem Aufruf und meldet die Zahl des Servers', async () => {
        const { result, fetchMock, fertig } = starte(() => ok({ moved: 2 }));
        await act(() => result.current.verschieben('newsletter', [1, 2]));

        expect(fetchMock).toHaveBeenCalledWith('/api/emails/bulk/move-to-folder', expect.objectContaining({
            method: 'POST', body: JSON.stringify({ ids: [1, 2], targetFolder: 'newsletter' }),
        }));
        expect(await screen.findByText('2 E-Mails nach Newsletter verschoben.')).toBeInTheDocument();
        expect(fertig).toHaveBeenCalledWith({ freigeben: [1, 2], neuLaden: false });
    });

    it('sagt bei Spam als Ziel, dass zugeordnete Mails bleiben, wo sie sind, und lädt dann neu', async () => {
        const { result, fertig } = starte(() => ok({ moved: 1 }));
        await act(() => result.current.verschieben('spam', [1, 2]));
        expect(fertig).toHaveBeenCalledWith({ freigeben: [1, 2], neuLaden: true });

        expect(await screen.findByText('E-Mail nach Spam verschoben.')).toBeInTheDocument();
        expect(screen.getByText('1 von 2 E-Mails gehören zu einem Projekt, einer Anfrage oder einem Lieferanten und bleiben, wo sie sind.'))
            .toBeInTheDocument();
    });

    it('zeigt bei Ablehnung die Meldung des Servers und lädt neu', async () => {
        const { result, fertig } = starte(() => fehler(400, 'Bitte höchstens 1000 E-Mails auf einmal verschieben.'));
        await act(() => result.current.verschieben('inbox', [1]));

        expect(await screen.findByText('Bitte höchstens 1000 E-Mails auf einmal verschieben.')).toBeInTheDocument();
        expect(fertig).toHaveBeenCalledWith({ freigeben: [1], neuLaden: true });
    });
});
