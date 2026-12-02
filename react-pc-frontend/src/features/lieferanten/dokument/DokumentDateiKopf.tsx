import { FileText } from 'lucide-react';
import type { LieferantDokument } from '../../../types';
import { cn } from '../../../lib/utils';
import { formatDatum } from '../../../lib/datum';

/** Dateiname, Eingangsdatum und Sicherheit der KI-Erkennung. */
export function DokumentDateiKopf({ dokument }: { dokument: LieferantDokument }) {
    const confidence = dokument.geschaeftsdaten?.aiConfidence;
    return (
        <div className="flex items-start gap-3 rounded-lg border border-slate-100 bg-slate-50 p-3">
            <FileText className="h-8 w-8 shrink-0 text-rose-500" aria-hidden="true" />
            <div className="min-w-0 flex-1">
                <p className="truncate font-semibold text-slate-900" title={dokument.originalDateiname}>{dokument.originalDateiname}</p>
                <p className="text-sm text-slate-500">Hochgeladen: {formatDatum(dokument.uploadDatum)}</p>
            </div>
            {confidence !== undefined && (
                <span className={cn(
                    'shrink-0 rounded-full px-2.5 py-1 text-xs font-semibold',
                    confidence >= 0.9 ? 'bg-green-100 text-green-700' : confidence >= 0.7 ? 'bg-yellow-100 text-yellow-700' : 'bg-red-100 text-red-700',
                )}>
                    KI: {Math.round(confidence * 100)}%
                </span>
            )}
        </div>
    );
}
