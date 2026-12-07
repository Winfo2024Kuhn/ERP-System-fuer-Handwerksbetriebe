import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { starteDownload } from '../../../lib/herunterladen';
import { ERechnungHinweis, ERechnungVorschauHinweis } from './ERechnungHinweis';

vi.mock('../../../lib/herunterladen', () => ({ starteDownload: vi.fn() }));

const XML_URL = '/api/lieferanten/7/dokumente/42/original-xml';

function zeige(props: Partial<Parameters<typeof ERechnungHinweis>[0]>) {
    return render(<ToastProvider><ERechnungHinweis dateiname="RE-4711.pdf" {...props} /></ToastProvider>);
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    vi.mocked(starteDownload).mockClear();
});

describe('ERechnungHinweis', () => {
    it('zeigt ohne gespeicherte XML nichts, auch bei alten Antworten ohne die Felder', () => {
        const { container } = zeige({});
        expect(container.querySelector('[data-erechnung]')).toBeNull();
        expect(screen.queryByRole('button', { name: /Original-XML/ })).not.toBeInTheDocument();
    });

    it('kennzeichnet eine Lesefassung und erklärt sie', () => {
        zeige({ originalXmlUrl: XML_URL, lesefassung: true });
        expect(screen.getByText('E-Rechnung · Lesefassung')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: /Lesefassung einer E-Rechnung/ }));
        expect(screen.getByText(/Das Programm hat daraus ein PDF zum Ansehen und Drucken erzeugt\./)).toBeInTheDocument();
        expect(screen.getByText(/Maßgeblich bleibt die XML-Datei\./)).toBeInTheDocument();
    });

    it('kennzeichnet eine E-Rechnung mit PDF ohne das Wort Lesefassung', () => {
        zeige({ originalXmlUrl: XML_URL, lesefassung: false });
        expect(screen.getByText('E-Rechnung')).toBeInTheDocument();
        expect(screen.queryByText(/Lesefassung/)).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: /E-Rechnung mit PDF/ }));
        expect(screen.getByText(/Angezeigt wird das PDF des Lieferanten\./)).toBeInTheDocument();
    });

    it('lädt die Original-XML herunter und sperrt den Knopf solange', async () => {
        vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:xml');
        let antworte: (res: Response) => void = () => undefined;
        const fetchMock = vi.fn(() => new Promise<Response>(r => { antworte = r; }));
        vi.stubGlobal('fetch', fetchMock);
        zeige({ originalXmlUrl: XML_URL, lesefassung: true, belegName: 'Rechnung RE-4711' });

        const knopf = screen.getByRole('button', { name: 'Original-XML zu Rechnung RE-4711 herunterladen' });
        fireEvent.click(knopf);
        expect(knopf).toBeDisabled();
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock.mock.calls[0][0]).toBe(XML_URL);

        antworte(new Response('<Invoice />', { status: 200 }));
        await waitFor(() => expect(starteDownload).toHaveBeenCalledWith('blob:xml', 'RE-4711.xml'));
        await waitFor(() => expect(knopf).toBeEnabled());
    });

    it('meldet einen Fehler als Toast', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('', { status: 404 })));
        zeige({ originalXmlUrl: XML_URL, lesefassung: true, knopf: 'text' });
        fireEvent.click(screen.getByRole('button', { name: 'Original-XML herunterladen' }));
        expect(await screen.findByText('Die XML-Datei konnte nicht geladen werden.')).toBeInTheDocument();
        expect(starteDownload).not.toHaveBeenCalled();
    });
});

describe('ERechnungVorschauHinweis', () => {
    it('erklärt die Vorschau und bietet keinen Download an', () => {
        render(<ERechnungVorschauHinweis />);
        expect(screen.getByText('E-Rechnung · Lesefassung')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Original-XML/ })).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: /Vorschau einer E-Rechnung/ }));
        expect(screen.getByText(/Gespeichert wird noch nichts\./)).toBeInTheDocument();
    });
});
