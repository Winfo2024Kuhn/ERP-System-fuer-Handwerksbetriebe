import { useMemo } from 'react';
import { BarChart3 } from 'lucide-react';
import type { KategorieUmsatzVergleich } from '../erfolgsanalyseTypen';
import { DiagrammKarte, DiagrammLeer } from './DiagrammKarte';
import { baueKategorieDaten } from './diagrammDaten';
import { BALKEN_OPTIONEN, Bar } from './diagrammGrundlagen';

const OPTIONEN = {
    ...BALKEN_OPTIONEN,
    plugins: { legend: { display: true, position: 'bottom' as const } },
};

/** Leistung je Kategorie, dieses gegen letztes Jahr. */
export function KategorienDiagramm({ kategorien, jahr }: { kategorien: KategorieUmsatzVergleich[] | undefined; jahr: number }) {
    const daten = useMemo(() => baueKategorieDaten(kategorien), [kategorien]);
    return (
        <DiagrammKarte symbol={BarChart3} symbolFarbe="text-emerald-600" titel="Kategorie-Performance" className="lg:col-span-2">
            <div className="h-[280px] w-full relative">
                {daten ? <Bar key={`kat-perf-${jahr}`} data={daten} options={OPTIONEN} /> : <DiagrammLeer />}
            </div>
        </DiagrammKarte>
    );
}
