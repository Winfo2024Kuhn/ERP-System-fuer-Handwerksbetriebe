import { FileText } from 'lucide-react';
import { cn } from '../../../lib/utils';

const RUND = 'inline-flex h-9 w-9 items-center justify-center rounded-full border';

/** Rundes Dokument-Symbol in der Zeile: öffnet das PDF; ohne PDF nur ein blasser Platzhalter. */
export function PdfKnopf({ url, titel, mahnung = false, onOeffnen }: {
    url?: string;
    titel: string;
    /** Gelbe Fassung für Mahnungszeilen. */
    mahnung?: boolean;
    onOeffnen: (url: string) => void;
}) {
    if (!url) {
        return <span className={cn(RUND, 'border-dashed border-slate-200 text-slate-300')}><FileText className="w-5 h-5" /></span>;
    }
    return (
        <button
            type="button"
            onClick={() => onOeffnen(url)}
            title={titel}
            className={cn(RUND, 'bg-white transition-colors', mahnung
                ? 'border-amber-200 text-amber-600 hover:border-amber-300 hover:text-amber-700'
                : 'border-slate-200 text-slate-600 hover:border-rose-200 hover:text-rose-600')}
        >
            <FileText className="w-5 h-5" />
        </button>
    );
}
