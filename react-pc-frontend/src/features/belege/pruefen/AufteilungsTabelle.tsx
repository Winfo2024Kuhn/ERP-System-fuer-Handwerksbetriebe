import { Check, Minus } from 'lucide-react';
import { formatEur } from '../../../lib/dezimalZahl';
import type { Beleg } from '../../../types';

const euro = (wert: number | null | undefined) => wert == null ? '–' : formatEur(wert);
const menge = (wert: number | null | undefined, einheit?: string | null) => wert == null ? '–'
    : `${new Intl.NumberFormat('de-DE', { maximumFractionDigits: 2 }).format(wert)}${einheit ? ` ${einheit}` : ''}`;

/** Gemischter Bon: welche Positionen am Handy für die Firma markiert wurden (nur Anzeige). */
export function AufteilungsTabelle({ beleg }: { beleg: Beleg }) {
    const positionen = beleg.positionen ?? [];
    if (beleg.aufteilungsModus !== 'TEILWEISE') return null;
    if (positionen.length === 0) return <p className="rounded-lg bg-slate-50 p-3 text-sm text-slate-700">Nur ein Teil dieses Bons ist für die Firma. Die einzelnen Positionen sind noch nicht gelesen.</p>;
    const firma = positionen.filter((p) => p.istFuerFirma).length;
    return (
        <section aria-label="Firma und privat" className="overflow-hidden rounded-lg border border-slate-200">
            <header className="flex flex-wrap items-baseline justify-between gap-2 bg-slate-50 px-3 py-2 text-sm">
                <h3 className="font-semibold text-slate-900">Firma und privat</h3>
                <span className="text-slate-600">{firma} von {positionen.length} Positionen für die Firma</span>
            </header>
            <div className="overflow-x-auto">
                <table className="w-full text-sm tabular-nums">
                    <thead className="text-left text-xs text-slate-600">
                        <tr><th className="px-3 py-1.5 font-medium">Firma</th><th className="px-2 py-1.5 font-medium">Position</th><th className="px-2 py-1.5 text-right font-medium">Menge</th>
                            <th className="px-2 py-1.5 text-right font-medium">Einzeln</th><th className="px-2 py-1.5 text-right font-medium">Betrag</th><th className="px-3 py-1.5 text-right font-medium">MwSt</th></tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100 border-t border-slate-200">
                        {positionen.map((p) => (
                            <tr key={p.id} className={p.istFuerFirma ? 'text-slate-900' : 'text-slate-600'}>
                                <td className="px-3 py-1.5">{p.istFuerFirma
                                    ? <><Check className="h-4 w-4 text-emerald-700" aria-hidden="true" /><span className="sr-only">Firma</span></>
                                    : <><Minus className="h-4 w-4 text-slate-500" aria-hidden="true" /><span className="sr-only">privat</span></>}</td>
                                <td className="px-2 py-1.5">{p.beschreibung || `Position ${p.sortierung}`}</td>
                                <td className="px-2 py-1.5 text-right">{menge(p.menge, p.einheit)}</td>
                                <td className="px-2 py-1.5 text-right">{euro(p.einzelpreis)}</td>
                                <td className="px-2 py-1.5 text-right">{euro(p.betragBrutto)}</td>
                                <td className="px-3 py-1.5 text-right">{p.mwstSatz == null ? '–' : `${p.mwstSatz} %`}</td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            </div>
            <footer className="border-t border-slate-200 px-3 py-2 text-sm">
                <p className="flex justify-between gap-3 font-semibold text-slate-900"><span>Für die Firma</span><span className="tabular-nums">{euro(beleg.betragFirmaBrutto)}</span></p>
                <p className="flex justify-between gap-3 text-slate-600"><span>davon netto und MwSt</span><span className="tabular-nums">{euro(beleg.betragFirmaNetto)} + {euro(beleg.betragFirmaMwst)}</span></p>
                <p className="mt-1 text-slate-600">Ausgewählt am Handy. Ändern geht nur dort.</p>
            </footer>
        </section>
    );
}
