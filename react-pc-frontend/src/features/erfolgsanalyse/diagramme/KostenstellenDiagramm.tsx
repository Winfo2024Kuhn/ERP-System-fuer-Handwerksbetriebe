import { useMemo } from 'react';
import { Wallet } from 'lucide-react';
import { formatEur } from '../../../lib/dezimalZahl';
import type { KostenstelleVergleich } from '../erfolgsanalyseTypen';
import { DiagrammKarte, DiagrammLeer } from './DiagrammKarte';
import { baueKostenstellenDaten } from './diagrammDaten';
import { BALKEN_OPTIONEN, Bar } from './diagrammGrundlagen';

const OPTIONEN = {
    ...BALKEN_OPTIONEN,
    plugins: { legend: { display: true, position: 'bottom' as const } },
    scales: {
        y: {
            beginAtZero: true,
            ticks: {
                callback: (value: number | string) => formatEur(Number(value)),
            },
        },
    },
};

interface Props {
    kostenstellen: KostenstelleVergleich[];
    jahr: number;
    monat: string;
}

/** Kosten je Kostenstelle, dieses gegen letztes Jahr. */
export function KostenstellenDiagramm({ kostenstellen, jahr, monat }: Props) {
    const daten = useMemo(() => baueKostenstellenDaten(kostenstellen), [kostenstellen]);
    return (
        <DiagrammKarte symbol={Wallet} titel="Kostenstellen (Vorjahresvergleich)">
            <div className="h-[320px] w-full relative">
                {daten
                    ? <Bar key={`kostenstellen-${jahr}-${monat}`} data={daten} options={OPTIONEN} />
                    : <DiagrammLeer text="Keine Kostenstellen-Daten verfügbar" />}
            </div>
        </DiagrammKarte>
    );
}
