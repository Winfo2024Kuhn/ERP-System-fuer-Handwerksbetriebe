import { useMemo } from 'react';
import { TrendingUp } from 'lucide-react';
import { formatEur } from '../../../lib/dezimalZahl';
import type { MonatsumsatzDto } from '../erfolgsanalyseTypen';
import { UmsatzVerlaufInfo } from '../erfolgsInfos';
import { letzterGezaehlterMonat } from '../erfolgsRechnung';
import { baueVerlaufDaten } from '../verlaufDiagramm';
import { DiagrammKarte, DiagrammLeer } from './DiagrammKarte';
import { Line } from './diagrammGrundlagen';

const OPTIONEN = {
    responsive: true,
    maintainAspectRatio: false,
    animation: {
        duration: 0,
    },
    plugins: {
        legend: { position: 'bottom' as const },
    },
    scales: {
        y: {
            beginAtZero: true,
            title: { display: true, text: '€ Netto', font: { weight: 'bold' as const } },
            ticks: {
                callback: (value: number | string) => formatEur(Number(value)),
            },
        },
    },
};

interface Props {
    monatsUmsaetze: MonatsumsatzDto[] | undefined;
    jahr: number;
    monat: string;
}

/** Monatlicher Verlauf: Umsatz, „Bleibt übrig“ (nur mit sichtbaren Löhnen) und Einkauf. */
export function VerlaufDiagramm({ monatsUmsaetze, jahr, monat }: Props) {
    const daten = useMemo(() => baueVerlaufDaten(monatsUmsaetze ?? [], letzterGezaehlterMonat(jahr)), [monatsUmsaetze, jahr]);
    return (
        <DiagrammKarte
            symbol={TrendingUp}
            titel={daten?.mitBleibtUebrig ? 'Entwicklung: Umsatz und was übrig bleibt' : 'Entwicklung: Umsatz'}
            info={<UmsatzVerlaufInfo />}
            className="xl:col-span-2"
        >
            <div className="h-[400px] w-full relative">
                {daten ? <Line key={`line-${jahr}-${monat}`} data={daten} options={OPTIONEN} /> : <DiagrammLeer art="gross" />}
            </div>
        </DiagrammKarte>
    );
}
