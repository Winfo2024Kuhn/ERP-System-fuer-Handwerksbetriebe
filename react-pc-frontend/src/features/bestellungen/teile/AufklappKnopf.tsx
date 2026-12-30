import { ChevronDown } from 'lucide-react';
import { cn } from '../../../lib/utils';
import { aufklappText } from '../belegAngaben';
import type { DokumentenKette } from '../ketteTypen';

interface Props {
    kette: DokumentenKette;
    offen: boolean;
    onUmschalten: () => void;
    bereichId: string;
    className?: string;
}

/** „2 Belege, 4 Artikel“: klappt alles Weitere zu einer Bestellung auf. */
export function AufklappKnopf({ kette, offen, onUmschalten, bereichId, className }: Props) {
    const text = aufklappText(kette.dokumente);
    return (
        <button
            type="button"
            aria-expanded={offen}
            aria-controls={offen ? bereichId : undefined}
            onClick={onUmschalten}
            className={cn('flex cursor-pointer items-center gap-1.5 text-[13px] font-medium text-slate-600 transition-colors hover:text-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500', className)}
        >
            {offen && text === 'Mehr anzeigen' ? 'Weniger anzeigen' : text}
            <span className="sr-only"> zu {kette.lieferantName || 'Unbekannter Lieferant'}</span>
            <ChevronDown className={cn('h-4 w-4 shrink-0 motion-safe:transition-transform', offen && 'rotate-180')} aria-hidden="true" />
        </button>
    );
}
