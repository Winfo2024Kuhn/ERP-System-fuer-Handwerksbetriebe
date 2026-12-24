import type { ReactNode } from 'react';
import { Edit2, Trash2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { cn } from '../../../lib/utils';
import type { StammdatenListe } from './useLohnStammdaten';

export interface Spalte<T> {
    titel: string;
    inhalt: (eintrag: T) => ReactNode;
    /** Zahlen stehen rechtsbündig. */
    rechts?: boolean;
    klasse?: string;
}

interface Props<T> {
    liste: StammdatenListe<T>;
    spalten: Spalte<T>[];
    /** Name in den Knöpfen, z. B. „Gewerk Metallbau“. */
    name: (eintrag: T) => string;
    leer: string;
    onBearbeiten: (eintrag: T) => void;
    onLoeschen: (eintrag: T) => void;
}

/** Tabelle der Lohn-Stammdaten mit Bearbeiten und Löschen; Laden, Fehler und leer sehen verschieden aus. */
export function StammdatenTabelle<T extends { id?: number }>({ liste, spalten, name, leer, onBearbeiten, onLoeschen }: Props<T>) {
    if (!liste.daten && liste.fehler) {
        return <div className="flex justify-center py-8"><VerbindungsHinweis text={liste.fehler} onErneut={liste.neuLaden} /></div>;
    }
    if (!liste.daten) {
        return (
            <div role="status" aria-label="Liste wird geladen" className="space-y-2">
                {[0, 1, 2, 3].map(i => <div key={i} className="h-10 rounded bg-slate-100 motion-safe:animate-pulse" />)}
            </div>
        );
    }
    if (liste.daten.length === 0) {
        return <p className="rounded-lg border border-dashed border-slate-200 bg-slate-50 px-4 py-8 text-center text-sm text-slate-600">{leer}</p>;
    }
    return (
        <div className="overflow-x-auto rounded-lg border border-slate-200">
            <table className="w-full text-sm">
                <thead className="bg-slate-50 text-slate-600">
                    <tr>
                        {spalten.map(s => <th key={s.titel} scope="col" className={cn('px-4 py-2 font-semibold', s.rechts ? 'text-right' : 'text-left')}>{s.titel}</th>)}
                        <th scope="col" className="px-4 py-2 text-right font-semibold">Aktionen</th>
                    </tr>
                </thead>
                <tbody>
                    {liste.daten.map(eintrag => (
                        <tr key={eintrag.id} className="border-t border-slate-100 hover:bg-slate-50">
                            {spalten.map((s, i) => (
                                <td key={s.titel} className={cn('px-4 py-1.5', i === 0 ? 'font-medium text-slate-900' : 'text-slate-700', s.rechts && 'text-right tabular-nums', s.klasse)}>
                                    {s.inhalt(eintrag)}
                                </td>
                            ))}
                            <td className="whitespace-nowrap px-4 py-1.5 text-right">
                                <Button variant="ghost" size="sm" aria-label={`${name(eintrag)} bearbeiten`} title="Bearbeiten" onClick={() => onBearbeiten(eintrag)}>
                                    <Edit2 aria-hidden="true" className="h-4 w-4" />
                                </Button>
                                <Button variant="ghost" size="sm" aria-label={`${name(eintrag)} löschen`} title="Löschen" onClick={() => onLoeschen(eintrag)} className="text-red-600 hover:text-red-700">
                                    <Trash2 aria-hidden="true" className="h-4 w-4" />
                                </Button>
                            </td>
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
}

export function AktivMarke({ aktiv }: { aktiv?: boolean }) {
    return (
        <span className={cn('inline-block rounded border px-2 py-0.5 text-xs', aktiv ? 'border-emerald-200 bg-emerald-50 text-emerald-800' : 'border-slate-200 bg-slate-100 text-slate-600')}>
            {aktiv ? 'aktiv' : 'inaktiv'}
        </span>
    );
}
