import type { Anker } from '../chip/ankerLage';
import { skontoText, type SkontoWerte } from '../../../lib/skonto';

export interface SkontoFussProps {
    wert: SkontoWerte | null;
    /** Öffnet die Auswahl an der Stelle des Knopfs. Fehlt = nur lesen. */
    onOeffnen?: (anker: Anker) => void;
}

/** „Skonto: 2 % in 10 Tagen“ in der Summenzeile, neben dem Zahlungsziel. */
export function SkontoFuss({ wert, onOeffnen }: SkontoFussProps) {
    const text = wert ? skontoText(wert) : 'aus';
    return (
        <div className="flex flex-shrink-0 items-center gap-1 whitespace-nowrap">
            <span className="text-slate-500">Skonto:</span>
            {onOeffnen ? (
                <button
                    type="button"
                    aria-label={`Skonto: ${text}`}
                    title="Skonto bearbeiten"
                    aria-haspopup="dialog"
                    onClick={e => onOeffnen(e.currentTarget.getBoundingClientRect())}
                    className="rounded border border-slate-200 bg-white px-1 text-slate-700 tabular-nums transition-colors hover:border-rose-300 hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    {text}
                </button>
            ) : (
                <span className="text-slate-700 tabular-nums">{text}</span>
            )}
        </div>
    );
}
