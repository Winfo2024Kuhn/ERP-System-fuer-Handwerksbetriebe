import { useEffect, useId, useRef } from 'react';
import { cn } from '../../../lib/utils';
import type { KopfZustand } from './useUeberweisungsAuswahl';

const HAKEN = 'h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500 disabled:cursor-not-allowed disabled:border-slate-300 disabled:bg-slate-100';

interface Props {
    nummer: string;
    /** `null` = ankreuzbar; sonst Grund vom Server, sichtbar als Tooltip und für Screenreader. */
    sperrgrund: string | null;
    gewaehlt: boolean;
    onUmschalten: () => void;
}

/** Haken links in der Zeile: Rechnung für die Sammelüberweisung auswählen. */
export function AuswahlHaken({ nummer, sperrgrund, gewaehlt, onUmschalten }: Props) {
    const grundId = useId();
    return (
        // Der Tooltip hängt am Rahmen: ein gesperrtes Eingabefeld meldet kein Überfahren mit der Maus.
        <span title={sperrgrund ?? 'Für die Sammelüberweisung auswählen'} className={cn('inline-flex p-1', sperrgrund && 'cursor-not-allowed')}>
            <input
                type="checkbox"
                className={HAKEN}
                checked={gewaehlt}
                disabled={sperrgrund !== null}
                onChange={onUmschalten}
                aria-label={`${nummer} für Überweisung auswählen`}
                aria-describedby={sperrgrund ? grundId : undefined}
            />
            {sperrgrund && <span id={grundId} className="sr-only">{sperrgrund}</span>}
        </span>
    );
}

/** Kopf-Haken: alle überweisbaren auswählen bzw. Auswahl aufheben; bei Teilauswahl halb gesetzt. */
export function KopfAuswahlHaken({ zustand, ueberweisbar, onUmschalten }: { zustand: KopfZustand; ueberweisbar: number; onUmschalten: () => void }) {
    const ref = useRef<HTMLInputElement>(null);
    const grundId = useId();
    useEffect(() => { if (ref.current) ref.current.indeterminate = zustand === 'teil'; }, [zustand]);
    const gesperrt = ueberweisbar === 0;
    const grund = 'Keine Rechnung kann gerade überwiesen werden.';
    return (
        <span title={gesperrt ? grund : 'Alle überweisbaren Rechnungen auswählen'} className={cn('inline-flex p-1', gesperrt && 'cursor-not-allowed')}>
            <input
                ref={ref}
                type="checkbox"
                className={HAKEN}
                checked={zustand === 'alle'}
                disabled={gesperrt}
                onChange={onUmschalten}
                aria-label="Alle überweisbaren Rechnungen auswählen"
                aria-describedby={gesperrt ? grundId : undefined}
            />
            {gesperrt && <span id={grundId} className="sr-only">{grund}</span>}
        </span>
    );
}
