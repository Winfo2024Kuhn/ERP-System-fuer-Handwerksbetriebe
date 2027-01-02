import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { FileText, ImageOff, ZoomIn } from 'lucide-react';
import DocumentPreviewModal from '../DocumentPreviewModal';
import { Button } from '../ui/button';
import { ImageViewer } from '../ui/image-viewer';
import { PdfCanvasViewer } from '../ui/PdfCanvasViewer';
import { toSafeResourceUrl } from '../../lib/htmlSanitizer';
import { cn } from '../../lib/utils';

interface Props {
    url: string;
    mimeType?: string | null;
    dateiname?: string | null;
    className?: string;
    /** Der Beleg ist zu sehen, oder es steht fest, dass es nichts zu sehen gibt. */
    onBereit?: () => void;
}

/** Bild oder PDF eines Belegs, vom Server oder als gewählte Datei (Blob-Adresse). Bilder lassen sich per Klick groß ansehen, Fehler zeigen eine Kachel. */
export function DateiVorschau({ url, mimeType, dateiname, className, onBereit }: Props) {
    const [zustand, setZustand] = useState<'laedt' | 'da' | 'fehler'>('laedt');
    const [gross, setGross] = useState(false);
    const src = toSafeResourceUrl(url);
    const name = dateiname ?? 'Beleg';
    const istPdf = mimeType?.includes('pdf') || dateiname?.toLowerCase().endsWith('.pdf');

    const istBild = !istPdf && mimeType?.startsWith('image/');
    const meldeBereit = useRef(onBereit);
    useLayoutEffect(() => { meldeBereit.current = onBereit; });
    // Ein PDF meldet sich selbst.
    const bereit = !istPdf && (!istBild || zustand !== 'laedt');
    useEffect(() => { if (bereit) meldeBereit.current?.(); }, [bereit]);

    if (istPdf) {
        return (
            <div className={cn('flex flex-col gap-2', className)}>
                <PdfCanvasViewer url={src} showPrintButton={false} onBereit={onBereit} className="min-h-0 w-full flex-1 overflow-y-auto rounded-lg border border-slate-200" />
                <Button type="button" variant="outline" size="sm" aria-label={`${name} groß ansehen`} onClick={() => setGross(true)} className="self-start max-lg:min-h-11"><ZoomIn className="h-4 w-4" aria-hidden="true" />Groß ansehen</Button>
                {gross && <DocumentPreviewModal isPdf doc={{ url: src, title: name }} onClose={() => setGross(false)} />}
            </div>
        );
    }
    if (!istBild || zustand === 'fehler') {
        const Symbol = zustand === 'fehler' ? ImageOff : FileText;
        return (
            <div className={cn('flex flex-col items-center justify-center gap-2 rounded-lg bg-slate-100 p-6 text-center text-sm text-slate-600', className)}>
                <Symbol className="h-10 w-10 text-slate-400" aria-hidden="true" />
                <p>{zustand === 'fehler' ? 'Das Bild lässt sich nicht anzeigen.' : mimeType ? name : 'Zu diesem Beleg gibt es keine Datei.'}</p>
                {mimeType && !src.startsWith('blob:') && <a href={src} target="_blank" rel="noopener noreferrer" className="font-medium text-rose-700 underline">Datei öffnen</a>}
            </div>
        );
    }
    return (
        <>
            <button type="button" onClick={() => setGross(true)} aria-label={`${name} groß ansehen`}
                className={cn('group relative flex items-center justify-center overflow-hidden rounded-lg bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500', className)}>
                {zustand === 'laedt' && <span className="absolute inset-0 bg-slate-200 motion-safe:animate-pulse" aria-hidden="true" />}
                <img src={src} alt={name} onLoad={() => setZustand('da')} onError={() => setZustand('fehler')} className="max-h-full max-w-full object-contain" />
                <span className="absolute bottom-3 right-3 inline-flex items-center gap-1.5 rounded-lg bg-white/95 px-2.5 py-1.5 text-xs font-medium text-slate-700 shadow-sm">
                    <ZoomIn className="h-4 w-4" aria-hidden="true" />Groß ansehen
                </span>
            </button>
            {gross && <ImageViewer src={src} alt={name} onClose={() => setGross(false)} />}
        </>
    );
}
