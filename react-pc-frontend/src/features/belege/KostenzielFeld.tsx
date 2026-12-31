import { useCallback, useRef } from 'react';
import { HintergrundInfo } from '../../components/ui/info-button';
import { SearchableSelect, type SearchableSelectOption } from '../../components/ui/searchable-select';
import { useToast } from '../../components/ui/toast';
import { apiJson, fehlerText } from '../../lib/apiFehler';
import type { Kostenziel } from './kostenziel';

interface Kostenstelle { id: number; bezeichnung: string; nummer?: string | null; beschreibung?: string | null }
interface ProjektTreffer { id: number; bauvorhaben: string | null; auftragsnummer: string | null; kunde?: string | null }

const TITEL = 'Für welches Projekt oder welche Kostenstelle?';

interface Props {
    wert: Kostenziel | null;
    onChange: (ziel: Kostenziel | null) => void;
    disabled?: boolean;
}

/** Freiwillige Zuordnung einer Barausgabe: ein Feld für Projekte (Suche am Server) und Kostenstellen. */
export function KostenzielFeld({ wert, onChange, disabled }: Props) {
    const toast = useToast();
    const kostenstellen = useRef<Kostenstelle[] | null>(null);
    const namen = useRef(new Map<string, string>());

    const suche = useCallback(async (text: string): Promise<SearchableSelectOption[]> => {
        try {
            kostenstellen.current ??= await apiJson<Kostenstelle[]>('/api/bestellungen-uebersicht/kostenstellen', undefined, 'Die Kostenstellen konnten nicht geladen werden.');
            const projekte = await apiJson<ProjektTreffer[]>(`/api/projekte/simple?size=20&nurOffene=true&q=${encodeURIComponent(text)}`, undefined, 'Die Projekte konnten nicht geladen werden.');
            const klein = text.toLocaleLowerCase('de-DE');
            const treffer = [
                ...projekte.map((p) => ({ value: `p:${p.id}`, label: p.bauvorhaben || p.auftragsnummer || `Projekt ${p.id}`, sublabel: ['Projekt', p.auftragsnummer, p.kunde].filter(Boolean).join(' · ') })),
                ...kostenstellen.current.filter((k) => `${k.bezeichnung} ${k.nummer ?? ''}`.toLocaleLowerCase('de-DE').includes(klein))
                    .map((k) => ({ value: `k:${k.id}`, label: k.bezeichnung, sublabel: ['Kostenstelle', k.nummer].filter(Boolean).join(' · ') })),
            ];
            for (const t of treffer) namen.current.set(t.value, t.label);
            return treffer;
        } catch (err) {
            toast.error(fehlerText(err, 'Projekte und Kostenstellen konnten nicht geladen werden.'));
            return [];
        }
    }, [toast]);

    const waehle = (wahl: string) => {
        if (!wahl) return onChange(null);
        onChange({ art: wahl.startsWith('p:') ? 'projekt' : 'kostenstelle', id: Number(wahl.slice(2)), name: namen.current.get(wahl) ?? '' });
    };

    return (
        <div>
            <div className="flex items-center gap-1.5">
                <span className="text-sm font-medium text-slate-900">{TITEL}</span>
                <HintergrundInfo titel={TITEL}
                    hintergrund="Das ist dieselbe Zuordnung wie unter Bestellungen. Sie zählt genau einmal in den Kosten."
                    wirkung="Lässt du das Feld leer, steht der Beleg unter Bestellungen im Reiter „Kosten zuordnen“ und das Büro ordnet ihn dort zu." />
            </div>
            <div className="mt-1.5">
                <SearchableSelect ariaLabel={TITEL} disabled={disabled}
                    value={wert ? `${wert.art === 'projekt' ? 'p' : 'k'}:${wert.id}` : ''}
                    selectedLabel={wert?.name} onSearch={suche} onChange={waehle}
                    placeholder="Freiwillig, geht auch später" searchPlaceholder="Projekt oder Kostenstelle suchen"
                    keineTrefferText="Kein Projekt und keine Kostenstelle gefunden." leerenText="Zuordnung entfernen" />
            </div>
        </div>
    );
}
