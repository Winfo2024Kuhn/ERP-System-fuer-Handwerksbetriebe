import { useId, type ReactNode } from 'react';
import { HANDY_VOLLBILD } from '../ui/fensterMasse';
import { cn } from '../../lib/utils';
import { Dialog, DialogTitle } from '../ui/dialog';
import type { PruefRahmenStand } from './usePruefRahmen';

interface Props {
    titel: string;
    rahmen: PruefRahmenStand;
    /** Info-Knopf neben dem Titel. */
    info?: ReactNode;
    /** Rechts vom Titel, z. B. der Fortschritt. */
    kopf?: ReactNode;
    /** Ein Satz unter dem Titel. */
    grund?: string;
    /** Solange gespeichert wird: X und Escape schließen nicht. */
    gesperrt?: boolean;
    children: ReactNode;
}

/** Das eine Fenster, in dem Rechnungen und Belege hochgeladen und geprüft werden. Auf dem Handy bildschirmfüllend. */
export function PruefRahmen({ titel, rahmen, info, kopf, grund, gesperrt = false, children }: Props) {
    const id = useId();
    return (
        <Dialog open onOpenChange={(offen) => { if (!offen && !gesperrt) rahmen.schliesse(); }} aria-labelledby={id} className={cn('h-[calc(100vh-2rem)] w-full max-w-[1500px] overflow-hidden p-0', HANDY_VOLLBILD)}>
            {rahmen.sperre}
            <header className="flex shrink-0 flex-wrap items-center gap-x-6 gap-y-2 border-b border-slate-200 px-5 py-3 pr-14">
                <div className="flex items-center gap-1.5">
                    <DialogTitle id={id} className="leading-snug text-slate-900">{titel}</DialogTitle>
                    {info}
                </div>
                {kopf}
                {grund && <p className="w-full text-sm text-slate-700">{grund}</p>}
            </header>
            {children}
        </Dialog>
    );
}
