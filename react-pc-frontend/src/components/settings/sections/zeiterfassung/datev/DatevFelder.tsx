import { useId, type ReactNode } from 'react';
import { Input } from '../../../../ui/input';
import { Label } from '../../../../ui/label';
import type { Konfiguration } from '../../../../../features/monatsabschluss/types';

/** Was jeder Teil der DATEV-Karte bekommt: den gemeinsamen Entwurf und wie man ihn ändert. */
export interface DatevTeilProps {
    config: Konfiguration;
    speichert: boolean;
    onChange: (config: Konfiguration) => void;
}

export function DatevAbschnitt({ titel, erklaerung, info, children }: { titel: string; erklaerung: string; info?: ReactNode; children: ReactNode }) {
    return (
        <section aria-label={titel} className="min-w-0">
            <div className="flex items-center gap-1.5">
                <h4 className="font-semibold text-slate-900">{titel}</h4>
                {info}
            </div>
            <p className="mb-2 mt-0.5 text-sm text-slate-600">{erklaerung}</p>
            {children}
        </section>
    );
}

export function NummerFeld({ label, hinweis, value, onChange, ariaLabel }: {
    label?: string; hinweis?: string; value: string; onChange: (wert: string) => void; ariaLabel?: string;
}) {
    const id = useId();
    const hinweisId = `${id}-hinweis`;
    return (
        <div>
            {label && <Label htmlFor={id}>{label}</Label>}
            <Input id={id} type="text" inputMode="numeric" autoComplete="off" value={value} aria-label={ariaLabel}
                aria-describedby={hinweis ? hinweisId : undefined} onChange={(e) => onChange(e.target.value)} />
            {hinweis && <p id={hinweisId} className="mt-1 text-xs text-slate-500">{hinweis}</p>}
        </div>
    );
}
