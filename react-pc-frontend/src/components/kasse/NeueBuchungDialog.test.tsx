import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { ToastProvider } from '../ui/toast';
import { NeueBuchungDialog } from './NeueBuchungDialog';

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

function oeffne(fetchStub: (pfad: string, init?: RequestInit) => Promise<Response>) {
    const fetchMock = vi.fn((eingabe: RequestInfo | URL, init?: RequestInit) => fetchStub(String(eingabe), init));
    vi.stubGlobal('fetch', fetchMock);
    render(<ToastProvider><NeueBuchungDialog offen sachkonten={[]} onClose={vi.fn()} onGebucht={vi.fn()} /></ToastProvider>);
    return fetchMock;
}
const leer = async () => new Response('[]', { status: 200 });

it('kennt keine Baustelle mehr und sagt, wo man sie bei einer Ausgabe zuordnet', () => {
    const fetchMock = oeffne(leer);
    fireEvent.click(screen.getByRole('button', { name: /^Geld ausgegeben/ }));
    expect(screen.queryByRole('combobox', { name: 'Baustelle / Bereich' })).not.toBeInTheDocument();
    expect(screen.getByText('Die Baustelle ordnest du danach unter Bestellungen zu.')).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([pfad]) => String(pfad).includes('kostenstellen'))).toBe(false);
});

it('zeigt den Hinweis nicht, wenn gar keine Kosten entstehen', () => {
    oeffne(leer);
    fireEvent.click(screen.getByRole('button', { name: /^Geld von der Bank geholt/ }));
    expect(screen.queryByText(/ordnest du danach unter Bestellungen/)).not.toBeInTheDocument();
});

it('sendet keine Kostenstelle mit', async () => {
    let daten: FormData | undefined;
    oeffne(async (_pfad, init) => { if (init?.method === 'POST') daten = init.body as FormData; return new Response('{}', { status: 200 }); });
    fireEvent.click(screen.getByRole('button', { name: /^Geld von der Bank geholt/ }));
    fireEvent.change(screen.getByRole('textbox', { name: 'Betrag (€)' }), { target: { value: '20' } });
    fireEvent.click(screen.getByRole('button', { name: 'Buchen' }));
    await waitFor(() => expect(daten).toBeDefined());
    const text = await new Promise<string>((fertig) => {
        const leser = new FileReader();
        leser.onload = () => fertig(String(leser.result));
        leser.readAsText(daten!.get('daten') as Blob);
    });
    expect(JSON.parse(text)).not.toHaveProperty('kostenstelleId');
});

it('meldet, wenn die offenen Rechnungen nicht geladen werden können', async () => {
    oeffne(async () => { throw new TypeError('Failed to fetch'); });
    fireEvent.click(screen.getByRole('button', { name: /^Geld eingenommen/ }));
    expect(await screen.findByText('Die offenen Rechnungen konnten nicht geladen werden.')).toBeInTheDocument();
});
