import type { ReactNode } from 'react';
import { CheckCircle2, Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { cn } from '../../lib/utils';
import { SchrittKarte, TABELLEN_KOPF, ZAHL_ZELLE, ZahlKopf } from './SchrittKarte';
import { rechenweg, uebernehmenSperrgrund } from './rechenweg';
import { UebernehmenInfo } from './stundensatzInfos';
import { formatProzent, formatStunden } from './stundensatzFormat';
import { formatEur } from '../../lib/dezimalZahl';
import type { StundensatzErgebnis } from './stundensatzTypen';
import { useUebernehmen } from './useUebernehmen';

/** Schritt 5 „Ergebnis“: Rechenweg und Satz je Abteilung. Die Übernahme steht in der Fußleiste ({@link UebernehmenAktion}). */
export function SchrittErgebnis({ ergebnis }: { ergebnis: StundensatzErgebnis }) {
    const weg = rechenweg(ergebnis);
    return (
        <div className="grid items-start gap-4 xl:grid-cols-2">
            <SchrittKarte titel="So rechnet das Programm">
                <ol aria-label="Rechenweg" className="divide-y divide-slate-100 text-sm">
                    <Zeile text="Lohnkosten" wert={formatEur(weg.lohn)} zeichen="" />
                    <Zeile text="Laufende Kosten" wert={formatEur(weg.laufend)} zeichen="+" />
                    <Zeile text="Zusätzliche Kosten" wert={formatEur(weg.zusatz)} zeichen="+" />
                    <Zeile text="Kosten im Jahr" wert={formatEur(weg.kostenImJahr)} zeichen="=" summe />
                    <Zeile text="Verkaufbare Stunden" wert={formatStunden(weg.stunden)} zeichen="÷" />
                    <Zeile text="Selbstkosten pro Stunde" wert={formatEur(weg.selbstkosten)} zeichen="=" summe />
                    <Zeile text={`Wagnis (${formatProzent(weg.wagnisProzent)})`} wert={formatEur(weg.wagnis)} zeichen="+" />
                    <Zeile text={`Gewinn (${formatProzent(weg.gewinnProzent)})`} wert={formatEur(weg.gewinn)} zeichen="+" />
                    <Zeile text="Verkaufspreis pro Stunde" wert={formatEur(weg.verkaufspreis)} zeichen="=" summe gross />
                </ol>
            </SchrittKarte>

            {weg.abteilungen.length > 0 && (
                <SchrittKarte titel="Satz je Abteilung">
                    <table className="w-full text-sm">
                        <thead>
                            <tr className={TABELLEN_KOPF}>
                                <th scope="col" className="py-2 pr-4 font-medium">Abteilung</th>
                                <ZahlKopf>Auf- oder Abschlag</ZahlKopf>
                                <ZahlKopf>Satz pro Stunde</ZahlKopf>
                            </tr>
                        </thead>
                        <tbody>
                            {weg.abteilungen.map(a => (
                                <tr key={a.abteilungId} className="border-b border-slate-100">
                                    <td className="py-2 pr-4 font-medium text-slate-900">{a.name}</td>
                                    <td className={`${ZAHL_ZELLE} text-slate-600`}>{formatEur(a.aufschlag)}</td>
                                    <td className={`${ZAHL_ZELLE} font-semibold text-slate-900`}>{formatEur(a.endsatz)}</td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                </SchrittKarte>
            )}

        </div>
    );
}

/** „Auf alle Arbeitsgänge übernehmen“ mit Info und Sperrgrund; sitzt in der Fußleiste von Schritt 5. */
export function UebernehmenAktion({ ergebnis }: { ergebnis: StundensatzErgebnis }) {
    const sperrgrund = uebernehmenSperrgrund(ergebnis);
    const { uebernehmen, laeuft } = useUebernehmen(ergebnis);
    return (
        <div className="flex items-center gap-3">
            {sperrgrund && <p className="max-w-md text-right text-sm text-amber-800">{sperrgrund}</p>}
            <Button onClick={() => void uebernehmen()} disabled={!!sperrgrund || laeuft} title={sperrgrund ?? undefined}>
                {laeuft ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <CheckCircle2 aria-hidden="true" className="h-4 w-4" />}
                Auf alle Arbeitsgänge für {ergebnis.jahr} übernehmen
            </Button>
            <UebernehmenInfo />
        </div>
    );
}

function Zeile({ text, wert, zeichen, summe, gross }: { text: string; wert: ReactNode; zeichen: string; summe?: boolean; gross?: boolean }) {
    return (
        <li className={cn('flex items-baseline justify-between gap-4 py-2', summe && 'font-semibold text-slate-900', gross && 'text-base')}>
            <span className="flex items-baseline gap-3">
                <span aria-hidden="true" className="w-4 text-center text-slate-400">{zeichen}</span>
                <span className={summe ? undefined : 'text-slate-700'}>{text}</span>
            </span>
            <span className={cn('tabular-nums', gross && 'text-rose-700')}>{wert}</span>
        </li>
    );
}
