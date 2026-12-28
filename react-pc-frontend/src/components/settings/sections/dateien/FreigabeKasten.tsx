import { useId, type ReactNode } from 'react';
import { Network } from 'lucide-react';

interface FreigabeKastenProps {
    titel: string;
    /** Info-Knopf neben der Überschrift. */
    info: ReactNode;
    children: ReactNode;
}

/** Ruhiger Kasten unter dem Ablageort: Hinweise zur Ordner-Freigabe aus dem ERP-Paket. */
export function FreigabeKasten({ titel, info, children }: FreigabeKastenProps) {
    const titelId = useId();
    return (
        <section
            aria-labelledby={titelId}
            className="mt-3 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm"
        >
            <div className="flex min-h-6 items-center gap-1.5">
                <h4 id={titelId} className="flex items-center gap-2 font-semibold text-slate-900">
                    <Network aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-500" />
                    {titel}
                </h4>
                {info}
            </div>
            {children}
        </section>
    );
}
