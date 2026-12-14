import React from 'react';
import { Card } from '../../../components/ui/card';
import { cn } from '../../../lib/utils';
import type { KundeProjektKurz } from '../../../types';
import { KartenMetaZeilen } from './KartenMetaZeilen';

const CHIP = 'text-xs font-semibold tracking-wider uppercase px-2 py-0.5 rounded-full';

/** Projekt im Reiter „Projekte“ der Kundenakte; Klick öffnet das Projekt. */
export const KundenProjektKarte: React.FC<{ projekt: KundeProjektKurz; onOpen: () => void }> = ({ projekt, onOpen }) => (
    <Card className="group cursor-pointer hover:shadow-md transition-all border-slate-200 bg-white overflow-hidden h-full flex flex-col" onClick={onOpen}>
        {/* gap-3 statt space-y-3: dessen Selektor schlägt sonst mt-auto am Fußblock (siehe ProjektCard). */}
        <div className="p-4 gap-3 flex-1 flex flex-col">
            <div className="flex items-center gap-2 flex-wrap">
                <span className={cn(CHIP, projekt.bezahlt ? 'bg-green-50 text-green-700' : 'bg-amber-50 text-amber-700')}>
                    {projekt.bezahlt ? 'Bezahlt' : 'Offen'}
                </span>
                {projekt.abschlussdatum && (
                    <span className={cn(CHIP, 'bg-slate-200 text-slate-600')}>Beendet</span>
                )}
            </div>
            {/* line-clamp-2 wie in der Übersicht; title trägt den vollen Namen. */}
            <h3 className="font-semibold text-slate-900 line-clamp-2 text-base" title={projekt.bauvorhaben} data-kuerzung-erlaubt>
                {projekt.bauvorhaben || 'Unbenannt'}
            </h3>
            <KartenMetaZeilen nummer={projekt.auftragsnummer} datum={projekt.anlegedatum} betrag={projekt.bruttoPreis} />
        </div>
    </Card>
);
