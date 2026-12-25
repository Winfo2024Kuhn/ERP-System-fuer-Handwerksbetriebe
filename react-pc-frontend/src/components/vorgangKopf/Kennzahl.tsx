import type { ReactNode } from 'react';
import { cn } from '../../lib/utils';
import { formatEuro } from './formatEuro';

interface KennzahlProps {
    titel: string;
    betrag?: number | null;
    /** Steht statt des Betrags da, z. B. Platzhalter beim Laden oder „nicht sichtbar“. */
    ersatz?: ReactNode;
    /** Optionaler Info-Knopf hinter dem Titel. */
    info?: ReactNode;
    /** Farbe des Werts, Standard `text-slate-800`. */
    wertKlasse?: string;
}

/**
 * Eine Kennzahl im Kopf von Projekt und Anfrage (Brutto, Netto, Ergebnis …).
 * Mehrere stehen nebeneinander in {@link VorgangKopfKarte}; der Trennstrich fällt nach der letzten weg.
 */
export function Kennzahl({ titel, betrag, ersatz, info, wertKlasse = 'text-slate-800' }: KennzahlProps) {
    return (
        <div className="flex flex-col items-center px-4 py-2 border-r border-slate-200 last:border-r-0 min-w-[7rem]">
            {/* Feste Zeilenhöhe: Das (i) ist höher als der Text und schöbe den Betrag sonst unter die Nachbarn. */}
            <p className="flex h-4 items-center gap-0.5 text-[11px] text-slate-500 uppercase tracking-wider font-medium">
                {titel}
                {info}
            </p>
            <p className={cn('text-base font-semibold tabular-nums', wertKlasse)}>{ersatz ?? formatEuro(betrag)}</p>
        </div>
    );
}
