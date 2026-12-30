import { cn } from '../../../lib/utils';
import { stufen } from '../belegAngaben';
import type { KetteDokument } from '../ketteTypen';
import { SchrittBelege } from '../teile/SchrittBelege';

interface Props {
    dokumente: KetteDokument[];
    onOeffnen: (dokument: KetteDokument) => void;
    offen: boolean;
    onAufklappen: () => void;
    bereichId: string;
}

/** Die vier Schritte. Farbe gibt es nur, wo wirklich ein Beleg da ist; die Nummern darunter öffnen das PDF. */
export function KartenFortschritt({ dokumente, ...belege }: Props) {
    return (
        <ol className="grid grid-cols-4 gap-2" aria-label="Fortschritt">
            {stufen(dokumente).map(stufe => (
                <li key={stufe.name} className="min-w-0 text-xs">
                    <div className={cn('mb-2 h-1 rounded-full', stufe.erreicht ? 'bg-rose-500' : 'bg-slate-200')} />
                    <span className={cn('block leading-4', stufe.erreicht ? 'font-medium text-slate-900' : 'text-slate-500')}>{stufe.name}</span>
                    {!stufe.erreicht && <span className="sr-only"> (kein Beleg)</span>}
                    {/* Platz für zwei Zeilen auf jeder Karte, auch wenn nur eine da ist */}
                    <SchrittBelege stufe={stufe} {...belege} className="mt-1 h-10 leading-5" />
                </li>
            ))}
        </ol>
    );
}
