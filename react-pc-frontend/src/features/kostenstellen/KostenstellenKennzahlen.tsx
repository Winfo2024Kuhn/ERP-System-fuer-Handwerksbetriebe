import { formatEur } from '../../lib/dezimalZahl';
import { KennzahlKarte, TrendAnzeige } from './Bausteine';
import { BetraegeInfo, VorjahrInfo } from './kostenstellenInfos';
import { berechneTrend } from './trend';
import { zeitraumText } from './zeitraum';

interface Props {
    jahr: number;
    monat: number | null;
    summe: number;
    vorjahr: number;
    /** Angezeigte Kostenstellen (nach Suche und Art). */
    anzahl: number;
    /** Alle Kostenstellen im Zeitraum. */
    anzahlGesamt: number;
    laedt: boolean;
}

/** Kennzahlen über der Übersicht: Kosten im Zeitraum, Vorjahr mit Differenz, Anzahl Kostenstellen. */
export function KostenstellenKennzahlen({ jahr, monat, summe, vorjahr, anzahl, anzahlGesamt, laedt }: Props) {
    return (
        <div className="grid grid-cols-3 gap-4">
            <KennzahlKarte
                titel={`Kosten ${zeitraumText(jahr, monat)}`}
                info={<BetraegeInfo uebersicht />}
                wert={formatEur(summe)}
                laedt={laedt}
            />
            <KennzahlKarte
                titel={`Vorjahr ${zeitraumText(jahr - 1, monat)}`}
                info={<VorjahrInfo />}
                wert={formatEur(vorjahr)}
                zusatz={<TrendAnzeige trend={berechneTrend(summe, vorjahr)} />}
                laedt={laedt}
            />
            <KennzahlKarte
                titel="Kostenstellen"
                wert={anzahl === anzahlGesamt ? anzahl : `${anzahl} von ${anzahlGesamt}`}
                laedt={laedt}
            />
        </div>
    );
}
