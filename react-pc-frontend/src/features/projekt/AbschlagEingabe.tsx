import { useId } from 'react';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import type { AbschlagModus } from './abschlagRechnung';

interface AbschlagEingabeProps {
    modus: AbschlagModus;
    eingabe: string;
    /** Gerechneter Nettobetrag zur Eingabe (abschlagNetto). */
    netto: number;
    /** Satz der nächsten Rechnung laut Server; 0 = ohne Umsatzsteuer, undefined = nicht geladen. */
    steuersatz: number | undefined;
    restbetrag: number | undefined;
    onModus: (modus: AbschlagModus) => void;
    onEingabe: (eingabe: string) => void;
}

/** Ohne Umsatzsteuer gibt es kein Netto und Brutto; ohne bekannten Satz lässt sich Brutto nicht umrechnen. */
function modiFuer(steuersatz: number | undefined): { wert: AbschlagModus; name: string }[] {
    const prozent = { wert: 'prozent' as const, name: 'Prozentual' };
    if (steuersatz === 0) return [{ wert: 'netto', name: 'Betrag' }, prozent];
    return [
        { wert: 'netto', name: 'Netto absolut' },
        ...(steuersatz === undefined ? [] : [{ wert: 'brutto' as const, name: 'Brutto absolut' }]),
        prozent,
    ];
}

/** Betrag einer Abschlagsrechnung: als Betrag oder in Prozent der Auftragssumme. */
export function AbschlagEingabe({ modus, eingabe, netto, steuersatz, restbetrag, onModus, onEingabe }: AbschlagEingabeProps) {
    const feldId = useId();
    const modi = modiFuer(steuersatz);
    const inProzent = modus === 'prozent';
    return (
        <div className="space-y-3 p-4 bg-slate-50 rounded-xl border border-slate-200">
            <Label htmlFor={feldId} className="text-sm font-semibold text-slate-700 uppercase tracking-wide">
                Abschlagsbetrag
            </Label>
            <div className={cn('grid gap-2', modi.length === 2 ? 'grid-cols-2' : 'grid-cols-3')}>
                {modi.map(m => (
                    <button
                        key={m.wert}
                        type="button"
                        aria-pressed={modus === m.wert}
                        onClick={() => onModus(m.wert)}
                        className={cn(
                            'px-3 py-2 rounded-lg border text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                            modus === m.wert
                                ? 'border-rose-400 bg-rose-50 text-rose-700'
                                : 'border-slate-200 text-slate-600 hover:border-slate-300',
                        )}
                    >
                        {m.name}
                    </button>
                ))}
            </div>
            <div className="relative">
                <Input
                    id={feldId}
                    type="number"
                    step={inProzent ? '1' : '0.01'}
                    min="0"
                    max={inProzent ? '100' : undefined}
                    value={eingabe}
                    onChange={e => onEingabe(e.target.value)}
                    placeholder={inProzent ? '0' : '0,00'}
                    className="pr-8 rounded-lg bg-white"
                />
                <span className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 text-sm">{inProzent ? '%' : '€'}</span>
            </div>
            {netto > 0 && modus !== 'netto' && (
                <p className="text-xs text-slate-500">{`= ${formatEur(netto)}${steuersatz === 0 ? '' : ' netto'}`}</p>
            )}
            {restbetrag !== undefined && netto > restbetrag && (
                <p className="text-xs text-red-600">Betrag übersteigt den verfügbaren Restbetrag ({formatEur(restbetrag)})</p>
            )}
        </div>
    );
}
