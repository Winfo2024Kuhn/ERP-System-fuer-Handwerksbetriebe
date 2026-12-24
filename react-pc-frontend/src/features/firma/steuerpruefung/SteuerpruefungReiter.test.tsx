import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { SteuerpruefungReiter } from './SteuerpruefungReiter';

const zeige = (thema: 'pruefpaket' | 'pruefung') => render(<ToastProvider><SteuerpruefungReiter thema={thema} /></ToastProvider>);
const stubbe = (antwort: () => Response) => {
    const fetcher = vi.fn(async (url: string) => { void url; return antwort(); });
    vi.stubGlobal('fetch', fetcher);
    return fetcher;
};

beforeEach(() => { vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 4, 12, 0, 30) }); });
afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers(); });

describe('Prüfpaket', () => {
    it('nennt das Protokoll der Nummern-Einstellungen als Teil des Pakets', async () => {
        stubbe(() => new Response('3', { status: 200 }));
        zeige('pruefpaket');
        expect(await screen.findByText('3 Audit-Einträge')).toBeInTheDocument();
        const datei = screen.getByText('nummern_protokoll.csv').closest('li');
        expect(datei).toHaveTextContent(/alle Änderungen an den Nummern für Belege, auch von außerhalb des Zeitraums/);
        expect(datei).toHaveTextContent(/Regel, die beim Export gilt/);
    });

    it('zählt ab dem 1. Januar bis heute (Ortszeit) und zeigt den Datenschutz-Hinweis', async () => {
        const fetcher = stubbe(() => new Response('3', { status: 200 }));
        zeige('pruefpaket');
        await screen.findByText('3 Audit-Einträge');
        expect(fetcher.mock.calls[0][0]).toBe('/api/ausgangs-dokumente/audit/anzahl?von=2026-01-01&bis=2026-05-12');
        expect(screen.getByText(/enthält personenbezogene Daten/)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: '2025' }));
        await waitFor(() => expect(fetcher.mock.calls.at(-1)?.[0]).toBe('/api/ausgangs-dokumente/audit/anzahl?von=2025-01-01&bis=2025-12-31'));
    });

    it('meldet, wenn das Zählen oder der Download scheitert', async () => {
        stubbe(() => new Response('{}', { status: 500 }));
        zeige('pruefpaket');
        expect(await screen.findByText('Die Einträge konnten nicht gezählt werden.')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Prüfpaket herunterladen (ZIP)' }));
        expect(await screen.findByText('Das Prüfpaket konnte nicht erstellt werden.')).toBeVisible();
    });
});

describe('Auf Manipulation prüfen', () => {
    it('zeigt eine intakte Kette und bei einem Bruch die betroffenen Dokumente', async () => {
        const user = userEvent.setup();
        stubbe(() => new Response(JSON.stringify({ intakt: true, gesamtAnzahl: 1200, letzterChainIndex: 1200, letzterEntryHash: 'abc', fehler: [] }), { status: 200 }));
        zeige('pruefung');
        await user.click(screen.getByRole('button', { name: 'Jetzt prüfen' }));
        expect(await screen.findByText('Nichts verändert: 1.200 Einträge geprüft')).toBeVisible();
        stubbe(() => new Response(JSON.stringify({ intakt: false, gesamtAnzahl: 2, letzterChainIndex: 2, letzterEntryHash: null,
            fehler: [{ auditId: 1, chainIndex: 2, dokumentNummer: 'RE-1', typ: 'HASH', beschreibung: 'Hash passt nicht.' }] }), { status: 200 }));
        await user.click(screen.getByRole('button', { name: 'Jetzt prüfen' }));
        expect(await screen.findByText(/Hash passt nicht\./)).toHaveTextContent('RE-1');
        expect(screen.getByText('Die Kette ist unterbrochen: Jemand hat Daten verändert')).toBeVisible();
    });
});

describe('Themenwechsel', () => {
    it('behält Zeitraum und Prüfbericht', async () => {
        const user = userEvent.setup();
        const fetcher = vi.fn(async (url: string) => new Response(url.includes('/verify')
            ? JSON.stringify({ intakt: true, gesamtAnzahl: 12, letzterChainIndex: 12, letzterEntryHash: 'abc', fehler: [] }) : '3', { status: 200 }));
        vi.stubGlobal('fetch', fetcher);
        const reiter = (thema: 'pruefpaket' | 'pruefung') => <ToastProvider><SteuerpruefungReiter thema={thema} /></ToastProvider>;
        const { rerender } = render(reiter('pruefpaket'));
        await user.click(screen.getByRole('button', { name: '2025' }));
        rerender(reiter('pruefung'));
        await user.click(screen.getByRole('button', { name: 'Jetzt prüfen' }));
        expect(await screen.findByText('Nichts verändert: 12 Einträge geprüft')).toBeVisible();
        rerender(reiter('pruefpaket'));
        expect(screen.getByRole('button', { name: '2025' })).toHaveAttribute('aria-pressed', 'true');
        rerender(reiter('pruefung'));
        expect(screen.getByText('Nichts verändert: 12 Einträge geprüft')).toBeVisible();
    });
});
