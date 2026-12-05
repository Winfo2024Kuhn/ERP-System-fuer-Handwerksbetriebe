import { useId } from 'react';
import { Search, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { Select } from '../../components/ui/select-custom';
import { ZeitraumAuswahl } from './ZeitraumAuswahl';
import { getTypKurz } from './kostenstellenTypen';
import { UEBERSICHT_SORTIERUNGEN, type ArtFilter, type UebersichtSortierung } from './uebersichtLogik';
import type { UebersichtFilter } from './adresse';

interface Props {
    filter: UebersichtFilter;
    jahrHeute: number;
    /** Zähler je Art (nur Arten, die vorkommen), „Alle“ zuerst. */
    arten: { art: ArtFilter; anzahl: number }[];
    onFilter: (teil: Partial<UebersichtFilter>, optionen?: { ersetzen?: boolean }) => void;
}

const artText = (art: ArtFilter) => (art === 'ALLE' ? 'Alle' : getTypKurz(art));

/** Filterleiste der Übersicht: Zeitraum, Suche, Sortierung und Art. Alles steht in der Adresse. */
export function KostenstellenFilterLeiste({ filter, jahrHeute, arten, onFilter }: Props) {
    const id = useId();
    const gefiltert = filter.suche.trim() !== '' || filter.art !== 'ALLE';
    // Eine gewählte Art, die es im Zeitraum nicht gibt, bleibt als Segment sichtbar, damit sie abwählbar ist.
    const artOptionen = arten.some(a => a.art === filter.art) ? arten : [...arten, { art: filter.art, anzahl: 0 }];

    return (
        <Card className="space-y-4 p-4">
            <div className="flex flex-wrap items-end gap-4">
                <ZeitraumAuswahl
                    jahr={filter.jahr}
                    monat={filter.monat}
                    jahrHeute={jahrHeute}
                    onJahr={jahr => onFilter({ jahr: jahr ?? jahrHeute })}
                    onMonat={monat => onFilter({ monat })}
                />
                <div className="min-w-[220px] flex-1">
                    <Label htmlFor={`${id}-suche`}>Suche</Label>
                    <div className="relative">
                        <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
                        <Input
                            id={`${id}-suche`}
                            type="search"
                            value={filter.suche}
                            onChange={e => onFilter({ suche: e.target.value }, { ersetzen: true })}
                            placeholder="Name, Beschreibung oder Art"
                            className="pl-9"
                        />
                    </div>
                </div>
                <div className="w-48">
                    <Label htmlFor={`${id}-sortierung`}>Sortierung</Label>
                    <Select
                        id={`${id}-sortierung`}
                        value={filter.sortierung}
                        onChange={wert => onFilter({ sortierung: wert as UebersichtSortierung })}
                        options={UEBERSICHT_SORTIERUNGEN}
                    />
                </div>
            </div>
            <div className="flex flex-wrap items-center gap-3">
                <SegmentAuswahl
                    beschriftung="Art der Kostenstelle"
                    wert={filter.art}
                    onChange={wert => onFilter({ art: wert as ArtFilter })}
                    optionen={artOptionen.map(a => ({ wert: a.art, text: `${artText(a.art)} (${a.anzahl})` }))}
                />
                {gefiltert && (
                    <Button variant="ghost" size="sm" onClick={() => onFilter({ suche: '', art: 'ALLE' })}>
                        <X className="h-4 w-4" aria-hidden="true" />
                        Filter zurücksetzen
                    </Button>
                )}
            </div>
        </Card>
    );
}
