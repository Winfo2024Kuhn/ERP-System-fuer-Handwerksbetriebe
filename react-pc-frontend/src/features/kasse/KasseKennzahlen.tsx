import type { ReactNode } from 'react';
import { AlertTriangle, ArrowDownLeft, ArrowUpRight, Coins, Smartphone } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { formatDatum } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import type { Kassenbuch } from '../../types';
import type { KasseUebersicht } from './kasseTypen';
import { monatsWort, type Monat } from './monat';

interface Props {
    uebersicht: KasseUebersicht | null;
    kassenbuch: Kassenbuch | null;
    monat: Monat;
    veraltet: boolean;
}

/** Vier Zahlen auf einen Blick: was drin ist, was im Monat rein- und rausging, was noch wartet. */
export function KasseKennzahlen({ uebersicht, kassenbuch, monat, veraltet }: Props) {
    const gezaehlt = uebersicht?.letzteZaehlung;
    const imMonat = `im ${monatsWort(monat)}`;
    const offen = uebersicht?.barOffen.anzahl ?? 0;
    return (
        <section aria-label="Kassenstand" className="grid grid-cols-2 gap-3 lg:grid-cols-4 lg:gap-4">
            <Kachel hervor symbol={<Coins className="h-4 w-4" aria-hidden="true" />} titel="In der Kasse" wert={uebersicht && uebersicht.bestand}
                text={!gezaehlt ? 'Noch nie gezählt' : `Gezählt am ${formatDatum(gezaehlt.am)}, ${gezaehlt.differenz === 0 ? 'hat gestimmt' : 'mit Unterschied'}`}>
                {uebersicht?.mindestbestandUnterschritten && (
                    <p className="mt-2 flex items-start gap-1.5 text-sm font-medium text-red-700">
                        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />Unter dem Mindestbestand von {formatEur(uebersicht.mindestbestand)}
                    </p>
                )}
            </Kachel>
            <Kachel symbol={<ArrowDownLeft className="h-4 w-4" aria-hidden="true" />} titel="Eingenommen" gedimmt={veraltet} wert={kassenbuch && kassenbuch.summeEinnahmen + kassenbuch.summePrivateinlagen} text={imMonat} />
            <Kachel symbol={<ArrowUpRight className="h-4 w-4" aria-hidden="true" />} titel="Ausgegeben" gedimmt={veraltet} wert={kassenbuch && kassenbuch.summeAusgaben + kassenbuch.summePrivatentnahmen} text={imMonat} />
            <Kachel symbol={<Smartphone className="h-4 w-4" aria-hidden="true" />} titel="Noch zu prüfen" wert={uebersicht && uebersicht.barOffen.summe}
                text={offen === 0 ? 'Kein Bar-Bon wartet' : offen === 1 ? '1 Bar-Bon' : `${offen} Bar-Bons`} />
        </section>
    );
}

function Kachel({ titel, symbol, wert, text, hervor, gedimmt, children }: { titel: string; symbol: ReactNode; wert: number | null; text: string; hervor?: boolean; gedimmt?: boolean; children?: ReactNode }) {
    return (
        <Card className={cn('min-w-0 p-3 sm:p-4', hervor && 'border-l-4 border-l-slate-700')}>
            <p className="flex items-center gap-2 text-sm font-medium text-slate-600">{symbol}{titel}</p>
            {wert === null
                ? <div className="mt-2 h-8 w-28 max-w-full rounded bg-slate-200 motion-safe:animate-pulse" aria-hidden="true" />
                : <p className={cn('mt-1 text-xl font-bold tabular-nums text-slate-900 sm:text-2xl', gedimmt && 'opacity-50')}>{formatEur(wert)}</p>}
            {wert === null ? <p className="mt-1 text-sm text-transparent" aria-hidden="true">–</p> : <p className="mt-1 text-sm text-slate-600">{text}</p>}
            {children}
        </Card>
    );
}
