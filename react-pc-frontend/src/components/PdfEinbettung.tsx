import { AlertCircle, Loader2 } from 'lucide-react';
import { toSafeResourceUrl } from '../lib/htmlSanitizer';

interface Props {
    /** Selbst erzeugte Blob-Adresse; andere Adressen werden nie eingebettet. */
    url: string | null;
    fehler: string | null;
    /** Seite, auf die die Vorschau springt (ab 1). */
    seite?: number | null;
}

/** Eingebettete PDF auf dunkler Fläche, sonst Fehlertext oder Ladeanzeige. Füllt den Platz des Elternelements. */
export function PdfEinbettung({ url, fehler, seite }: Props) {
    // Nur die selbst erzeugte Blob-Adresse einbetten, nie javascript:, data: oder fremde Seiten.
    const sicher = toSafeResourceUrl(url, ['blob:']);
    if (sicher) {
        const src = seite ? `${sicher}#page=${seite}` : sicher;
        // key: Ein neuer Sprung lädt das Fenster neu, der Browser folgt sonst nicht jeder Änderung am #page.
        return <iframe key={src} src={src} title="PDF Vorschau" className="h-full w-full border-0" />;
    }
    if (fehler) {
        return (
            <div role="alert" className="flex h-full flex-col items-center justify-center gap-2 px-6 text-center text-sm text-slate-200">
                <AlertCircle aria-hidden className="h-6 w-6 text-slate-400" />
                {fehler}
            </div>
        );
    }
    return (
        <div className="flex h-full items-center justify-center gap-3 text-sm text-white">
            <Loader2 aria-hidden className="h-5 w-5 motion-safe:animate-spin" />
            PDF wird geladen …
        </div>
    );
}
