import { Clock, FileText, Plane, Stethoscope, type LucideIcon } from 'lucide-react';
import { cn } from '../../lib/utils';
import type { AntragTyp } from './meinUrlaubApi';
import { typText } from './urlaubsTexte';

const ART: Record<AntragTyp, { symbol: LucideIcon; farbe: string }> = {
    KRANKHEIT: { symbol: Stethoscope, farbe: 'bg-red-100 text-red-800' },
    URLAUB: { symbol: Plane, farbe: 'bg-blue-100 text-blue-800' },
    FORTBILDUNG: { symbol: FileText, farbe: 'bg-purple-100 text-purple-800' },
    ZEITAUSGLEICH: { symbol: Clock, farbe: 'bg-teal-100 text-teal-800' },
};

/** Worum es im Antrag geht, zum Überfliegen der Liste. */
export function AntragArtChip({ typ }: { typ: AntragTyp }) {
    const { symbol: Symbol, farbe } = ART[typ];
    return (
        <span className={cn('inline-flex items-center gap-1 rounded px-2 py-0.5 text-xs font-medium', farbe)}>
            <Symbol aria-hidden="true" className="h-3 w-3" />
            {typText(typ)}
        </span>
    );
}
