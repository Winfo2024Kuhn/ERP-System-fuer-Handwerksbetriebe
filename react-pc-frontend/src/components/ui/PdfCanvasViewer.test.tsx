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

    it('zeigt einen als Foto gescannten Beleg als Bild statt einer Fehlermeldung', async () => {
        const jpeg = new Blob([new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 16])], { type: 'image/jpeg' });
        vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, status: 200, blob: async () => jpeg })));
        render(<PdfCanvasViewer url="/api/lieferant-dokumente/7/download" />);
        const bild = await screen.findByRole('img', { name: 'Dokument' });
        expect(bild).toHaveAttribute('src', expect.stringMatching(/^blob:/));
        expect(screen.queryByTestId('pdf-fallback-error')).not.toBeInTheDocument();
        // Der Druckweg ist nur für PDFs gebaut.
        expect(screen.queryByRole('button', { name: 'Drucken' })).not.toBeInTheDocument();
    });

    /** Liefert je URL eine Datei und zählt die Abrufe. */
    function dateien(inhalte: Record<string, Blob>) {
        const abrufe: string[] = [];
        vi.stubGlobal('fetch', vi.fn(async (url: string) => {
            abrufe.push(url);
            return { ok: true, status: 200, blob: async () => inhalte[url] };
        }));
        return abrufe;
    }
    const foto = () => new Blob([new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 16])], { type: 'image/jpeg' });
    const heic = () => new Blob(['\0\0\0\x18ftypheic'], { type: 'image/heic' });

    it('lädt ein Bild nur einmal und zeigt das nächste PDF wieder normal statt im Ersatzfenster', async () => {
        stubPdfjs();
        const abrufe = dateien({ '/foto': foto(), '/rechnung': pdfBlob('%PDF-1.4 test') });
        const { rerender } = render(<PdfCanvasViewer url="/foto" />);
        const bildUrl = (await screen.findByRole('img', { name: 'Dokument' })).getAttribute('src');
        expect(abrufe).toEqual(['/foto']);

        rerender(<PdfCanvasViewer url="/rechnung" />);
        await druckKnopf();
        expect(screen.getByRole('button', { name: 'Vergrößern' })).toBeInTheDocument();
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
        expect(screen.queryByRole('img')).not.toBeInTheDocument();
        expect(abrufe).toEqual(['/foto', '/rechnung']);
        expect(revokeObjectURL).toHaveBeenCalledWith(bildUrl);
    });

    it('zeigt nach einem Ladefehler das nächste PDF wieder normal', async () => {
        stubPdfjs();
        vi.stubGlobal('fetch', vi.fn(async (url: string) => {
            if (url === '/kaputt') throw new TypeError('Failed to fetch');
            return { ok: true, status: 200, blob: async () => pdfBlob('%PDF-1.4 test') };
        }));
        const { rerender } = render(<PdfCanvasViewer url="/kaputt" />);
        await screen.findByTestId('pdf-fallback-error');
        rerender(<PdfCanvasViewer url="/rechnung" />);
        await druckKnopf();
        expect(screen.queryByTestId('pdf-fallback-error')).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Vergrößern' })).toBeInTheDocument();
    });

    it('lässt eine verspätete Antwort nicht das neuere Dokument überschreiben', async () => {
        stubPdfjs();
        let spaet: (wert: unknown) => void = () => {};
        vi.stubGlobal('fetch', vi.fn((url: string) => url === '/langsam'
            ? new Promise(r => { spaet = r; })
            : Promise.resolve({ ok: true, status: 200, blob: async () => pdfBlob('%PDF-1.4 test') })));
        const { rerender } = render(<PdfCanvasViewer url="/langsam" />);
        await waitFor(() => expect(fetch).toHaveBeenCalledWith('/langsam'));
        rerender(<PdfCanvasViewer url="/rechnung" />);
        await druckKnopf();
        spaet({ ok: true, status: 200, blob: async () => foto() });
        await new Promise(r => setTimeout(r, 20));
        expect(screen.queryByRole('img')).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Drucken' })).toBeEnabled();
    });

    it.each([['mit PDF.js', true], ['ohne PDF.js', false]])('sagt bei einem iPhone-Foto, was zu tun ist (%s)', async (_name, mitPdfjs) => {
        if (mitPdfjs) stubPdfjs();
        dateien({ '/heic': heic() });
        const { unmount } = render(<PdfCanvasViewer url="/heic" herunterladenVorhanden />);
        expect((await screen.findByRole('alert')).textContent).toBe('Dieses Foto kann hier nicht angezeigt werden. Lade es herunter, um es anzusehen.');
        unmount();
        // Ohne Knopf zum Herunterladen kein Rat, dem niemand folgen kann.
        render(<PdfCanvasViewer url="/heic" />);
        expect((await screen.findByRole('alert')).textContent).toBe('Dieses Foto kann hier nicht angezeigt werden.');
    });

    it('zeigt eine HTML-Fehlerseite nie als Bild, auch wenn sie sich als Bild ausgibt', async () => {
        const html = new Blob(['<html></html>'], { type: 'image/png' });
        vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, status: 200, blob: async () => html })));
        render(<PdfCanvasViewer url="/api/lieferant-dokumente/8/download" />);
        expect(await screen.findByTestId('pdf-fallback-error')).toBeInTheDocument();
        expect(screen.queryByRole('img')).not.toBeInTheDocument();
    });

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

    it('meldet sich bereit, sobald etwas zu sehen ist: Seiten, Bild oder Fehlermeldung', async () => {
        stubPdfjs();
        vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(400);
        dateien({ '/rechnung': pdfBlob('%PDF-1.4 test'), '/foto': foto(), '/kaputt': new Blob(['nichts']) });
        for (const url of ['/rechnung', '/foto', '/kaputt']) {
            const onBereit = vi.fn();
            render(<PdfCanvasViewer url={url} onBereit={onBereit} />);
            expect(onBereit).not.toHaveBeenCalled();
            await waitFor(() => expect(onBereit).toHaveBeenCalled());
            cleanup();
        }
    });

    it('zeichnet die Seiten nach, wenn die Vorschau beim Laden noch verborgen war', async () => {
        stubPdfjs();
        let breite = 0;
        let melde = () => { };
        vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockImplementation(() => breite);
        const original = window.ResizeObserver;
        window.ResizeObserver = class { constructor(rueckruf: () => void) { melde = rueckruf; } observe() { } unobserve() { } disconnect() { } } as unknown as typeof ResizeObserver;
        const { container } = render(<PdfCanvasViewer url="/rechnung" />);
        await druckKnopf();
        expect(container.querySelector('canvas')).toBeNull();
        breite = 400;
        melde();
        await waitFor(() => expect(container.querySelector('canvas')).not.toBeNull());
        window.ResizeObserver = original;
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
