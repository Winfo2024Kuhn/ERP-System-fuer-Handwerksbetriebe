import { memo } from 'react';
import { AlertTriangle, ChevronDown, ChevronRight, Folder, FolderOpen, Layers } from 'lucide-react';
import { DecimalInput } from '../../components/ui/decimal-input';
import { formatEur } from '../../lib/dezimalZahl';
import { formatDecimalInput } from '../../lib/numberInput';
import { cn } from '../../lib/utils';
import { ALLE_ARTIKEL, feldId, verkaufspreis, type AufschlagArt, type ZeilenId } from './aufschlagRechnung';

/** Ab dieser Tiefe rückt nichts mehr ein, sonst bliebe für den Namen kein Platz. */
const MAX_EINRUECKUNG = 10;

/** Nur einfache Werte: So zeichnet `memo` beim Tippen allein die Zeilen neu, bei denen sich etwas ändert. */
export interface AufschlagZeileProps {
    id: ZeilenId;
    name: string;
    /** Voller Weg, z. B. „Stahl › Rohre“: unterscheidet gleichnamige Ordner für Screenreader. */
    pfad: string;
    ebene: number;
    hatKinder: boolean;
    aufgeklappt: boolean;
    text: string;
    art: AufschlagArt;
    prozent: number | null;
    von: string | null;
    hinweis: string | null;
    geaendert: boolean;
    /** Zahl für den Hinweis „… Unterordner mit eigenem Aufschlag“; 0 zeigt keinen. */
    eigeneVerdeckt: number;
    gesperrt: boolean;
    onEingabe: (id: ZeilenId, text: string) => void;
    onUmschalten: (id: number) => void;
}

export const AufschlagZeile = memo(function AufschlagZeile(props: AufschlagZeileProps) {
    const { id, art, prozent } = props;
    const alle = id === ALLE_ARTIKEL;
    const wirkungId = `aufschlag-wirkung-${id}`;
    return (
        <tr data-testid={`aufschlag-zeile-${id}`} className={cn('border-b border-slate-100', alle ? 'bg-slate-50' : 'hover:bg-slate-50')}>
            <th scope="row" className="py-1.5 pl-3 pr-2 text-left font-normal">
                <div className="flex min-w-0 items-center gap-2" style={{ paddingLeft: Math.min(props.ebene, MAX_EINRUECKUNG) * 20 }}>
                    <OrdnerName {...props} />
                    {props.geaendert && <span className="shrink-0 rounded bg-rose-50 px-1.5 py-0.5 text-xs text-rose-700">geändert</span>}
                </div>
                {props.eigeneVerdeckt > 0 && (
                    <p className="text-xs text-slate-500" style={{ paddingLeft: Math.min(props.ebene, MAX_EINRUECKUNG) * 20 + 48 }}>
                        {props.eigeneVerdeckt} Unterordner mit eigenem Aufschlag
                    </p>
                )}
            </th>
            <td className="px-2 py-1.5">
                <div className="relative w-28">
                    <DecimalInput
                        id={feldId(id)}
                        aria-label={`Aufschlag in Prozent für ${props.pfad}`}
                        aria-describedby={wirkungId}
                        aria-invalid={art === 'ungueltig' || undefined}
                        value={props.text}
                        placeholder={art === 'geerbt' && prozent !== null ? formatDecimalInput(prozent) : undefined}
                        onChange={(text) => props.onEingabe(id, text)}
                        // Halb verdeckte Zeile angeklickt: ganz herholen, samt Fokus-Ring.
                        onFocus={(e) => e.currentTarget.scrollIntoView?.({ block: 'nearest' })}
                        readOnly={props.gesperrt}
                        nullBehalten
                        autoComplete="off"
                        className={cn('scroll-my-12 bg-white py-1.5 pr-8 text-right tabular-nums placeholder:text-slate-500', art === 'ungueltig' && 'border-red-600')}
                    />
                    <span aria-hidden="true" className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-sm text-slate-500">%</span>
                </div>
            </td>
            <td id={wirkungId} className="px-2 py-1.5 pr-3"><Wirkung art={art} prozent={prozent} von={props.von} hinweis={props.hinweis} /></td>
        </tr>
    );
});

function OrdnerName({ id, name, hatKinder, aufgeklappt, onUmschalten }: AufschlagZeileProps) {
    const Symbol = aufgeklappt ? FolderOpen : Folder;
    const Pfeil = aufgeklappt ? ChevronDown : ChevronRight;
    const text = <span className="truncate" title={name} data-kuerzung-erlaubt>{name}</span>;
    if (id === ALLE_ARTIKEL) {
        return <span className="flex min-w-0 items-center gap-2 px-1 py-1 font-semibold text-slate-900"><Layers className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />{text}</span>;
    }
    const symbol = <Symbol className="h-4 w-4 shrink-0 text-rose-500" aria-hidden="true" />;
    if (!hatKinder) return <span className="flex min-w-0 items-center gap-2 py-1 pl-6 pr-1 text-slate-900">{symbol}{text}</span>;
    return (
        <button
            type="button"
            aria-expanded={aufgeklappt}
            onClick={() => onUmschalten(id)}
            className="flex min-w-0 items-center gap-2 rounded px-1 py-1 text-left font-medium text-slate-900 transition-colors hover:text-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
        >
            <Pfeil className="-mr-1 h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />{symbol}{text}
        </button>
    );
}

/** Rechte Spalte: was aus 100 € Einkauf wird und woher der Aufschlag kommt. */
function Wirkung({ art, prozent, von, hinweis }: Pick<AufschlagZeileProps, 'art' | 'prozent' | 'von' | 'hinweis'>) {
    if (art === 'ungueltig') {
        return <p role="alert" className="flex items-center gap-1.5 text-red-700"><AlertTriangle className="h-4 w-4 shrink-0" aria-hidden="true" />{hinweis}</p>;
    }
    if (art === 'offen') return <Herkunft vorne="– (erst den Aufschlag bei " name={von} hinten=" berichtigen)" />;
    if (art === 'keiner' || prozent === null) {
        return (
            <p className="flex items-center gap-1.5 text-amber-800">
                <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />
                <span className="tabular-nums">{formatEur(verkaufspreis(0))}, ohne Aufschlag</span>
            </p>
        );
    }
    const preis = <span className={cn('shrink-0 tabular-nums', art === 'eigen' && 'font-semibold text-slate-900')}>{formatEur(verkaufspreis(prozent))}</span>;
    if (art === 'eigen') return preis;
    return <div className="flex min-w-0 gap-1 text-slate-600">{preis}{' '}<Herkunft vorne="(wie " name={von} hinten=")" /></div>;
}

function Herkunft({ vorne, name, hinten }: { vorne: string; name: string | null; hinten: string }) {
    return (
        <span className="flex min-w-0 text-slate-600">
            <span className="shrink-0 whitespace-pre">{vorne}</span>
            <span className="truncate" title={name ?? undefined} data-kuerzung-erlaubt>{name}</span>
            <span className="shrink-0 whitespace-pre">{hinten}</span>
        </span>
    );
}
