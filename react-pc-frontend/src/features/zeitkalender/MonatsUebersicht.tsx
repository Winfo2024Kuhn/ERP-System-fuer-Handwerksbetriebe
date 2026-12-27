import type { ReactNode } from 'react';
import { BarChart2, Briefcase, Clock } from 'lucide-react';
import { monatsName } from '../../lib/datum';
import type { KalenderData, Monatsabschluss } from './kalenderTypen';
import { saldoText, stundenText } from './stundenText';

function Kachel({ symbol, symbolFarbe, titel, wert, wertFarbe = 'text-slate-900', zusatz }: {
    symbol: ReactNode; symbolFarbe: string; titel: string; wert: string; wertFarbe?: string; zusatz?: string;
}) {
    return (
        <div className="bg-white p-4 rounded-lg border border-slate-200 shadow-sm">
            <div className="flex items-center gap-3">
                <div className={`p-2 rounded-lg ${symbolFarbe}`}>{symbol}</div>
                <div>
                    <p className="text-sm text-slate-500 font-medium">{titel}</p>
                    <p className={`text-xl font-bold ${wertFarbe}`}>{wert}</p>
                    {zusatz && <p className="text-xs text-slate-500 mt-0.5">{zusatz}</p>}
                </div>
            </div>
        </div>
    );
}

interface Props {
    kalender: KalenderData;
    /** Ist der Monat festgeschrieben, zeigen die Kacheln den festgehaltenen Stand. */
    abschluss: Monatsabschluss | null;
    monat: number;
    istGeschaeftsfuehrer: boolean;
}

/** Soll, Ist und Differenz des Monats; bei der Geschäftsführung nur die erfasste Arbeitszeit. */
export function MonatsUebersicht({ kalender, abschluss, monat, istGeschaeftsfuehrer }: Props) {
    if (istGeschaeftsfuehrer) {
        return (
            <div className="max-w-sm">
                <Kachel
                    symbol={<Briefcase className="w-5 h-5" />} symbolFarbe="bg-emerald-50 text-emerald-600"
                    titel={`Erfasste Arbeitszeit (${monatsName(monat)})`} wert={stundenText(kalender.istStundenMonat)}
                    zusatz="Projektbezogene Zeiterfassung ohne Arbeitszeitkonto"
                />
            </div>
        );
    }
    const fest = abschluss?.festgeschrieben ? abschluss : null;
    const differenz = fest ? fest.differenz : (kalender.differenz ?? 0);
    return (
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <Kachel
                symbol={<Clock className="w-5 h-5" />} symbolFarbe="bg-blue-50 text-blue-600"
                titel="Soll-Stunden" wert={stundenText(fest ? fest.sollStunden : kalender.sollStundenMonat)}
            />
            <Kachel
                symbol={<Briefcase className="w-5 h-5" />} symbolFarbe="bg-emerald-50 text-emerald-600"
                titel="Ist-Stunden" wert={stundenText(fest ? fest.gesamtIst : kalender.istStundenMonat)}
            />
            <Kachel
                symbol={<BarChart2 className="w-5 h-5" />} symbolFarbe={differenz >= 0 ? 'bg-green-50 text-green-600' : 'bg-red-50 text-red-600'}
                titel="Differenz" wert={saldoText(differenz)} wertFarbe={differenz >= 0 ? 'text-green-600' : 'text-red-600'}
            />
        </div>
    );
}
