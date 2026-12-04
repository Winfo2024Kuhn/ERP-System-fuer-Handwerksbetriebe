import { Check } from 'lucide-react';

/** Kleines „2× eingefügt“ am Eintrag eines Auswahlfensters. */
export function EingefuegtMarke({ anzahl }: { anzahl: number }) {
    if (anzahl === 0) return null;
    return (
        <span className="inline-flex items-center gap-1 rounded-md bg-emerald-50 px-1.5 py-0.5 text-[11px] font-medium text-emerald-700 whitespace-nowrap">
            <Check className="w-3 h-3" aria-hidden="true" />
            {anzahl}× eingefügt
        </span>
    );
}
