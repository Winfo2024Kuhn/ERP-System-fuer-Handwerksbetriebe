import { Plus } from 'lucide-react';
import { formatBetrag } from '../../lib/dezimalZahl';
import { AnteilKarte } from './AnteilKarte';
import { zielSchluessel } from './positionen';
import type { Zuordnung } from './useZuordnung';

/** Die gewählten Projekte und Kostenstellen mit Anteil, darunter was noch offen ist. */
export function AnteilListe({ zuordnung, istBeleg }: { zuordnung: Zuordnung; istBeleg: boolean }) {
    const { anteile, summe, modus, daten, jahr } = zuordnung;
    if (anteile.length === 0) {
        return (
            <div className="rounded-xl border-2 border-dashed py-8 text-center text-slate-500">
                <Plus className="mx-auto mb-2 h-8 w-8" aria-hidden="true" />
                <p>Klick oben, um {istBeleg ? 'Kostenstellen' : 'Projekte oder Kostenstellen'} zuzuordnen</p>
            </div>
        );
    }
    const vollstaendig = Math.abs(summe.rest) < 0.01;
    return (
        <>
            <div className="space-y-3">
                {anteile.map((anteil, index) => (
                    <AnteilKarte
                        key={zielSchluessel(anteil) || index}
                        anteil={anteil}
                        modus={modus === 'absolut' ? 'absolut' : 'prozent'}
                        istRest={anteile.length >= 2 && index === anteile.length - 1}
                        jahr={jahr}
                        onAendern={(feld, wert) => zuordnung.aendern(index, feld, wert)}
                        onEntfernen={() => zuordnung.entfernen(index)}
                    />
                ))}
            </div>
            <dl className={`space-y-1 rounded-xl border p-4 text-sm ${vollstaendig ? 'border-green-200 bg-green-50' : 'border-amber-200 bg-amber-50'}`}>
                <div className="flex justify-between">
                    <dt>Zugeordnet:</dt>
                    <dd className="font-medium">{formatBetrag(summe.betrag)} € ({summe.prozent.toFixed(1)} %)</dd>
                </div>
                <div className="flex justify-between">
                    <dt>Gesamt:</dt>
                    <dd className="font-medium">{formatBetrag(daten?.betragNetto || null)} €</dd>
                </div>
                <div className="flex justify-between font-semibold">
                    <dt>Rest:</dt>
                    <dd className={vollstaendig ? 'text-green-700' : 'text-amber-700'}>{formatBetrag(summe.rest)} €</dd>
                </div>
            </dl>
        </>
    );
}
