import { Briefcase, FileText, Truck, User, type LucideIcon } from 'lucide-react';
import type { SearchableSelectOption } from '../../components/ui/searchable-select';
import { SearchableSelect } from '../../components/ui/searchable-select';
import type { Termin } from './kalenderTypen';
import type { TerminEntwurf } from './terminEntwurf';
import { sucheAnfragen, sucheKunden, sucheLieferanten, sucheProjekte } from './terminSuche';

type VerknuepfungFeld = 'projektId' | 'kundeId' | 'lieferantId' | 'anfrageId';

const FELDER: { feld: VerknuepfungFeld; name: string; Icon: LucideIcon; suche: (b: string) => Promise<SearchableSelectOption[]>; anzeige: (t: Termin | null) => string | null | undefined }[] = [
    { feld: 'projektId', name: 'Projekt', Icon: Briefcase, suche: sucheProjekte, anzeige: t => t?.projektName },
    { feld: 'kundeId', name: 'Kunde', Icon: User, suche: sucheKunden, anzeige: t => t?.kundeName },
    { feld: 'lieferantId', name: 'Lieferant', Icon: Truck, suche: sucheLieferanten, anzeige: t => t?.lieferantName },
    { feld: 'anfrageId', name: 'Anfrage', Icon: FileText, suche: sucheAnfragen, anzeige: t => t?.anfrageBetreff },
];

interface TerminVerknuepfungenProps {
    entwurf: TerminEntwurf;
    termin: Termin | null;
    onAendern: (feld: VerknuepfungFeld, wert: string) => void;
}

/** Projekt, Kunde, Lieferant und Anfrage zum Termin, je mit Suche beim Server. */
export function TerminVerknuepfungen({ entwurf, termin, onAendern }: TerminVerknuepfungenProps) {
    return (
        <fieldset className="min-w-0">
            <legend className="mb-2 text-sm font-medium text-slate-700">Verknüpfungen <span className="font-normal text-slate-500">(optional)</span></legend>
            {/* Kompakt: Beschriftung links, Auswahl rechts, eine Zeile je Verknüpfung. */}
            <div className="grid grid-cols-[6.5rem_minmax(0,1fr)] items-center gap-x-3 gap-y-2">
                {FELDER.map(({ feld, name, Icon, suche, anzeige }) => (
                    <div key={feld} className="contents">
                        <span aria-hidden="true" className="flex items-center gap-1.5 text-sm text-slate-600">
                            <Icon className="h-4 w-4 text-slate-400" />
                            {name}
                        </span>
                        <SearchableSelect
                            value={entwurf[feld]}
                            onChange={wert => onAendern(feld, wert)}
                            onSearch={suche}
                            selectedLabel={anzeige(termin) || undefined}
                            ariaLabel={name}
                            placeholder={`${name} auswählen …`}
                            searchPlaceholder={`${name} suchen …`}
                        />
                    </div>
                ))}
            </div>
        </fieldset>
    );
}
