import { useRef, type KeyboardEvent } from 'react';
import { reiterIds, reiterZiel } from '../../../components/ui/reiterLogik';
import { cn } from '../../../lib/utils';
import type { KetteDokument } from '../ketteTypen';

type MitId = Pick<KetteDokument, 'id'>;

export interface BelegReiterWahl<D extends MitId> {
    /** Name der Reiterleiste. */
    name: string;
    belege: readonly D[];
    aktivId: number;
    beschriftung: (beleg: D) => string;
    onWechsel: (beleg: D) => void;
    gesperrt?: boolean;
}

/** Umschalter im Kopf einer `BelegSpalte`. Zu viele oder zu lange Reiter scrollen in sich, der Rest des Kopfes bleibt stehen. */
export function BelegReiter<D extends MitId>({ idPrefix, name, belege, aktivId, beschriftung, onWechsel, gesperrt }: BelegReiterWahl<D> & { idPrefix: string }) {
    const knoepfe = useRef<(HTMLButtonElement | null)[]>([]);
    const beiTaste = (event: KeyboardEvent, index: number) => {
        const ziel = reiterZiel(event.key, index, belege.length);
        if (ziel === null) return;
        event.preventDefault();
        onWechsel(belege[ziel]);
        knoepfe.current[ziel]?.focus();
    };
    return (
        <div className="flex min-w-0 gap-1 overflow-x-auto" role="tablist" aria-label={name}>
            {belege.map((beleg, index) => {
                const aktiv = aktivId === beleg.id;
                const ids = reiterIds(idPrefix, String(beleg.id));
                return (
                    <button
                        key={beleg.id}
                        ref={el => { knoepfe.current[index] = el; }}
                        type="button"
                        role="tab"
                        id={ids.reiter}
                        aria-controls={ids.panel}
                        aria-selected={aktiv}
                        tabIndex={aktiv ? 0 : -1}
                        disabled={gesperrt}
                        onClick={() => onWechsel(beleg)}
                        onKeyDown={event => beiTaste(event, index)}
                        className={cn(
                            'shrink-0 px-2.5 py-1 text-xs font-medium rounded-md whitespace-nowrap focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:opacity-50',
                            aktiv ? 'bg-rose-50 text-rose-700' : 'text-slate-500 hover:bg-slate-100',
                        )}
                    >
                        {beschriftung(beleg)}
                    </button>
                );
            })}
        </div>
    );
}
