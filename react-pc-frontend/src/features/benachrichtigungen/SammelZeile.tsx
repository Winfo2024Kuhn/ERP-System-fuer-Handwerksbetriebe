import { useId, useState } from 'react';
import { ChevronDown } from 'lucide-react';
import { cn } from '../../lib/utils';
import type { RecentItemDto } from './meldungen';
import { GANZE_ZEILE, GelesenKnopf, MeldungsZeile, ZeilenIcon } from './MeldungsZeile';
import { RestZeile } from './RestZeile';
import type { Sammelzeile } from './zusammenfassen';

interface SammelZeileProps {
    zeile: Sammelzeile;
    /** Steht die Zeile allein da, ist sie gleich aufgeklappt. */
    gleichOffen: boolean;
    onWegklicken: (item: RecentItemDto) => void;
    onGelesen: (item: RecentItemDto) => void;
    onAlleGelesen: () => void;
}

/** Mehrere Neuigkeiten einer Art in einer Zeile („12 ungelesene E-Mails“), aufklappbar. */
export function SammelZeile({ zeile, gleichOffen, onWegklicken, onGelesen, onAlleGelesen }: SammelZeileProps) {
    const listeId = useId();
    const [umgeschaltet, setUmgeschaltet] = useState<boolean | null>(null);
    const offen = umgeschaltet ?? gleichOffen;
    return (
        <li>
            <div className="relative flex items-center gap-3 py-3 pl-5 pr-5 transition-colors hover:bg-slate-50">
                <ZeilenIcon icon={zeile.icon} />
                <div className="min-w-0 flex-1">
                    <button
                        type="button"
                        aria-expanded={offen}
                        aria-controls={offen ? listeId : undefined}
                        onClick={() => setUmgeschaltet(!offen)}
                        className={cn('flex w-full flex-wrap items-center gap-x-3 text-left text-sm font-medium text-slate-700', GANZE_ZEILE)}
                    >
                        <span className="tabular-nums">{zeile.titel}</span>
                        {zeile.untertitel && <span className="font-normal tabular-nums text-slate-500">{zeile.untertitel}</span>}
                    </button>
                </div>
                <ChevronDown aria-hidden="true" className={cn('h-4 w-4 shrink-0 text-slate-400', offen && 'rotate-180')} />
                <GelesenKnopf was={zeile.titel} onClick={onAlleGelesen} />
            </div>
            {offen && (
                <ul id={listeId} className="divide-y divide-slate-100 border-t border-slate-100">
                    {zeile.items.map(item => <MeldungsZeile key={item.id} item={item} eingerueckt onWegklicken={onWegklicken} onGelesen={onGelesen} />)}
                    {zeile.reste.map(rest => <RestZeile key={rest.kategorie.type} rest={rest} eingerueckt />)}
                </ul>
            )}
        </li>
    );
}
