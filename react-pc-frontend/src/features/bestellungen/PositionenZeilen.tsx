import { useState } from 'react';
import type { DokumentPosition } from '../../components/zuordnung/positionen';
import { cn } from '../../lib/utils';
import { positionTrifftSuche } from './dokumentPositionen';
import { euro, mengeMitEinheit, positionsZusatz, strich } from './positionenTexte';

interface Props {
    positionen: DokumentPosition[];
    suchbegriff?: string;
    id?: string;
    /** So viele zuerst; ohne Angabe gleich alle. */
    zuerst?: number;
    className?: string;
}

/**
 * Artikelpositionen untereinander statt als Tabelle: Bezeichnung und Gesamtpreis oben,
 * darunter Menge und Einzelpreis, dann Artikelnummer, Werkstoff und Charge. Bricht um,
 * statt etwas abzuschneiden, und passt deshalb in jede Karte.
 */
export function PositionenZeilen({ positionen, suchbegriff, id, zuerst = positionen.length, className }: Props) {
    const [alle, setAlle] = useState(false);
    const sichtbar = alle ? positionen : positionen.slice(0, zuerst);
    return (
        <div id={id} className={className}>
            <ul aria-label="Artikelpositionen" className="divide-y divide-slate-100 text-xs text-slate-600">
                {sichtbar.map(position => {
                    const zusatz = positionsZusatz(position, true);
                    return (
                        <li key={position.id} className={cn('py-1.5', positionTrifftSuche(position, suchbegriff) && 'bg-rose-50')}>
                            <div className="flex items-start justify-between gap-3">
                                <span className="min-w-0 break-words font-medium text-slate-800">{strich(position.bezeichnung)}</span>
                                <span className="shrink-0 whitespace-nowrap font-medium tabular-nums text-slate-800" title="Gesamt netto">{euro(position.gesamtpreisNetto)}</span>
                            </div>
                            <p className="tabular-nums">
                                {mengeMitEinheit(position)}
                                {position.einzelpreis != null && ` zu ${euro(position.einzelpreis)}${position.preiseinheit ? ` / ${position.preiseinheit}` : ''}`}
                            </p>
                            {zusatz && <p className="break-words text-slate-500">{zusatz}</p>}
                        </li>
                    );
                })}
            </ul>
            {positionen.length > zuerst && (
                <button
                    type="button"
                    aria-expanded={alle}
                    onClick={() => setAlle(vorher => !vorher)}
                    className="mt-1 cursor-pointer rounded px-1 py-1 text-xs font-medium text-rose-700 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    {alle ? 'Weniger anzeigen' : `Alle ${positionen.length} anzeigen`}
                </button>
            )}
        </div>
    );
}
