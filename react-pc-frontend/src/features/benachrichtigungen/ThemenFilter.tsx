import { LayoutList } from 'lucide-react';
import { cn } from '../../lib/utils';
import { zahl, type IconKomponente } from './eintragArten';
import { gruppeZuId, type ThemaMitAnzahl } from './gruppen';

interface ThemenFilterProps {
    themen: ThemaMitAnzahl[];
    /** Anzahl an „Alle“. */
    gesamt: number;
    /** id des gewählten Themas, `null` = alle. */
    aktiv: string | null;
    onWechsel: (id: string | null) => void;
}

/** Filter nach Thema, eine Zeile Chips mit Anzahl. */
export function ThemenFilter({ themen, gesamt, aktiv, onWechsel }: ThemenFilterProps) {
    const chips: { id: string | null; label: string; icon: IconKomponente; anzahl: number }[] = [
        { id: null, label: 'Alle', icon: LayoutList, anzahl: gesamt },
        ...themen.map(({ gruppe, anzahl }) => ({ id: gruppe.id, label: gruppe.label, icon: gruppe.icon, anzahl })),
    ];
    // Ein gewähltes Thema ohne Meldungen bleibt sichtbar, damit klar ist, wo man steht.
    const gewaehlt = aktiv ? gruppeZuId(aktiv) : undefined;
    if (gewaehlt && !chips.some(c => c.id === gewaehlt.id)) {
        chips.push({ id: gewaehlt.id, label: gewaehlt.label, icon: gewaehlt.icon, anzahl: 0 });
    }

    return (
        <div role="group" aria-label="Nach Thema filtern" className="flex flex-wrap gap-2">
            {chips.map(({ id, label, icon: Icon, anzahl }) => {
                const an = id === aktiv;
                return (
                    <button
                        key={id ?? 'alle'}
                        type="button"
                        aria-pressed={an}
                        onClick={() => onWechsel(id)}
                        className={cn(
                            'inline-flex items-center gap-2 rounded-full border px-3 py-1.5 text-sm font-medium transition-colors',
                            'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                            an ? 'border-rose-300 bg-rose-50 text-rose-700' : 'border-slate-200 bg-white text-slate-600 hover:border-rose-200 hover:text-rose-700',
                        )}
                    >
                        <Icon aria-hidden="true" className="h-4 w-4 shrink-0" />
                        {label}
                        <span className={cn('tabular-nums', an ? 'font-semibold' : 'text-slate-500')}>{zahl(anzahl)}</span>
                    </button>
                );
            })}
        </div>
    );
}
