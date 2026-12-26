import { useId, type ReactNode } from 'react';
import { TriangleAlert } from 'lucide-react';
import { cn } from '../../../lib/utils';

/** Bausteine der Formulare in den E-Mail-Einstellungen (Signaturen, Abwesenheit). */

interface AbschnittProps {
    titel: string;
    icon?: ReactNode;
    info?: ReactNode;
    satz?: ReactNode;
    children: ReactNode;
}

/** Ein Abschnitt im Formular: Überschrift, höchstens ein Satz, dann die Felder. */
export function Abschnitt({ titel, icon, info, satz, children }: AbschnittProps) {
    const id = useId();
    return (
        <section aria-labelledby={id} className="border-t border-slate-200 py-5 first:border-t-0 first:pt-0 last:pb-0">
            <div className="flex items-center gap-1.5">
                <h4 id={id} className="flex items-center gap-2 text-sm font-semibold text-slate-900">{icon}{titel}</h4>
                {info}
            </div>
            {satz && <p className="mt-1 text-sm text-slate-600">{satz}</p>}
            <div className="mt-3">{children}</div>
        </section>
    );
}

/** Ruhiger gelber Hinweis: etwas fehlt oder wirkt anders als erwartet. */
export function Achtung({ children, className }: { children: ReactNode; className?: string }) {
    return (
        <div className={cn('flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-slate-800', className)}>
            <TriangleAlert aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            <div className="min-w-0 flex-1 space-y-2">{children}</div>
        </div>
    );
}
