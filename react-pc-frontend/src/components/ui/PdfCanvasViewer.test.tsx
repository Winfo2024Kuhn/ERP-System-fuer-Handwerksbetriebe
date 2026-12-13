import { render, screen, waitFor, cleanup } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { PdfCanvasViewer } from './PdfCanvasViewer';
import { ladePdfjs, type PdfjsLib } from '../../lib/pdfjs';

vi.mock('../../lib/pdfjs', () => ({
    ladePdfjs: vi.fn(),
    oeffnePdf: (lib: PdfjsLib, data: ArrayBuffer) => lib.getDocument({ data }),
}));

const pdfBlob = (inhalt: string) => new Blob([inhalt], { type: 'application/pdf' });

/** Zählt die von der Komponente an den Body gehängten Druck-iframes. */
function druckFrames(): HTMLIFrameElement[] {
    return Array.from(document.body.querySelectorAll('iframe[aria-hidden="true"]'));
}

/**
 * Ohne PDF.js (Lader liefert null) läuft die Komponente im iframe-Fallback. Für den Canvas-Pfad
 * (und damit für die Prüfung "nie das falsche PDF drucken") muss PDF.js gestubbt werden.
 */
function stubPdfjs() {
    vi.mocked(ladePdfjs).mockResolvedValue({
        getDocument: () => ({
            promise: Promise.resolve({
                numPages: 1,
                getPage: async () => ({
                    getViewport: () => ({ width: 100, height: 140 }),
                    render: () => ({ promise: Promise.resolve() }),
                }),
                destroy: () => { },
            }),
        }),
    } as unknown as PdfjsLib);
}

describe('PdfCanvasViewer', () => {
    let createObjectURL: ReturnType<typeof vi.spyOn>;
    let revokeObjectURL: ReturnType<typeof vi.spyOn>;

    beforeEach(() => {
        vi.mocked(ladePdfjs).mockResolvedValue(null);
        let zaehler = 0;
        vi.stubGlobal('fetch', vi.fn(async () => ({
            ok: true,
            status: 200,
            blob: async () => pdfBlob('%PDF-1.4 test'),
        })));
        createObjectURL = vi.spyOn(URL, 'createObjectURL').mockImplementation(() => `blob:test/${++zaehler}`);
        revokeObjectURL = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => { });
    });

    afterEach(() => {
        cleanup();
        druckFrames().forEach(frame => frame.remove());
        vi.unstubAllGlobals();
        vi.restoreAllMocks();
    });

    /** Wartet, bis die Bytes geladen sind und der Knopf freigeschaltet ist. */
    async function druckKnopf(): Promise<HTMLElement> {
        // Erst nach dem Laden steht fest, ob Canvas oder iframe-Fallback – der Knopf kann dabei
        // neu entstehen. Deshalb bei jedem Versuch frisch suchen.
        await waitFor(() => expect(screen.getByRole('button', { name: 'Drucken' })).toBeEnabled());
        return screen.getByRole('button', { name: 'Drucken' });
    }

    it('bietet standardmäßig einen Drucken-Knopf an', async () => {
        render(<PdfCanvasViewer url="/api/projekte/export-pdf" />);

        await waitFor(() => expect(fetch).toHaveBeenCalled());
        expect(screen.getByRole('button', { name: 'Drucken' })).toBeInTheDocument();
    });

    it('blendet den Drucken-Knopf aus, wenn er nicht gewünscht ist', async () => {
        render(<PdfCanvasViewer url="/api/projekte/export-pdf" showPrintButton={false} />);

        await waitFor(() => expect(fetch).toHaveBeenCalled());
        expect(screen.queryByRole('button', { name: 'Drucken' })).not.toBeInTheDocument();
    });

    it('sperrt den Drucken-Knopf, solange das Dokument noch nicht geladen ist', async () => {
        // Der Fetch bleibt offen – es gibt also noch keine Bytes zum Drucken.
        vi.stubGlobal('fetch', vi.fn(() => new Promise(() => { })));
        render(<PdfCanvasViewer url="/api/projekte/export-pdf" />);

        expect(await screen.findByRole('button', { name: 'Drucken' })).toBeDisabled();
        expect(druckFrames()).toHaveLength(0);
    });

    it('hängt beim Klick genau ein unsichtbares Druck-iframe an die Seite', async () => {
        const user = userEvent.setup();
        render(<PdfCanvasViewer url="/api/projekte/export-pdf" />);

        await user.click(await druckKnopf());

        const frames = druckFrames();
        expect(frames).toHaveLength(1);
        expect(frames[0].style.visibility).toBe('hidden');
    });

    it('behält das Druck-iframe, wenn die Vorschau während des Drucks geschlossen wird', async () => {
        const user = userEvent.setup();
        const { unmount } = render(<PdfCanvasViewer url="/api/projekte/export-pdf" />);

        await user.click(await druckKnopf());
        unmount();

        // Würde das iframe beim Schließen mit entfernt, bräche der laufende Druck ab.
        expect(druckFrames()).toHaveLength(1);
    });

    it('druckt aus den geladenen Bytes statt aus der Quell-URL', async () => {
        stubPdfjs();
        const user = userEvent.setup();
        render(<PdfCanvasViewer url="/api/projekte/export-pdf" />);

        await user.click(await druckKnopf());

        // Eine eigens erzeugte Object-URL landet im Frame – nicht die rohe Server-URL.
        expect(createObjectURL).toHaveBeenCalled();
        expect(druckFrames()[0].getAttribute('src')).toMatch(/^blob:/);
    });

    it('druckt nach einem gescheiterten Dokumentwechsel nicht mehr das vorherige PDF', async () => {
        stubPdfjs();
        const ersterBlob = pdfBlob('%PDF-1.4 dokument-A');
        let aufruf = 0;
        vi.stubGlobal('fetch', vi.fn(async () => {
            aufruf += 1;
            if (aufruf === 1) return { ok: true, status: 200, blob: async () => ersterBlob };
            throw new Error('Netzwerkfehler');
        }));

        const { rerender } = render(<PdfCanvasViewer url="/dokument-a.pdf" />);
        await druckKnopf();

        rerender(<PdfCanvasViewer url="/dokument-b.pdf" />);

        // Dokument B ließ sich nicht laden – dann darf nichts mehr das noch im
        // Speicher liegende Dokument A ausdrucken: Es gibt keinen Drucken-Knopf mehr.
        await waitFor(() => expect(screen.getByTestId('pdf-fallback-error')).toBeInTheDocument());
        expect(screen.queryByRole('button', { name: 'Drucken' })).not.toBeInTheDocument();
        expect(druckFrames()).toHaveLength(0);
    });

    it('gibt die Object-URL des Drucks wieder frei, sobald der Druckdialog endet', async () => {
        stubPdfjs();
        const user = userEvent.setup();
        render(<PdfCanvasViewer url="/api/projekte/export-pdf" />);

        await user.click(await druckKnopf());
        const frame = druckFrames()[0];
        const genutzteUrl = frame.getAttribute('src');

        // jsdom lädt blob:-URLs nicht, deshalb den Ladevorgang selbst auslösen.
        frame.dispatchEvent(new Event('load'));
        frame.contentWindow?.dispatchEvent(new Event('afterprint'));

        await waitFor(() => expect(revokeObjectURL).toHaveBeenCalledWith(genutzteUrl));
        expect(druckFrames()).toHaveLength(0);
    });

    it('validiert den Blob im Fallback und lehnt HTML-Inhalte ohne iframe-Erzeugung ab (CodeQL DOM-XSS Schutz)', async () => {
        // Fallback-Modus (kein PDF.js) mit HTML-Antwort statt PDF
        const htmlBlob = new Blob(['<!DOCTYPE html><html><body><script>alert(1)</script></body></html>'], { type: 'text/html' });
        vi.stubGlobal('fetch', vi.fn(async () => ({
            ok: true,
            status: 200,
            blob: async () => htmlBlob,
        })));

        render(<PdfCanvasViewer url="/api/projekte/export-html-as-pdf" />);

        // Es darf KEINE Object-URL erzeugt werden
        await waitFor(() => expect(screen.getByTestId('pdf-fallback-error')).toBeInTheDocument());
        expect(createObjectURL).not.toHaveBeenCalled();

        // Es darf KEIN Vorschau-iframe existieren
        expect(document.querySelector('iframe[title="PDF Vorschau"]')).toBeNull();
    });

    it('zeigt beim Laden keinen Fehler und bei einem Ladefehler nur die Meldung, ohne Drucken-Knopf darüber', async () => {
        let antworten: (wert: unknown) => void = () => {};
        vi.stubGlobal('fetch', vi.fn(() => new Promise(r => { antworten = r; })));
        render(<PdfCanvasViewer url="/api/dokumente/41" className="w-full h-full rounded-lg overflow-y-auto" />);

        expect(await screen.findByText('PDF wird geladen …')).toBeInTheDocument();
        expect(screen.queryByTestId('pdf-fallback-error')).not.toBeInTheDocument();

        antworten({ ok: false, status: 500, blob: async () => new Blob() });
        const fehler = await screen.findByTestId('pdf-fallback-error');
        expect(fehler).toHaveTextContent('PDF konnte nicht geladen werden.');
        expect(fehler).toHaveAttribute('role', 'alert');
        expect(screen.queryByRole('button', { name: 'Drucken' })).not.toBeInTheDocument();
        expect(screen.queryByText('PDF wird geladen …')).not.toBeInTheDocument();
    });
});
