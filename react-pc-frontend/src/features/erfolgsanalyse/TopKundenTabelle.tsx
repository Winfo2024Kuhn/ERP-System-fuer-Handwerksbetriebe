import { useMemo, useState, type ReactNode } from 'react';
import { ArrowDown, ArrowUp, ArrowUpDown, Users } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { HintergrundInfo } from '../../components/ui/info-button';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import { sortiereTopKunden } from './topKundenSortierung';
import type { KundenSortFeld, SortRichtung, TopKundeDto } from './erfolgsanalyseTypen';

interface Spalte {
    feld: KundenSortFeld;
    titel: string;
    rechts?: boolean;
    info?: ReactNode;
}

const SPALTEN: Spalte[] = [
    { feld: 'kundenName', titel: 'Kunde' },
    { feld: 'umsatzNetto', titel: 'Umsatz (netto)', rechts: true },
    { feld: 'projektAnzahl', titel: 'Projekte', rechts: true },
    {
        feld: 'ergebnisNachkalkulation',
        titel: 'Ergebnis laut Nachkalkulation',
        rechts: true,
        info: (
            <HintergrundInfo
                titel="Ergebnis laut Nachkalkulation"
                hintergrund="Vom Nettopreis der fertigen Projekte werden die gebuchten Stunden mal Stundensatz und das Material abgezogen, wie beim Ergebnis im Projekt. Es zählt immer das ganze Projekt, auch wenn du nur einen Monat ausgewählt hast. Zum Material zählen von Hand eingetragene Kosten, Ware aus dem eigenen Lager und zugeordnete Lieferantenrechnungen. Skonto und Nachlässe der Kunden gehen ebenfalls ab."
                wirkung="Die Zahl zeigt, ob sich die Aufträge mit deinem Stundensatz gerechnet haben. Sie ist ein kalkulierter Wert mit Stundensätzen und lässt sich nicht zu „Bleibt übrig“ oben dazurechnen."
            />
        ),
    },
];

const RANG_FARBEN = ['bg-amber-100 text-amber-700', 'bg-slate-200 text-slate-700', 'bg-orange-100 text-orange-700'];

function SortSymbol({ aktiv, richtung }: { aktiv: boolean; richtung: SortRichtung }) {
    if (!aktiv) return <ArrowUpDown className="w-3.5 h-3.5 text-slate-400" aria-hidden />;
    return richtung === 'asc'
        ? <ArrowUp className="w-3.5 h-3.5 text-rose-600" aria-hidden />
        : <ArrowDown className="w-3.5 h-3.5 text-rose-600" aria-hidden />;
}

/** Top 10 Kunden aus Rechnungen fertiger Projekte und Rechnungen ohne Projekt, sortierbar per Klick auf die Spaltenköpfe. */
export function TopKundenTabelle({ kunden, zeitraum }: { kunden: TopKundeDto[]; zeitraum: string }) {
    const [feld, setFeld] = useState<KundenSortFeld>('umsatzNetto');
    const [richtung, setRichtung] = useState<SortRichtung>('desc');
    const sortiert = useMemo(() => sortiereTopKunden(kunden, feld, richtung), [kunden, feld, richtung]);

    if (sortiert.length === 0) return null;

    const sortiereNach = (neu: KundenSortFeld) => {
        if (neu === feld) {
            setRichtung(r => (r === 'asc' ? 'desc' : 'asc'));
        } else {
            setFeld(neu);
            setRichtung('desc');
        }
    };

    return (
        <Card className="p-6 overflow-hidden">
            <div className="mb-4 pb-3 border-b border-slate-100">
                <div className="flex items-center gap-3">
                    <Users className="w-5 h-5 text-rose-600" aria-hidden />
                    <h3 className="text-lg font-bold text-slate-900">Top 10 Kunden ({zeitraum})</h3>
                </div>
                <p className="text-sm text-slate-500 mt-1 ml-8">
                    Zusammengerechnet aus Rechnungen fertiger Projekte und Rechnungen ohne Projekt. Laufende Projekte zählen erst mit, wenn sie beendet sind.
                </p>
            </div>
            <div className="overflow-x-auto">
                <table className="w-full">
                    <thead>
                        <tr className="border-b border-slate-200">
                            <th className="text-left py-3 px-4 text-xs font-semibold text-slate-600 uppercase w-16">#</th>
                            {SPALTEN.map(s => (
                                <th
                                    key={s.feld}
                                    aria-sort={s.feld === feld ? (richtung === 'asc' ? 'ascending' : 'descending') : undefined}
                                    className={cn('py-3 px-4 text-xs font-semibold text-slate-600 uppercase', s.rechts ? 'text-right' : 'text-left')}
                                >
                                    <span className={cn('inline-flex items-center gap-1', s.rechts && 'justify-end')}>
                                        <button
                                            type="button"
                                            onClick={() => sortiereNach(s.feld)}
                                            aria-label={`Nach ${s.titel} sortieren`}
                                            className="inline-flex items-center gap-1 uppercase rounded hover:text-rose-600 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                                        >
                                            {s.titel}
                                            <SortSymbol aktiv={s.feld === feld} richtung={richtung} />
                                        </button>
                                        {s.info}
                                    </span>
                                </th>
                            ))}
                        </tr>
                    </thead>
                    <tbody>
                        {sortiert.map((kunde, idx) => (
                            <tr key={kunde.kundenId ?? kunde.kundennummer ?? kunde.kundenName} className="border-b border-slate-50 hover:bg-slate-50 transition-colors">
                                <td className="py-3 px-4">
                                    <span className={cn('inline-flex items-center justify-center w-7 h-7 rounded-full text-xs font-bold', RANG_FARBEN[idx] ?? 'bg-slate-100 text-slate-600')}>
                                        {idx + 1}
                                    </span>
                                </td>
                                <td className="py-3 px-4 font-medium text-slate-900">{kunde.kundenName}</td>
                                <td className="py-3 px-4 text-right text-slate-700 tabular-nums">{formatEur(kunde.umsatzNetto)}</td>
                                <td className="py-3 px-4 text-right text-slate-600 tabular-nums">{kunde.projektAnzahl}</td>
                                <td className={cn('py-3 px-4 text-right font-semibold tabular-nums', kunde.ergebnisNachkalkulation >= 0 ? 'text-emerald-700' : 'text-red-600')}>
                                    {formatEur(kunde.ergebnisNachkalkulation)}
                                </td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            </div>
        </Card>
    );
}
