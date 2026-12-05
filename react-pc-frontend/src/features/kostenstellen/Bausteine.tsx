import type { ReactNode } from 'react';
import { ArrowDownRight, ArrowUpRight, Minus } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { cn } from '../../lib/utils';
import { getTypColor, getTypLabel } from './kostenstellenTypen';
import type { Trend } from './trend';

/** Kennzeichen der Art einer Kostenstelle („Gemeinkosten (Fixkosten)“). Nur Anzeige, nicht klickbar. */
export function ArtChip({ typ, className }: { typ: string; className?: string }) {
    return (
        <span className={cn('inline-block whitespace-nowrap rounded border px-2 py-0.5 text-xs', getTypColor(typ), className)}>
            {getTypLabel(typ)}
        </span>
    );
}

const TREND_SYMBOL = { hoch: ArrowUpRight, runter: ArrowDownRight, gleich: Minus, neu: Minus };

/** Vergleich zum Vorjahr als Pfeil und Klartext. Steigende Kosten sind rose, stehen aber immer auch im Text. */
export function TrendAnzeige({ trend, className }: { trend: Trend; className?: string }) {
    const Symbol = TREND_SYMBOL[trend.richtung];
    return (
        <span className={cn('inline-flex items-start gap-1 text-sm', trend.richtung === 'hoch' ? 'font-medium text-rose-700' : 'text-slate-600', className)}>
            <Symbol className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <span className="tabular-nums">{trend.text}</span>
        </span>
    );
}

/** Schmaler Balken für einen Anteil von 0 bis 100 %. Die Zahl steht als Text daneben, der Balken ist nur Bild. */
export function AnteilBalken({ prozent, className }: { prozent: number; className?: string }) {
    return (
        <span className={cn('block h-1.5 overflow-hidden rounded-full bg-slate-100', className)} aria-hidden="true">
            <span className="block h-full rounded-full bg-slate-400" style={{ width: `${Math.max(0, Math.min(100, prozent))}%` }} />
        </span>
    );
}

interface KennzahlKarteProps {
    titel: string;
    /** Info-Knopf direkt neben dem Titel. */
    info?: ReactNode;
    wert: ReactNode;
    /** Zeile unter dem Wert, z. B. der Vergleich zum Vorjahr. */
    zusatz?: ReactNode;
    /** Zahlen werden gerade neu geholt: Platzhalter statt Wert. */
    laedt?: boolean;
}

/** Eine Kennzahl oben auf der Seite: kleiner Titel, große Zahl, optional eine Zeile darunter. */
export function KennzahlKarte({ titel, info, wert, zusatz, laedt = false }: KennzahlKarteProps) {
    return (
        <Card className="min-w-0 p-4">
            <div className="flex min-h-6 items-center gap-1">
                <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">{titel}</p>
                {info}
            </div>
            {laedt ? (
                <span className="mt-2 block h-7 w-32 rounded bg-slate-200/80 motion-safe:animate-pulse" role="status" aria-label="Wird geladen" />
            ) : (
                <>
                    <p className="mt-1 text-xl font-bold tabular-nums text-slate-900">{wert}</p>
                    {zusatz && <div className="mt-1 text-sm text-slate-600">{zusatz}</div>}
                </>
            )}
        </Card>
    );
}
