import { Trash2 } from 'lucide-react';
import { KALENDER_ARTEN, farbFlaeche } from '../kalender/kalenderArten';
import type { AbwesenheitTyp, Buchung } from './kalenderTypen';
import { loeschKnopfName } from './buchungLoeschen';

interface Props {
    buchung: Buchung & { typ: AbwesenheitTyp };
    readOnly: boolean;
    onLoeschen: () => void;
}

/**
 * Kompakte Karte für Urlaub, Krankheit, Fortbildung, Zeitausgleich – ohne Projekt und Tätigkeit.
 * Farbe, Icon und Name kommen aus `features/kalender/kalenderArten.ts` (wie im Termin-Kalender).
 */
export function AbwesenheitKarte({ buchung, readOnly, onLoeschen }: Props) {
    const { bezeichnung, farbe, Icon } = KALENDER_ARTEN[buchung.typ];
    const stunden = buchung.dauerMinuten != null ? buchung.dauerMinuten / 60 : null;
    return (
        <div className="rounded-lg border border-slate-200 border-l-4 bg-white shadow-sm p-4" style={{ borderLeftColor: farbe }}>
            <div className="flex items-center gap-4">
                <div className="p-3 rounded-xl flex-shrink-0" style={{ backgroundColor: farbFlaeche(farbe), color: farbe }}>
                    <Icon aria-hidden="true" className="w-6 h-6" />
                </div>
                <div className="flex-1 min-w-0">
                    <p className="font-semibold text-slate-900">{bezeichnung}</p>
                    <p className="text-sm text-slate-500">
                        {stunden != null ? `${stunden.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 1 })} Std. angerechnet` : 'Ganzer Tag'}
                    </p>
                    {buchung.notiz && <p className="text-xs text-slate-400 mt-0.5 truncate" title={buchung.notiz}>{buchung.notiz}</p>}
                </div>
                {!readOnly && (
                    <button
                        type="button"
                        onClick={onLoeschen}
                        aria-label={loeschKnopfName(buchung)}
                        className="p-2 text-slate-400 rounded hover:bg-red-50 hover:text-red-600 transition-colors flex-shrink-0"
                        title="Entfernen"
                    >
                        <Trash2 className="w-5 h-5" />
                    </button>
                )}
            </div>
        </div>
    );
}
