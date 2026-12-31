import { RefreshCw } from 'lucide-react';
import { cn } from '../../lib/utils';
import { formatBetrag } from '../../lib/dezimalZahl';
import { ZuschlagBezugInfo } from './BezugDialog';
import { istBetragDa, istZuschlag, nebenkostenAufAlle } from './positionen';
import type { PositionsAufteilung } from './usePositionsAufteilung';

/** Summen unter der Positionsliste: Ware, Nebenkosten und was davon verteilt ist. */
export function VorschauZusammenfassung({ aufteilung }: { aufteilung: PositionsAufteilung }) {
    const { vorschau, vorschauLaeuft, uebersicht, positionen } = aufteilung;
    const verteilt = vorschau?.ziele.reduce((s, z) => s + (z.betragNetto ?? 0), 0) ?? 0;
    const mitBezug = vorschau?.nebenkostenMitBezug;
    const hatZuschlaege = positionen.some(istZuschlag);
    return (
        <div
            aria-live="polite"
            aria-busy={vorschauLaeuft}
            className={cn(
                'rounded-xl border p-4 text-sm transition-opacity',
                vorschauLaeuft && 'opacity-70',
                aufteilung.speicherbar ? 'border-green-200 bg-green-50' : 'border-amber-200 bg-amber-50',
            )}
        >
            <div className="flex items-center justify-between">
                <span>Ware</span>
                <span className="tabular-nums">{formatBetrag(vorschau?.warenwert)} €</span>
            </div>
            <div className="mt-1 flex items-center justify-between">
                <span className="flex items-center gap-1">
                    <span>Nebenkosten und Rabatte <span className="text-slate-500">(anteilig auf alle verteilt)</span></span>
                    {hatZuschlaege && <ZuschlagBezugInfo />}
                </span>
                <span className="tabular-nums">{formatBetrag(nebenkostenAufAlle(vorschau))} €</span>
            </div>
            {istBetragDa(mitBezug) && (
                <div className="mt-1 flex items-center justify-between">
                    <span>Nebenkosten und Rabatte <span className="text-slate-500">(nur für bestimmte Positionen)</span></span>
                    <span className="tabular-nums">{formatBetrag(mitBezug)} €</span>
                </div>
            )}
            <div className="mt-1 flex items-center justify-between font-semibold">
                <span className="flex items-center gap-2">
                    Verteilt (netto)
                    {vorschauLaeuft && <RefreshCw className="h-3.5 w-3.5 text-slate-400 motion-safe:animate-spin" aria-label="Wird berechnet" />}
                </span>
                <span className="tabular-nums">
                    {formatBetrag(verteilt)} € <span className="font-normal text-slate-500">von {formatBetrag(uebersicht?.betragNetto)} €</span>
                </span>
            </div>
            {vorschau?.hinweis && !vorschauLaeuft && (
                <p className="mt-2 text-amber-800">{vorschau.hinweis}</p>
            )}
            {aufteilung.vorschauFehler && (
                <p role="alert" className="mt-2 text-rose-700">{aufteilung.vorschauFehler}</p>
            )}
        </div>
    );
}
