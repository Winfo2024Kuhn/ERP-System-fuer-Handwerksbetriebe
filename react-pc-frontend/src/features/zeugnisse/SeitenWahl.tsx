import { useEffect, useRef, useState } from 'react';
import type { PDFDocumentProxy } from 'pdfjs-dist';
import { Check } from 'lucide-react';
import { cn } from '../../lib/utils';
import { usePdfDokument } from './usePdfDokument';

interface Props {
    url: string;
    gesamt: number;
    /** Seiten je Teil, in der Reihenfolge der Teile. */
    teile: number[][];
    /** Teil, dem ein Klick die Seite gibt oder nimmt (ab 0). */
    aktiverTeil: number;
    onSeite: (seite: number) => void;
}

/** Alle Seiten der PDF als Bilder zum Anklicken. Gezeichnet wird eine Seite erst, wenn sie ins Bild kommt. */
export function SeitenWahl({ url, gesamt, teile, aktiverTeil, onSeite }: Props) {
    const { dokument, fehler } = usePdfDokument(url);
    return (
        <div className="space-y-3">
            {fehler && <p role="status" className="text-sm text-slate-600">Die Vorschau der Seiten klappt gerade nicht. Du kannst die Seiten trotzdem auswählen.</p>}
            <ul aria-label="Seiten der PDF" className="grid grid-cols-2 gap-4 xl:grid-cols-3">
                {Array.from({ length: gesamt }, (_, i) => i + 1).map(seite => {
                    const nummern = teile.flatMap((seiten, i) => (seiten.includes(seite) ? [i + 1] : []));
                    const gewaehlt = teile[aktiverTeil]?.includes(seite) ?? false;
                    const zugehoerig = nummern.length > 0 ? `Teil ${nummern.join(', ')}` : 'gehört zu keinem Zeugnis';
                    return (
                        <li key={seite}>
                            <button
                                type="button" onClick={() => onSeite(seite)} aria-pressed={gewaehlt} aria-label={`Seite ${seite}: ${zugehoerig}`}
                                className={cn(
                                    'block w-full overflow-hidden rounded-lg border-2 bg-white text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2',
                                    gewaehlt ? 'border-rose-600' : 'border-slate-200 hover:border-slate-400',
                                )}
                            >
                                <SeitenBild dokument={dokument} seite={seite} />
                                <span className="flex items-center justify-between gap-2 border-t border-slate-200 px-3 py-2 text-sm">
                                    <span className="font-medium text-slate-900">Seite {seite}</span>
                                    <span className="flex items-center gap-1 text-slate-600">
                                        {gewaehlt && <Check className="h-4 w-4 text-rose-600" aria-hidden="true" />}
                                        {nummern.length > 0 ? zugehoerig : 'frei'}
                                    </span>
                                </span>
                            </button>
                        </li>
                    );
                })}
            </ul>
        </div>
    );
}

/** Ein Blatt im Hochformat; bis es gezeichnet ist, bleibt die Fläche grau. */
function SeitenBild({ dokument, seite }: { dokument: PDFDocumentProxy | null; seite: number }) {
    const flaeche = useRef<HTMLSpanElement>(null);
    const leinwand = useRef<HTMLCanvasElement>(null);
    const [imBild, setImBild] = useState(false);

    useEffect(() => {
        const element = flaeche.current;
        if (!element || typeof IntersectionObserver === 'undefined') return;
        const beobachter = new IntersectionObserver(eintraege => {
            if (!eintraege.some(e => e.isIntersecting)) return;
            setImBild(true);
            beobachter.disconnect();
        }, { rootMargin: '300px' });
        beobachter.observe(element);
        return () => beobachter.disconnect();
    }, []);

    useEffect(() => {
        const canvas = leinwand.current;
        const breite = flaeche.current?.clientWidth ?? 0;
        if (!dokument || !imBild || !canvas || breite === 0) return;
        let abbrechen = () => { };
        let abgeloest = false;
        dokument.getPage(seite).then(blatt => {
            if (abgeloest) return;
            const massstab = (breite / blatt.getViewport({ scale: 1 }).width) * (window.devicePixelRatio || 1);
            const viewport = blatt.getViewport({ scale: massstab });
            canvas.width = Math.floor(viewport.width);
            canvas.height = Math.floor(viewport.height);
            const auftrag = blatt.render({ canvas, viewport });
            abbrechen = () => auftrag.cancel();
            return auftrag.promise;
        }).catch(() => { /* abgebrochen oder unlesbare Seite: Die Fläche bleibt grau, auswählen geht trotzdem. */ });
        return () => { abgeloest = true; abbrechen(); };
    }, [dokument, imBild, seite]);

    return (
        <span ref={flaeche} aria-hidden="true" className="flex aspect-[210/297] items-start justify-center overflow-hidden bg-slate-100">
            <canvas ref={leinwand} className="max-h-full max-w-full" />
        </span>
    );
}
