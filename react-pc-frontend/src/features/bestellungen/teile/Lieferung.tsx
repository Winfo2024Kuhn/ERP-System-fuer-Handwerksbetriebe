import { AlertCircle, Truck, type LucideIcon } from 'lucide-react';
import { cn } from '../../../lib/utils';
import type { DokumentenKette } from '../ketteTypen';
import { lieferstand, type Lieferstand } from '../lieferung';

const TON: Record<Lieferstand['art'], { Symbol: LucideIcon; symbol: string; wert: string; zusatz: string }> = {
    kommt: { Symbol: Truck, symbol: 'text-slate-900', wert: 'text-slate-900', zusatz: 'text-slate-700' },
    erwartet: { Symbol: Truck, symbol: 'text-slate-900', wert: 'text-slate-900', zusatz: 'text-slate-700' },
    ueberfaellig: { Symbol: AlertCircle, symbol: 'text-amber-700', wert: 'text-amber-700', zusatz: 'text-amber-700' },
    geliefert: { Symbol: Truck, symbol: 'text-emerald-700', wert: 'text-emerald-700', zusatz: 'text-slate-700' },
    reklamation: { Symbol: AlertCircle, symbol: 'text-amber-700', wert: 'text-slate-900', zusatz: 'text-slate-700' },
    unbekannt: { Symbol: Truck, symbol: 'text-slate-400', wert: 'text-slate-500', zusatz: 'text-slate-500' },
};

/** Was fehlt, geht vor: Es verdrängt „ein Teil kam am …“, das dann nur im Titel steht. */
const FEHLT = 'shrink-0 whitespace-nowrap font-medium text-amber-800';

interface Props { kette: DokumentenKette; heute: Date }

/** Auf der Karte: der Termin groß, darüber klein, was er bedeutet. */
export function LieferungKarte({ kette, heute }: Props) {
    const { art, vorspann, wert, zusatz, dazu, fehlt } = lieferstand(kette, heute);
    const { Symbol, ...ton } = TON[art];
    return (
        <div className="flex items-center gap-3">
            <Symbol className={cn('h-6 w-6 shrink-0', ton.symbol)} aria-hidden="true" />
            <div className="min-w-0">
                <p className="flex gap-1.5 text-[13px] leading-[18px] text-slate-500" title={dazu ? [vorspann, fehlt, dazu].filter(Boolean).join(', ') : undefined}>
                    <span className="truncate" data-kuerzung-erlaubt="">{vorspann}{fehlt ? ',' : dazu && `, ${dazu}`}</span>
                    {fehlt && <span className={FEHLT}>{fehlt}</span>}
                </p>
                <p className={cn('h-6 truncate text-lg font-semibold leading-6 tabular-nums', ton.wert)} title={zusatz ? `${wert}, ${zusatz}` : undefined} data-kuerzung-erlaubt="">
                    {wert}
                    {zusatz && <span className={cn('text-[13px] font-medium', ton.zusatz)}> · {zusatz}</span>}
                </p>
            </div>
        </div>
    );
}

/** In der Tabelle: Termin, darunter wie bald oder wie spät. */
export function LieferungZelle({ kette, heute }: Props) {
    const { art, vorspann, wert, zusatz, dazu, fehlt } = lieferstand(kette, heute);
    const { Symbol, ...ton } = TON[art];
    // Die Spalte heißt schon „Lieferung“; nur was sich daraus nicht ergibt, steht dabei
    const unten = [
        (art === 'geliefert' || art === 'reklamation') && vorspann !== 'Lieferung' && (zusatz ? 'zuletzt geliefert' : 'geliefert'),
        art === 'unbekannt' && vorspann === 'Termin war' && 'war geplant',
        zusatz,
    ].filter(Boolean).join(', ');
    return (
        <div className="flex items-center gap-3">
            <Symbol className={cn('h-5 w-5 shrink-0', ton.symbol)} aria-hidden="true" />
            <div className="min-w-0">
                <p className={cn('whitespace-nowrap text-[15px] leading-6 tabular-nums', art === 'unbekannt' ? 'font-normal' : 'font-semibold', ton.wert)}>{wert}</p>
                {unten && <p className={cn('text-xs leading-[18px]', ton.zusatz)}>{unten}</p>}
                {fehlt ? <p className={cn('text-xs leading-[18px]', FEHLT)} title={dazu ?? undefined}>{fehlt}</p>
                    : dazu && <p className="text-xs leading-[18px] text-slate-500">{dazu}</p>}
            </div>
        </div>
    );
}
