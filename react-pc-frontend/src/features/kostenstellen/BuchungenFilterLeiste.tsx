import { X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { Select } from '../../components/ui/select-custom';
import { SuchFeld } from '../../components/ui/such-feld';
import { SUCHE_MIN_ZEICHEN } from './auswertungApi';
import { BUCHUNGEN_FILTER_LEER, hatBuchungenFilter, type BuchungSortierung, type DetailFilter, type QuelleFilter } from './adresse';

const QUELLEN = [
    { wert: 'ALLE', text: 'Alle' },
    { wert: 'LIEFERANTENRECHNUNG', text: 'Lieferantenrechnungen' },
    { wert: 'BELEG', text: 'Beleg & Kasse' },
];

const SORTIERUNGEN: { value: BuchungSortierung; label: string }[] = [
    { value: 'DATUM_AB', label: 'Neueste zuerst' },
    { value: 'DATUM_AUF', label: 'Älteste zuerst' },
    { value: 'BETRAG_AB', label: 'Höchster Betrag' },
    { value: 'BETRAG_AUF', label: 'Niedrigster Betrag' },
];

interface Props {
    filter: DetailFilter;
    /** Name zum Lieferanten-Filter, soweit der Server ihn kennt. */
    lieferantName: string | null;
    onFilter: (teil: Partial<DetailFilter>, optionen?: { ersetzen?: boolean }) => void;
}

/** Suche, Art und Sortierung der Buchungsliste. Alles geht an den Server und steht in der Adresse. */
export function BuchungenFilterLeiste({ filter, lieferantName, onFilter }: Props) {
    const lieferantChip = `Lieferant: ${lieferantName ?? 'Lieferant'}`;
    const sucheZuKurz = filter.suche.trim().length > 0 && filter.suche.trim().length < SUCHE_MIN_ZEICHEN;

    return (
        <div className="space-y-2">
            <div className="flex flex-wrap items-center gap-3">
                <SuchFeld
                    wert={filter.suche}
                    onSuche={suche => onFilter({ suche }, { ersetzen: true })}
                    beschriftung="Buchungen durchsuchen"
                    platzhalter="Lieferant, Nummer oder Beschreibung"
                    className="min-w-[240px] flex-1"
                />
                <SegmentAuswahl
                    beschriftung="Art der Buchung"
                    optionen={QUELLEN}
                    wert={filter.quelle}
                    onChange={wert => onFilter({ quelle: wert as QuelleFilter })}
                />
                <Select
                    aria-label="Sortierung"
                    className="w-52"
                    value={filter.sortierung}
                    onChange={wert => onFilter({ sortierung: wert as BuchungSortierung })}
                    options={SORTIERUNGEN}
                />
            </div>
            {sucheZuKurz && <p className="text-xs text-slate-600">Gesucht wird ab zwei Zeichen.</p>}
            {hatBuchungenFilter(filter) && (
                <div className="flex flex-wrap items-center gap-2">
                    {filter.lieferant !== null && (
                        <span className="inline-flex max-w-full items-center gap-1 rounded-full border border-slate-200 bg-slate-50 py-0.5 pl-3 pr-1 text-sm text-slate-800">
                            <span className="min-w-0 break-words">{lieferantName ? lieferantChip : 'Lieferant'}</span>
                            <button
                                type="button"
                                onClick={() => onFilter({ lieferant: null })}
                                aria-label={`Filter „${lieferantName ? lieferantChip : 'Lieferant'}“ entfernen`}
                                title="Filter entfernen"
                                className="cursor-pointer rounded-full p-1 text-slate-500 hover:bg-slate-200 hover:text-slate-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                            >
                                <X className="h-3.5 w-3.5" aria-hidden="true" />
                            </button>
                        </span>
                    )}
                    <Button variant="ghost" size="sm" onClick={() => onFilter(BUCHUNGEN_FILTER_LEER)}>
                        <X className="h-4 w-4" aria-hidden="true" />
                        Filter zurücksetzen
                    </Button>
                </div>
            )}
        </div>
    );
}
