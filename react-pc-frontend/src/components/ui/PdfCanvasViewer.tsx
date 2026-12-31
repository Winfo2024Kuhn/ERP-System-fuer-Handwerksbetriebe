import { useCallback, useLayoutEffect, useRef, useEffect, useState } from 'react';
import { ZoomIn, ZoomOut, Maximize2, Printer } from 'lucide-react';
import { ladePdfjs, oeffnePdf } from '../../lib/pdfjs';
import { toSafeResourceUrl } from '../../lib/htmlSanitizer';
import { istBildBlob, istHeicBlob } from '../../lib/bildErkennung';
import { istPdfBlob, oeffneDruckFenster } from '../../lib/pdfDrucken';

/* eslint-disable @typescript-eslint/no-explicit-any */

interface PdfCanvasViewerProps {
    url: string;
    className?: string;
    /** Zoom-Steuerung ein-/ausblenden (Standard: an). */
    showZoomControls?: boolean;
    /**
     * Drucken-Knopf ein-/ausblenden (Standard: an).
     * Drucken ist rein lesend auf einem bereits erzeugten PDF und löst keine Buchung aus –
     * der GoBD-Pfad "buchen & sperren" hängt am Dokument-Editor, der ein neues PDF erzeugt.
     */
    showPrintButton?: boolean;
    /** Neben der Vorschau steht ein Knopf zum Herunterladen. Nur dann rät die Meldung dazu. */
    herunterladenVorhanden?: boolean;
    /** Es ist etwas zu sehen: die Seiten, ein Bild oder die Fehlermeldung. */
    onBereit?: () => void;
}

/** Was statt eines PDFs zu sehen ist: ein Bild, die Meldung zum iPhone-Foto oder der Ladefehler. */
type Ersatz = { art: 'BILD'; bildUrl: string } | { art: 'HEIC' } | { art: 'FEHLER' };

async function ersatzArt(blob: Blob): Promise<Ersatz['art']> {
    if (await istBildBlob(blob)) return 'BILD';
    return await istHeicBlob(blob) ? 'HEIC' : 'FEHLER';
}

const ZOOM_MIN = 0.5;
const ZOOM_MAX = 4;
const ZOOM_STEP = 0.25;

function clampZoom(z: number): number {
    return Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, Math.round(z * 100) / 100));
}

function buildSafePdfIframeSrc(rawUrl?: string | null): string | undefined {
    const safeUrl = toSafeResourceUrl(rawUrl);
    if (!safeUrl || !safeUrl.startsWith('blob:')) {
        return undefined;
    }

    return `${safeUrl}#toolbar=0&navpanes=0&view=FitH`;
}

/**
 * Canvas-basierte PDF-Vorschau ohne Browser-PDF-Viewer.
 * Rendert alle Seiten als Canvas-Elemente mit HiDPI-Support.
 *
 * Zoom: Buttons in der schwebenden Toolbar oben links sowie Strg + Mausrad.
 * Das Dokument wird nur einmal pro URL geladen (fetch + parse); ein Zoom-Wechsel
 * rendert lediglich neu – ohne erneuten Netzwerk-Request.
 *
 * Drucken: Gedruckt wird das echte PDF (über ein unsichtbares iframe), nicht die
 * Canvas-Vorschau – dadurch bleiben Schrift und Layout in Druckqualität erhalten.
 *
 * Ist die Datei gar kein PDF, sondern ein Foto (mit dem Handy gescannter Beleg), zeigt sie
 * das Bild. So öffnen sich Lieferanten-Dokumente überall gleich, egal wie sie ins Programm kamen.
 *
 * Fallback auf iframe mit ausgeblendetem Toolbar falls PDF.js nicht verfügbar.
 */
export function PdfCanvasViewer({ url, className, showZoomControls = true, showPrintButton = true, herunterladenVorhanden = false, onBereit }: PdfCanvasViewerProps) {
    const bereitRef = useRef(onBereit);
    useLayoutEffect(() => { bereitRef.current = onBereit; });
    const scrollContainerRef = useRef<HTMLDivElement>(null);
    const canvasContainerRef = useRef<HTMLDivElement>(null);
    const pdfDocRef = useRef<any>(null);
    /**
     * Bytes des geladenen PDFs samt zugehöriger Quell-URL – wird zum Drucken wiederverwendet,
     * statt erneut zu laden. Die URL wird mitgeführt, damit nach einem Dokumentwechsel niemals
     * das vorherige PDF gedruckt wird. Beide Pfade (Canvas und iframe-Fallback) füllen dieselbe Ref.
     */
    const pdfBlobRef = useRef<{ src: string; blob: Blob } | null>(null);
    const renderingRef = useRef(false);
    const rerenderPendingRef = useRef(false);
    const [pageCount, setPageCount] = useState(0);
    /**
     * URL, zu der druckbare Bytes bereitliegen. Bewusst die URL statt eines Booleans:
     * So prüft die Anzeige exakt dieselbe Bedingung wie `handlePrint` – eine Wahrheit statt zwei.
     */
    const [readySrc, setReadySrc] = useState<string | null>(null);
    const [useFallback, setUseFallback] = useState(false);
    const [fallbackBlobUrl, setFallbackBlobUrl] = useState<string | null>(null);
    /** Gesetzt, wenn die Datei kein PDF ist oder der Abruf endgültig gescheitert ist. */
    const [ersatz, setErsatz] = useState<Ersatz | null>(null);
    const [zoom, setZoom] = useState(1);
    const zoomRef = useRef(1);
    // Vor allen übrigen Effekten abgleichen: renderPages liest den Zoom über die Ref.
    useLayoutEffect(() => { zoomRef.current = zoom; }, [zoom]);

    /**
     * Rendert alle Seiten des bereits geladenen Dokuments auf Basis von Container-Breite × Zoom.
     * Wurde während eines Renders ein weiterer angefordert, folgt er direkt danach in derselben Schleife.
     */
    const renderPages = useCallback(async () => {
        let nochmal = true;
        while (nochmal) {
            nochmal = false;
            const doc = pdfDocRef.current;
            const container = canvasContainerRef.current;
            const scroller = scrollContainerRef.current;
            if (!doc || !container || !scroller) return;

            const containerWidth = scroller.clientWidth;
            // Verborgen (Handy zeigt erst die Angaben): Gezeichnet wird, sobald die Fläche sichtbar ist.
            if (containerWidth <= 0) { bereitRef.current?.(); return; }

            // Läuft schon ein Render? Dann nur vormerken – verhindert überlappende Renders bei schnellem Zoomen.
            if (renderingRef.current) { rerenderPendingRef.current = true; return; }
            renderingRef.current = true;

            try {
                const z = zoomRef.current;
                // In ein Fragment rendern und erst am Ende atomar einhängen → kein Flackern.
                const frag = document.createDocumentFragment();
                for (let i = 1; i <= doc.numPages; i++) {
                    const page = await doc.getPage(i);
                    const defaultViewport = page.getViewport({ scale: 1 });
                    const fitScale = containerWidth / defaultViewport.width;
                    const viewport = page.getViewport({ scale: fitScale * z });

                    const canvas = document.createElement('canvas');

                    const dpr = window.devicePixelRatio || 1;
                    canvas.width = Math.floor(viewport.width * dpr);
                    canvas.height = Math.floor(viewport.height * dpr);
                    canvas.style.width = `${Math.floor(viewport.width)}px`;
                    canvas.style.height = `${Math.floor(viewport.height)}px`;
                    canvas.style.display = 'block';

                    const wrapper = document.createElement('div');
                    wrapper.style.background = 'white';
                    wrapper.style.lineHeight = '0';
                    // fit-content + margin auto: zentriert bei Zoom < 100%, links bündig + Scrollbar bei Überbreite.
                    wrapper.style.width = 'fit-content';
                    wrapper.style.margin = '0 auto';
                    if (i < doc.numPages) {
                        wrapper.style.marginBottom = '8px';
                    }
                    wrapper.appendChild(canvas);
                    frag.appendChild(wrapper);

                    await page.render({ canvas, viewport, transform: dpr === 1 ? undefined : [dpr, 0, 0, dpr, 0, 0] }).promise;
                }
                container.replaceChildren(frag);
                bereitRef.current?.();
            } catch {
                // Ein inzwischen abgelöstes Dokument darf das neue nicht in den Ersatzmodus ziehen.
                if (doc === pdfDocRef.current) setUseFallback(true);
            } finally {
                renderingRef.current = false;
                if (rerenderPendingRef.current) {
                    rerenderPendingRef.current = false;
                    nochmal = true;
                }
            }
        }
    }, []);

    /**
     * Lädt das Dokument (fetch + parse) und rendert es anschließend. Ein Bild wird aus denselben
     * Bytes gezeigt, ohne zweiten Abruf. `istAktuell` wird false, sobald eine andere URL angezeigt wird.
     */
    const loadDocument = useCallback((pdfUrl: string, istAktuell: () => boolean, zeigeErsatz: (blob: Blob) => Promise<void>) => ladePdfjs().then(async (pdfjsLib) => {
        if (!istAktuell()) return;
        if (!pdfjsLib) {
            setUseFallback(true);
            return;
        }
        // Sofort verwerfen: Ab hier gehört das alte PDF nicht mehr zur angezeigten URL.
        // Schlägt das Laden fehl, bleibt so nichts Veraltetes zum Drucken übrig.
        pdfBlobRef.current = null;
        setReadySrc(null);
        try {
            const response = await fetch(pdfUrl);
            if (!response.ok) throw new Error(`HTTP ${response.status}`);
            // Umweg über den Blob, damit dieselben Bytes auch zum Drucken zur Verfügung
            // stehen – PDF.js übernimmt den ArrayBuffer und leert ihn dabei.
            const blob = await response.blob();
            if (!(await istPdfBlob(blob))) {
                await zeigeErsatz(blob);
                return;
            }
            const data = await blob.arrayBuffer();
            if (!istAktuell()) return;
            pdfBlobRef.current = { src: pdfUrl, blob };
            setReadySrc(pdfUrl);

            if (pdfDocRef.current) {
                try { pdfDocRef.current.destroy(); } catch { /* ok */ }
            }

            const loadingTask = oeffnePdf(pdfjsLib, data);
            const doc = await loadingTask.promise;
            if (!istAktuell()) { void loadingTask.destroy(); return; }
            pdfDocRef.current = doc;
            setPageCount(doc.numPages);
            await renderPages();
        } catch {
            if (istAktuell()) setUseFallback(true);
        }
    }), [renderPages]);

    /**
     * Druckt das Original-PDF – bevorzugt aus den bereits geladenen Bytes, damit
     * nichts erneut über das Netz muss.
     *
     * Der Abgleich auf `url` ist entscheidend: Nach einem Dokumentwechsel darf nie
     * das vorherige PDF im Drucker landen.
     */
    const handlePrint = useCallback(() => {
        const cached = pdfBlobRef.current;
        if (!cached || cached.src !== url) return;
        // Frische Object-URL pro Druck – der Druck-Frame gibt sie selbst wieder frei.
        // Dadurch kann kein Aufräumen der Vorschau die Quelle unter dem Druck wegziehen.
        oeffneDruckFenster(URL.createObjectURL(cached.blob), true);
    }, [url]);

    /** Ohne Bytes zur aktuell angezeigten URL würde ein leeres Dokument im Drucker landen. */
    const canPrint = readySrc === url;

    // Neue URL: Zoom und Ersatzanzeige beim Rendern zurücksetzen (geladen wird im Effekt darunter).
    // Ein Bild oder ein Ladefehler sagt nichts über das nächste Dokument.
    const [zoomFuerUrl, setZoomFuerUrl] = useState(url);
    if (zoomFuerUrl !== url) {
        setZoomFuerUrl(url);
        setZoom(1);
        setErsatz(null);
        setUseFallback(false);
    }

    // Dokument (neu) laden, wenn sich die URL ändert.
    useEffect(() => {
        if (!url) return;
        if (useFallback) return;
        let abgeloest = false;
        let bildUrl: string | null = null;
        void loadDocument(url, () => !abgeloest, async blob => {
            const art = await ersatzArt(blob);
            if (abgeloest) return;
            // Das vorige PDF ist nicht mehr zu sehen und darf später nicht kurz aufblitzen.
            try { pdfDocRef.current?.destroy(); } catch { /* ok */ }
            pdfDocRef.current = null;
            setPageCount(0);
            if (art === 'BILD') bildUrl = URL.createObjectURL(blob);
            setErsatz(bildUrl ? { art: 'BILD', bildUrl } : { art: art === 'HEIC' ? 'HEIC' : 'FEHLER' });
        });
        return () => {
            abgeloest = true;
            if (bildUrl) URL.revokeObjectURL(bildUrl);
        };
    }, [url, loadDocument, useFallback]);

    // Bei Zoom-Änderung nur neu rendern (kein erneuter Fetch).
    useEffect(() => {
        if (useFallback) return;
        if (!pdfDocRef.current) return;
        void renderPages();
    }, [zoom, renderPages, useFallback]);

    // Resize-Handler – Fit-Breite an neue Container-Größe anpassen.
    useEffect(() => {
        if (useFallback) return;
        let timer: ReturnType<typeof setTimeout>;
        const onResize = () => {
            clearTimeout(timer);
            timer = setTimeout(() => { void renderPages(); }, 300);
        };
        window.addEventListener('resize', onResize);
        return () => { clearTimeout(timer); window.removeEventListener('resize', onResize); };
    }, [renderPages, useFallback]);

    // Beim Laden noch verborgen: nachzeichnen, sobald die Fläche eine Breite bekommt.
    useEffect(() => {
        const el = scrollContainerRef.current;
        if (!el || useFallback || typeof ResizeObserver === 'undefined') return;
        let verborgen = el.clientWidth <= 0;
        const beobachter = new ResizeObserver(() => {
            const jetztVerborgen = el.clientWidth <= 0;
            if (verborgen && !jetztVerborgen) void renderPages();
            verborgen = jetztVerborgen;
        });
        beobachter.observe(el);
        return () => beobachter.disconnect();
    }, [renderPages, useFallback]);

    useEffect(() => {
        if (ersatz || fallbackBlobUrl) bereitRef.current?.();
    }, [ersatz, fallbackBlobUrl]);

    // Strg + Mausrad zoomt (native, nicht-passiver Listener wegen preventDefault).
    useEffect(() => {
        const el = scrollContainerRef.current;
        if (!el || useFallback) return;
        const onWheel = (e: WheelEvent) => {
            if (!e.ctrlKey) return;
            e.preventDefault();
            setZoom(z => clampZoom(e.deltaY < 0 ? z + ZOOM_STEP : z - ZOOM_STEP));
        };
        el.addEventListener('wheel', onWheel, { passive: false });
        return () => el.removeEventListener('wheel', onWheel);
    }, [useFallback]);

    // Fallback-Pfad: PDF als Blob laden, damit das iframe auch extern gehostete PDFs
    // mit X-Frame-Options anzeigen kann (blob:// ist immer same-origin). Erst danach iframe.
    // Auch hier zuerst verwerfen: Solange die neuen Bytes fehlen, darf nichts Altes gedruckt werden.
    // Die Druckfreigabe wird beim Rendern zurückgenommen, die Bytes im Effekt darunter.
    const fallbackFuer = useFallback && url ? url : null;
    const [fallbackGestartetFuer, setFallbackGestartetFuer] = useState<string | null>(null);
    if (fallbackGestartetFuer !== fallbackFuer) {
        setFallbackGestartetFuer(fallbackFuer);
        setErsatz(null);
        if (fallbackFuer) setReadySrc(null);
    }

    useEffect(() => {
        if (!useFallback || !url) return;
        let createdUrl: string | null = null;
        let cancelled = false;
        pdfBlobRef.current = null;
        fetch(url)
            .then(async res => {
                if (!res.ok) throw new Error(`HTTP ${res.status}`);
                const blob = await res.blob();
                return { blob, art: await istPdfBlob(blob) ? 'PDF' as const : await ersatzArt(blob) };
            })
            .then(({ blob, art }) => {
                if (cancelled) return;
                if (art === 'HEIC' || art === 'FEHLER') { setErsatz({ art }); return; }
                createdUrl = URL.createObjectURL(blob);
                if (art === 'BILD') { setErsatz({ art, bildUrl: createdUrl }); return; }
                setFallbackBlobUrl(createdUrl);
                // Der Druck bekommt den Blob, nicht diese URL – die wird beim Aufräumen
                // freigegeben und würde einen laufenden Druck sonst ins Leere laufen lassen.
                pdfBlobRef.current = { src: url, blob };
                setReadySrc(url);
            })
            .catch(() => {
                if (cancelled) return;
                setFallbackBlobUrl(null);
                setErsatz({ art: 'FEHLER' });
            });
        return () => {
            cancelled = true;
            if (createdUrl) URL.revokeObjectURL(createdUrl);
            setFallbackBlobUrl(null);
        };
    }, [useFallback, url]);

    // Cleanup
    useEffect(() => {
        return () => {
            if (pdfDocRef.current) {
                try { pdfDocRef.current.destroy(); } catch { /* ok */ }
                pdfDocRef.current = null;
            }
            // Der Blob wird einfach losgelassen (GC). Bewusst kein Aufräumen des Druck-Frames:
            // Der lebt außerhalb der Komponente weiter, damit ein laufender Druck nicht abbricht,
            // wenn die Vorschau geschlossen wird.
            pdfBlobRef.current = null;
        };
    }, []);

    const zoomLabel = `${Math.round(zoom * 100)}%`;
    const btnClass = "p-1 rounded-full text-slate-600 hover:bg-slate-100 disabled:opacity-40 disabled:hover:bg-transparent transition-colors";
    const toolbarPillClass = "flex items-center gap-0.5 bg-white/90 backdrop-blur-sm rounded-full border border-slate-200 shadow-sm px-1 py-0.5 pointer-events-auto";

    // Deckt beide Fälle ehrlich ab: noch am Laden und dauerhaft nicht ladbar.
    const nichtBereitHinweis = "Dokument steht noch nicht zum Drucken bereit";
    const printButton = (
        <button
            type="button"
            onClick={handlePrint}
            disabled={!canPrint}
            title={canPrint ? "Drucken" : nichtBereitHinweis}
            aria-label="Drucken"
            className={btnClass}
        >
            <Printer className="w-4 h-4" />
        </button>
    );

    if (ersatz?.art === 'BILD') {
        return (
            <div className={className || "w-full h-[70vh] rounded-lg overflow-y-auto"} style={{ background: '#f8fafc' }}>
                <img src={toSafeResourceUrl(ersatz.bildUrl)} alt="Dokument" className="mx-auto block max-w-full" />
            </div>
        );
    }
    // Nur die Meldung, mittig in der Fläche. Ohne Dokument gibt es nichts zu drucken,
    // also auch keinen Knopf, der über der Meldung liegen könnte.
    if (ersatz) {
        return (
            <div className={className || "w-full h-[70vh] rounded-lg border border-slate-200 bg-white"}>
                <div
                    role="alert"
                    data-testid="pdf-fallback-error"
                    className="flex h-full min-h-48 w-full items-center justify-center p-6 text-center text-sm text-slate-600"
                >
                    {ersatz.art === 'FEHLER'
                        ? 'PDF konnte nicht geladen werden.'
                        : `Dieses Foto kann hier nicht angezeigt werden.${herunterladenVorhanden ? ' Lade es herunter, um es anzusehen.' : ''}`}
                </div>
            </div>
        );
    }

    if (useFallback) {
        const iframeSrc = fallbackBlobUrl ? buildSafePdfIframeSrc(fallbackBlobUrl) : undefined;
        return (
            <div className="relative w-full h-full">
                {showPrintButton && (
                    <div className="absolute top-2 left-2 z-20 pointer-events-none">
                        <div className={toolbarPillClass}>{printButton}</div>
                    </div>
                )}
                {iframeSrc ? (
                    <iframe
                        src={iframeSrc}
                        className={className || "w-full h-[70vh] rounded-lg border border-slate-200"}
                        style={{ background: 'white' }}
                        title="PDF Vorschau"
                    />
                ) : (
                    <div className={className || "w-full h-[70vh] rounded-lg border border-slate-200 bg-white"}>
                        <div role="status" className="flex h-full min-h-48 w-full items-center justify-center p-6 text-sm text-slate-500">
                            PDF wird geladen …
                        </div>
                    </div>
                )}
            </div>
        );
    }

    return (
        <div
            ref={scrollContainerRef}
            className={className || "w-full h-[70vh] rounded-lg overflow-y-auto"}
            // overflowX inline überschreibt evtl. mitgegebenes overflow-x-hidden – nötig für horizontales Scrollen beim Zoomen.
            style={{ background: '#f8fafc', overflowX: 'auto' }}
        >
            {(showZoomControls || showPrintButton || pageCount > 0) && (
                <div className="sticky top-0 left-0 z-20 flex items-center justify-between px-3 py-1.5 pointer-events-none">
                    {showZoomControls ? (
                        <div className={toolbarPillClass}>
                            <button
                                type="button"
                                onClick={() => setZoom(z => clampZoom(z - ZOOM_STEP))}
                                disabled={zoom <= ZOOM_MIN}
                                title="Verkleinern"
                                aria-label="Verkleinern"
                                className={btnClass}
                            >
                                <ZoomOut className="w-4 h-4" />
                            </button>
                            <span className="text-[11px] tabular-nums text-slate-600 w-10 text-center select-none">
                                {zoomLabel}
                            </span>
                            <button
                                type="button"
                                onClick={() => setZoom(z => clampZoom(z + ZOOM_STEP))}
                                disabled={zoom >= ZOOM_MAX}
                                title="Vergrößern"
                                aria-label="Vergrößern"
                                className={btnClass}
                            >
                                <ZoomIn className="w-4 h-4" />
                            </button>
                            <button
                                type="button"
                                onClick={() => setZoom(1)}
                                title="An Breite anpassen"
                                aria-label="An Breite anpassen"
                                className={btnClass}
                            >
                                <Maximize2 className="w-4 h-4" />
                            </button>
                            {showPrintButton && (
                                <>
                                    <span className="w-px h-4 bg-slate-200 mx-0.5" aria-hidden="true" />
                                    {printButton}
                                </>
                            )}
                        </div>
                    ) : showPrintButton ? (
                        <div className={toolbarPillClass}>{printButton}</div>
                    ) : <span />}
                    {pageCount > 0 && (
                        <span className="text-[11px] text-slate-400 bg-white/80 backdrop-blur-sm px-2 py-0.5 rounded-full border border-slate-100 pointer-events-auto">
                            {pageCount} {pageCount === 1 ? 'Seite' : 'Seiten'}
                        </span>
                    )}
                </div>
            )}
            <div ref={canvasContainerRef} style={{ lineHeight: 0 }} />
        </div>
    );
}
