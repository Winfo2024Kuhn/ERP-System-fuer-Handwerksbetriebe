import type { ReactNode } from 'react';
import { CheckCircle2, Clock, FileText, Wallet, type LucideIcon } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { BetragNettoBrutto } from '../../components/BetragNettoBrutto';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import type { RechnungsKennzahlen } from './rechnungsSummen';

function Kachel({ titel, icon: Icon, iconTon, info, children }: {
    titel: string; icon: LucideIcon; iconTon: string; info?: ReactNode; children: ReactNode;
}) {
    return (
        <Card role="group" aria-label={titel} className="px-4 py-3 border-0 shadow-sm bg-white rounded-xl">
            <div className="flex items-start gap-2.5">
                <div className={cn('p-1.5 rounded-lg', iconTon)}>
                    <Icon className="w-4 h-4" aria-hidden />
                </div>
                <div className="min-w-0">
                    <div className="flex h-5 items-center gap-1">
                        <p className="text-xs text-slate-500 uppercase tracking-wide leading-none">{titel}</p>
                        {info}
                    </div>
                    {children}
                </div>
            </div>
        </Card>
    );
}

interface Props {
    kennzahlen: RechnungsKennzahlen;
    /** Farbe des Gesamtsummen-Symbols: rose bei Kunden-, amber bei Lieferantenrechnungen. */
    summenTon: string;
    /** Info-Knopf neben „Gesamtsumme“. */
    summenInfo?: ReactNode;
}

/** Vier Kacheln über einer Rechnungstabelle: Gesamtsumme (netto, brutto klein), Anzahl, Offen, Bezahlt. */
export function RechnungsKacheln({ kennzahlen, summenTon, summenInfo }: Props) {
    const { summe, anzahl, offen, offenNetto, bezahlt, ohneNetto } = kennzahlen;
    return (
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 mb-5">
            <Kachel titel="Gesamtsumme" icon={Wallet} iconTon={summenTon} info={summenInfo}>
                <BetragNettoBrutto netto={summe.netto} brutto={summe.brutto} groesse="gross" className="text-left" />
                {ohneNetto > 0 && (
                    <p className="text-xs text-amber-700">
                        {ohneNetto === 1 ? '1 Rechnung ohne Nettobetrag fehlt darin' : `${ohneNetto} Rechnungen ohne Nettobetrag fehlen darin`}
                    </p>
                )}
            </Kachel>
            <Kachel titel="Rechnungen" icon={FileText} iconTon="bg-slate-50 text-slate-500">
                <p className="text-base font-bold text-slate-900 tabular-nums">{anzahl}</p>
            </Kachel>
            <Kachel titel="Offen" icon={Clock} iconTon="bg-red-50 text-red-500">
                <p className="text-base font-bold text-red-600 tabular-nums">{offen}</p>
                {offen > 0 && <p className="text-xs text-slate-500 tabular-nums whitespace-nowrap">{formatEur(offenNetto)} netto</p>}
            </Kachel>
            <Kachel titel="Bezahlt" icon={CheckCircle2} iconTon="bg-green-50 text-green-600">
                <p className="text-base font-bold text-green-700 tabular-nums">{bezahlt}</p>
            </Kachel>
        </div>
    );
}
