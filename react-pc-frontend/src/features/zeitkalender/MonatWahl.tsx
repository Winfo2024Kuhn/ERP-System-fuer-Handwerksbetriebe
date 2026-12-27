import { useState } from 'react';
import { Calendar } from 'lucide-react';
import { MONATSNAMEN, monatsName } from '../../lib/datum';

/** Knopf mit dem gewählten Monat; öffnet alle zwölf Monate zur Auswahl. */
export function MonatWahl({ monat, onWaehle }: { monat: number; onWaehle: (monat: number) => void }) {
    const [offen, setOffen] = useState(false);
    return (
        <div className="relative">
            <label className="block text-xs font-semibold text-slate-500 uppercase tracking-wider mb-1">Monat</label>
            <button
                onClick={() => setOffen(!offen)}
                className="flex items-center justify-between w-40 px-3 py-2 bg-white border border-slate-300 rounded-md hover:bg-slate-50 transition-colors"
            >
                <span className="font-medium">{monatsName(monat)}</span>
                <Calendar className="w-4 h-4 text-slate-400" />
            </button>

            {offen && (
                <div className="absolute top-full right-0 mt-2 w-64 bg-white rounded-lg shadow-xl border border-slate-200 z-50 p-4 animate-in fade-in zoom-in-95 duration-200">
                    <div className="grid grid-cols-3 gap-2">
                        {MONATSNAMEN.map((name, idx) => (
                            <button
                                key={name}
                                onClick={() => { onWaehle(idx + 1); setOffen(false); }}
                                className={`p-2 text-sm rounded-md transition-colors ${monat === idx + 1
                                    ? 'bg-rose-100 text-rose-700 font-bold'
                                    : 'hover:bg-slate-100 text-slate-700'
                                    }`}
                            >
                                {name}
                            </button>
                        ))}
                    </div>
                </div>
            )}
        </div>
    );
}
