import { Unlink } from 'lucide-react';
import { cn } from '../../lib/utils';
import { vonAmText } from './zeugnisTexte';
import type { ProjektZeugnis } from './zeugnisTypen';

const SPALTEN = ['Material', 'Werkstoff', 'Charge', 'Abmessung', 'Art', 'Lieferant', 'Lieferschein', 'Rechnung'];
/** Bis zu dieser Länge stehen Nummern in einer Zeile: die Charge immer (Vergleich mit der Prägung), Belege, wenn Platz ist. */
const OHNE_UMBRUCH = 16;
const wert = (text: string | null | undefined) => text?.trim() || '–';

interface Props {
    zeugnisse: ProjektZeugnis[];
    darfBearbeiten: boolean;
    /** Teil, der gerade entfernt wird. */
    entfernt: number | null;
    onOeffnen: (zeugnis: ProjektZeugnis) => void;
    onEntfernen: (zeugnis: ProjektZeugnis) => void;
}

/** Zeugnisse eines Projekts, je Zeile ein Material. Klick auf die Zeile öffnet die PDF. */
export function ProjektZeugnisTabelle({ zeugnisse, darfBearbeiten, entfernt, onOeffnen, onEntfernen }: Props) {
    return (
        <div className="overflow-x-auto rounded-lg border border-slate-200">
            <table aria-label="Werkstoffzeugnisse" className="w-full text-left text-sm">
                <thead className="bg-slate-50 text-slate-600">
                    <tr>
                        {SPALTEN.map(titel => <th key={titel} scope="col" className="px-3 py-2 font-medium">{titel}</th>)}
                        <th scope="col" className="w-12 px-3 py-2"><span className="sr-only">Entfernen</span></th>
                    </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 text-slate-700">
                    {zeugnisse.map(z => (
                        // Der Klick auf den Namen läuft bis zur Zeile durch: ein Handler für Maus und Tastatur.
                        <tr key={z.teilId} onClick={() => onOeffnen(z)} className="cursor-pointer align-top transition-colors hover:bg-slate-50">
                            <td className="px-3 py-2">
                                <button type="button" aria-label={`Zeugnis „${z.material}“ öffnen`}
                                    className="rounded text-left font-medium text-slate-900 underline-offset-2 hover:text-rose-700 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                                    {z.material}
                                </button>
                                {z.vonHandHinzugefuegt && (
                                    <p className="text-xs text-slate-500">
                                        {['von Hand hinzugefügt', vonAmText(z.hinzugefuegtVon, z.hinzugefuegtAm)].filter(Boolean).join(', ')}
                                    </p>
                                )}
                            </td>
                            <td className="px-3 py-2">{wert(z.werkstoff)}</td>
                            <td className={cn('px-3 py-2 tabular-nums', wert(z.charge).length <= OHNE_UMBRUCH && 'whitespace-nowrap')}>{wert(z.charge)}</td>
                            <td className="px-3 py-2">{wert(z.abmessung)}</td>
                            <td className="px-3 py-2">{wert(z.art)}</td>
                            <td className="px-3 py-2">{wert(z.lieferantName)}</td>
                            {[z.lieferschein?.nummer, z.rechnung?.nummer].map((nummer, i) => (
                                <td key={i} className={cn('px-3 py-2', wert(nummer).length <= OHNE_UMBRUCH && 'min-[1800px]:whitespace-nowrap')}>{wert(nummer)}</td>
                            ))}
                            <td className="px-3 py-1">
                                {z.vonHandHinzugefuegt && darfBearbeiten && (
                                    <button type="button" title="Entfernen" aria-label={`Zeugnis „${z.material}“ entfernen`} disabled={entfernt === z.teilId}
                                        onClick={e => { e.stopPropagation(); onEntfernen(z); }}
                                        className="rounded-lg p-2 text-slate-500 transition-colors hover:bg-rose-50 hover:text-rose-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:opacity-50">
                                        <Unlink className="h-4 w-4" aria-hidden="true" />
                                    </button>
                                )}
                            </td>
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
}
