import type { LucideIcon } from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * Kompakte Aktionsleiste oben rechts an einer Karte des Dokumenteditors
 * (Textbaustein, Leistung). Ruhig, solange man nicht mit der Karte arbeitet:
 * sichtbar bei Hover, Tastaturfokus in der Karte oder wenn die Karte aktiv ist.
 * Der Wrapper der Karte trägt dafür die Klasse `group/card`.
 */
export function KartenAktionsLeiste({ aktiv, art, children }: { aktiv: boolean; art: string; children: React.ReactNode }) {
    return (
        <div
            role="group"
            aria-label={`Aktionen: ${art}`}
            className={cn(
                'flex items-center gap-0.5 rounded-lg border border-slate-200 bg-white p-0.5 shadow-sm',
                'motion-safe:transition-opacity group-hover/card:opacity-100 group-focus-within/card:opacity-100',
                aktiv ? 'opacity-100' : 'opacity-0',
            )}
        >
            {children}
        </div>
    );
}

interface KartenAktionProps {
    symbol: LucideIcon;
    /** Kurzer Name, zugleich Tooltip und Screenreader-Text. */
    beschriftung: string;
    onClick: () => void;
    /** Löschen: rot beim Überfahren. */
    gefahr?: boolean;
}

/** Symbol-Knopf in der Aktionsleiste; der Klick fällt nicht auf die Karte durch. */
export function KartenAktion({ symbol: Symbol, beschriftung, onClick, gefahr = false }: KartenAktionProps) {
    return (
        <button
            type="button"
            onClick={(e) => { e.stopPropagation(); onClick(); }}
            aria-label={beschriftung}
            title={beschriftung}
            className={cn(
                'flex h-7 w-7 items-center justify-center rounded-md text-slate-500 transition-colors',
                'focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500/40',
                gefahr ? 'hover:bg-red-50 hover:text-red-600' : 'hover:bg-rose-50 hover:text-rose-700',
            )}
        >
            <Symbol className="h-3.5 w-3.5" aria-hidden="true" />
        </button>
    );
}
