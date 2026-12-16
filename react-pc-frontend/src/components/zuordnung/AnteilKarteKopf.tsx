import { Trash2 } from 'lucide-react';
import { zielAnzeige, type ProjektAnteil } from './zuordnungAnteile';

interface Props {
    anteil: ProjektAnteil;
    /** Letzter Eintrag bekommt automatisch den Rest. */
    istRest: boolean;
    onEntfernen: () => void;
}

/** Kopf einer Anteil-Karte im Zuordnungsdialog: Projekt bzw. Kostenstelle, Kennzeichen und Entfernen. */
export function AnteilKarteKopf({ anteil, istRest, onEntfernen }: Props) {
    const name = zielAnzeige(anteil);
    return (
        <div className="flex items-start justify-between gap-2 mb-3">
            <div className="min-w-0">
                <p className="font-medium text-slate-900 truncate" title={name}>{name}</p>
                <div className="flex gap-1 mt-0.5">
                    {anteil.kostenstelleId != null && (
                        <span className="text-xs bg-slate-200 text-slate-600 px-1.5 py-0.5 rounded">Kostenstelle</span>
                    )}
                    {istRest && (
                        <span className="text-xs bg-rose-200 text-rose-700 px-1.5 py-0.5 rounded">Automatisch (Rest)</span>
                    )}
                </div>
            </div>
            <button onClick={onEntfernen} aria-label={`${name} entfernen`} title="Entfernen" className="shrink-0 text-slate-400 hover:text-red-500">
                <Trash2 className="w-4 h-4" />
            </button>
        </div>
    );
}
