import { useState } from 'react';
import { RotateCcw, Truck, X } from 'lucide-react';
import { LieferantSearchModal } from '../../components/LieferantSearchModal';
import { Button } from '../../components/ui/button';
import { DatePicker } from '../../components/ui/datepicker';
import { Select } from '../../components/ui/select-custom';
import { AbschlussInfo } from './bestellungenInfos';
import { ABSCHLUSS_TEXT, type Abschluss } from './ketteTypen';
import { KEIN_FILTER, istGefiltert, type VergangeneFilter } from './vergangeneLaden';

const ABSCHLUESSE = [
    { value: '', label: 'Alle' },
    ...(Object.keys(ABSCHLUSS_TEXT) as Abschluss[]).map(value => ({ value, label: ABSCHLUSS_TEXT[value] })),
];

interface Props {
    filter: VergangeneFilter;
    onFilter: (filter: VergangeneFilter) => void;
}

/** Filter über „Vergangene“: Zeitraum, Lieferant, Abschluss. Alle zusammen grenzen ein. */
export function VergangeneFilterLeiste({ filter, onFilter }: Props) {
    const [sucheLieferant, setSucheLieferant] = useState(false);
    const setze = (teil: Partial<VergangeneFilter>) => onFilter({ ...filter, ...teil });
    return (
        <div role="group" aria-label="Filter" className="flex flex-wrap items-end gap-3">
            <div className="w-40">
                <span className="mb-1 block text-xs font-medium text-slate-600">Von</span>
                <DatePicker value={filter.von} onChange={von => setze({ von })} max={filter.bis || undefined} aria-label="Von" placeholder="Beginn" />
            </div>
            <div className="w-40">
                <span className="mb-1 block text-xs font-medium text-slate-600">Bis</span>
                <DatePicker value={filter.bis} onChange={bis => setze({ bis })} min={filter.von || undefined} aria-label="Bis" placeholder="Ende" />
            </div>
            <div className="w-64">
                <span className="mb-1 block text-xs font-medium text-slate-600">Lieferant</span>
                <div className="relative">
                    <Button variant="outline" onClick={() => setSucheLieferant(true)} title={filter.lieferant?.name}
                        aria-label={filter.lieferant ? `Lieferant wechseln, gewählt: ${filter.lieferant.name}` : 'Lieferant auswählen'}
                        className={`h-10 w-full justify-start border-slate-200 bg-white font-normal ${filter.lieferant ? 'pr-9 text-slate-900' : 'text-slate-500'}`}>
                        <Truck className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                        <span className="truncate" data-kuerzung-erlaubt="">{filter.lieferant?.name ?? 'Alle Lieferanten'}</span>
                    </Button>
                    {filter.lieferant && (
                        <button type="button" onClick={() => setze({ lieferant: null })} aria-label="Lieferant entfernen" title="Lieferant entfernen"
                            className="absolute right-2 top-1/2 -translate-y-1/2 cursor-pointer rounded p-1 text-slate-500 hover:text-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                            <X className="h-4 w-4" aria-hidden="true" />
                        </button>
                    )}
                </div>
            </div>
            <div className="w-44">
                <span className="mb-1 flex h-4 items-center gap-1 text-xs font-medium text-slate-600">Abschluss <AbschlussInfo /></span>
                <Select options={ABSCHLUESSE} value={filter.abschluss} onChange={wert => setze({ abschluss: wert as VergangeneFilter['abschluss'] })} aria-label="Abschluss" />
            </div>
            {istGefiltert(filter) && (
                <Button variant="ghost" className="h-10" onClick={() => onFilter(KEIN_FILTER)}>
                    <RotateCcw className="h-4 w-4" aria-hidden="true" />
                    Filter zurücksetzen
                </Button>
            )}
            <LieferantSearchModal
                isOpen={sucheLieferant}
                onClose={() => setSucheLieferant(false)}
                onSelect={l => { setze({ lieferant: { id: l.id, name: l.lieferantenname } }); setSucheLieferant(false); }}
                currentLieferantId={filter.lieferant?.id}
                nurAktive={false}
            />
        </div>
    );
}
