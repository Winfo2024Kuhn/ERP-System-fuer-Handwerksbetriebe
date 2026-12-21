import { BadgePercent, Receipt } from 'lucide-react';
import { formatEur } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';

interface Props {
    mitSkonto: number;
    brutto: number;
    /** Aktuell eingetragener Betrag (gültig) oder `null`; der passende Knopf ist gedrückt. */
    wert: number | null;
    onWaehle: (betrag: number) => void;
    /** Kleine Knöpfe mit Betrag im Text, z. B. in einer Tabellenzeile. */
    kompakt?: boolean;
    /** Ergänzt die Knopf-Namen für Screenreader, z. B. die Rechnungsnummer. */
    zusatz?: string;
}

const gleich = (a: number | null, b: number) => a !== null && Math.abs(a - b) < 0.005;

/** Zwei Knöpfe „Mit Skonto“ / „Voller Betrag“ zum schnellen Eintragen des gezahlten Betrags. */
export function SkontoSchnellwahl({ mitSkonto, brutto, wert, onWaehle, kompakt, zusatz }: Props) {
    const knoepfe = [
        { text: 'Mit Skonto', betrag: mitSkonto, symbol: BadgePercent },
        { text: 'Voller Betrag', betrag: brutto, symbol: Receipt },
    ];
    return (
        <div className={cn('flex flex-wrap', kompakt ? 'gap-1' : 'gap-2')}>
            {knoepfe.map(({ text, betrag, symbol: Symbol }) => {
                const aktiv = gleich(wert, betrag);
                return (
                    <button
                        key={text}
                        type="button"
                        aria-pressed={aktiv}
                        aria-label={zusatz ? `${text} ${formatEur(betrag)} für ${zusatz}` : undefined}
                        onClick={() => onWaehle(betrag)}
                        className={cn(
                            'inline-flex items-center gap-1.5 rounded-lg border font-medium transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                            kompakt ? 'px-2 py-0.5 text-xs' : 'px-3 py-1.5 text-sm',
                            aktiv
                                ? 'border-rose-300 bg-rose-50 text-rose-700'
                                : 'border-slate-200 bg-white text-slate-600 hover:border-rose-200 hover:text-rose-700',
                        )}
                    >
                        {!kompakt && <Symbol aria-hidden className="h-4 w-4" />}
                        {text}
                        {kompakt && <span className="tabular-nums">{formatEur(betrag)}</span>}
                    </button>
                );
            })}
        </div>
    );
}
