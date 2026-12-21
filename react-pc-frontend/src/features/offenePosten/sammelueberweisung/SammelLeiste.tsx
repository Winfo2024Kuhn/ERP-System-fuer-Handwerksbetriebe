import { Landmark, X } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { anzahlUndSumme } from './sammelRechnung';
import { UeberweisungInfo } from './UeberweisungInfo';

interface Props {
    anzahl: number;
    summe: number;
    onHerunterladen: () => void;
    onAufheben: () => void;
}

/** Leiste unten über der Liste, sobald Rechnungen angekreuzt sind: Summe und „Überweisung herunterladen“. */
export function SammelLeiste({ anzahl, summe, onHerunterladen, onAufheben }: Props) {
    if (anzahl === 0) return null;
    return (
        <div
            role="region"
            aria-label="Ausgewählte Rechnungen"
            className="sticky bottom-4 z-20 flex flex-wrap items-center gap-x-4 gap-y-2 rounded-xl border border-rose-200 bg-white px-4 py-3 shadow-lg"
        >
            <div className="flex items-center gap-2.5">
                <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-rose-50">
                    <Landmark aria-hidden className="h-5 w-5 text-rose-600" />
                </span>
                <div>
                    <p aria-live="polite" className="text-base font-semibold text-slate-900 tabular-nums">{anzahlUndSumme(anzahl, summe)}</p>
                    <p className="text-xs text-slate-500">für die Sammelüberweisung ausgewählt</p>
                </div>
            </div>
            <div className="ml-auto flex items-center gap-2">
                <Button variant="ghost" size="sm" onClick={onAufheben} className="text-slate-600 hover:bg-slate-100 hover:text-slate-900">
                    <X aria-hidden className="mr-1.5 h-4 w-4" />
                    Auswahl aufheben
                </Button>
                <Button size="sm" onClick={onHerunterladen}>
                    <Landmark aria-hidden className="mr-2 h-4 w-4" />
                    Überweisung herunterladen
                </Button>
                <UeberweisungInfo />
            </div>
        </div>
    );
}
