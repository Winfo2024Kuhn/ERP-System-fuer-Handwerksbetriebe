import { useState } from 'react';
import { DecimalInput } from '../../components/ui/decimal-input';
import { cn } from '../../lib/utils';

interface ZahlFeldProps {
    /** Gespeicherter Wert als Feldtext („4200“, „7,5“). */
    startWert: string;
    /** Name des Feldes (für Screenreader und Tests). */
    beschriftung: string;
    /** Feste id, damit ein Hinweis das Feld anspringen kann. */
    id?: string;
    einheit?: string;
    disabled?: boolean;
    className?: string;
    /**
     * Wird bei Enter oder beim Verlassen mit dem geänderten Text aufgerufen.
     * `false` = abgelehnt (der Aufrufer meldet den Grund per Toast), der Text bleibt stehen.
     */
    onUebernehmen: (entwurf: string) => boolean | Promise<boolean>;
}

const istNull = (text: string) => /^[+-]?0+(?:,0+)?$/.test(text.trim());

/**
 * Zahl, die erst beim Abschluss der Eingabe gespeichert wird (Enter oder Feld
 * verlassen), nie bei jedem Tastendruck. Escape verwirft die Eingabe.
 */
export function ZahlFeld({ startWert, beschriftung, id, einheit, disabled, className, onUebernehmen }: ZahlFeldProps) {
    // null = der gespeicherte Wert gilt; sonst steht eine eigene Eingabe im Feld.
    const [entwurf, setEntwurf] = useState<string | null>(null);
    const [abgelehnt, setAbgelehnt] = useState(false);
    const [sendet, setSendet] = useState(false);

    const abschliessen = async () => {
        if (entwurf === null || entwurf === startWert || (entwurf.trim() === '' && istNull(startWert))) {
            setEntwurf(null);
            return;
        }
        setSendet(true);
        const ok = await onUebernehmen(entwurf);
        setSendet(false);
        setAbgelehnt(!ok);
        if (ok) setEntwurf(null);
    };

    return (
        <div className={cn('relative w-fit', className)}>
            <DecimalInput
                id={id}
                aria-label={beschriftung}
                value={entwurf ?? startWert}
                onChange={text => { setEntwurf(text); setAbgelehnt(false); }}
                onBlur={() => void abschliessen()}
                onKeyDown={event => {
                    if (event.key === 'Enter') event.currentTarget.blur();
                    if (event.key === 'Escape') {
                        event.preventDefault();
                        event.stopPropagation();
                        setEntwurf(null);
                        setAbgelehnt(false);
                    }
                }}
                disabled={disabled || sendet}
                aria-invalid={abgelehnt || undefined}
                className={cn(
                    'h-9 w-32 text-right tabular-nums',
                    einheit && 'pr-9',
                    abgelehnt && 'border-red-500 focus-visible:ring-red-500',
                )}
            />
            {einheit && (
                <span aria-hidden="true" className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-sm text-slate-500">
                    {einheit}
                </span>
            )}
        </div>
    );
}
