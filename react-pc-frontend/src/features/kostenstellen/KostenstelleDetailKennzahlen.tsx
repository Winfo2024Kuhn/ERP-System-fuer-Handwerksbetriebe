import { formatEur } from '../../lib/dezimalZahl';
import { KennzahlKarte, TrendAnzeige } from './Bausteine';
import { BetraegeInfo, VorjahrInfo } from './kostenstellenInfos';
import { berechneTrend } from './trend';
import { durchschnittJeMonat, zeitraumText } from './zeitraum';
import type { Kennzahlen } from './auswertungApi';

interface Props {
    kennzahlen: Kennzahlen;
    jahr: number;
    monat: number | null;
    /** Die Zahlen gehören noch zum vorherigen Zeitraum: Platzhalter zeigen. */
    laedt: boolean;
}

/** Kennzahlen der Detailseite: Kosten im Zeitraum, Vorjahr mit Differenz, Anzahl, Durchschnitt je Monat (nur ganzes Jahr). */
export function KostenstelleDetailKennzahlen({ kennzahlen, jahr, monat, laedt }: Props) {
    const summe = kennzahlen.summe ?? 0;
    const vorjahr = kennzahlen.summeVorjahr ?? 0;
    const platzhalter = laedt || kennzahlen.summe === null;
    const durchschnitt = monat === null ? durchschnittJeMonat(summe, jahr, new Date()) : null;

    return (
        <div className={durchschnitt === null ? 'grid grid-cols-3 gap-4' : 'grid grid-cols-4 gap-4'}>
            <KennzahlKarte titel={`Kosten ${zeitraumText(jahr, monat)}`} info={<BetraegeInfo />} wert={formatEur(summe)} laedt={platzhalter} />
            <KennzahlKarte
                titel={`Vorjahr ${zeitraumText(jahr - 1, monat)}`}
                info={<VorjahrInfo />}
                wert={formatEur(vorjahr)}
                zusatz={<TrendAnzeige trend={berechneTrend(summe, vorjahr)} />}
                laedt={platzhalter}
            />
            <KennzahlKarte titel="Buchungen" wert={kennzahlen.anzahl ?? 0} laedt={platzhalter} />
            {durchschnitt !== null && <KennzahlKarte titel="Durchschnitt je Monat" wert={formatEur(durchschnitt)} laedt={platzhalter} />}
        </div>
    );
}
