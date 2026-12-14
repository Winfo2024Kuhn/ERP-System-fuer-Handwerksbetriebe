import React from 'react';
import { Calendar, Euro, FileText } from 'lucide-react';
import { kartenBetrag, kartenDatum } from './kartenFormat';

interface KartenMetaZeilenProps {
    nummer?: string;
    datum?: string;
    betrag?: number;
}

/** Fußblock der Projekt- und Anfragekarte: Nummer, Datum, Betrag. `mt-auto` hält ihn unten, alle Karten gleich hoch. */
export const KartenMetaZeilen: React.FC<KartenMetaZeilenProps> = ({ nummer, datum, betrag }) => (
    <div className="space-y-1 pt-2 border-t border-slate-50 mt-auto">
        {nummer && (
            <div className="flex items-center gap-2 text-sm text-slate-600">
                <FileText className="w-4 h-4 text-slate-400 shrink-0" />
                {/* min-w-0 + break-words statt truncate: eine Nummer wird nie abgeschnitten. */}
                <span className="min-w-0 break-words">{nummer}</span>
            </div>
        )}
        <div className="flex items-center gap-2 text-sm text-slate-600">
            <Calendar className="w-4 h-4 text-slate-400 shrink-0" />
            <span>{kartenDatum(datum)}</span>
        </div>
        <div className="flex items-center gap-2 text-sm font-medium text-rose-600">
            <Euro className="w-4 h-4 shrink-0" />
            <span>{kartenBetrag(betrag)}</span>
        </div>
    </div>
);
