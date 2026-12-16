import type { ReactNode } from 'react';
import { cn } from '../../lib/utils';
import { formatEuro } from './formatEuro';

interface KennzahlProps {
    titel: string;
    betrag?: number | null;
    /** Optionaler Info-Knopf hinter dem Titel. */
    info?: ReactNode;
    /** Farbe des Werts, Standard `text-slate-800`. */
    wertKlasse?: string;
}

/**
 * Eine Kennzahl im Kopf von Projekt und Anfrage (Brutto, Netto, Gewinn …).
 * Mehrere stehen nebeneinander in {@link VorgangKopfKarte}; der Trennstrich fällt nach der letzten weg.
 */
export function Kennzahl({ titel, betrag, info, wertKlasse = 'text-slate-800' }: KennzahlProps) {
    return (
        <div className="flex flex-col items-center px-4 py-2 border-r border-slate-200 last:border-r-0 min-w-[7rem]">
            <p className={cn('text-[11px] text-slate-400 uppercase tracking-wider font-medium', info ? 'flex items-center gap-0.5' : undefined)}>
                {titel}
                {info}
            </p>
            <p className={cn('text-base font-semibold tabular-nums', wertKlasse)}>{formatEuro(betrag)}</p>
        </div>
    );
}
