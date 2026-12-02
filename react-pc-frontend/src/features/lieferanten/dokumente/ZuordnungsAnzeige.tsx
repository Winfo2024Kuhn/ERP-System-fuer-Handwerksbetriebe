import { Briefcase, Building2, ExternalLink, User } from 'lucide-react';
import type { LieferantProjektAnteil } from '../../../types';
import { anteilText } from './anteilText';
import { formatDatum } from '../../../lib/datum';

interface Props {
    anteile: LieferantProjektAnteil[];
    onNavigate: (pfad: string) => void;
}

/**
 * Zuordnung eines Belegs zu Projekten und Kostenstellen, nur zur Anzeige.
 * Geändert wird sie im Dialog „Dokument bearbeiten“ (Stift an der Karte).
 */
export function ZuordnungsAnzeige({ anteile, onNavigate }: Props) {
    const mitNotiz = anteile.find(a => a.beschreibung);
    const vonWem = anteile.find(a => a.zugeordnetVonName);
    return (
        <div className="space-y-1.5">
            {anteile.map(anteil => (
                <div key={`${anteil.projektId ?? ''}-${anteil.kostenstelleId ?? ''}`} className="flex items-center justify-between gap-2 text-xs">
                    <div className="flex min-w-0 items-center gap-1 text-slate-600">
                        {anteil.projektId ? (
                            <button
                                type="button"
                                onClick={(e) => { e.stopPropagation(); onNavigate(`/projekte?projektId=${anteil.projektId}`); }}
                                className="flex min-w-0 items-center gap-1 text-rose-600 hover:text-rose-700 hover:underline"
                            >
                                <Briefcase className="h-3 w-3 shrink-0" aria-hidden="true" />
                                <span className="truncate font-medium">{anteil.projektName}</span>
                                {anteil.auftragsnummer && <span className="text-slate-500">({anteil.auftragsnummer})</span>}
                                <ExternalLink className="h-2.5 w-2.5 shrink-0" aria-hidden="true" />
                            </button>
                        ) : anteil.kostenstelleId ? (
                            <span className="flex min-w-0 items-center gap-1">
                                <Building2 className="h-3 w-3 shrink-0 text-slate-500" aria-hidden="true" />
                                <span className="truncate font-medium">{anteil.kostenstelleName}</span>
                            </span>
                        ) : null}
                    </div>
                    <span className="shrink-0 tabular-nums text-slate-600">{anteilText(anteil)}</span>
                </div>
            ))}
            {mitNotiz && (
                <p className="truncate text-xs italic text-slate-500" title={mitNotiz.beschreibung}>„{mitNotiz.beschreibung}“</p>
            )}
            {vonWem && (
                <p className="flex items-center gap-1 text-xs text-slate-500">
                    <User className="h-3 w-3" aria-hidden="true" />
                    Zugeordnet von <span className="font-medium text-slate-600">{vonWem.zugeordnetVonName}</span>
                    {vonWem.zugeordnetAm && <span>am {formatDatum(vonWem.zugeordnetAm)}</span>}
                </p>
            )}
        </div>
    );
}
