import { Check, Circle } from 'lucide-react';
import { formatEur } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';
import { TYP_LABELS, formatiereAlter, fortschritt, kettenBetrag, letzteBewegung } from '../bestellungenListe';
import type { DokumentenKette } from '../ketteTypen';

/** Oberste Zone der Karte: Lieferant, letzte Bewegung und der aussagekräftigste Betrag. Immer zwei Zeilen hoch. */
export function KartenKopf({ kette, heute, fundort }: { kette: DokumentenKette; heute: Date; fundort?: string }) {
    const betrag = kettenBetrag(kette);
    const alter = formatiereAlter(letzteBewegung(kette), heute);
    const name = kette.lieferantName || 'Unbekannter Lieferant';
    return (
        <div className="flex h-11 items-start justify-between gap-3">
            <div className="min-w-0">
                <h3 className="truncate text-sm font-semibold leading-6 text-slate-900" title={name} data-kuerzung-erlaubt="">{name}</h3>
                <p className="flex h-5 items-center gap-1.5 text-xs text-slate-500">
                    {fundort && (
                        <span data-fundort="" className="shrink-0 whitespace-nowrap rounded bg-slate-100 px-1.5 font-medium leading-5 text-slate-700">{fundort}</span>
                    )}
                    <span className="truncate" title={`Letzte Bewegung ${alter}`} data-kuerzung-erlaubt="">{fundort ? alter : `Letzte Bewegung ${alter}`}</span>
                </p>
            </div>
            {betrag && (
                <div className="shrink-0 text-right">
                    <div className="text-sm font-semibold leading-6 tabular-nums text-slate-900">{formatEur(betrag.betrag)}</div>
                    <div className="text-xs leading-5 text-slate-500">
                        {betrag.anzahl > 1 ? `laut ${betrag.anzahl} Rechnungen` : `laut ${TYP_LABELS[betrag.typ]}`}
                    </div>
                </div>
            )}
        </div>
    );
}

/** Die vier Schritte. Farbe und Haken gibt es nur, wo wirklich ein Beleg dieser Art da ist. */
export function KartenFortschritt({ kette }: { kette: DokumentenKette }) {
    return (
        <ol className="grid h-7 grid-cols-4 gap-1.5" aria-label="Fortschritt">
            {fortschritt(kette).map(({ name, erreicht }) => (
                <li key={name}>
                    <div className={cn('h-1.5 rounded-full', erreicht ? 'bg-rose-500' : 'bg-slate-200')} />
                    <span className={cn('mt-1 flex items-center gap-1 text-xs leading-4', erreicht ? 'font-medium text-slate-700' : 'text-slate-500')}>
                        {erreicht
                            ? <Check className="h-3 w-3 shrink-0 text-rose-600" strokeWidth={3} aria-hidden="true" />
                            : <Circle className="h-2.5 w-2.5 shrink-0 text-slate-300" aria-hidden="true" />}
                        {name}
                        <span className="sr-only">{erreicht ? ' (Beleg da)' : ' (kein Beleg)'}</span>
                    </span>
                </li>
            ))}
        </ol>
    );
}
