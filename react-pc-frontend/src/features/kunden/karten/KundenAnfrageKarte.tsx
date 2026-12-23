import React from 'react';
import { Card } from '../../../components/ui/card';
import { anfrageNummernText } from '../../../lib/anfrageNummern';
import type { KundeAnfrageKurz } from '../../../types';
import { KartenMetaZeilen } from './KartenMetaZeilen';

/** Anfrage im Reiter „Anfragen“ der Kundenakte; Klick öffnet die Anfrage. */
export const KundenAnfrageKarte: React.FC<{ anfrage: KundeAnfrageKurz; onOpen: () => void }> = ({ anfrage, onOpen }) => (
    <Card className="group cursor-pointer hover:shadow-md transition-all border-slate-200 bg-white overflow-hidden h-full flex flex-col" onClick={onOpen}>
        <div className="p-4 gap-3 flex-1 flex flex-col">
            <div className="flex items-center gap-2 flex-wrap">
                <span className="text-xs font-semibold tracking-wider uppercase px-2 py-0.5 rounded-full bg-purple-50 text-purple-700">
                    Anfrage
                </span>
            </div>
            <h3 className="font-semibold text-slate-900 line-clamp-2 text-base" title={anfrage.bauvorhaben} data-kuerzung-erlaubt>
                {anfrage.bauvorhaben || 'Unbenannt'}
            </h3>
            <KartenMetaZeilen nummer={anfrageNummernText(anfrage)} datum={anfrage.anlegedatum} betrag={anfrage.betrag} />
        </div>
    </Card>
);
