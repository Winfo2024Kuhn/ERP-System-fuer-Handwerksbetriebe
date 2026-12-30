import { useId } from 'react';
import { cn } from '../../lib/utils';

export interface AuswahlKartenOption<T extends string> {
    wert: T;
    titel: string;
    text: string;
    /** Kleines Kästchen hinter dem Titel, z. B. „Gesetzlicher Standard“. */
    zusatz?: string;
}

interface AuswahlKartenProps<T extends string> {
    beschriftung: string;
    optionen: AuswahlKartenOption<T>[];
    /** `null`: noch nichts gewählt. */
    wert: T | null;
    onChange: (wert: T) => void;
    disabled?: boolean;
    /** Untereinander statt nebeneinander, z. B. im schmalen Fenster. */
    untereinander?: boolean;
}

/** Zwei oder drei Möglichkeiten mit Erklärung nebeneinander oder untereinander, als Radiogruppe. */
export function AuswahlKarten<T extends string>({ beschriftung, optionen, wert, onChange, disabled, untereinander = false }: AuswahlKartenProps<T>) {
    const name = useId();
    return (
        <div role="radiogroup" aria-label={beschriftung} className={cn('grid gap-3', !untereinander && 'md:grid-cols-2')}>
            {optionen.map((option) => {
                const gewaehlt = option.wert === wert;
                return (
                    <label key={option.wert} className={cn(
                        'flex cursor-pointer items-start gap-3 rounded-lg border px-4 py-3 transition-colors focus-within:ring-2 focus-within:ring-rose-500',
                        gewaehlt ? 'border-rose-300 bg-rose-50/60' : 'border-slate-200 bg-white hover:bg-slate-50',
                    )}>
                        <input type="radio" name={name} value={option.wert} checked={gewaehlt} disabled={disabled} onChange={() => onChange(option.wert)}
                            className="mt-0.5 h-4 w-4 shrink-0 accent-rose-600 focus:outline-none" />
                        <span className="min-w-0">
                            <span className="mr-2 text-sm font-semibold text-slate-900">{option.titel}</span>
                            {option.zusatz && <span className="inline-block whitespace-nowrap rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-600">{option.zusatz}</span>}
                            <span className="mt-1 block text-sm text-slate-600">{option.text}</span>
                        </span>
                    </label>
                );
            })}
        </div>
    );
}
