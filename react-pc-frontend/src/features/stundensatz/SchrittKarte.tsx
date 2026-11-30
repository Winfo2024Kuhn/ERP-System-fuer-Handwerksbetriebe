import type { ReactNode } from 'react';
import { AlertTriangle } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { cn } from '../../lib/utils';

interface SchrittKarteProps {
    titel: string;
    info?: ReactNode;
    /** Rechts im Kopf, z. B. Knöpfe oder eine Summe. */
    aktionen?: ReactNode;
    beschreibung?: ReactNode;
    children?: ReactNode;
    className?: string;
}

/** Karte mit Überschrift, optionalem Info-Knopf und Aktionen; Baustein jedes Schritts. */
export function SchrittKarte({ titel, info, aktionen, beschreibung, children, className }: SchrittKarteProps) {
    return (
        <Card className={cn('p-5', className)}>
            <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                        <h2 className="text-lg font-semibold text-slate-900">{titel}</h2>
                        {info}
                    </div>
                    {beschreibung && <div className="mt-1 text-sm text-slate-600">{beschreibung}</div>}
                </div>
                {aktionen && <div className="flex flex-wrap items-center gap-2">{aktionen}</div>}
            </div>
            {children && <div className="mt-4">{children}</div>}
        </Card>
    );
}

/** Kleine amberfarbene Markierung für Werte, die das Programm nur geschätzt hat. */
export function GeschaetztMarke({ text = 'Geschätzter Wert, bitte prüfen' }: { text?: string }) {
    return (
        <span className="inline-flex items-center gap-1 whitespace-nowrap text-xs font-medium text-amber-700" title={text}>
            <AlertTriangle aria-hidden="true" className="h-3.5 w-3.5" />
            {text}
        </span>
    );
}

/** Kopfzelle einer Zahlenspalte (rechtsbündig). */
export function ZahlKopf({ children, className }: { children: ReactNode; className?: string }) {
    return <th scope="col" className={cn('py-2 pl-4 text-right font-medium', className)}>{children}</th>;
}

export const TABELLEN_KOPF = 'border-b border-slate-200 text-left text-xs uppercase tracking-wide text-slate-500';
export const ZAHL_ZELLE = 'py-2 pl-4 text-right tabular-nums';

/** Knopf in einem amberfarbenen Hinweis („Beheben“, „Betrag eintragen“). */
export const HINWEIS_KNOPF = 'inline-flex items-center gap-1.5 rounded border border-amber-300 bg-white px-3 py-1 text-sm font-medium text-amber-900 transition-colors hover:bg-amber-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';
