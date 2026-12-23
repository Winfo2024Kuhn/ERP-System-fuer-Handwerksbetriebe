import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';

/**
 * Mehrfaches Einfügen über die echte Oberfläche: Das Auswahlfenster bleibt
 * offen, mehrere Einträge landen in Klick-Reihenfolge unter dem Anker, und
 * „Fertig“ schließt. Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

const ADRESSE = 'Max Mustermann\nMusterweg 1\n12345 Musterstadt';
const BLOECKE = [
    { id: 'L1', type: 'SERVICE', title: 'Beton', quantity: 1, unit: 'Stk', price: 100, fontSize: 10 },
    { id: 'L9', type: 'SERVICE', title: 'Abdichtung', quantity: 1, unit: 'Stk', price: 80, fontSize: 10 },
];
const STUNDENSAETZE = [
    { id: 11, bezeichnung: 'Geselle', stundensatz: 55 },
    { id: 12, bezeichnung: 'Meister', stundensatz: 70 },
];

const dokument = {
    id: 1, typ: 'ANGEBOT', dokumentNummer: 'AG-2026/11/00001', datum: '2026-11-05', betreff: 'Rohbau',
    betragNetto: 100, htmlInhalt: '', positionenJson: JSON.stringify({ blocks: BLOECKE, globalRabatt: 0 }),
    kundenName: 'Max Mustermann', rechnungsadresse: ADRESSE, rechnungsadresseOverride: ADRESSE,
    ...DOKUMENT_MIT_STEUER,
    gebucht: false, storniert: false, bearbeitbar: true, zahlungszielTage: 14,
};

function jsonAntwort(body: unknown) {
    return Promise.resolve({
        ok: true, status: 200,
        headers: new Headers({ 'content-type': 'application/json' }),
        json: () => Promise.resolve(body),
        text: () => Promise.resolve(JSON.stringify(body)),
    });
}

function mockFetch() {
    return vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
            return jsonAntwort({ ...dokument, ...JSON.parse(init.body as string) });
        }
        if (url === '/api/ausgangs-dokumente/1') return jsonAntwort(dokument);
        if (url.startsWith('/api/dokument-generator')) {
            return Promise.resolve({ ok: true, status: 200, blob: () => Promise.resolve(new Blob(['%PDF-1.4'], { type: 'application/pdf' })) });
        }
        if (url.startsWith('/api/formulare/templates/selection')) return jsonAntwort({ templateName: null });
        if (url === '/api/arbeitszeitarten') return jsonAntwort(STUNDENSAETZE);
        return jsonAntwort([]);
    });
}

function renderEditor() {
    return render(
        <MemoryRouter initialEntries={['/dokument-editor?dokumentId=1']}>
            <ConfirmProvider>
                <ToastProvider>
                    <DocumentEditor dokumentId={1} onClose={() => { }} />
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>,
    );
}

let fetchMock: ReturnType<typeof mockFetch>;
beforeEach(() => {
    fetchMock = mockFetch();
    global.fetch = fetchMock as unknown as typeof fetch;
    global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
    global.URL.revokeObjectURL = vi.fn();
    window.HTMLElement.prototype.scrollIntoView = vi.fn();
});
afterEach(() => {
    vi.restoreAllMocks();
});

function gespeicherteTitel(): string[] {
    const puts = fetchMock.mock.calls.filter(([url, init]) => url === '/api/ausgangs-dokumente/1' && (init as RequestInit | undefined)?.method === 'PUT');
    const body = JSON.parse((puts.at(-1)![1] as RequestInit).body as string);
    return (JSON.parse(body.positionenJson).blocks as { title?: string }[]).map(b => b.title ?? '');
}

describe('DocumentEditor: mehrfach einfügen', () => {
    it('lässt das Fenster offen und fügt unter dem Anker in Klick-Reihenfolge ein', async () => {
        const { container } = renderEditor();
        const beton = await waitFor(() => {
            const karte = container.querySelector<HTMLElement>('[data-block-id="L1"]');
            if (!karte) throw new Error('Karte fehlt');
            return karte;
        });
        fireEvent.click(within(beton).getByTitle('Direkt darunter Leistung, Stundensatz oder Textbaustein einfügen'));
        await userEvent.click(await screen.findByText('Stundensatz'));
        await screen.findByText('Stundensatz einfügen');

        await userEvent.click(await screen.findByText('Geselle'));
        await userEvent.click(screen.getByText('Meister'));

        expect(screen.getByText('Stundensatz einfügen')).toBeInTheDocument();
        expect(screen.getByText('2 eingefügt')).toBeInTheDocument();
        expect(screen.getAllByText('1× eingefügt')).toHaveLength(2);

        await userEvent.click(within(screen.getByRole('group', { name: 'Auswahl abschließen' })).getByRole('button', { name: 'Schließen' }));
        await waitFor(() => expect(screen.queryByText('Stundensatz einfügen')).not.toBeInTheDocument());

        await userEvent.click(screen.getByRole('button', { name: /^Speichern/ }));
        await waitFor(() => expect(gespeicherteTitel()).toEqual(['Beton', 'Geselle', 'Meister', 'Abdichtung']));
    });
});
