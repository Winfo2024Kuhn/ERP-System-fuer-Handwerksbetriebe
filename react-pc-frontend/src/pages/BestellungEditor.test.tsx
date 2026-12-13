/**
 * Vitest-Suite fuer die Seite „Bedarf“ (BestellungEditor). Den Mail-Dialog
 * prueft features/bestellungen/bedarf/BestellungEmailModal.test.tsx.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import BestellungEditor from './BestellungEditor';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';

function antwort(daten: unknown) {
    return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(daten) });
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('Bedarf-Seite', () => {
    it('blendet die noch nicht fertige Bestellanfrage per E-Mail aus', async () => {
        vi.stubGlobal('fetch', vi.fn((url: string) => {
            if (url === '/api/bestellungen/offen') {
                return antwort([{ id: 1, artikelId: 10, produktname: 'Flachstahl 40x5', stueckzahl: 4, bestellt: false, lieferantId: 7, lieferantName: 'Mustermann Stahlhandel' }]);
            }
            return antwort([]);
        }));
        render(<ToastProvider><ConfirmProvider><BestellungEditor /></ConfirmProvider></ToastProvider>);

        expect(await screen.findByRole('button', { name: /PDF/ })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /^E-Mail$/ })).not.toBeInTheDocument();
    });
});

describe('Bedarf-Seite Liste', () => {
    it('zeigt je Lieferant eine Karte und setzt den Haken „Bestellt“ per PATCH, danach neu laden', async () => {
        let listenAbrufe = 0;
        const fetchMock = vi.fn((url: string) => {
            if (url === '/api/bestellungen/offen') {
                listenAbrufe += 1;
                // Das Nachladen nach dem Haken bleibt offen: Die Liste muss trotzdem stehen bleiben.
                if (listenAbrufe > 1) return new Promise<never>(() => {});
                return antwort([
                    { id: 1, artikelId: 10, produktname: 'Flachstahl 40x5', stueckzahl: 4, bestellt: false, lieferantId: 7, lieferantName: 'Mustermann Stahlhandel', projektId: 3, kilogramm: 1.5 },
                    { id: 2, artikelId: 11, produktname: 'Rundrohr 30x2', stueckzahl: 2, bestellt: false, lieferantId: 7, lieferantName: 'Mustermann Stahlhandel', projektId: 3, kilogramm: 2 },
                    { id: 3, artikelId: 12, produktname: 'Winkel 50x5', stueckzahl: 1, bestellt: false, lieferantId: 8, lieferantName: 'Ähren Metall' },
                ]);
            }
            return antwort({});
        });
        vi.stubGlobal('fetch', fetchMock);
        render(<ToastProvider><ConfirmProvider><BestellungEditor /></ConfirmProvider></ToastProvider>);

        const karten = await screen.findAllByRole('heading', { level: 3 });
        expect(karten.map(k => k.textContent)).toEqual(['Ähren Metall', 'Mustermann Stahlhandel']);
        expect(screen.getByText('2 Positionen')).toBeInTheDocument();
        expect(screen.getByText('1 Projekte')).toBeInTheDocument();
        expect(screen.getByText('3,50 kg')).toBeInTheDocument();

        fireEvent.click(screen.getByLabelText('Position Rundrohr 30x2 als bestellt markieren'));
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/bestellungen/2?bestellt=true', { method: 'PATCH' }));
        await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => url === '/api/bestellungen/offen')).toHaveLength(2));
        // still nachgeladen: die Liste bleibt stehen, kein Lade-Kreisel über allem
        expect(screen.getByRole('heading', { level: 3, name: 'Mustermann Stahlhandel' })).toBeInTheDocument();
    });

    it('zeigt den Leerzustand ohne offene Positionen', async () => {
        vi.stubGlobal('fetch', vi.fn(() => antwort([])));
        render(<ToastProvider><ConfirmProvider><BestellungEditor /></ConfirmProvider></ToastProvider>);
        expect(await screen.findByText('Keine offenen Bestellungen vorhanden.')).toBeInTheDocument();
    });
});

describe('Bedarf-Seite Fehler', () => {
    it('meldet einen gescheiterten Haken „Bestellt“ und lädt den gespeicherten Stand neu', async () => {
        const fetchMock = vi.fn((url: string) => {
            if (url === '/api/bestellungen/offen') {
                return antwort([{ id: 2, artikelId: 11, produktname: 'Rundrohr 30x2', stueckzahl: 2, bestellt: false, lieferantId: 7, lieferantName: 'Mustermann Stahlhandel' }]);
            }
            return Promise.resolve(new Response('', { status: 500 }));
        });
        vi.stubGlobal('fetch', fetchMock);
        render(<ToastProvider><ConfirmProvider><BestellungEditor /></ConfirmProvider></ToastProvider>);

        fireEvent.click(await screen.findByLabelText('Position Rundrohr 30x2 als bestellt markieren'));

        expect(await screen.findByText('Haken „Bestellt“ konnte nicht gespeichert werden.')).toBeInTheDocument();
        await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => url === '/api/bestellungen/offen')).toHaveLength(2));
        expect(await screen.findByLabelText('Position Rundrohr 30x2 als bestellt markieren')).not.toBeChecked();
    });

    it('zeigt bei einem Ladefehler eine Meldung mit „Erneut versuchen“ statt der leeren Liste', async () => {
        let versuch = 0;
        vi.stubGlobal('fetch', vi.fn(() => {
            versuch += 1;
            return versuch === 1
                ? Promise.resolve(new Response('', { status: 500 }))
                : antwort([{ id: 1, artikelId: 10, produktname: 'Flachstahl 40x5', stueckzahl: 4, bestellt: false, lieferantId: 7, lieferantName: 'Mustermann Stahlhandel' }]);
        }));
        render(<ToastProvider><ConfirmProvider><BestellungEditor /></ConfirmProvider></ToastProvider>);

        expect(await screen.findAllByText('Offene Bestellungen konnten nicht geladen werden.')).not.toHaveLength(0);
        expect(screen.queryByText('Keine offenen Bestellungen vorhanden.')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(await screen.findByRole('heading', { level: 3, name: 'Mustermann Stahlhandel' })).toBeInTheDocument();
    });
});
