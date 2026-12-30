import { useId } from 'react';
import { formatBetrag } from '../../lib/dezimalZahl';
import { AnteilKarteKopf } from './AnteilKarteKopf';
import type { ProjektAnteil, VerteilModus } from './zuordnungAnteile';

interface Props {
    anteil: ProjektAnteil;
    modus: VerteilModus;
    /** Letzter von mehreren: bekommt automatisch den Rest. */
    istRest: boolean;
    jahr: number;
    onAendern: (feld: keyof ProjektAnteil, wert: number | string) => void;
    onEntfernen: () => void;
}

const FELD = 'w-full rounded-lg border border-slate-200 px-3 py-1.5 text-sm focus:ring-2 focus:ring-rose-500';

/** Ein Projekt oder eine Kostenstelle mit Anteil, Beschreibung und Verteilung über Jahre. */
export function AnteilKarte({ anteil, modus, istRest, jahr, onAendern, onEntfernen }: Props) {
    const id = useId();
    const prozent = anteil.prozentanteil || 0;
    const inProzent = modus === 'prozent';
    const zuViel = prozent < 0 || anteil.betrag < 0;
    const jahre = anteil.streckungJahre && anteil.streckungJahre > 0 ? anteil.streckungJahre : 1;

    return (
        <div className={`rounded-xl border p-4 ${istRest ? 'border-rose-200 bg-rose-50' : 'border-slate-200 bg-slate-50'}`}>
            <AnteilKarteKopf anteil={anteil} istRest={istRest} onEntfernen={onEntfernen} />
            <div className="grid grid-cols-3 gap-3">
                <div>
                    <label htmlFor={`${id}-anteil`} className="text-xs text-slate-500">{inProzent ? 'Anteil %' : 'Betrag €'}</label>
                    {istRest ? (
                        <p id={`${id}-anteil`} className={`rounded-lg px-3 py-1.5 text-sm font-medium ${zuViel ? 'bg-red-100 text-red-700' : 'bg-rose-100 text-rose-700'}`}>
                            {inProzent ? prozent.toFixed(2) : formatBetrag(anteil.betrag)}
                        </p>
                    ) : (
                        <input
                            id={`${id}-anteil`}
                            type="number"
                            value={inProzent ? prozent : anteil.betrag}
                            onChange={e => onAendern(inProzent ? 'prozentanteil' : 'betrag', Number(e.target.value))}
                            className={FELD}
                        />
                    )}
                </div>
                <div>
                    <span className="text-xs text-slate-500">= {inProzent ? 'Betrag' : 'Prozent'}</span>
                    <p className={`rounded-lg px-3 py-1.5 text-sm font-medium ${istRest ? 'bg-rose-100' : 'bg-slate-100'}`}>
                        {inProzent ? `${formatBetrag(anteil.betrag)} €` : `${prozent.toFixed(1)} %`}
                    </p>
                </div>
                <div>
                    <label htmlFor={`${id}-beschreibung`} className="text-xs text-slate-500">Beschreibung</label>
                    <input
                        id={`${id}-beschreibung`}
                        type="text"
                        value={anteil.beschreibung}
                        onChange={e => onAendern('beschreibung', e.target.value)}
                        placeholder="z. B. Dachlatten"
                        className={FELD}
                    />
                </div>
            </div>

            {/* Kosten über mehrere Jahre verteilen, nur für Kostenstellen */}
            {anteil.kostenstelleId != null && (
                <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-slate-200 pt-3 text-xs text-slate-600">
                    <label htmlFor={`${id}-jahre`}>Kosten verteilen über</label>
                    <input
                        id={`${id}-jahre`}
                        type="number"
                        min={1}
                        max={20}
                        value={jahre}
                        onChange={e => onAendern('streckungJahre', Math.max(1, Math.min(20, Number(e.target.value) || 1)))}
                        className="w-16 rounded-lg border border-slate-200 px-2 py-1 text-center text-sm focus:ring-2 focus:ring-rose-500"
                    />
                    <span>{jahre === 1 ? 'Jahr' : 'Jahre'}</span>
                    {jahre > 1 && <span className="ml-1 font-medium text-rose-600">≈ {formatBetrag(anteil.betrag / jahre)} € / Jahr ab {jahr}</span>}
                </div>
            )}
        </div>
    );
}
