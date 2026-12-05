import { Card } from '../../components/ui/card';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import { AnteilBalken } from './Bausteine';
import { anteilProzent } from './uebersichtLogik';
import type { LieferantSumme } from './auswertungApi';

interface Props {
    /** Höchstens fünf, absteigend nach Summe; ein Eintrag ohne `lieferantId` sind Buchungen ohne Lieferant. */
    lieferanten: LieferantSumme[];
    /** Kosten der Kostenstelle im Zeitraum, für den Anteil. */
    summe: number;
    aktiverLieferant: number | null;
    /** Filtert die Buchungsliste; `null` hebt den Filter auf. */
    onLieferant: (lieferantId: number | null) => void;
}

/** „Größte Lieferanten“ im Zeitraum. Ein Klick filtert die Buchungsliste auf diesen Lieferanten, ein zweiter hebt das auf. */
export function GroessteLieferanten({ lieferanten, summe, aktiverLieferant, onLieferant }: Props) {
    return (
        <Card className="min-w-0 p-4">
            <h2 className="font-semibold text-slate-900">Größte Lieferanten</h2>
            {lieferanten.length === 0 ? (
                <p className="mt-3 text-sm text-slate-600">Im Zeitraum gibt es keine Kosten.</p>
            ) : (
                <>
                    <p className="mt-1 text-sm text-slate-600">Ein Klick zeigt nur die Buchungen dieses Lieferanten.</p>
                    <ul className="-mx-2 mt-2 space-y-0.5">
                        {lieferanten.map((l) => {
                            const anteil = anteilProzent(l.summe, summe);
                            const inhalt = (
                                <>
                                    <span className="flex items-baseline justify-between gap-3">
                                        <span className="min-w-0 break-words font-medium text-slate-900">{l.name || 'Ohne Lieferant'}</span>
                                        <span className="shrink-0 font-semibold tabular-nums text-slate-900">{formatEur(l.summe)}</span>
                                    </span>
                                    <span className="mt-1 flex items-center gap-2">
                                        <AnteilBalken prozent={anteil} className="flex-1" />
                                        <span className="shrink-0 whitespace-nowrap text-xs tabular-nums text-slate-600">
                                            {anteil} % · {l.anzahl} {l.anzahl === 1 ? 'Buchung' : 'Buchungen'}
                                        </span>
                                    </span>
                                </>
                            );
                            if (l.lieferantId === null) return <li key="ohne" className="px-2 py-2">{inhalt}</li>;
                            const aktiv = aktiverLieferant === l.lieferantId;
                            return (
                                <li key={l.lieferantId}>
                                    <button
                                        type="button"
                                        aria-pressed={aktiv}
                                        onClick={() => onLieferant(aktiv ? null : l.lieferantId)}
                                        className={cn(
                                            'block w-full cursor-pointer rounded-lg px-2 py-2 text-left transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                                            aktiv ? 'bg-rose-50 ring-1 ring-rose-200' : 'hover:bg-slate-50',
                                        )}
                                    >
                                        {inhalt}
                                    </button>
                                </li>
                            );
                        })}
                    </ul>
                </>
            )}
        </Card>
    );
}
