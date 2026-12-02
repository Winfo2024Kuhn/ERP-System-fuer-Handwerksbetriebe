import { AlertCircle } from 'lucide-react';
import { toSafeResourceUrl } from '../../../lib/htmlSanitizer';

/** Linke Spalte des Dialogs: eingebettetes PDF, Fehlertext oder Ladeanzeige. */
export function DokumentVorschau({ pdfBlobUrl, pdfFehler }: { pdfBlobUrl: string | null; pdfFehler: string | null }) {
    // Nur die selbst erzeugte Blob-Adresse einbetten, nie javascript:, data: oder fremde Seiten.
    const sicher = toSafeResourceUrl(pdfBlobUrl, ['blob:']);
    return (
        <div className="flex min-w-0 flex-1 flex-col bg-slate-800">
            {sicher ? (
                <iframe src={sicher} className="h-full w-full border-0" title="PDF Vorschau" />
            ) : pdfFehler ? (
                <div role="alert" className="flex h-full flex-col items-center justify-center gap-2 px-6 text-center text-sm text-slate-200">
                    <AlertCircle className="h-6 w-6 text-slate-400" aria-hidden="true" />
                    {pdfFehler}
                </div>
            ) : (
                <div className="flex h-full items-center justify-center text-sm text-white">
                    <div className="mr-3 h-5 w-5 rounded-full border-2 border-white border-t-transparent motion-safe:animate-spin" />
                    PDF wird geladen …
                </div>
            )}
        </div>
    );
}
