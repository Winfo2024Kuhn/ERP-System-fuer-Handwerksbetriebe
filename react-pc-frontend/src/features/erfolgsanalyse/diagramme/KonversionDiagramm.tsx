import { useMemo } from 'react';
import { RefreshCw } from 'lucide-react';
import type { ConversionRateDto } from '../erfolgsanalyseTypen';
import { DiagrammKarte, DiagrammLeer } from './DiagrammKarte';
import { baueKonversionDaten } from './diagrammDaten';
import { Doughnut, RING_OPTIONEN } from './diagrammGrundlagen';

const OPTIONEN = {
    ...RING_OPTIONEN,
    plugins: { legend: { position: 'bottom' as const } },
    cutout: '65%',
};

// Eine Nachkommastelle; `formatProzent` aus lib/dezimalZahl zeigt zwei.
const prozent = new Intl.NumberFormat('de-DE', { style: 'percent', maximumFractionDigits: 1 });

/** Wie viele Anfragen zu Projekten wurden. */
export function KonversionDiagramm({ konversion, jahr }: { konversion: ConversionRateDto | undefined; jahr: number }) {
    const daten = useMemo(() => baueKonversionDaten(konversion), [konversion]);
    return (
        <DiagrammKarte symbol={RefreshCw} titel="Konversionsrate" className="overflow-hidden">
            <div className="h-48 relative">
                {daten ? <Doughnut key={`conv-${jahr}`} data={daten} options={OPTIONEN} /> : <DiagrammLeer art="schlicht" text="Daten fehlen" />}
            </div>
            {konversion && (
                <div className="mt-6 text-center p-3 rounded-xl bg-rose-50">
                    <p className="text-3xl font-bold text-rose-600">
                        {prozent.format(konversion.conversionRate / 100)}
                    </p>
                    <p className="text-sm text-slate-500 mt-1">
                        {konversion.anfragenZuProjekt} von {konversion.anfragenGesamt} Projekten
                    </p>
                </div>
            )}
        </DiagrammKarte>
    );
}
