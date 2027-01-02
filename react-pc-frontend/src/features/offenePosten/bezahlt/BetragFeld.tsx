import type { ReactNode } from 'react';
import { AlertTriangle } from 'lucide-react';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { formatEur } from '../../../lib/dezimalZahl';

interface Props {
    id: string;
    beschriftung: string;
    info?: ReactNode;
    entwurf: string;
    onChange: (entwurf: string) => void;
    fehler: string | null;
    autoFocus?: boolean;
}

/** Großes Betragsfeld mit „€“ für die Zahlungs-Fenster. */
export function BetragFeld({ id, beschriftung, info, entwurf, onChange, fehler, autoFocus }: Props) {
    return (
        <div className="space-y-3">
            <div className="flex items-center gap-1">
                <label htmlFor={id} className="text-sm font-medium text-slate-700">{beschriftung}</label>
                {info}
            </div>
            <div className="relative">
                <DecimalInput
                    id={id}
                    aria-label={beschriftung}
                    value={entwurf}
                    onChange={onChange}
                    error={fehler ?? undefined}
                    autoFocus={autoFocus}
                    className="h-11 pr-8 text-right text-lg font-semibold tabular-nums"
                />
                <span aria-hidden className="pointer-events-none absolute right-3 top-0 flex h-11 items-center text-slate-500">€</span>
            </div>
        </div>
    );
}

/** Mehr Geld als erwartet ist erlaubt: nur ein Hinweis. `was` z. B. „der Rechnungsbetrag“. */
export function MehrAlsHinweis({ was, betrag }: { was: string; betrag: number }) {
    return (
        <p role="status" className="flex items-start gap-2 text-sm text-amber-800">
            <AlertTriangle aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            Mehr als {was} ({formatEur(betrag)}), z. B. mit Mahngebühr. Speichern geht trotzdem.
        </p>
    );
}
