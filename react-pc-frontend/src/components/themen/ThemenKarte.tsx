import { useId, type ReactNode } from 'react';
import { cn } from '../../lib/utils';
import { Card } from '../ui/card';

interface ThemenKarteProps {
    titel: string;
    /** Lucide-Symbol vor dem Titel, z. B. `<Clock className="h-5 w-5 text-rose-600" />`. */
    icon?: ReactNode;
    /** `InfoButton` neben dem Titel. Lange Erklärungen gehören hierhin, nicht in den Satz. */
    info?: ReactNode;
    /** Ein kurzer Satz unter dem Titel. */
    satz?: ReactNode;
    /** Knopf rechts im Kartenkopf, z. B. „Neues Postfach“. */
    aktion?: ReactNode;
    /** `KartenFuss` mit Stand und „Speichern“. */
    fuss?: ReactNode;
    children?: ReactNode;
    className?: string;
}

/** Einheitliche Karte eines Themas: Titel, (i), ein Satz, Inhalt, eine Fußzeile. */
export function ThemenKarte({ titel, icon, info, satz, aktion, fuss, children, className }: ThemenKarteProps) {
    const titelId = useId();
    return (
        <Card role="region" aria-labelledby={titelId} className={cn('flex flex-col', className)}>
            <div className="flex flex-wrap items-start justify-between gap-3 px-6 pt-4">
                <div className="min-w-0">
                    {/* Der Info-Knopf steht neben, nicht in der Überschrift, sonst hieße sie für Screenreader „… Mehr zu: …“. */}
                    <div className="flex items-center gap-1.5">
                        <h3 id={titelId} className="flex min-w-0 items-center gap-2 text-lg font-semibold text-slate-900 [overflow-wrap:anywhere]">{icon}{titel}</h3>
                        {info}
                    </div>
                    {satz && <div className="mt-1 max-w-[110ch] text-sm text-slate-600">{satz}</div>}
                </div>
                {aktion && <div className="shrink-0">{aktion}</div>}
            </div>
            <div className="min-w-0 px-6 pb-5 pt-4">{children}</div>
            {fuss}
        </Card>
    );
}
