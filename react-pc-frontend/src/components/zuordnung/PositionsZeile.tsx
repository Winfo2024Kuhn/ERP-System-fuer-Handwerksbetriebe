import { memo } from 'react';
import { useDraggable } from '@dnd-kit/core';
import { GripVertical } from 'lucide-react';
import { Select } from '../ui/select-custom';
import { cn } from '../../lib/utils';
import { formatBetrag } from '../../lib/dezimalZahl';
import { AufteilenKnopf, TeilmengenListe } from './PositionsTeile';
import { formatMenge, istWare, type DokumentPosition, type ZielSchluessel } from './positionen';
import { RASTER, type ZiehDaten } from './positionsRaster';
import type { TeilMenge } from './teilmengen';
import type { ZielFarbe } from './zielFarben';

interface PositionsZeileProps {
    position: DokumentPosition;
    ziel: ZielSchluessel;
    farbe: ZielFarbe | undefined;
    zielName: string | undefined;
    ausgewaehlt: boolean;
    /** Wie viele Positionen mitwandern, wenn diese Zeile gezogen wird. */
    anzahlBeimZiehen: number;
    wirdGezogen: boolean;
    optionen: { value: string; label: string; gruppe?: string }[];
    gesperrtGrund?: string;
    /** Nur bei Nebenkosten/Rabatt: Text hinter „Gilt für:“, z. B. „alle Positionen“ oder „Pos. 3, 5“. */
    gueltigFuer?: string;
    onZiel: (positionId: number, ziel: string) => void;
    onAuswahl: (positionId: number, an: boolean) => void;
    onBezugAendern: (positionId: number) => void;
    /** Teilmengen, wenn die Position auf mehrere Ziele verteilt ist. */
    teile?: TeilMenge[];
    /** Name je Ziel, für die Anzeige der Teilmengen. */
    zielNamen: ReadonlyMap<ZielSchluessel, { name: string }>;
    /** Öffnet „Auf mehrere aufteilen“. */
    onAufteilen: (positionId: number) => void;
}

/** Eine Zeile; memo, damit bei 100+ Positionen nur die geänderte Zeile neu zeichnet. */
export const PositionsZeile = memo(function PositionsZeile({
    position, ziel, farbe, zielName, ausgewaehlt, anzahlBeimZiehen, wirdGezogen, optionen, gesperrtGrund, gueltigFuer, onZiel, onAuswahl, onBezugAendern,
    teile, zielNamen, onAufteilen,
}: PositionsZeileProps) {
    const ware = istWare(position);
    const name = position.bezeichnung || `Position ${position.positionNr}`;
    const { setNodeRef, listeners } = useDraggable({
        id: `position:${position.id}`,
        data: { positionId: position.id, anzahl: anzahlBeimZiehen } satisfies ZiehDaten,
        disabled: !ware || !!gesperrtGrund,
    });
    return (
        <div
            ref={setNodeRef}
            role="listitem"
            aria-label={`Position ${position.positionNr}: ${name}`}
            className={cn(
                RASTER,
                // Trennlinie je Zeile: `divide-*` an der Liste würde die Zielfarbe am linken Rand überdecken.
                'border-l-4 border-t border-t-slate-100 px-3 py-2 text-sm transition-opacity first:border-t-0',
                ware && farbe ? farbe.rand : 'border-l-transparent',
                ware ? 'text-slate-800' : 'bg-slate-50 text-slate-500',
                ausgewaehlt && 'bg-rose-50',
                wirdGezogen && 'opacity-40',
            )}
        >
            <span>
                {ware && !gesperrtGrund && (
                    <span
                        {...listeners}
                        aria-hidden="true"
                        data-griff
                        title="Ziehen, um die Position zuzuordnen"
                        className="flex h-8 cursor-grab touch-none items-center text-slate-400 hover:text-rose-600 active:cursor-grabbing"
                    >
                        <GripVertical className="h-4 w-4" />
                    </span>
                )}
            </span>
            <span>
                {ware && (
                    <input
                        type="checkbox"
                        className="h-4 w-4"
                        aria-label={`Position ${position.positionNr} markieren`}
                        checked={ausgewaehlt}
                        disabled={!!gesperrtGrund}
                        onChange={e => onAuswahl(position.id, e.target.checked)}
                    />
                )}
            </span>
            <span className="tabular-nums text-slate-500">{position.positionNr}</span>
            <span className="min-w-0">
                <span className="block break-words">{name}</span>
                {position.externeArtikelnummer && (
                    <span className="block text-xs text-slate-400">Art.-Nr. {position.externeArtikelnummer}</span>
                )}
            </span>
            <span className="text-right tabular-nums">
                {formatMenge(position.menge)}{position.mengeneinheit ? ` ${position.mengeneinheit}` : ''}
            </span>
            <span className="text-right tabular-nums">
                {position.einzelpreis != null ? `${formatBetrag(position.einzelpreis)} €` : '–'}
                {position.preiseinheit && <span className="block text-xs text-slate-400">je {position.preiseinheit}</span>}
            </span>
            <span className="text-right font-medium tabular-nums">{formatBetrag(position.gesamtpreisNetto)} €</span>
            <span>
                {ware ? (
                    <>
                        {teile ? <TeilmengenListe teile={teile} einheit={position.mengeneinheit} zielNamen={zielNamen} /> : (
                            // Lange Projektnamen dürfen gekürzt werden – der volle Name steht im Tooltip und in der Zielliste.
                            <div className="flex items-center gap-2" title={gesperrtGrund ?? zielName} data-kuerzung-erlaubt>
                                <span
                                    aria-hidden="true"
                                    className={cn('h-2.5 w-2.5 shrink-0 rounded-full', farbe ? farbe.punkt : 'border border-dashed border-slate-300')}
                                />
                                <Select
                                    options={optionen}
                                    value={ziel}
                                    onChange={wert => onZiel(position.id, wert)}
                                    disabled={!!gesperrtGrund}
                                    placeholder="Zuordnen zu …"
                                    aria-label={`Ziel für Position ${position.positionNr}`}
                                />
                            </div>
                        )}
                        <AufteilenKnopf position={position} aufgeteilt={!!teile} zielFehlt={gesperrtGrund} genugZiele={zielNamen.size > 1} onKlick={() => onAufteilen(position.id)} />
                    </>
                ) : gueltigFuer != null ? (
                    <span className="flex flex-wrap items-baseline gap-x-2 text-xs">
                        <span className="min-w-0 break-words">
                            Gilt für: <span className="font-medium text-slate-700">{gueltigFuer}</span>
                        </span>
                        <button
                            type="button"
                            onClick={() => onBezugAendern(position.id)}
                            aria-label={`Wofür ${position.positionsArt === 'RABATT' ? 'der Rabatt' : 'die Nebenkosten'} „${name}“ gilt, ändern`}
                            className="rounded font-medium text-rose-700 underline underline-offset-2 hover:text-rose-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
                        >
                            ändern
                        </button>
                    </span>
                ) : null}
            </span>
        </div>
    );
});
