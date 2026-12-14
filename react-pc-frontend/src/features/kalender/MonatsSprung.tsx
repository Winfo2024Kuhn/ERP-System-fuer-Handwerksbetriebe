import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { ChevronDown, ChevronLeft, ChevronRight } from 'lucide-react';
import { cn } from '../../lib/utils';

const MONATE = ['Januar', 'Februar', 'März', 'April', 'Mai', 'Juni', 'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember'];

interface MonatsSprungProps {
    stichtag: Date;
    /** Gewählter Monat (`monat` 0–11). */
    onSprung: (jahr: number, monat: number) => void;
    /** Beschriftung des Knopfs, z. B. „Dezember 2026“. */
    children: ReactNode;
}

const FOKUS = 'focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';

/**
 * Schneller Sprung zu Monat und Jahr: Der Titel im Kalenderkopf ist ein Knopf,
 * der darunter Jahr (Pfeile) und zwölf Monate zeigt. Escape oder ein Klick
 * daneben schließt, der Fokus geht zurück an den Knopf (Muster wie `InfoButton`).
 */
export function MonatsSprung({ stichtag, onSprung, children }: MonatsSprungProps) {
    const titelId = useId();
    const [offen, setOffen] = useState(false);
    const [jahr, setJahr] = useState(stichtag.getFullYear());
    const knopfRef = useRef<HTMLButtonElement>(null);
    const panelRef = useRef<HTMLDivElement>(null);

    const schliessen = () => { setOffen(false); knopfRef.current?.focus(); };
    const oeffnen = () => { setJahr(stichtag.getFullYear()); setOffen(true); };

    useEffect(() => {
        if (!offen) return;
        panelRef.current?.focus();
        const daneben = (event: MouseEvent) => {
            const ziel = event.target as Node;
            if (knopfRef.current?.contains(ziel) || panelRef.current?.contains(ziel)) return;
            setOffen(false);
        };
        document.addEventListener('mousedown', daneben);
        return () => document.removeEventListener('mousedown', daneben);
    }, [offen]);

    const aktuell = (monat: number) => jahr === stichtag.getFullYear() && monat === stichtag.getMonth();

    return (
        <div className="relative min-w-0">
            <button
                ref={knopfRef}
                type="button"
                aria-haspopup="dialog"
                aria-expanded={offen}
                title="Monat und Jahr wählen"
                onClick={() => (offen ? schliessen() : oeffnen())}
                className={cn('-mx-2 flex min-w-0 items-baseline gap-2 rounded-lg px-2 py-1 text-left transition-colors hover:bg-slate-100', offen && 'bg-slate-100', FOKUS)}
            >
                {children}
                <ChevronDown aria-hidden="true" className="h-4 w-4 shrink-0 self-center text-slate-400" />
            </button>
            {offen && (
                <div
                    ref={panelRef}
                    role="dialog"
                    aria-modal="false"
                    aria-labelledby={titelId}
                    tabIndex={-1}
                    onKeyDown={event => {
                        if (event.key === 'Escape') { event.preventDefault(); event.stopPropagation(); schliessen(); }
                    }}
                    className="absolute left-0 top-full z-40 mt-2 w-72 rounded-lg border border-slate-200 bg-white p-3 text-base font-normal shadow-xl focus:outline-none"
                >
                    <p id={titelId} className="sr-only">Monat wählen</p>
                    <div className="mb-2 flex items-center justify-between">
                        <button type="button" aria-label="Vorheriges Jahr" title="Vorheriges Jahr" onClick={() => setJahr(j => j - 1)}
                            className={cn('flex h-8 w-8 items-center justify-center rounded-lg text-slate-600 transition-colors hover:bg-slate-100', FOKUS)}>
                            <ChevronLeft aria-hidden="true" className="h-4 w-4" />
                        </button>
                        <span className="text-sm font-semibold tabular-nums text-slate-900">{jahr}</span>
                        <button type="button" aria-label="Nächstes Jahr" title="Nächstes Jahr" onClick={() => setJahr(j => j + 1)}
                            className={cn('flex h-8 w-8 items-center justify-center rounded-lg text-slate-600 transition-colors hover:bg-slate-100', FOKUS)}>
                            <ChevronRight aria-hidden="true" className="h-4 w-4" />
                        </button>
                    </div>
                    <div className="grid grid-cols-3 gap-1">
                        {MONATE.map((name, monat) => (
                            <button
                                key={name}
                                type="button"
                                aria-current={aktuell(monat) ? 'true' : undefined}
                                onClick={() => { onSprung(jahr, monat); schliessen(); }}
                                className={cn(
                                    'rounded-md px-2 py-1.5 text-sm transition-colors',
                                    aktuell(monat) ? 'bg-rose-100 font-semibold text-rose-700' : 'text-slate-700 hover:bg-slate-100',
                                    FOKUS,
                                )}
                            >
                                {name}
                            </button>
                        ))}
                    </div>
                </div>
            )}
        </div>
    );
}
