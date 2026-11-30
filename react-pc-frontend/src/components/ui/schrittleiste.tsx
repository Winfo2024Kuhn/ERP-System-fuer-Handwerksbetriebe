import { useRef, type KeyboardEvent } from 'react';
import { Check } from 'lucide-react';
import { cn } from '../../lib/utils';

export interface SchrittleisteSchritt {
    id: string;
    titel: string;
}

interface SchrittleisteProps {
    schritte: readonly SchrittleisteSchritt[];
    /** Id des aktuellen Schritts. Alle davor gelten als erledigt. */
    aktiv: string;
    /** Ohne Callback zeigt die Leiste nur an (keine Knöpfe). */
    onWaehle?: (id: string) => void;
    /** Name der Navigation für Screenreader. */
    beschriftung?: string;
    /** Kleinere Schrift und Kreise, z. B. im Kopf eines Dialogs. */
    kompakt?: boolean;
    className?: string;
}

/**
 * Nummerierte Schritte eines längeren Ablaufs: aktueller Schritt rose,
 * erledigte mit Haken, spätere grau. Mit `onWaehle` ist jeder Schritt ein
 * Knopf; Pfeiltasten, Pos1 und Ende wandern zwischen ihnen, Enter wählt.
 */
export function Schrittleiste({ schritte, aktiv, onWaehle, beschriftung = 'Schritte', kompakt, className }: SchrittleisteProps) {
    const refs = useRef<(HTMLButtonElement | null)[]>([]);
    const aktivIndex = schritte.findIndex(s => s.id === aktiv);

    const taste = (index: number) => (event: KeyboardEvent<HTMLButtonElement>) => {
        const ziel = { ArrowRight: index + 1, ArrowLeft: index - 1, Home: 0, End: schritte.length - 1 }[event.key];
        if (ziel === undefined) return;
        event.preventDefault();
        refs.current[Math.max(0, Math.min(schritte.length - 1, ziel))]?.focus();
    };

    return (
        <nav aria-label={beschriftung} className={className}>
            <ol className="flex flex-wrap items-center gap-x-1 gap-y-2">
                {schritte.map((schritt, index) => {
                    const zustand = index < aktivIndex ? 'erledigt' : index === aktivIndex ? 'aktiv' : 'offen';
                    const inhalt = <SchrittInhalt nummer={index + 1} titel={schritt.titel} zustand={zustand} kompakt={kompakt} />;
                    return (
                        <li key={schritt.id} className="flex items-center gap-1" aria-current={!onWaehle && zustand === 'aktiv' ? 'step' : undefined}>
                            {onWaehle ? (
                                <button
                                    ref={el => { refs.current[index] = el; }}
                                    type="button"
                                    aria-current={zustand === 'aktiv' ? 'step' : undefined}
                                    aria-label={`Schritt ${index + 1}: ${schritt.titel}${zustand === 'erledigt' ? ', erledigt' : ''}`}
                                    onClick={() => onWaehle(schritt.id)}
                                    onKeyDown={taste(index)}
                                    className={cn(
                                        'flex items-center gap-2 rounded-lg px-2 py-1.5 text-sm transition-colors',
                                        'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                                        zustand === 'aktiv' ? 'bg-rose-50' : 'hover:bg-slate-100',
                                    )}
                                >
                                    {inhalt}
                                </button>
                            ) : (
                                <span className={cn('flex items-center gap-2', kompakt ? 'px-1 py-0.5 text-xs' : 'px-2 py-1.5 text-sm')}>{inhalt}</span>
                            )}
                            {index < schritte.length - 1 && <span aria-hidden="true" className="h-px w-4 bg-slate-300" />}
                        </li>
                    );
                })}
            </ol>
        </nav>
    );
}

function SchrittInhalt({ nummer, titel, zustand, kompakt }: { nummer: number; titel: string; zustand: 'erledigt' | 'aktiv' | 'offen'; kompakt?: boolean }) {
    return (
        <>
            <span
                aria-hidden="true"
                className={cn(
                    'flex shrink-0 items-center justify-center rounded-full font-semibold tabular-nums',
                    kompakt ? 'h-5 w-5 text-[11px]' : 'h-6 w-6 text-xs',
                    zustand === 'aktiv' && 'bg-rose-600 text-white',
                    zustand === 'erledigt' && 'bg-rose-100 text-rose-700',
                    zustand === 'offen' && 'bg-slate-100 text-slate-600',
                )}
            >
                {zustand === 'erledigt' ? <Check className="h-3.5 w-3.5" /> : nummer}
            </span>
            <span className={cn('whitespace-nowrap', zustand === 'aktiv' ? 'font-semibold text-rose-700' : 'text-slate-700')}>{titel}</span>
        </>
    );
}
