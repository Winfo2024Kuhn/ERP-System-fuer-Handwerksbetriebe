import type { LucideIcon } from 'lucide-react';
import { Clock, FileText, ShieldCheck, Wallet } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { cn } from '../../lib/utils';
import { formatEuro, type Eingangsrechnung } from './eingangsrechnung';

/** Vier Kennzahlen über den Eingangsrechnungen: offene Summe, offen, überfällig, genehmigt. */
export function EingangsKennzahlen({ items }: { items: readonly Eingangsrechnung[] }) {
    const offen = items.filter(i => !i.bezahlt);
    const summe = offen.reduce((s, i) => s + (i.betragBrutto || 0), 0);
    return (
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            <Kennzahl symbol={Wallet} flaeche="bg-amber-50" farbe="text-amber-600" titel="Offene Summe" wert={`${formatEuro(summe)} €`} />
            <Kennzahl symbol={FileText} flaeche="bg-slate-50" farbe="text-slate-500" titel="Offen" wert={offen.length} />
            <Kennzahl symbol={Clock} flaeche="bg-red-50" farbe="text-red-500" titel="Überfällig"
                wert={offen.filter(i => i.ueberfaellig).length} wertFarbe="text-red-600" />
            <Kennzahl symbol={ShieldCheck} flaeche="bg-emerald-50" farbe="text-emerald-600" titel="Genehmigt"
                wert={offen.filter(i => i.genehmigt).length} wertFarbe="text-emerald-700" />
        </div>
    );
}

function Kennzahl({ symbol: Symbol, flaeche, farbe, titel, wert, wertFarbe = 'text-slate-900' }: {
    symbol: LucideIcon; flaeche: string; farbe: string; titel: string; wert: string | number; wertFarbe?: string;
}) {
    return (
        <Card className="px-4 py-3 border-0 shadow-sm bg-white rounded-xl">
            <div className="flex items-center gap-2.5">
                <div className={cn('p-1.5 rounded-lg', flaeche)}>
                    <Symbol className={cn('w-4 h-4', farbe)} />
                </div>
                <div>
                    <p className="text-[11px] text-slate-400 uppercase tracking-wide leading-none mb-0.5">{titel}</p>
                    <p className={cn('text-base font-bold tabular-nums', wertFarbe)}>{wert}</p>
                </div>
            </div>
        </Card>
    );
}
