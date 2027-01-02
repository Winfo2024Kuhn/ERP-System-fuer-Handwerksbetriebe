import { useId, type ReactNode } from 'react';
import { Card } from '../../../components/ui/card';
import { formatEur } from '../../../lib/dezimalZahl';
import { monatsName } from '../../../lib/datum';
import { cn } from '../../../lib/utils';
import { KommtNochReinInfo, SteuerberaterVergleichInfo } from '../erfolgsInfos';
import type { ErfolgsSumme } from '../erfolgsRechnung';
import type { BwaAbgleich, OffeneKundenrechnungen } from '../erfolgsanalyseTypen';
import type { StandSpalten } from './standUebersicht';

interface Props {
    spalten: StandSpalten | null;
    laedt: boolean;
    offene: OffeneKundenrechnungen | null | undefined;
    bwaAbgleich: BwaAbgleich | null | undefined;
    /** „Bleibt übrig“ laut Programm über dieselben Monate wie die Auswertung des Steuerberaters; `null` ohne Lohnrecht. */
    programmBisBwa?: number | null;
}

interface Zeile {
    titel: string;
    unterzeile?: string;
    wert: (s: ErfolgsSumme) => number | null;
    ergebnis?: boolean;
    /** Nur zeigen, wenn eine der beiden Spalten etwas hat. */
    nurMitBetrag?: boolean;
}

const ZEILEN: Zeile[] = [
    { titel: 'Umsatz', unterzeile: 'gestellte Rechnungen, netto', wert: s => s.netto },
    { titel: '– Skonto & Nachlässe', unterzeile: 'von Kunden abgezogen, netto', wert: s => s.kundenabzuege, nurMitBetrag: true },
    { titel: '– Material & Einkauf', wert: s => s.einkauf },
    { titel: '– Kassenbons & Barausgaben', wert: s => s.belegausgaben },
    { titel: '– Löhne', wert: s => s.loehne },
    { titel: '– Feste Kosten', unterzeile: 'Miete, Versicherung …', wert: s => s.festeKosten },
    { titel: '= Bleibt übrig', unterzeile: 'vor Steuern', wert: s => s.bleibtUebrig, ergebnis: true },
];

function Betrag({ wert, laedt, ergebnis }: { wert: number | null; laedt: boolean; ergebnis?: boolean }) {
    if (laedt) return <span className="ml-auto block h-5 w-24 rounded bg-slate-100 motion-safe:animate-pulse" />;
    if (wert === null) return <span className="text-sm text-slate-500">nicht sichtbar</span>;
    const ton = !ergebnis ? 'text-slate-900' : wert > 0 ? 'text-emerald-700' : wert < 0 ? 'text-red-700' : 'text-slate-900';
    return <span className={cn('tabular-nums', ton)}>{formatEur(wert)}</span>;
}

function Hinweis({ children, info }: { children: ReactNode; info: ReactNode }) {
    return (
        <div className="flex items-start gap-1">
            <p className="text-sm text-slate-700">{children}</p>
            {info}
        </div>
    );
}

/** Karte „So stehst du gerade“: Monat und Jahr bis heute, Umsatz netto minus Ausgaben in Zeilen wie auf dem Kontoauszug. */
export function SoStehenSieGerade({ spalten, laedt, offene, bwaAbgleich, programmBisBwa }: Props) {
    const titelId = useId();
    const zeigeLaden = laedt || !spalten;
    const zeilen = ZEILEN.filter(z => !z.nurMitBetrag || (spalten && (z.wert(spalten.monat) || z.wert(spalten.bisHeute))));
    return (
        <Card role="region" aria-labelledby={titelId} aria-busy={zeigeLaden || undefined} className="p-5">
            <h2 id={titelId} className="text-lg font-bold text-slate-900">So stehst du gerade</h2>
            <table className="mt-3 w-full text-sm">
                <thead>
                    <tr className="border-b border-slate-200 text-slate-600">
                        <th scope="col" className="py-2 text-left font-medium"><span className="sr-only">Was</span></th>
                        <th scope="col" className="w-48 py-2 text-right font-medium">{spalten?.monatTitel ?? 'Monat'}</th>
                        <th scope="col" className="w-48 py-2 text-right font-medium">{spalten?.jahrTitel ?? 'bis heute'}</th>
                    </tr>
                </thead>
                <tbody>
                    {zeilen.map(z => (
                        <tr key={z.titel} className={cn('border-b border-slate-100', z.ergebnis && 'border-t-2 border-t-slate-300 font-bold')}>
                            <th scope="row" className="py-2 text-left font-normal text-slate-900">
                                <span className={cn(z.ergebnis && 'font-bold')}>{z.titel}</span>
                                {z.unterzeile && <span className="ml-2 text-xs font-normal text-slate-500">{z.unterzeile}</span>}
                            </th>
                            <td className="py-2 text-right"><Betrag wert={spalten ? z.wert(spalten.monat) : null} laedt={zeigeLaden} ergebnis={z.ergebnis} /></td>
                            <td className="py-2 text-right"><Betrag wert={spalten ? z.wert(spalten.bisHeute) : null} laedt={zeigeLaden} ergebnis={z.ergebnis} /></td>
                        </tr>
                    ))}
                </tbody>
            </table>
            {!zeigeLaden && (offene?.anzahl || bwaAbgleich) ? (
                <div className="mt-4 space-y-2">
                    {offene && offene.anzahl > 0 && (
                        <Hinweis info={<KommtNochReinInfo />}>
                            Kommt noch rein: <span className="font-semibold tabular-nums">{formatEur(offene.summeBrutto)}</span> brutto
                            {` aus ${offene.anzahl} offenen ${offene.anzahl === 1 ? 'Kundenrechnung' : 'Kundenrechnungen'}`}
                        </Hinweis>
                    )}
                    {bwaAbgleich && (
                        <Hinweis info={<SteuerberaterVergleichInfo />}>
                            {`Zum Vergleich: dein Steuerberater bis ${monatsName(bwaAbgleich.bisMonat)} ${bwaAbgleich.jahr}: `}
                            <span className="font-semibold tabular-nums">{formatEur(bwaAbgleich.ergebnisVorSteuern)}</span>.
                            {programmBisBwa != null && (
                                <>
                                    {` Das Programm bis ${monatsName(bwaAbgleich.bisMonat)}: `}
                                    <span className="font-semibold tabular-nums">{formatEur(programmBisBwa)}</span>.
                                </>
                            )}
                        </Hinweis>
                    )}
                </div>
            ) : null}
        </Card>
    );
}
