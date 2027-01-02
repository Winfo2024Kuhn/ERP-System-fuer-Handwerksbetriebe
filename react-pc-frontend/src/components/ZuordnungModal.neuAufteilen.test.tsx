import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { ConfirmProvider } from './ui/confirm-dialog';
import { ZuordnungModal } from './ZuordnungModal';

/** Hinweis im Zuordnungsfenster, nachdem die Rechnung neu ausgelesen wurde. Nur Dummy-Daten (DSGVO). */

vi.mock('./ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: () => <div /> }));
vi.mock('./ui/toast', () => ({ useToast: () => ({ error: vi.fn(), success: vi.fn(), info: vi.fn() }) }));
vi.mock('./ProjektSearchModal', () => ({ ProjektSearchModal: () => null }));
vi.mock('./KostenstelleSelectModal', () => ({ KostenstelleSelectModal: () => null }));

const SATZ = 'Die Rechnung wurde neu ausgelesen. Eine Position ließ sich nicht sicher wiedererkennen. Ordne sie neu zu und speichere.';
const HALLE = { projektId: 10, projektName: 'Halle Mustermann' };
const ware = (id: number, ziel: object = {}) => ({ id, positionNr: id, positionsArt: 'WARE', bezeichnung: `Flachstahl ${id}`, menge: 2, gesamtpreisNetto: 50, projektId: null, kostenstelleId: null, ...ziel });
const json = (body: unknown) => new Response(JSON.stringify(body));

afterEach(() => vi.unstubAllGlobals());

it('zeigt den Hinweis mit Erklärung in jedem Modus und lässt Unklares offen', async () => {
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
        if (url.endsWith('/vorschau')) return json({ ziele: [], nichtZugeordnet: 1, speicherbar: false, hinweis: null });
        if (url.includes('/positionen/')) {
            return json({ geschaeftsdokumentId: 1, dokumentTyp: 'RECHNUNG', auslesbar: true, nachPositionenAufgeteilt: true, neuAufteilenHinweis: SATZ, positionen: [ware(1, HALLE), ware(2)] });
        }
        return json(url.includes('/zuordnungen/') ? [{ ...HALLE, prozentanteil: 100, betrag: 100 }] : { id: 1, dokumentNummer: 'RE-1', betragNetto: 100 });
    }));
    render(<ConfirmProvider><ZuordnungModal geschaeftsdokumentId={1} onClose={vi.fn()} onSuccess={vi.fn()} /></ConfirmProvider>);

    expect(await screen.findByText(SATZ)).toBeInTheDocument();
    expect(screen.getByRole('combobox', { name: 'Ziel für Position 1' })).toHaveTextContent('Halle Mustermann');
    expect(screen.getByRole('combobox', { name: 'Ziel für Position 2' })).toHaveTextContent('Zuordnen zu …');
    expect(screen.getByRole('button', { name: /Speichern/ })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Neu aufteilen' }));
    expect(await screen.findByText(/Was es sicher erkennt, behält Projekt und Menge/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Prozentual' }));
    expect(screen.getByText(SATZ)).toBeInTheDocument();
});
