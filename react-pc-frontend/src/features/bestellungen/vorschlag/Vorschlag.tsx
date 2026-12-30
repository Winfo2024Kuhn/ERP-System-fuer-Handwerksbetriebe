import { useId, type ReactNode } from 'react';
import { AlertCircle, CheckCircle2 } from 'lucide-react';
import { cn } from '../../../lib/utils';

/** „passt sicher“ oder „bitte prüfen“, überall gleich: Rechnung gefunden, Gutschrift zu Rechnung. */
export function Passung({ sicher }: { sicher: boolean }) {
    const Symbol = sicher ? CheckCircle2 : AlertCircle;
    return (
        <span className={cn('inline-flex shrink-0 items-center gap-1 whitespace-nowrap font-medium', sicher ? 'text-emerald-700' : 'text-amber-800')}>
            <Symbol className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{sicher ? 'passt sicher' : 'bitte prüfen'}</span>
        </span>
    );
}

interface Props {
    titel: string;
    /** Name für Screenreader, wenn der Titel allein nicht reicht. */
    name?: string;
    /** Info-Button neben dem Titel. */
    info: ReactNode;
    /** Rechts im Kopf, z. B. eine {@link Passung}. */
    status?: ReactNode;
    children: ReactNode;
    /** Warum das Programm es vorschlägt. */
    gruende?: string;
    /** Färbt die Gründe: false = passt sicher, true = bitte prüfen. */
    pruefen?: boolean;
    /** Antworten. Der Hauptknopf der Bestellung bleibt der einzige gefüllte, außer der Vorschlag passt sicher. */
    knoepfe?: ReactNode;
}

/** Ein Vorschlag des Programms: worum es geht, warum, und die Antworten darunter. */
export function Vorschlag({ titel, name, info, status, children, gruende, pruefen, knoepfe }: Props) {
    const titelId = useId();
    return (
        <div role="group" aria-label={name} aria-labelledby={name ? undefined : titelId} className="min-w-0 text-sm leading-6 text-slate-700">
            <div className="mb-1 flex min-h-6 items-center gap-1">
                <p id={titelId} className="min-w-0 break-words font-semibold text-slate-900">{titel}</p>
                {info}
                {status && <span className="ml-auto shrink-0 pl-2 text-[13px]">{status}</span>}
            </div>
            {children}
            {gruende && <p className={cn('mt-1 break-words text-[13px] leading-5', pruefen === undefined ? 'text-slate-600' : pruefen ? 'text-amber-800' : 'text-emerald-700')}>{gruende}</p>}
            {knoepfe && <div className="mt-3 flex flex-wrap gap-2">{knoepfe}</div>}
        </div>
    );
}
