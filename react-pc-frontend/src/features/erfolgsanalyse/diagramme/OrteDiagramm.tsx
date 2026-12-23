import { useMemo } from 'react';
import { MapPin } from 'lucide-react';
import type { OrtHeatmapDto } from '../erfolgsanalyseTypen';
import { DiagrammKarte, DiagrammLeer } from './DiagrammKarte';
import { baueOrteDaten } from './diagrammDaten';
import { Doughnut, RING_OPTIONEN } from './diagrammGrundlagen';

interface Props {
    orte: OrtHeatmapDto[] | undefined;
    jahr: number;
    monat: string;
}

/** Projekte je Ort. */
export function OrteDiagramm({ orte, jahr, monat }: Props) {
    const daten = useMemo(() => baueOrteDaten(orte), [orte]);
    return (
        <DiagrammKarte symbol={MapPin} titel="Regionale Verteilung">
            <div className="h-[400px] w-full relative">
                {daten ? <Doughnut key={`ort-${jahr}-${monat}`} data={daten} options={RING_OPTIONEN} /> : <DiagrammLeer art="gross" />}
            </div>
        </DiagrammKarte>
    );
}
