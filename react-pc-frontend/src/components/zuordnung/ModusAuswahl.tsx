import { Euro, ListChecks, Percent } from 'lucide-react';
import type { ZuordnungsModus } from './useZuordnung';

interface Props {
    modus: ZuordnungsModus;
    onWechsel: (modus: ZuordnungsModus) => void;
    /** Steht im Tooltip von „Nach Positionen“: Rechnung oder Gutschrift. */
    belegName: string;
    mitPositionen: boolean;
}

/** Prozentual, absolut oder nach Positionen aufteilen. */
export function ModusAuswahl({ modus, onWechsel, belegName, mitPositionen }: Props) {
    const optionen = [
        { wert: 'prozent' as const, text: 'Prozentual', Icon: Percent },
        { wert: 'absolut' as const, text: 'Absolut', Icon: Euro },
        ...(mitPositionen ? [{
            wert: 'positionen' as const, text: 'Nach Positionen', Icon: ListChecks,
            hinweis: `Jede Position der ${belegName} einem Projekt zuordnen. Die Beträge rechnet das Programm aus.`,
        }] : []),
    ];
    return (
        <div className="flex items-center gap-4">
            <span className="text-sm font-medium text-slate-700">Verteilungsmodus:</span>
            <div className="flex rounded-lg bg-slate-100 p-1">
                {optionen.map(({ wert, text, Icon, ...rest }) => (
                    <button
                        key={wert}
                        type="button"
                        aria-pressed={modus === wert}
                        onClick={() => onWechsel(wert)}
                        title={'hinweis' in rest ? rest.hinweis : undefined}
                        className={`flex items-center gap-1 rounded-md px-3 py-1.5 text-sm font-medium transition-colors ${modus === wert ? 'bg-white text-rose-600 shadow' : 'text-slate-500'}`}
                    >
                        <Icon className="h-4 w-4" aria-hidden="true" />
                        {text}
                    </button>
                ))}
            </div>
        </div>
    );
}
