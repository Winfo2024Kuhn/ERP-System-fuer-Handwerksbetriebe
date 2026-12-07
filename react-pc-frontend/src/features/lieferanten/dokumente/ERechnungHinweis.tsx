import { Download, FileCode2, Loader2 } from 'lucide-react';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { cn } from '../../../lib/utils';
import { erechnungArt, erechnungInfo, kennzeichenText, type ERechnungAngaben, type ERechnungArt } from './erechnungRegeln';
import { useOriginalXmlDownload } from './useOriginalXmlDownload';

/** Ruhiges Kennzeichen „E-Rechnung“ mit Info-Knopf direkt daneben. */
function Kennzeichen({ art }: { art: ERechnungArt }) {
    return (
        <span className="inline-flex min-w-0 items-center gap-0.5">
            <span className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-700">
                <FileCode2 className="h-3.5 w-3.5" aria-hidden="true" />
                {kennzeichenText(art)}
            </span>
            <HintergrundInfo {...erechnungInfo(art)} />
        </span>
    );
}

interface Props extends ERechnungAngaben {
    /** Dateiname des Belegs; daraus entsteht der Name der heruntergeladenen XML, wenn der Server keinen nennt. */
    dateiname?: string | null;
    /** Name des Belegs für Screenreader („Rechnung RE-4711“), wenn mehrere Belege untereinander stehen. */
    belegName?: string;
    /** `symbol` (Standard) für Karten und Tabellenzeilen, `text` wo Platz für die Beschriftung ist. */
    knopf?: 'symbol' | 'text';
    className?: string;
}

/**
 * Kennzeichen, Erklärung und Download für Belege, zu denen die Original-XML einer E-Rechnung gespeichert ist.
 * Ohne gespeicherte XML (auch bei alten Antworten ohne die Felder) wird nichts angezeigt.
 */
export function ERechnungHinweis(props: Props) {
    const art = erechnungArt(props);
    return art ? <Hinweis {...props} art={art} /> : null;
}

function Hinweis({ art, originalXmlUrl, dateiname, belegName, knopf = 'symbol', className }: Props & { art: ERechnungArt }) {
    const download = useOriginalXmlDownload(originalXmlUrl, dateiname);
    const beschriftung = belegName ? `Original-XML zu ${belegName} herunterladen` : 'Original-XML herunterladen';
    const Symbol = download.laeuft ? Loader2 : Download;
    return (
        <div data-erechnung={art} className={cn('flex flex-wrap items-center gap-x-2 gap-y-1', className)}>
            <Kennzeichen art={art} />
            <button
                type="button"
                onClick={(e) => { e.stopPropagation(); download.starten(); }}
                disabled={download.laeuft}
                aria-label={beschriftung}
                title={knopf === 'symbol' ? 'Original-XML herunterladen' : undefined}
                className={cn(
                    'inline-flex shrink-0 items-center gap-1.5 rounded-lg text-sm font-medium text-slate-600 transition-colors hover:bg-slate-100 hover:text-slate-900',
                    'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-wait disabled:opacity-60',
                    knopf === 'symbol' ? 'p-1' : 'border border-slate-200 bg-white px-2.5 py-1',
                )}
            >
                <Symbol className={cn('h-4 w-4', download.laeuft && 'motion-safe:animate-spin')} aria-hidden="true" />
                {knopf === 'text' && 'Original-XML herunterladen'}
            </button>
        </div>
    );
}

/** Kennzeichen und Erklärung an der Vorschau einer XML im Import-Dialog. Gespeichert ist dort noch nichts, darum ohne Download. */
export function ERechnungVorschauHinweis({ className }: { className?: string }) {
    return (
        <div data-erechnung="vorschau" className={cn('flex items-center', className)}>
            <Kennzeichen art="vorschau" />
        </div>
    );
}
