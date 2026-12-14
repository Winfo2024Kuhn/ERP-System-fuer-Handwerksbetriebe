import React from 'react';
import { Calendar } from 'lucide-react';
import { Card } from '../../../components/ui/card';
import { cn } from '../../../lib/utils';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { DOK_TYP_COLORS, DOK_TYP_LABELS } from './dokumentTypen';
import { kartenBetrag, kartenDatum } from './kartenFormat';

/** Woher das Dokument stammt; `null`, wenn es an einem Projekt ohne Namen hängt. */
function herkunftVon(dok: AusgangsGeschaeftsDokument): string | null {
    if (dok.projektBauvorhaben) return `Projekt: ${dok.projektBauvorhaben}`;
    if (dok.anfrageId) return 'Aus Anfrage';
    return dok.projektId ? null : 'Ohne Projekt';
}

/** Geschäftsdokument im Reiter „Dokumente“ der Kundenakte. */
export const KundenDokumentKarte: React.FC<{ dok: AusgangsGeschaeftsDokument; onOpen: () => void }> = ({ dok, onOpen }) => {
    const herkunft = herkunftVon(dok);
    return (
        <Card className="group cursor-pointer hover:shadow-md transition-all border-slate-200 bg-white" onClick={onOpen}>
            <div className="p-4 flex items-center justify-between gap-4">
                <div className="min-w-0 space-y-1">
                    <div className="flex items-center gap-2 flex-wrap">
                        <span className={cn(
                            'text-xs font-semibold px-2 py-0.5 rounded-full border',
                            DOK_TYP_COLORS[dok.typ] || 'bg-slate-50 text-slate-600 border-slate-200'
                        )}>
                            {DOK_TYP_LABELS[dok.typ] || dok.typ}
                        </span>
                        {/* Belegnummer bricht um statt gekürzt zu werden: halb abgeschnitten ist sie wertlos. */}
                        <span className="text-sm font-medium text-slate-900 break-words" title={dok.dokumentNummer}>{dok.dokumentNummer}</span>
                        {dok.storniert && (
                            <span className="text-xs px-1.5 py-0.5 rounded bg-red-50 text-red-600">storniert</span>
                        )}
                    </div>
                    {herkunft && <p className="text-xs text-slate-500 line-clamp-2" title={herkunft} data-kuerzung-erlaubt>{herkunft}</p>}
                    <div className="flex items-center gap-1 text-xs text-slate-500">
                        <Calendar className="w-3.5 h-3.5" />
                        <span>{kartenDatum(dok.datum)}</span>
                    </div>
                </div>
                <p className="text-sm font-semibold text-rose-600 shrink-0">{kartenBetrag(dok.betragBrutto)}</p>
            </div>
        </Card>
    );
};
