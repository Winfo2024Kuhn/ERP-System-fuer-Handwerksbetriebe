import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import AnfrageEditor from './AnfrageEditor';

// 13 Anfragen: genug für zwei Seiten, damit der Seitenwechsel testbar ist.
const mockAnfragen = Array.from({ length: 13 }, (_, i) => ({
    id: i + 1,
    bauvorhaben: `Dachsanierung Musterweg ${i + 1}`,
    kundenName: 'Max Mustermann',
    // Nur die erste Anfrage hat eine eigene Nummer; die übrigen sehen aus wie bisher.
    anfragenummer: i === 0 ? 'ANF-2026-0001' : null,
    anfragesnummer: `AG-2026/07/${String(i + 1).padStart(5, '0')}`,
    betrag: 1585.08,
    anlegedatum: '2026-07-28',
    abgeschlossen: false,
}));

function mockFetch() {
    return vi.fn((url: string) => {
        if (url.startsWith('/api/anfragen/jahre')) {
            return Promise.resolve({ ok: true, json: () => Promise.resolve([2026]) });
        }
        if (url.startsWith('/api/anfragen/freigabe-status')) {
            return Promise.resolve({ ok: true, json: () => Promise.resolve({}) });
        }
        if (url.startsWith('/api/anfragen?')) {
            return Promise.resolve({
                ok: true,
                json: () => Promise.resolve({ anfragen: mockAnfragen.slice(0, 12), gesamt: mockAnfragen.length }),
            });
        }
        if (url.startsWith('/api/last-accessed/')) {
            return Promise.resolve({ ok: true, json: () => Promise.resolve({}) });
        }
        return Promise.resolve({ ok: false, status: 404, json: () => Promise.resolve({}) });
    });
}

function renderAnfrageEditor() {
    return render(
        <MemoryRouter initialEntries={['/anfragen']}>
            <ConfirmProvider>
                <ToastProvider>
                    <AnfrageEditor />
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>
    );
}

/** Alle URLs, mit denen die Anfragenliste geladen wurde. */
function anfragenlistenAufrufe(fetchMock: ReturnType<typeof mockFetch>): string[] {
    return fetchMock.mock.calls
        .map(call => call[0] as string)
        .filter(url => typeof url === 'string' && url.startsWith('/api/anfragen?'));
}

/**
 * Öffnet das Dropdown unter der gegebenen Feldbeschriftung und wählt einen Eintrag.
 * Gesucht wird innerhalb des Feldes, weil mehrere Filter den Text "Alle" zeigen.
 */
async function waehleFilter(
    user: ReturnType<typeof userEvent.setup>,
    feld: string,
    aktuell: string,
    label: string,
) {
    const feldContainer = screen.getByText(feld).parentElement as HTMLElement;
    await user.click(within(feldContainer).getByText(aktuell));
    const dropdown = await screen.findByRole('listbox');
    await user.click(within(dropdown).getByRole('option', { name: label }));
}

async function waehleAngebotsStatus(user: ReturnType<typeof userEvent.setup>, label: string) {
    await waehleFilter(user, 'Angebots-Status', 'Alle', label);
}

/** Query-Parameter des zuletzt abgesetzten Listen-Requests. */
function letzteListenParameter(fetchMock: ReturnType<typeof mockFetch>): URLSearchParams {
    const alle = anfragenlistenAufrufe(fetchMock);
    const letzte = alle[alle.length - 1];
    return new URLSearchParams(letzte.substring(letzte.indexOf('?') + 1));
}

describe('AnfrageEditor – Anfragenliste', () => {
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('beschriftet die eigene Anfragenummer neben der Angebotsnummer, ohne eigene bleibt die Karte wie bisher', async () => {
        renderAnfrageEditor();
        expect(await screen.findByText('Anfragenummer ANF-2026-0001 · Angebotsnummer AG-2026/07/00001')).toBeInTheDocument();
        expect(screen.getByText('AG-2026/07/00002')).toBeInTheDocument();
    });

    it('schickt den Angebots-Status als Filter ans Backend, statt nur die geladene Seite auszudünnen', async () => {
        const user = userEvent.setup();
        renderAnfrageEditor();

        await waitFor(() => expect(screen.getByText('Dachsanierung Musterweg 1')).toBeInTheDocument());

        await waehleAngebotsStatus(user, 'Wartet auf Kunden');

        await waitFor(() => {
            expect(anfragenlistenAufrufe(fetchMock).some(url => url.includes('freigabe=pending'))).toBe(true);
        });
    });

    it('springt beim Filtern zurück auf die erste Seite', async () => {
        const user = userEvent.setup();
        renderAnfrageEditor();

        await waitFor(() => expect(screen.getByText('Dachsanierung Musterweg 1')).toBeInTheDocument());

        await user.click(screen.getByRole('button', { name: /Weiter/i }));
        await waitFor(() => {
            expect(anfragenlistenAufrufe(fetchMock).some(url => url.includes('page=1'))).toBe(true);
        });

        await waehleAngebotsStatus(user, 'Angebot angenommen');

        await waitFor(() => {
            const aufrufe = anfragenlistenAufrufe(fetchMock);
            const letzter = aufrufe[aufrufe.length - 1];
            expect(letzter).toContain('page=0');
            expect(letzter).toContain('freigabe=accepted');
        });
    });

    it('lädt ohne gesetzten Status-Filter keinen freigabe-Parameter', async () => {
        renderAnfrageEditor();

        await waitFor(() => expect(screen.getByText('Dachsanierung Musterweg 1')).toBeInTheDocument());

        expect(anfragenlistenAufrufe(fetchMock).every(url => !url.includes('freigabe='))).toBe(true);
    });

    it('zeigt standardmäßig nur offene Anfragen, neueste zuerst, ohne Herkunfts-Filter', async () => {
        renderAnfrageEditor();

        await waitFor(() => expect(screen.getByText('Dachsanierung Musterweg 1')).toBeInTheDocument());

        const params = letzteListenParameter(fetchMock);
        expect(params.get('status')).toBe('offen');
        expect(params.get('sortierung')).toBe('neu');
        expect(params.has('herkunft')).toBe(false);
    });

    it('schickt Herkunft, Status und Sortierung ans Backend und springt auf Seite 1', async () => {
        const user = userEvent.setup();
        renderAnfrageEditor();

        await waitFor(() => expect(screen.getByText('Dachsanierung Musterweg 1')).toBeInTheDocument());
        await user.click(screen.getByRole('button', { name: /Weiter/i }));
        await waitFor(() => expect(letzteListenParameter(fetchMock).get('page')).toBe('1'));

        await waehleFilter(user, 'Herkunft', 'Alle', 'Über die Webseite');
        await waitFor(() => {
            const params = letzteListenParameter(fetchMock);
            expect(params.get('herkunft')).toBe('webseite');
            expect(params.get('page')).toBe('0');
        });

        await waehleFilter(user, 'Status', 'Nur offene', 'Offene und beendete');
        await waitFor(() => expect(letzteListenParameter(fetchMock).has('status')).toBe(false));

        await waehleFilter(user, 'Sortierung', 'Neueste zuerst', 'Älteste zuerst');
        await waitFor(() => expect(letzteListenParameter(fetchMock).get('sortierung')).toBe('alt'));
    });
});

describe('AnfrageEditor – Reihenfolge und Webseiten-Kennzeichnung', () => {
    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('übernimmt die Reihenfolge des Backends und kennzeichnet Webseiten-Anfragen', async () => {
        const liste = [
            { ...mockAnfragen[2], id: 3, bauvorhaben: 'Treppe Musterstraße' },
            { ...mockAnfragen[0], id: 1, bauvorhaben: 'Geländer Musterweg', ausWebseite: true },
            { ...mockAnfragen[1], id: 2, bauvorhaben: 'Balkon Musterplatz', ausWebseite: true, abgeschlossen: true },
        ];
        global.fetch = vi.fn((url: string) => {
            const antwort = (daten: unknown) => Promise.resolve({ ok: true, json: () => Promise.resolve(daten) });
            if (url.startsWith('/api/anfragen/jahre')) return antwort([2026]);
            if (url.startsWith('/api/anfragen/freigabe-status')) return antwort({});
            if (url.startsWith('/api/anfragen?')) return antwort({ anfragen: liste, gesamt: liste.length });
            return Promise.resolve({ ok: false, status: 404, json: () => Promise.resolve({}) });
        }) as unknown as typeof fetch;

        renderAnfrageEditor();

        await waitFor(() => expect(screen.getByText('Treppe Musterstraße')).toBeInTheDocument());

        const titel = screen.getAllByText(/Musterstraße|Musterweg|Musterplatz/).map(el => el.textContent);
        expect(titel).toEqual(['Treppe Musterstraße', 'Geländer Musterweg', 'Balkon Musterplatz']);
        expect(screen.getByText('Webseite · neu')).toBeInTheDocument();
        expect(screen.getByText('Webseite')).toBeInTheDocument();
    });
});

describe('AnfrageEditor – Haken "Beendet"', () => {
    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('setzt nur den Haken und schickt keine anderen Felder mit, damit die Beschreibung erhalten bleibt', async () => {
        const fetchMock = vi.fn((url: string, init?: RequestInit) => {
            const antwort = (daten: unknown) => Promise.resolve({ ok: true, json: () => Promise.resolve(daten) });
            if (url.startsWith('/api/anfragen/jahre')) return antwort([2026]);
            if (url.startsWith('/api/anfragen/freigabe-status')) return antwort({});
            if (url.startsWith('/api/anfragen?')) return antwort({ anfragen: mockAnfragen.slice(0, 1), gesamt: 1 });
            if (url.startsWith('/api/anfragen/1/abgeschlossen') && init?.method === 'PATCH') {
                return antwort({ ...mockAnfragen[0], abgeschlossen: true });
            }
            return Promise.resolve({ ok: false, status: 404, json: () => Promise.resolve({}) });
        });
        global.fetch = fetchMock as unknown as typeof fetch;
        const user = userEvent.setup();
        renderAnfrageEditor();

        await waitFor(() => expect(screen.getByText('Dachsanierung Musterweg 1')).toBeInTheDocument());
        await user.click(screen.getByRole('checkbox', { name: 'Beendet' }));

        await waitFor(() => {
            expect(fetchMock).toHaveBeenCalledWith(
                '/api/anfragen/1/abgeschlossen?abgeschlossen=true',
                expect.objectContaining({ method: 'PATCH' }),
            );
        });
        const aufrufe = fetchMock.mock.calls as unknown as [string, RequestInit | undefined][];
        expect(aufrufe.some(([, init]) => init?.method === 'PUT')).toBe(false);
        expect(await screen.findByText('Anfrage als beendet markiert.')).toBeInTheDocument();
    });
});

describe('AnfrageEditor – Pagination', () => {
    // PAGE_SIZE im AnfrageEditor ist 12 – bei 40 Treffern also 4 Seiten.
    const PAGE_SIZE = 12;
    const GESAMT = 40;

    let fetchMock: ReturnType<typeof vi.fn>;
    // Über diese Variable lässt sich im Test simulieren, dass die Trefferzahl schrumpft.
    let gesamtTreffer = GESAMT;

    /** Query-Parameter des zuletzt abgesetzten Listen-Requests. */
    function letzterListenRequest(): URLSearchParams {
        const alle = anfragenlistenAufrufe(fetchMock as ReturnType<typeof mockFetch>);
        const letzte = alle[alle.length - 1];
        return new URLSearchParams(letzte.substring(letzte.indexOf('?') + 1));
    }

    beforeEach(() => {
        gesamtTreffer = GESAMT;
        fetchMock = vi.fn((url: string) => {
            const antwort = (daten: unknown) => Promise.resolve({ ok: true, json: () => Promise.resolve(daten) });
            if (typeof url !== 'string') return antwort({});
            if (url.startsWith('/api/anfragen/jahre')) return antwort([2026]);
            if (url.startsWith('/api/anfragen/freigabe-status')) return antwort({});
            if (url.startsWith('/api/last-accessed/')) return antwort({});
            if (url.startsWith('/api/anfragen?')) {
                const params = new URLSearchParams(url.substring(url.indexOf('?') + 1));
                const seite = Number(params.get('page') ?? 0);
                const verbleibend = Math.max(0, gesamtTreffer - seite * PAGE_SIZE);
                return antwort({
                    anfragen: mockAnfragen.slice(0, Math.min(PAGE_SIZE, verbleibend)),
                    gesamt: gesamtTreffer,
                });
            }
            return Promise.resolve({ ok: false, status: 404, json: () => Promise.resolve({}) });
        });
        global.fetch = fetchMock as unknown as typeof fetch;
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('springt auf die letzte gültige Seite, wenn die Trefferzahl schrumpft', async () => {
        const user = userEvent.setup();
        renderAnfrageEditor();

        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('0'));

        const weiter = () => screen.getByRole('button', { name: /Weiter/i });
        await user.click(weiter());
        await user.click(weiter());
        await user.click(weiter());
        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('3'));

        // Ab jetzt liefert das Backend nur noch 20 Treffer – also zwei Seiten (0 und 1).
        gesamtTreffer = 20;
        await user.click(screen.getByRole('button', { name: /Neu laden/i }));

        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('1'));
        expect(screen.getByText('Dachsanierung Musterweg 1')).toBeInTheDocument();

        // Der Guard darf sich nicht selbst nachtriggern. Erwartet sind 6 Requests
        // (Start, 3x Weiter, Aktualisieren, Korrektur-Sprung); eine Endlosschleife
        // würde hier sofort auffallen.
        await act(async () => {
            await Promise.resolve();
        });
        expect(anfragenlistenAufrufe(fetchMock as ReturnType<typeof mockFetch>).length).toBeLessThanOrEqual(8);
    });
});
