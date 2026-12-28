import type { MouseEvent } from 'react';
import { BuchungKurz } from './BuchungKurz';
import type { KalenderTag } from './kalenderTypen';
import { stundenText } from './stundenText';

interface Props {
    tag: KalenderTag;
    markiert: boolean;
    onMouseDown: (e: MouseEvent) => void;
    onMouseEnter: () => void;
    onDoubleClick: () => void;
    onContextMenu: (e: MouseEvent) => void;
}

/** Ein Tag im Monatsraster: Tageszahl, Stunden, Feiertag und die ersten drei Buchungen. */
export function TagZelle({ tag, markiert, onMouseDown, onMouseEnter, onDoubleClick, onContextMenu }: Props) {
    const datum = new Date(tag.datum);
    const wochenende = tag.wochentag >= 6;
    // Nur Hervorhebung. Ob ein Tag bearbeitet werden darf, richtet sich nach dem Tag des Servers.
    const istHeute = datum.toDateString() === new Date().toDateString();
    const frei = wochenende || tag.istFeiertag;

    return (
        <div
            className={`bg-white min-h-32 p-2 transition-colors cursor-pointer group relative
                ${tag.istFeiertag ? 'bg-rose-50/50' : ''}
                ${wochenende ? 'bg-slate-50/50' : ''}
                ${markiert && !frei ? 'bg-rose-100 ring-2 ring-rose-400 ring-inset' : ''}
                ${markiert && frei ? 'bg-slate-200/50' : ''}
                ${!markiert ? 'hover:bg-slate-50' : 'hover:bg-rose-200'}
            `}
            onMouseDown={onMouseDown}
            onMouseEnter={onMouseEnter}
            onDoubleClick={onDoubleClick}
            onContextMenu={onContextMenu}
        >
            <div className="flex justify-between items-start mb-2">
                <span className={`text-sm font-bold w-7 h-7 flex items-center justify-center rounded-full transition-all
                    ${istHeute
                        ? 'bg-gradient-to-br from-rose-500 to-rose-600 text-white shadow-md shadow-rose-200/60'
                        : tag.istFeiertag
                            ? 'bg-rose-100 text-rose-700'
                            : 'text-slate-700 group-hover:bg-slate-200'
                    }`}>
                    {datum.getDate()}
                </span>
                {tag.buchungen.length > 0 && (
                    <span className="text-xs font-semibold bg-emerald-100 text-emerald-700 px-1.5 py-0.5 rounded">
                        {stundenText(tag.istStunden)}
                    </span>
                )}
            </div>

            {tag.feiertagName && (
                <div className="mb-1">
                    <span className="text-[10px] uppercase font-bold text-rose-500 truncate block bg-rose-50 px-1 rounded">{tag.feiertagName}</span>
                </div>
            )}

            <div className="space-y-1">
                {tag.buchungen.slice(0, 3).map(b => <BuchungKurz key={b.id} buchung={b} />)}
                {tag.buchungen.length > 3 && (
                    <p className="text-xs text-center text-slate-400 font-medium">+{tag.buchungen.length - 3} weitere</p>
                )}
            </div>
        </div>
    );
}
