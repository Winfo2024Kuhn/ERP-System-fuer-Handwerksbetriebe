import type { ReactNode } from 'react';
import type { LucideIcon } from 'lucide-react';
import { Card } from '../../../components/ui/card';
import { cn } from '../../../lib/utils';

interface DiagrammKarteProps {
    symbol: LucideIcon;
    /** Farbklasse des Symbols, Standard Rose. */
    symbolFarbe?: string;
    titel: string;
    /** Info-Knopf direkt neben dem Titel. */
    info?: ReactNode;
    /** Rechts im Kopf, z. B. ein Knopf. Auch `null` hält den Platz frei. */
    rechts?: ReactNode;
    className?: string;
    children: ReactNode;
}

/** Karte mit Symbol, Titel und Trennlinie für die Auswertungen der Erfolgsanalyse. */
export function DiagrammKarte({ symbol: Symbol, symbolFarbe = 'text-rose-600', titel, info, rechts, className, children }: DiagrammKarteProps) {
    const kopf = (
        <>
            <Symbol className={`w-5 h-5 ${symbolFarbe}`} />
            <h2 className="text-lg font-bold text-slate-900">{titel}</h2>
            {info}
        </>
    );
    return (
        <Card className={cn('p-6 border-0 shadow-sm rounded-xl', className)}>
            {rechts === undefined ? (
                <div className="flex items-center gap-3 mb-4 pb-3 border-b border-slate-100">{kopf}</div>
            ) : (
                <div className="flex items-center justify-between gap-3 mb-4 pb-3 border-b border-slate-100">
                    <div className="flex items-center gap-3">{kopf}</div>
                    {rechts}
                </div>
            )}
            {children}
        </Card>
    );
}

const LEER_KLASSEN = {
    gross: 'h-full flex flex-col items-center justify-center text-slate-400 gap-2 border-2 border-dashed border-slate-100 rounded-xl font-medium',
    rahmen: 'h-full flex items-center justify-center text-slate-400 border-2 border-dashed border-slate-100 rounded-xl',
    schlicht: 'h-full flex items-center justify-center text-slate-400',
};

/** Hinweis anstelle eines Diagramms, wenn es keine Daten gibt. */
export function DiagrammLeer({ art = 'rahmen', text = 'Keine Daten verfügbar' }: { art?: keyof typeof LEER_KLASSEN; text?: string }) {
    return <div className={LEER_KLASSEN[art]}>{text}</div>;
}
