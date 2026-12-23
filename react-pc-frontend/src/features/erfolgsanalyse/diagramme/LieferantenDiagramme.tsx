import { useMemo } from 'react';
import type { ChartOptions } from 'chart.js';
import { BarChart3, Search, Wallet } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import type { LieferantenkostenJahr, LieferantPerformance } from '../erfolgsanalyseTypen';
import { DiagrammKarte, DiagrammLeer } from './DiagrammKarte';
import { BALKEN_OPTIONEN, Bar, Chart } from './diagrammGrundlagen';
import { baueLieferantenJahreDaten, baueTopLieferantenDaten, findeZusatzLieferant } from './lieferantenDaten';

const JAHRE_OPTIONEN: ChartOptions<'bar' | 'line'> = {
    ...BALKEN_OPTIONEN,
    interaction: {
        mode: 'index',
        intersect: false,
    },
    scales: {
        y: {
            type: 'linear',
            display: true,
            position: 'left',
            title: { display: true, text: '€ Netto', font: { weight: 'bold' } },
            beginAtZero: true,
        },
        y1: {
            type: 'linear',
            display: true,
            position: 'right',
            title: { display: true, text: 'Bestellungen', font: { weight: 'bold' } },
            grid: { drawOnChartArea: false },
            beginAtZero: true,
        },
    },
};

interface Props {
    jahre: LieferantenkostenJahr[];
    lieferanten: LieferantPerformance[];
    /** Platz des Lieferanten, der zusätzlich in die Grafik soll. */
    hervorgehobenerRang: number | null;
    jahr: number;
    /** Öffnet die vollständige Lieferantenliste. */
    onDetails: () => void;
}

/** Kosten aller Jahre und daneben die zehn größten Lieferanten im Zeitraum. */
export function LieferantenDiagramme({ jahre, lieferanten, hervorgehobenerRang, jahr, onDetails }: Props) {
    const jahreDaten = useMemo(() => baueLieferantenJahreDaten(jahre), [jahre]);
    const zusatz = useMemo(() => findeZusatzLieferant(lieferanten, hervorgehobenerRang), [lieferanten, hervorgehobenerRang]);
    const topDaten = useMemo(() => baueTopLieferantenDaten(lieferanten, zusatz), [lieferanten, zusatz]);
    const topOptionen = {
        ...BALKEN_OPTIONEN,
        // Sobald ein zusätzlicher Lieferant dazukommt, erklärt die Legende die beiden
        // Balkenarten. Sie steht oben, weil die schrägen Lieferantennamen unten
        // den ganzen Platz brauchen.
        plugins: { legend: { display: !!zusatz, position: 'top' as const } },
    };

    return (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <DiagrammKarte symbol={Wallet} symbolFarbe="text-amber-600" titel="Lieferantenkosten (Historie)">
                <div className="h-[350px] w-full relative">
                    {jahreDaten
                        ? <Chart key={`lief-jahre-${jahr}`} type="bar" data={jahreDaten} options={JAHRE_OPTIONEN} />
                        : <DiagrammLeer />}
                </div>
            </DiagrammKarte>

            <DiagrammKarte
                symbol={BarChart3}
                titel={zusatz ? 'Top 10 Lieferanten + 1' : 'Top 10 Lieferanten'}
                rechts={(
                    <Button variant="outline" size="sm" onClick={onDetails} className="border-rose-300 text-rose-700 hover:bg-rose-50">
                        <Search className="w-4 h-4 mr-1.5" />
                        Details
                    </Button>
                )}
            >
                <div className="h-[350px] w-full relative">
                    {topDaten ? <Bar key={`lief-perf-${jahr}`} data={topDaten} options={topOptionen} /> : <DiagrammLeer />}
                </div>
            </DiagrammKarte>
        </div>
    );
}
