import { cn } from '../../../lib/utils';
import type { Bestellung } from './bedarfTypen';

const SPALTEN = ['Bestellt', 'Projektnummer', 'Projekt', 'Kunde', 'Artikelnummer', 'Produkt', 'Produkttext', 'Kommentar', 'Werkstoff', 'Kategorie', 'Menge'];

interface Props {
    items: Bestellung[];
    onToggleBestellt: (id: number, bestellt: boolean) => Promise<void>;
    inArbeit?: ReadonlySet<number>;
}

/** Tabelle der offenen Positionen eines Lieferanten mit Haken „Bestellt“. */
export function BedarfTabelle({ items, onToggleBestellt, inArbeit }: Props) {
    return (
        <div className="overflow-x-auto">
            <table className="w-full text-sm">
                <thead className="bg-slate-100">
                    <tr>
                        {SPALTEN.map(spalte => (
                            <th key={spalte} className="px-4 py-3 text-left font-medium text-slate-600">{spalte}</th>
                        ))}
                    </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                    {items.map((b) => (
                        <tr key={b.id} className={cn(
                            "hover:bg-slate-50 transition-colors",
                            b.bestellt && "bg-green-50"
                        )}>
                            <td className="px-4 py-3">
                                <input
                                    type="checkbox"
                                    checked={b.bestellt}
                                    disabled={inArbeit?.has(b.id)}
                                    onChange={e => onToggleBestellt(b.id, e.target.checked)}
                                    className="w-4 h-4 text-rose-600 border-slate-300 rounded focus:ring-rose-500"
                                    title={`Position ${b.produktname || ''} als bestellt markieren`}
                                    aria-label={`Position ${b.produktname || ''} als bestellt markieren`}
                                />
                            </td>
                            <td className="px-4 py-3 text-slate-600">{b.projektNummer || '-'}</td>
                            <td className="px-4 py-3 text-slate-900 font-medium">{b.projektName || '-'}</td>
                            <td className="px-4 py-3 text-slate-600">{b.kundenName || '-'}</td>
                            <td className="px-4 py-3 text-slate-900 font-mono text-xs">{b.externeArtikelnummer || '-'}</td>
                            <td className="px-4 py-3 text-slate-900 font-medium">{b.produktname || '-'}</td>
                            <td className="px-4 py-3 text-slate-600 max-w-xs truncate">{b.produkttext || '-'}</td>
                            <td className="px-4 py-3 text-slate-600 max-w-xs truncate">{b.kommentar || '-'}</td>
                            <td className="px-4 py-3 text-slate-600">{b.werkstoffName || '-'}</td>
                            <td className="px-4 py-3 text-slate-600">{b.kategorieName || '-'}</td>
                            <td className="px-4 py-3 text-slate-900">{b.menge ? `${b.menge} ${b.einheit || ''}` : '-'}</td>
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
}
