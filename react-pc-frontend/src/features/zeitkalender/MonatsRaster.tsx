import type { MouseEvent } from 'react';
import { Calendar, Loader2 } from 'lucide-react';
import type { KalenderTag } from './kalenderTypen';
import { TagZelle } from './TagZelle';
import type { TageAuswahl } from './useTageAuswahl';

const WOCHENTAGE = ['Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa', 'So'];

interface Props {
    /** Tage des Monats; `null`, solange kein Kalender da ist. */
    tage: KalenderTag[] | null;
    laedt: boolean;
    auswahl: TageAuswahl;
    onOeffnen: (tag: KalenderTag) => void;
    onRechtsklick: (e: MouseEvent, tag: KalenderTag) => void;
}

/** Monatsraster des Zeitkalenders: Tage markieren, per Doppelklick öffnen, Menü per Rechtsklick. */
export function MonatsRaster({ tage, laedt, auswahl, onOeffnen, onRechtsklick }: Props) {
    if (laedt) {
        return (
            <div className="flex justify-center py-24 bg-white rounded-lg border border-slate-200">
                <Loader2 className="w-10 h-10 animate-spin text-rose-600" />
            </div>
        );
    }
    if (!tage) {
        return (
            <div className="text-center py-24 bg-white rounded-lg border border-slate-200">
                <div className="inline-flex p-4 bg-slate-100 rounded-full mb-4">
                    <Calendar className="w-8 h-8 text-slate-400" />
                </div>
                <h3 className="text-lg font-medium text-slate-900">Kein Kalender verfügbar</h3>
                <p className="text-slate-500">Wähle einen Mitarbeiter um die Zeiterfassung zu starten.</p>
            </div>
        );
    }
    return (
        <div className="bg-white rounded-lg border border-slate-200 shadow-sm overflow-hidden">
            <div className="grid grid-cols-7 bg-slate-50 border-b border-slate-200">
                {WOCHENTAGE.map(name => (
                    <div key={name} className="p-3 text-center text-xs font-bold text-slate-500 uppercase tracking-widest">
                        {name}
                    </div>
                ))}
            </div>
            <div
                className="grid grid-cols-7 bg-slate-200 gap-px border-b border-white select-none"
                onMouseUp={auswahl.maus.fertig}
                onMouseLeave={auswahl.maus.fertig}
            >
                {/* Leere Felder vor dem Monatsersten */}
                {tage[0] && Array.from({ length: tage[0].wochentag - 1 }).map((_, i) => (
                    <div key={`empty-${i}`} className="bg-slate-50 min-h-32" />
                ))}
                {tage.map(tag => (
                    <TagZelle
                        key={tag.datum}
                        tag={tag}
                        markiert={auswahl.istMarkiert(tag.datum)}
                        onMouseDown={e => { if (e.button === 0) auswahl.maus.runter(tag, e); }}
                        onMouseEnter={() => auswahl.maus.ueber(tag)}
                        onDoubleClick={() => onOeffnen(tag)}
                        onContextMenu={e => onRechtsklick(e, tag)}
                    />
                ))}
            </div>
        </div>
    );
}
