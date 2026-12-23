import type { Anker } from '../chip/ankerLage';
import { LEISTUNGSDATUM_FEHLT, LEISTUNGSDATUM_WAEHLEN, leistungszeitText, type Leistungszeit } from './leistungszeit';

export interface LeistungsdatumFussProps {
    wert: Leistungszeit;
    /** Öffnet die Auswahl an der Stelle des Knopfs. Fehlt = nur lesen. */
    onOeffnen?: (anker: Anker) => void;
}

/** „Leistungsdatum: …“ in der Summenzeile, neben dem Zahlungsziel. */
export function LeistungsdatumFuss({ wert, onOeffnen }: LeistungsdatumFussProps) {
    const text = leistungszeitText(wert);
    return (
        <div className="flex flex-shrink-0 items-center gap-1 whitespace-nowrap">
            <span className="text-slate-500">Leistungsdatum:</span>
            {onOeffnen ? (
                <button
                    type="button"
                    aria-label={`Leistungsdatum: ${text || LEISTUNGSDATUM_WAEHLEN}`}
                    title="Leistungsdatum eintragen"
                    aria-haspopup="dialog"
                    onClick={e => onOeffnen(e.currentTarget.getBoundingClientRect())}
                    className="rounded border border-slate-200 bg-white px-1 text-slate-700 tabular-nums transition-colors hover:border-rose-300 hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    {text || LEISTUNGSDATUM_WAEHLEN}
                </button>
            ) : (
                <span className="text-slate-700 tabular-nums">{text || LEISTUNGSDATUM_FEHLT}</span>
            )}
        </div>
    );
}
