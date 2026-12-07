import { FileText, History, Pencil, Plus, RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { SeitenLeiste } from '../../../components/ui/seiten-leiste';
import { formatEur, formatProzent } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';
import type { ListenSeite } from '../../../hooks/useNachladeListe';
import { BG_SEITEN_GROESSE, type BgBescheid, type BgJahr } from './bgBeitragTypen';

export interface ZeilenAktionen {
    onEintragen: (jahr: number) => void;
    onKorrigieren: (bescheid: BgBescheid) => void;
    onPdf: (bescheid: BgBescheid) => void;
    onFassungen: (bescheid: BgBescheid) => void;
}

interface Props extends ZeilenAktionen {
    daten: ListenSeite<BgJahr> | null;
    /** Angezeigte Seite (ab 0). */
    seite: number;
    laedt: boolean;
    fehler: string | null;
    onErneut: () => void;
    onSeite: (seite: number) => void;
}

const ZAHL = 'whitespace-nowrap py-2.5 pl-4 text-right tabular-nums';
const KOPF_ZAHL = 'py-2 pl-4 text-right font-medium';

/** Tabelle „Beiträge je Jahr“: Löhne, hochgerechnet, laut Bescheid, mit Seiten. Laden, leer und Fehler sind getrennt. */
export function BeitraegeTabelle({ daten, seite, laedt, fehler, onErneut, onSeite, ...aktionen }: Props) {
    if (!daten && laedt) return <TabellenPlatzhalter />;
    if (!daten) {
        return (
            <div className="flex flex-wrap items-center gap-3 rounded-lg border border-rose-200 bg-rose-50 p-4">
                <p role="alert" className="text-sm text-rose-800">{fehler ?? 'Die Beiträge je Jahr konnten nicht geladen werden.'}</p>
                <Button variant="outline" size="sm" onClick={onErneut}>
                    <RefreshCw aria-hidden className="h-4 w-4" />
                    Erneut versuchen
                </Button>
            </div>
        );
    }
    if (daten.eintraege.length === 0) {
        return <p className="rounded-lg border border-dashed border-slate-300 p-4 text-sm text-slate-600">Noch keine Jahre mit Löhnen oder Bescheiden.</p>;
    }
    return (
        <div className="space-y-3">
            <div className={cn('overflow-x-auto', laedt && 'opacity-60')} aria-busy={laedt}>
                <table className="w-full text-sm">
                    <thead>
                        <tr className="border-b border-slate-200 text-left text-xs uppercase tracking-wide text-slate-600">
                            <th scope="col" className="py-2 pr-4 font-medium">Jahr</th>
                            <th scope="col" className={KOPF_ZAHL}>Löhne laut Lohnabrechnungen</th>
                            <th scope="col" className={KOPF_ZAHL}>Hochgerechnet</th>
                            <th scope="col" className={KOPF_ZAHL}>Laut Bescheid</th>
                            <th scope="col" className={KOPF_ZAHL}>Satz laut Bescheid</th>
                            <th scope="col" className="py-2 pl-6 font-medium">Bescheid</th>
                        </tr>
                    </thead>
                    <tbody>
                        {daten.eintraege.map(j => <JahresZeile key={j.jahr} zeile={j} {...aktionen} />)}
                    </tbody>
                </table>
            </div>
            <SeitenLeiste seite={seite} seitenGroesse={BG_SEITEN_GROESSE} gesamt={daten.gesamt} einheit={daten.gesamt === 1 ? 'Jahr' : 'Jahre'}
                laedt={laedt} onSeite={onSeite} />
        </div>
    );
}

function JahresZeile({ zeile: j, ...aktionen }: { zeile: BgJahr } & ZeilenAktionen) {
    const b = j.bescheid;
    return (
        <tr className="border-b border-slate-100 align-top">
            <th scope="row" className="py-2.5 pr-4 text-left font-semibold text-slate-900 tabular-nums">{j.jahr}</th>
            <td className={cn(ZAHL, 'text-slate-700')}>{formatEur(j.lohnsummeErp)}</td>
            <td className={cn(ZAHL, 'text-slate-700')}>
                {formatEur(j.hochgerechnetBeitrag)}
                <div className="text-xs text-slate-500">mit {formatProzent(j.hochgerechnetProzent)}</div>
            </td>
            <td className={ZAHL}>
                {b ? <span className="font-semibold text-slate-900">{formatEur(b.beitrag)}</span> : <span className="text-slate-500">noch offen</span>}
            </td>
            <td className={cn(ZAHL, 'text-slate-700')}>{b ? formatProzent(b.satzProzent) : '–'}</td>
            <td className="py-1.5 pl-6">
                {b ? <BescheidAktionen bescheid={b} {...aktionen} /> : (
                    <Button variant="outline" size="sm" onClick={() => aktionen.onEintragen(j.jahr)} aria-label={`Bescheid für ${j.jahr} eintragen`}>
                        <Plus aria-hidden className="h-4 w-4" />
                        Eintragen
                    </Button>
                )}
            </td>
        </tr>
    );
}

function BescheidAktionen({ bescheid: b, onPdf, onKorrigieren, onFassungen }: { bescheid: BgBescheid } & ZeilenAktionen) {
    const n = b.anzahlFassungen;
    return (
        <div className="flex flex-wrap items-center gap-1">
            <Button variant="ghost" size="sm" onClick={() => onPdf(b)} aria-label={`Bescheid ${b.jahr} als PDF ansehen`} title={b.pdfName ?? 'PDF ansehen'}>
                <FileText aria-hidden className="h-4 w-4" />
                PDF
            </Button>
            <Button variant="ghost" size="sm" onClick={() => onKorrigieren(b)} aria-label={`Bescheid ${b.jahr} korrigieren`} title="Korrigieren">
                <Pencil aria-hidden className="h-4 w-4" />
            </Button>
            {n > 0 && (
                <button type="button" onClick={() => onFassungen(b)}
                    className="inline-flex items-center gap-1 rounded px-1.5 py-1 text-xs text-slate-600 underline-offset-2 hover:text-rose-700 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                    <History aria-hidden className="h-3.5 w-3.5" />
                    {n} frühere {n === 1 ? 'Fassung' : 'Fassungen'}
                </button>
            )}
        </div>
    );
}

function TabellenPlatzhalter() {
    return (
        <div role="status" aria-label="Beiträge werden geladen" className="space-y-2">
            {[0, 1, 2].map(i => <div key={i} className="h-10 rounded bg-slate-100 motion-safe:animate-pulse" />)}
        </div>
    );
}
