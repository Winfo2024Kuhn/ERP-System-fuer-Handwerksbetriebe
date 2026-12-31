import type { ReactNode } from 'react';
import { journalKategorieLabel, type JournalZeile } from '../../components/kasse/journalSaldo';
import { formatDatum } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';

const ZAHL = 'whitespace-nowrap px-3 py-3 text-right align-top tabular-nums';

/** Barbewegungen eines Monats, Neuestes oben. Auf dem Handy stehen Datum und Betrag mit in der Zeile. */
export function KassenbuchTabelle({ zeilen, veraltet, leer, onOeffne }: { zeilen: JournalZeile[]; veraltet: boolean; leer: ReactNode; onOeffne: (belegId: number) => void }) {
    if (zeilen.length === 0) return <div className="px-4 py-12 text-center text-sm text-slate-600">{leer}</div>;
    return (
        <table aria-label="Kassenbuch" aria-busy={veraltet} className={cn('w-full text-sm', veraltet && 'opacity-50')}>
            <thead className="border-b border-slate-200 bg-slate-50 text-left text-slate-600">
                <tr>
                    <th scope="col" title="Die feste Nummer kommt mit dem Monatsabschluss." className="w-16 px-3 py-2.5 font-medium max-md:hidden">Nr.</th>
                    <th scope="col" className="w-28 px-3 py-2.5 font-medium max-md:hidden">Datum</th>
                    <th scope="col" className="px-3 py-2.5 font-medium">Wofür</th>
                    <th scope="col" className="px-3 py-2.5 text-right font-medium md:hidden">Betrag</th>
                    <th scope="col" className="w-36 px-3 py-2.5 text-right font-medium max-md:hidden">Einnahme</th>
                    <th scope="col" className="w-36 px-3 py-2.5 text-right font-medium max-md:hidden">Ausgabe</th>
                    <th scope="col" className="w-36 px-3 py-2.5 text-right font-medium max-md:hidden">Bestand</th>
                </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
                {zeilen.map((z) => <Zeile key={z.belegId} zeile={z} onOeffne={() => onOeffne(z.belegId)} />)}
            </tbody>
        </table>
    );
}

function Zeile({ zeile: z, onOeffne }: { zeile: JournalZeile; onOeffne: () => void }) {
    const storniert = z.storniertDurchBelegId != null;
    const privat = z.kategorie === 'PRIVATEINLAGE' || z.kategorie === 'PRIVATENTNAHME' ? journalKategorieLabel(z.kategorie) : null;
    const wofuer = z.beschreibung || privat || z.sachkontoBezeichnung || 'Buchung ansehen';
    const dazu = [...new Set([z.lieferantName, z.sachkontoBezeichnung ?? privat])].filter((t) => t && t !== wofuer).join(' · ');
    return (
        <tr onClick={onOeffne} className="cursor-pointer transition-colors hover:bg-slate-50">
            <td className="px-3 py-3 align-top tabular-nums text-slate-500 max-md:hidden" title={z.anzeigeNummer === null ? 'Die feste Nummer kommt mit dem Monatsabschluss.' : undefined}>{z.anzeigeNummer ?? `(${z.vorlaeufigeNummer})`}</td>
            <td className="px-3 py-3 align-top tabular-nums text-slate-600 max-md:hidden">{formatDatum(z.datum)}</td>
            <td className="min-w-0 px-3 py-3 align-top [overflow-wrap:anywhere]">
                <button type="button" onClick={(e) => { e.stopPropagation(); onOeffne(); }}
                    className={cn('rounded text-left font-medium hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 max-md:min-h-6', storniert ? 'text-slate-500 line-through' : 'text-slate-900')}>{wofuer}</button>
                {dazu && <span className="block text-slate-600">{dazu}</span>}
                <span className="block tabular-nums text-slate-600 md:hidden">{formatDatum(z.datum)}</span>
                {(storniert || z.stornoFuerBelegId != null) && <span className="mt-1 inline-block rounded bg-slate-200 px-1.5 py-0.5 text-xs font-medium text-slate-700">{storniert ? 'Storniert' : 'Gegenbuchung'}</span>}
            </td>
            <td className={cn(ZAHL, 'font-medium md:hidden', z.einnahme !== null ? 'text-emerald-700' : 'text-slate-900')}>{z.einnahme !== null ? `+ ${formatEur(z.einnahme)}` : `− ${formatEur(z.ausgabe ?? 0)}`}</td>
            <td className={cn(ZAHL, 'text-emerald-700 max-md:hidden')}>{z.einnahme !== null && formatEur(z.einnahme)}</td>
            <td className={cn(ZAHL, 'text-slate-900 max-md:hidden')}>{z.ausgabe !== null && formatEur(z.ausgabe)}</td>
            <td className={cn(ZAHL, 'text-slate-600 max-md:hidden')}>{formatEur(z.saldoNachher)}</td>
        </tr>
    );
}
