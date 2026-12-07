import type { ReactNode } from 'react';

/** Kleine Beschriftung über einem Eingabefeld (Monat, Jahr, Von, Bis). */
export function Feld({ label, children }: { label: string; children: ReactNode }) {
    return (
        <div>
            <span className="block text-xs font-semibold uppercase tracking-wide text-slate-500 mb-1">{label}</span>
            {children}
        </div>
    );
}
