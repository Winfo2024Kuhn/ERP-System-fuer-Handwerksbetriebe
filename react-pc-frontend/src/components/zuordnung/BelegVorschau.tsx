import { Download, FileText } from 'lucide-react';
import { PdfCanvasViewer } from '../ui/PdfCanvasViewer';
import { toSafeResourceUrl } from '../../lib/htmlSanitizer';

interface Props {
    url?: string | null;
    mimeType?: string | null;
    name: string;
}

/** Linke Seite des Zuordnungsdialogs: der Beleg zum Vergleichen, mit Download. */
export function BelegVorschau({ url, mimeType, name }: Props) {
    // Nur sichere Quellen (blob:, http(s):, relative Pfade) in href/src, nie javascript: oder data:.
    const sichereUrl = toSafeResourceUrl(url) || null;
    // iPhone-Fotos (HEIC) zeigt der Browser nicht; dafür hat die Dokument-Vorschau eine Meldung.
    const istBild = mimeType?.startsWith('image/') && !/hei[cf]/.test(mimeType);

    return (
        <>
            <div className="flex items-center justify-between border-b border-slate-300 bg-slate-200 px-4 py-2">
                <span className="text-sm font-medium text-slate-700">Vorschau</span>
                {sichereUrl && (
                    <a href={sichereUrl} download className="flex items-center gap-1 rounded border border-slate-300 bg-white px-2 py-1 text-xs text-slate-600 hover:bg-slate-50">
                        <Download className="h-3 w-3" aria-hidden="true" />
                        Download
                    </a>
                )}
            </div>
            <div className="flex-1 overflow-auto p-4">
                {!sichereUrl ? (
                    <div className="flex h-full flex-col items-center justify-center text-slate-400">
                        <FileText className="mb-3 h-12 w-12" aria-hidden="true" />
                        <p>Keine Vorschau verfügbar</p>
                    </div>
                ) : istBild ? (
                    <img src={sichereUrl} alt={name} className="mx-auto max-h-full max-w-full rounded-lg bg-white shadow" />
                ) : (
                    <PdfCanvasViewer url={sichereUrl} herunterladenVorhanden className="h-full min-h-[500px] w-full overflow-y-auto overflow-x-hidden rounded-lg" />
                )}
            </div>
        </>
    );
}
