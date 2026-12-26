import type { LucideIcon } from 'lucide-react';
import { cn } from '../../lib/utils';

const ART = {
    gut: 'bg-emerald-50 text-emerald-800 ring-emerald-200',
    achtung: 'bg-amber-50 text-amber-800 ring-amber-200',
    schlecht: 'bg-red-50 text-red-800 ring-red-200',
    neutral: 'bg-slate-100 text-slate-700 ring-slate-200',
};

export type StatusChipArt = keyof typeof ART;

/** Kleiner Zustand in Listen, z. B. „Genehmigt“. Der Text sagt alles, Farbe und Symbol helfen nur beim Überfliegen. */
export function StatusChip({ art, symbol: Symbol, children }: { art: StatusChipArt; symbol?: LucideIcon; children: string }) {
    return (
        <span className={cn('inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ring-1', ART[art])}>
            {Symbol && <Symbol aria-hidden="true" className="h-3.5 w-3.5 shrink-0" />}
            {children}
        </span>
    );
}
