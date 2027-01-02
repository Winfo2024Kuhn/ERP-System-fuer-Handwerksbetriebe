import type { ReactNode } from 'react';
import { cn } from '../../../../lib/utils';

interface Props {
    id: string;
    label: string;
    /** Wichtig und leer, obwohl die Datei gelesen wurde. */
    fehlt?: boolean;
    /** Hinweis unter dem Feld. */
    hinweis?: string | null;
    className?: string;
    children: ReactNode;
}

/** Beschriftetes Feld im Prüffenster. Nicht erkannte wichtige Angaben bekommen einen gelben Rand mit Hinweis. */
export function AngabenFeld({ id, label, fehlt, hinweis, className, children }: Props) {
    const text = fehlt ? 'Nicht erkannt, bitte eintragen' : hinweis;
    return (
        <div className={cn('min-w-0', fehlt && '[&_button]:border-amber-500 [&_input]:border-amber-500', className)}>
            <label htmlFor={id} className="mb-1 block text-sm font-medium text-slate-900">{label}</label>
            {children}
            {text && <p id={`${id}-hinweis`} className={cn('mt-1 text-sm', fehlt ? 'font-medium text-amber-800' : 'text-slate-700')}>{text}</p>}
        </div>
    );
}
