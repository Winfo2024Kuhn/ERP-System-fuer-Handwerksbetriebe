import { act, fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { KEINE_VERBINDUNG } from '../../lib/apiFehler';
import { EmailSyncLeiste } from './EmailSyncLeiste';
import { SYNC_FEHLER } from './usePostfachSync';

const antwort = (status: string, meldung: string) => new Response(JSON.stringify({ status, meldung }));

/** Rendert die Leiste; die Antwort des Servers gibt der Test selbst frei. */
function starte() {
    let antworten!: (res: Response) => void;
    let abbrechen!: (fehler: Error) => void;
    const fetchMock = vi.fn(() => new Promise<Response>((resolve, reject) => {
        antworten = resolve;
        abbrechen = reject;
    }));
    vi.stubGlobal('fetch', fetchMock);
    const onSynchronisiert = vi.fn();
    const leiste = (rueckruf: () => void) => <ToastProvider><EmailSyncLeiste onSynchronisiert={rueckruf} /></ToastProvider>;
    const { rerender, unmount } = render(leiste(onSynchronisiert));
    return {
        fetchMock, onSynchronisiert, unmount,
        neuerRueckruf: (rueckruf: () => void) => rerender(leiste(rueckruf)),
        antworte: (res: Response) => act(async () => { antworten(res); }),
        brichAb: () => act(async () => { abbrechen(new TypeError('Failed to fetch')); }),
    };
}

const knopf = () => screen.getByRole('button', { name: 'Synchronisieren' });

describe('EmailSyncLeiste', () => {
    afterEach(() => { vi.unstubAllGlobals(); });

    it('schickt POST ohne Body, sperrt den Knopf solange und sagt den Ladezustand an', async () => {
        const { fetchMock, onSynchronisiert, antworte } = starte();
        await userEvent.click(knopf());

        expect(fetchMock).toHaveBeenCalledExactlyOnceWith('/api/emails/abrufen', { method: 'POST' });
        expect(screen.getByRole('button', { name: 'Wird synchronisiert …' })).toBeDisabled();
        expect(screen.getByTestId('sync-ansage')).toHaveTextContent('E-Mails werden synchronisiert …');
        expect(onSynchronisiert).not.toHaveBeenCalled();

        await antworte(antwort('FERTIG', 'Alles geholt.'));
        expect(knopf()).toBeEnabled();
        expect(onSynchronisiert).toHaveBeenCalledTimes(1);
    });

    it('zeigt auch bei FERTIG das Ergebnis und leert die Ansage, damit nichts doppelt vorgelesen wird', async () => {
        const { antworte } = starte();
        await userEvent.click(knopf());
        await antworte(antwort('FERTIG', 'Alles geholt.'));
        expect(screen.getByText('Alles geholt.').closest('[role="status"]')).toHaveClass('bg-emerald-50');
        expect(screen.getByTestId('sync-ansage')).toBeEmptyDOMElement();
    });

    it.each([
        ['LAEUFT', 'Dauert noch etwas.', 'status'],
        ['KEIN_POSTFACH', 'Kein Postfach da.', 'status'],
        ['AUS', 'Ist ausgeschaltet.', 'status'],
        ['FEHLER', '1 von 3 Postfächern ging nicht.', 'alert'],
    ])('zeigt bei %s die Meldung des Servers und lädt trotzdem neu', async (status, meldung, rolle) => {
        const { onSynchronisiert, antworte } = starte();
        await userEvent.click(knopf());
        await antworte(antwort(status, meldung));

        expect(screen.getByText(meldung).closest(`[role="${rolle}"]`)).not.toBeNull();
        expect(onSynchronisiert).toHaveBeenCalledTimes(1);
        expect(knopf()).toBeEnabled();
    });

    it('meldet einen Netzwerkfehler verständlich und gibt den Knopf frei', async () => {
        const { onSynchronisiert, brichAb } = starte();
        await userEvent.click(knopf());
        await brichAb();
        expect(screen.getByText(KEINE_VERBINDUNG).closest('[role="alert"]')).not.toBeNull();
        expect(onSynchronisiert).not.toHaveBeenCalled();
        expect(knopf()).toBeEnabled();
    });

    it.each([
        ['HTTP-Fehler', () => new Response('', { status: 500 })],
        ['unlesbarer Antwort', () => new Response('<html></html>')],
        ['Antwort ohne Meldung', () => new Response('{}')],
    ])('meldet bei %s einen deutschen Satz und gibt den Knopf frei', async (_fall, res) => {
        const { antworte } = starte();
        await userEvent.click(knopf());
        await antworte(res());
        expect(screen.getByText(SYNC_FEHLER)).toBeInTheDocument();
        expect(knopf()).toBeEnabled();
    });

    it('schickt bei einem Doppelklick nur eine Anfrage', () => {
        const { fetchMock } = starte();
        const ziel = knopf();
        // Beide Klicks vor dem nächsten Rendern: disabled greift da noch nicht.
        act(() => { fireEvent.click(ziel); fireEvent.click(ziel); });
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('lädt mit dem neuesten Stand der Seite neu, nicht mit dem beim Klick', async () => {
        const { onSynchronisiert, neuerRueckruf, antworte } = starte();
        await userEvent.click(knopf());
        const nachOrdnerwechsel = vi.fn();
        neuerRueckruf(nachOrdnerwechsel);
        await antworte(antwort('FERTIG', 'Alles geholt.'));
        expect(nachOrdnerwechsel).toHaveBeenCalledTimes(1);
        expect(onSynchronisiert).not.toHaveBeenCalled();
    });

    it('macht nach dem Verlassen der Seite nichts mehr', async () => {
        const { onSynchronisiert, unmount, antworte } = starte();
        await userEvent.click(knopf());
        unmount();
        await antworte(antwort('FEHLER', '1 von 3 Postfächern ging nicht.'));
        expect(onSynchronisiert).not.toHaveBeenCalled();
    });

    it('erklärt den Knopf im Info-Button', async () => {
        starte();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Synchronisierung' }));
        const info = await screen.findByRole('dialog', { name: 'Synchronisierung' });
        expect(info).toHaveTextContent('Das Programm fragt deine E-Mail-Postfächer sofort nach neuen Nachrichten. Automatisch passiert das ungefähr jede Minute.');
        expect(info).toHaveTextContent('Auf dem Mail-Server wird dabei nichts gelöscht.');
    });
});
