import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';

/**
 * Karten im Bauabschnitt über die echte Oberfläche: herausholen (mit
 * Entweder-Oder-Gruppe), löschen, Rückgängig und was danach gespeichert wird.
 * Das Ziehen selbst prüfen `useBlockZiehen.test.ts` und die E2E-Spec
 * `textbaustein-im-bauabschnitt.spec.ts` (jsdom kennt keine Kartenmaße).
 * Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

const ADRESSE = 'Max Mustermann\nMusterweg 1\n12345 Musterstadt';
const KINDER = ['L1', 'V1', 'V2', 'T1'];
const BLOECKE = [{
    id: 'A', type: 'SECTION_HEADER', sectionLabel: 'Rohbau', children: [
        { id: 'L1', type: 'SERVICE', title: 'Beton', quantity: 1, unit: 'Stk', price: 100, fontSize: 10 },
        { id: 'V1', type: 'SERVICE', title: 'Fliesen', quantity: 1, unit: 'Stk', price: 50, optional: true, alternativGruppe: 'Belag', fontSize: 10 },
        { id: 'V2', type: 'SERVICE', title: 'Parkett', quantity: 1, unit: 'Stk', price: 60, optional: true, alternativGruppe: 'Belag', fontSize: 10 },
        { id: 'T1', type: 'TEXT', content: '<p>Die Statik stellt der Bauherr.</p>', fontSize: 10 },
    ],
}];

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

const kinderImAbschnitt = (container: HTMLElement) =>
    Array.from(container.querySelectorAll('[data-block-id="A"] [data-block-id]')).map(e => e.getAttribute('data-block-id'));

function gespeicherteKinder(): string[] {
    const puts = fetchMock.mock.calls.filter(([url, init]) => url === '/api/ausgangs-dokumente/1' && (init as RequestInit | undefined)?.method === 'PUT');
    const body = JSON.parse((puts.at(-1)![1] as RequestInit).body as string);
    const bloecke = JSON.parse(body.positionenJson).blocks as { id: string; children?: { id: string }[] }[];
    return bloecke.find(b => b.id === 'A')!.children!.map(c => c.id);
}

async function oeffneAbschnitt() {
    const ansicht = renderEditor();
    await waitFor(() => expect(screen.getByRole('button', { name: 'Aufklappen' })).toBeInTheDocument(), { timeout: 3000 });
    fireEvent.click(screen.getByRole('button', { name: 'Aufklappen' }));
    await waitFor(() => expect(kinderImAbschnitt(ansicht.container)).toEqual(KINDER));
    return ansicht;
}

describe('DocumentEditor – Karten im Bauabschnitt', () => {
    it('herausholen nimmt die ganze Entweder-Oder-Gruppe mit; Strg+Z stellt alles wieder her, gespeichert wird der alte Stand', async () => {
        const user = userEvent.setup();
        const { container } = await oeffneAbschnitt();

        const v2 = container.querySelector<HTMLElement>('[data-block-id="V2"]')!;
        fireEvent.click(within(v2).getByRole('button', { name: 'Aus Bauabschnitt entfernen' }));
        await waitFor(() => expect(kinderImAbschnitt(container)).toEqual(['L1', 'T1']));
        expect(container.querySelector('[data-block-id="V1"]')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Rückgängig' })).toHaveAttribute('title', 'Rückgängig: Position aus Bauabschnitt geholt (Strg+Z)');

        fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });
        await waitFor(() => expect(kinderImAbschnitt(container)).toEqual(KINDER));

        // Unverändert gibt es keinen Speichern-Knopf; Strg+S speichert trotzdem.
        await user.keyboard('{Control>}s{/Control}');
        await waitFor(() => expect(gespeicherteKinder()).toEqual(KINDER));
    });

    it('löschen heißt im Verlauf nach der Art der Karte', async () => {
        const { container } = await oeffneAbschnitt();

        const t1 = container.querySelector<HTMLElement>('[data-block-id="T1"]')!;
        fireEvent.click(within(t1).getByRole('button', { name: 'Textbaustein löschen' }));
        await waitFor(() => expect(kinderImAbschnitt(container)).toEqual(['L1', 'V1', 'V2']));
        expect(screen.getByRole('button', { name: 'Rückgängig' })).toHaveAttribute('title', 'Rückgängig: Textbaustein gelöscht (Strg+Z)');
    });
});
