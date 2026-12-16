import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ToastProvider } from './ui/toast';
import { BaustellenblattKnopf } from './BaustellenblattKnopf';
import { baustellenblattPfad } from '../lib/baustellenblatt';
import { POPUP_BLOCKIERT } from '../lib/popup';

function zeige(art: 'projekt' | 'anfrage', id: number) {
    return render(
        <ToastProvider>
            <BaustellenblattKnopf art={art} id={id} />
        </ToastProvider>,
    );
}

function pdfAntwort() {
    return { ok: true, blob: async () => new Blob(['%PDF-1.7'], { type: 'application/pdf' }) };
}

let tab: { location: { href: string }; close: ReturnType<typeof vi.fn>; opener: unknown };

beforeEach(() => {
    tab = { location: { href: 'about:blank' }, close: vi.fn(), opener: {} };
    vi.spyOn(window, 'open').mockReturnValue(tab as unknown as Window);
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/blatt');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
});

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('baustellenblattPfad', () => {
    it('baut den Pfad je Art', () => {
        expect(baustellenblattPfad('projekt', 12)).toBe('/api/projekte/12/baustellenblatt.pdf');
        expect(baustellenblattPfad('anfrage', 5)).toBe('/api/anfragen/5/baustellenblatt.pdf');
    });
});

describe('BaustellenblattKnopf', () => {
    it('zeigt Beschriftung und Erklärung', () => {
        zeige('projekt', 1);
        const knopf = screen.getByRole('button', { name: 'Baustellenblatt' });
        expect(knopf).toHaveAttribute('title', 'Leeres Blatt mit Kopfdaten zum Ausdrucken, für Skizzen und Notizen auf der Baustelle');
    });

    it('öffnet sofort einen Tab und zeigt dort das PDF des Projekts', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(pdfAntwort()));
        zeige('projekt', 42);

        await userEvent.click(screen.getByRole('button', { name: 'Baustellenblatt' }));

        expect(window.open).toHaveBeenCalledWith('about:blank', '_blank');
        expect(fetch).toHaveBeenCalledWith('/api/projekte/42/baustellenblatt.pdf', undefined);
        await waitFor(() => expect(tab.location.href).toBe('blob:http://localhost/blatt'));
        expect(tab.opener).toBeNull();
    });

    it('holt bei einer Anfrage den Anfrage-Pfad', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(pdfAntwort()));
        zeige('anfrage', 9);
        await userEvent.click(screen.getByRole('button', { name: 'Baustellenblatt' }));
        expect(fetch).toHaveBeenCalledWith('/api/anfragen/9/baustellenblatt.pdf', undefined);
    });

    it('sperrt den Knopf, solange das Blatt erstellt wird', async () => {
        let antworten: (wert: unknown) => void = () => {};
        vi.stubGlobal('fetch', vi.fn().mockReturnValue(new Promise(r => { antworten = r; })));
        zeige('projekt', 3);
        const knopf = screen.getByRole('button', { name: 'Baustellenblatt' });

        await userEvent.click(knopf);
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAttribute('aria-busy', 'true');
        await userEvent.click(knopf);
        expect(fetch).toHaveBeenCalledTimes(1);

        antworten(pdfAntwort());
        await waitFor(() => expect(knopf).toBeEnabled());
    });

    it('zeigt die Meldung des Servers als Fehler und schließt den leeren Tab', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
            ok: false, status: 404, json: async () => ({ message: 'Projekt nicht gefunden.' }),
        }));
        zeige('projekt', 99);
        await userEvent.click(screen.getByRole('button', { name: 'Baustellenblatt' }));

        expect(await screen.findByText('Projekt nicht gefunden.')).toBeInTheDocument();
        expect(tab.close).toHaveBeenCalled();
        expect(screen.getByRole('button', { name: 'Baustellenblatt' })).toBeEnabled();
    });

    it('nimmt den Ersatztext, wenn der Server nichts Lesbares schickt', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
            ok: false, status: 500, json: async () => { throw new Error('kein JSON'); },
        }));
        zeige('anfrage', 1);
        await userEvent.click(screen.getByRole('button', { name: 'Baustellenblatt' }));
        expect(await screen.findByText('Baustellenblatt konnte nicht erstellt werden. Bitte gleich noch einmal versuchen.')).toBeInTheDocument();
    });

    it('meldet einen blockierten Tab und fragt den Server gar nicht erst', async () => {
        vi.mocked(window.open).mockReturnValue(null);
        vi.stubGlobal('fetch', vi.fn());
        zeige('projekt', 1);
        await userEvent.click(screen.getByRole('button', { name: 'Baustellenblatt' }));
        expect(await screen.findByText(POPUP_BLOCKIERT)).toBeInTheDocument();
        expect(fetch).not.toHaveBeenCalled();
    });
});
