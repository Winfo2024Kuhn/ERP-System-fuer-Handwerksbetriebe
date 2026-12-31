import type { ReactNode } from 'react';
import { HintergrundInfo } from '../../../components/ui/info-button';

interface Props {
    titel: string;
    /** Ein Satz unter der Überschrift. */
    text?: string;
    /** Info-Knopf neben der Überschrift. */
    info?: { hintergrund: string; wirkung: string };
    children: ReactNode;
}

/** Ein Abschnitt im Prüffenster: Frage als Überschrift, bei Bedarf Info-Knopf, dann die Auswahl. */
export function PruefAbschnitt({ titel, text, info, children }: Props) {
    return (
        <section aria-label={titel}>
            <div className="flex items-center gap-1.5">
                <h3 className="text-base font-semibold text-slate-900">{titel}</h3>
                {info && <HintergrundInfo titel={titel} {...info} />}
            </div>
            {text && <p className="mt-0.5 text-sm text-slate-600">{text}</p>}
            <div className="mt-2">{children}</div>
        </section>
    );
}
