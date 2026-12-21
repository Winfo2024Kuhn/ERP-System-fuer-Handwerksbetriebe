import { AlertTriangle, CheckCircle2 } from 'lucide-react';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import { SchrittKarte, TABELLEN_KOPF, ZAHL_ZELLE, ZahlKopf } from './SchrittKarte';
import { differenzText, vergleichUeberschrift } from './satzVergleich';
import { SatzVergleichInfo } from './stundensatzInfos';
import type { SatzVergleichZeile, StundensatzErgebnis } from './stundensatzTypen';

/** Karte „Ihre Sätze im Vergleich“ (Regel 13): aktueller Satz je Arbeitsgang gegen den Vorschlag. Nur Anzeige. */
export function SatzVergleichKarte({ ergebnis }: { ergebnis: StundensatzErgebnis }) {
    const { satzVergleich, anzahlZuNiedrig } = ergebnis;
    return (
        <SchrittKarte titel="Deine Sätze im Vergleich" info={<SatzVergleichInfo />} className="xl:col-span-2">
            {ergebnis.verkaufspreisProStunde <= 0 ? (
                <LeerHinweis text="Sobald es einen Verkaufspreis gibt, steht hier der Vergleich mit deinen Arbeitsgängen." />
            ) : satzVergleich.length === 0 ? (
                <LeerHinweis text="Noch keine Arbeitsgänge zum Vergleichen." />
            ) : (
                <div className="space-y-3">
                    <Ueberschrift anzahl={anzahlZuNiedrig} />
                    <div className="-m-1 overflow-x-auto p-1">
                        <table className="w-full text-sm">
                            <thead>
                                <tr className={TABELLEN_KOPF}>
                                    <th scope="col" className="py-2 pr-4 font-medium">Arbeitsgang</th>
                                    <th scope="col" className="py-2 pr-4 font-medium">Abteilung</th>
                                    <ZahlKopf>Aktueller Satz</ZahlKopf>
                                    <ZahlKopf>Vorschlag</ZahlKopf>
                                    <ZahlKopf>Unterschied</ZahlKopf>
                                    <th scope="col" className="py-2 pl-4"><span className="sr-only">Bewertung</span></th>
                                </tr>
                            </thead>
                            <tbody>{satzVergleich.map(z => <VergleichReihe key={z.arbeitsgangId} zeile={z} jahr={ergebnis.jahr} />)}</tbody>
                        </table>
                    </div>
                </div>
            )}
        </SchrittKarte>
    );
}

function Ueberschrift({ anzahl }: { anzahl: number }) {
    const Symbol = anzahl > 0 ? AlertTriangle : CheckCircle2;
    return (
        <p className={cn('flex items-center gap-2 text-sm font-medium', anzahl > 0 ? 'text-amber-800' : 'text-emerald-700')}>
            <Symbol aria-hidden="true" className="h-4 w-4 shrink-0" />
            {vergleichUeberschrift(anzahl)}
        </p>
    );
}

function VergleichReihe({ zeile: z, jahr }: { zeile: SatzVergleichZeile; jahr: number }) {
    return (
        <tr className="border-b border-slate-100">
            <td className="py-2 pr-4 font-medium text-slate-900">{z.bezeichnung}</td>
            <td className="py-2 pr-4 text-slate-600">{z.abteilungName ?? '–'}</td>
            <td className={ZAHL_ZELLE}>
                {z.aktuellerSatz === null ? <span className="text-slate-500">noch keiner</span> : formatEur(z.aktuellerSatz)}
                {z.aktuellerSatz !== null && z.satzAusJahr !== null && z.satzAusJahr !== jahr && (
                    <div className="text-xs text-slate-500">aus {z.satzAusJahr}</div>
                )}
            </td>
            <td className={`${ZAHL_ZELLE} font-medium text-slate-900`}>{formatEur(z.vorschlag)}</td>
            <td className={`${ZAHL_ZELLE} whitespace-nowrap text-slate-700`}>{differenzText(z)}</td>
            <td className="py-2 pl-4">
                {z.zuNiedrig && (
                    <span className="inline-flex items-center gap-1 whitespace-nowrap text-xs font-medium text-amber-700">
                        <AlertTriangle aria-hidden="true" className="h-3.5 w-3.5" />
                        zu niedrig
                    </span>
                )}
            </td>
        </tr>
    );
}

function LeerHinweis({ text }: { text: string }) {
    return <p className="rounded-lg border border-dashed border-slate-200 p-4 text-sm text-slate-600">{text}</p>;
}
