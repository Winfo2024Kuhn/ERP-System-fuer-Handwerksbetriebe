import type { ReactNode } from 'react';

interface Props {
    titel: string;
    /** Kurzer Zusatz neben der Beschriftung, z. B. „freiwillig“. */
    zusatz?: string;
    info?: ReactNode;
    /** Hinweis oder Fehler unter dem Feld. */
    hinweis?: string | null;
    children: ReactNode;
}

/** Ein Feld im Kassen-Fenster: Frage darüber, bei Bedarf Zusatz, Info-Knopf und Hinweis. Das Feld selbst trägt denselben Namen als `aria-label`. */
export function FormFeld({ titel, zusatz, info, hinweis, children }: Props) {
    return (
        <div>
            <div className="mb-1.5 flex items-center gap-1.5">
                <span className="text-sm font-medium text-slate-900">{titel}</span>
                {zusatz && <span className="text-sm text-slate-500">{zusatz}</span>}
                {info}
            </div>
            {children}
            {hinweis && <p className="mt-1.5 text-sm text-slate-600">{hinweis}</p>}
        </div>
    );
}
