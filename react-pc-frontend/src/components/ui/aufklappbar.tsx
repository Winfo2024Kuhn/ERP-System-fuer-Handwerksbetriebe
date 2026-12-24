import { useId, useState, type ReactNode } from 'react';
import { ChevronDown } from 'lucide-react';
import { cn } from '../../lib/utils';

interface AufklappbarProps {
    titel: ReactNode;
    /** Schon beim ersten Anzeigen offen. */
    startOffen?: boolean;
    children: ReactNode;
    className?: string;
}

/** Anleitung oder Nebensache, die erst auf Klick erscheint. Der Inhalt wird erst dann gebaut. */
export function Aufklappbar({ titel, startOffen = false, children, className }: AufklappbarProps) {
    const [offen, setOffen] = useState(startOffen);
    const inhaltId = useId();
    return (
        <div className={className}>
            <button
                type="button"
                aria-expanded={offen}
                aria-controls={inhaltId}
                onClick={() => setOffen((o) => !o)}
                className="flex items-center gap-2 rounded-md px-1 py-1 text-left text-sm font-medium text-rose-700 transition-colors hover:text-rose-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
            >
                <ChevronDown aria-hidden="true" className={cn('h-4 w-4 shrink-0 motion-safe:transition-transform', offen && 'rotate-180')} />
                {titel}
            </button>
            {offen && <div id={inhaltId} className="mt-3">{children}</div>}
        </div>
    );
}
