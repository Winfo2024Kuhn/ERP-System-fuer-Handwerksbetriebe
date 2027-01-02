import { useId, type ReactNode } from 'react';
import { cn } from '../../lib/utils';
import { zahl } from './eintragArten';

interface AbschnittProps {
    titel: string;
    anzahl: number;
    /** Aufgaben fallen auf (rot), Neuigkeiten bleiben grau. */
    auffaellig?: boolean;
    /** Info-Knopf direkt neben der Überschrift. */
    info?: ReactNode;
    /** Hinweis oder Knopf rechts in der Kopfzeile. */
    rechts?: ReactNode;
    /** Steht da, wenn nichts offen ist. */
    leerText: string;
    children: ReactNode;
}

/** Weiße Karte mit Überschrift, Anzahl und Liste: „Zu tun“ und „Neuigkeiten“. */
export function Abschnitt({ titel, anzahl, auffaellig = false, info, rechts, leerText, children }: AbschnittProps) {
    const id = useId();
    return (
        <section aria-labelledby={id} className="rounded-lg border border-slate-200 bg-white shadow-sm">
            <div className="flex min-h-14 flex-wrap items-center gap-x-3 gap-y-1 border-b border-slate-100 px-5 py-2">
                <div className="flex items-center gap-1">
                    <h2 id={id} tabIndex={-1} className="text-base font-semibold text-slate-900 focus:outline-none">{titel}</h2>
                    {info}
                </div>
                {anzahl > 0 && <AnzahlMarke anzahl={anzahl} auffaellig={auffaellig} />}
                {rechts && <div className="ml-auto">{rechts}</div>}
            </div>
            {anzahl > 0
                ? <ul className="divide-y divide-slate-100">{children}</ul>
                : <p className="px-5 py-5 text-sm text-slate-600">{leerText}</p>}
        </section>
    );
}

export function AnzahlMarke({ anzahl, auffaellig }: { anzahl: number; auffaellig: boolean }) {
    return (
        <span className={cn(
            'rounded-full px-2 py-0.5 text-xs font-bold tabular-nums',
            auffaellig ? 'bg-rose-100 text-rose-700' : 'bg-slate-100 text-slate-600',
        )}>
            {zahl(anzahl)}
        </span>
    );
}
