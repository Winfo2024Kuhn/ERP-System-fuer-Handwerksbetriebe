import { AlertTriangle, Loader2 } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { zuNiedrigKurz } from './satzVergleich';
import { formatEur } from '../../lib/dezimalZahl';
import type { StundensatzErgebnis } from './stundensatzTypen';

interface Props {
    ergebnis: StundensatzErgebnis;
    rechnet: boolean;
    /** Springt zum Ergebnis; ohne (schon im Ergebnis) kein Hinweis auf zu niedrige Sätze. */
    onSaetzeAnsehen?: () => void;
}

/** Kleine Zusammenfassung rechts: jede Änderung wirkt hier sofort sichtbar. */
export function StundensatzZusammenfassung({ ergebnis, rechnet, onSaetzeAnsehen }: Props) {
    return (
        <Card className="p-4" aria-live="polite">
            <p className="flex items-center justify-between text-xs font-semibold uppercase tracking-wide text-slate-500">
                Stand {ergebnis.jahr}
                {rechnet && (
                    <span className="flex items-center gap-1 normal-case tracking-normal">
                        <Loader2 aria-hidden="true" className="h-3.5 w-3.5 motion-safe:animate-spin" />
                        wird gerechnet
                    </span>
                )}
            </p>
            <dl className="mt-3 space-y-3">
                <div>
                    <dt className="text-sm text-slate-600">Selbstkosten</dt>
                    <dd className="text-xl font-semibold tabular-nums text-slate-900">{formatEur(ergebnis.selbstkostenProStunde)} / Std.</dd>
                </div>
                <div>
                    <dt className="text-sm text-slate-600">Verkaufspreis</dt>
                    <dd className="text-2xl font-bold tabular-nums text-rose-700">{formatEur(ergebnis.verkaufspreisProStunde)} / Std.</dd>
                </div>
            </dl>
            {onSaetzeAnsehen && ergebnis.anzahlZuNiedrig > 0 && (
                <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3 text-xs">
                    <span className="inline-flex items-center gap-1 font-medium text-amber-700">
                        <AlertTriangle aria-hidden="true" className="h-3.5 w-3.5" />
                        {zuNiedrigKurz(ergebnis.anzahlZuNiedrig)}
                    </span>
                    <button type="button" onClick={onSaetzeAnsehen}
                        className="rounded font-medium text-rose-700 underline-offset-2 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                        Sätze ansehen
                    </button>
                </div>
            )}
            {!ergebnis.einstellungen.gespeichert && (
                <p className="mt-3 border-t border-slate-100 pt-3 text-xs text-slate-500">Gewinn und interne Stunden sind noch Standardwerte.</p>
            )}
        </Card>
    );
}
