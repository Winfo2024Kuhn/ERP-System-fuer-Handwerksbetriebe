import { useId, type ReactNode } from 'react';
import type { LucideIcon } from 'lucide-react';
import { Dialog, DialogDescription, DialogTitle } from '../../../components/ui/dialog';
import { cn } from '../../../lib/utils';

interface Props {
    titel: string;
    beschreibung: ReactNode;
    symbol: LucideIcon;
    /** Info-Knopf neben dem Titel. */
    info?: ReactNode;
    /** Solange gespeichert wird: weder Escape noch X schließen. */
    gesperrt: boolean;
    onClose: () => void;
    /** Meist eine `BelegSpalte`. */
    links: ReactNode;
    mitte: ReactNode;
    /** Meist eine `BelegSpalte`. */
    rechts: ReactNode;
    /** Steht in der Mitte wenig, bekommen die Belege den Platz. */
    schmaleMitte?: boolean;
    /** Was der Hauptknopf gerade tun würde. */
    fussText: ReactNode;
    fussKnoepfe: ReactNode;
    /** Weitere Fenster darüber. */
    children?: ReactNode;
}

/** Zwei Belege nebeneinander, dazwischen die Auswahl, unten die Entscheidung. */
export function VergleichsFenster({ titel, beschreibung, symbol: Symbol, info, gesperrt, onClose, links, mitte, rechts, schmaleMitte, fussText, fussKnoepfe, children }: Props) {
    const titelId = useId();
    return (
        <Dialog
            open
            onOpenChange={offen => { if (!offen && !gesperrt) onClose(); }}
            className="w-[calc(100vw-2cm)] h-[calc(100vh-2cm)] max-w-none p-0 overflow-hidden"
            aria-labelledby={titelId}
        >
            <div className="px-6 py-4 pr-16 border-b border-slate-200 flex items-center gap-3 flex-shrink-0">
                <span className="w-10 h-10 rounded-xl bg-rose-100 text-rose-600 flex items-center justify-center flex-shrink-0">
                    <Symbol className="w-5 h-5" aria-hidden="true" />
                </span>
                <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                        <DialogTitle id={titelId} className="min-w-0 text-xl truncate">{titel}</DialogTitle>
                        {info}
                    </div>
                    <DialogDescription>{beschreibung}</DialogDescription>
                </div>
            </div>

            <div className={cn('flex-1 min-h-0 grid divide-x divide-slate-200',
                schmaleMitte ? 'grid-cols-[minmax(0,1fr)_20rem_minmax(0,1fr)]' : 'grid-cols-[minmax(0,1fr)_minmax(320px,26rem)_minmax(0,1fr)]')}>
                {links}
                {mitte}
                {rechts}
            </div>

            <div className="px-6 py-3 border-t border-slate-200 flex flex-wrap items-center justify-between gap-3 flex-shrink-0 bg-white">
                {fussText}
                <div className="flex gap-2">{fussKnoepfe}</div>
            </div>
            {children}
        </Dialog>
    );
}
