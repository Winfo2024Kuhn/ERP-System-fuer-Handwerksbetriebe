import { PdfEinbettung } from '../../../components/PdfEinbettung';
import { toSafeResourceUrl } from '../../../lib/htmlSanitizer';
import { cn } from '../../../lib/utils';
import { ERechnungVorschauHinweis } from './ERechnungHinweis';
import type { LesefassungStand } from './useLesefassungVorschau';

const KEINE_VORSCHAU = 'Für diese Datei gibt es keine Vorschau.';

/** Platzhalter in Blattform, solange der Server die Lesefassung erzeugt. */
function Platzhalter() {
    return (
        <div role="status" className="flex h-full flex-col items-center justify-center gap-4 p-6">
            <div aria-hidden="true" className="flex aspect-[1/1.414] max-h-[70%] w-2/3 max-w-xs flex-col gap-3 rounded-lg bg-slate-700 p-5 motion-safe:animate-pulse">
                <div className="h-4 w-1/2 rounded bg-slate-600" />
                <div className="h-3 w-3/4 rounded bg-slate-600" />
                <div className="mt-4 h-3 rounded bg-slate-600" />
                <div className="h-3 rounded bg-slate-600" />
                <div className="h-3 w-5/6 rounded bg-slate-600" />
            </div>
            <p className="text-sm text-white">Lesefassung wird erzeugt …</p>
        </div>
    );
}

/**
 * Vorschau-Fläche des Import-Dialogs für eine XML-Rechnung: oben Kennzeichen mit Erklärung,
 * darunter Platzhalter (lädt) oder die eingebettete Lesefassung. Gibt es keine Vorschau, steht nur der Hinweis da.
 */
export function LesefassungVorschau({ stand, className }: { stand: LesefassungStand; className?: string }) {
    // Nur die selbst erzeugte Blob-Adresse gilt als fertig; alles andere wird nie eingebettet.
    const sicher = toSafeResourceUrl(stand.url, ['blob:']);
    const fehler = stand.fehler || (!stand.laedt && !sicher) ? KEINE_VORSCHAU : null;
    return (
        <div className={cn('flex flex-col overflow-hidden rounded-lg border border-slate-200', className)}>
            {/* Ohne lesbare E-Rechnung kein Kennzeichen: Die Datei ist dann eben keine. */}
            {!fehler && <ERechnungVorschauHinweis className="shrink-0 border-b border-slate-200 bg-white px-3 py-2" />}
            <div className="min-h-0 flex-1 bg-slate-800">
                {stand.laedt ? <Platzhalter /> : <PdfEinbettung url={sicher || null} fehler={fehler} />}
            </div>
        </div>
    );
}
