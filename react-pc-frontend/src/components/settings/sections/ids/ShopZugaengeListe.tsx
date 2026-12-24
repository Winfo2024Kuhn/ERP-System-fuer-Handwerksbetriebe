import { Pencil, Trash2 } from 'lucide-react';
import { Button } from '../../../ui/button';
import type { IdsZugang } from '../../../ids/api';
import { formatGeaendert, protokollText } from './idsFormular';

interface ShopZugaengeListeProps {
    zugaenge: IdsZugang[];
    /** Lieferant, dessen Zugang gerade gelöscht wird. */
    loeschtId: number | null;
    onBearbeiten: (zugang: IdsZugang) => void;
    onLoeschen: (zugang: IdsZugang) => void;
}

/** Je Lieferant eine Zeile. Das Passwort steht nie darin, nur ob eins gesetzt ist. */
export function ShopZugaengeListe({ zugaenge, loeschtId, onBearbeiten, onLoeschen }: ShopZugaengeListeProps) {
    if (zugaenge.length === 0) {
        return <p className="rounded-lg border border-dashed border-slate-300 p-4 text-center text-sm text-slate-500">Noch kein Shop-Zugang eingerichtet.</p>;
    }
    return (
        <ul className="divide-y divide-slate-100 rounded-lg border border-slate-200" aria-label="Shop-Zugänge">
            {zugaenge.map((z) => (
                <li key={z.lieferantId} className="flex flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3">
                    <div className="min-w-0 flex-1">
                        <p className="flex flex-wrap items-center gap-2 font-medium text-slate-900">
                            {z.lieferantName}
                            <span className={z.aktiv
                                ? 'rounded-full bg-emerald-100 px-2 py-0.5 text-xs font-medium text-emerald-800'
                                : 'rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600'}
                            >
                                {z.aktiv ? 'aktiv' : 'aus'}
                            </span>
                        </p>
                        <p className="truncate text-xs text-slate-500" title={z.shopUrl}>{z.shopUrl}</p>
                        <p className="text-xs text-slate-500">
                            {protokollText(z.protokoll)} · Kundennr. {z.kundennummer || '–'} · Benutzer {z.benutzername || '–'} ·{' '}
                            Passwort {z.passwortGesetzt ? <span className="text-emerald-700">gesetzt</span> : <span className="text-amber-700">nicht gesetzt</span>}
                            {' '}· geändert {formatGeaendert(z.geaendertAm)}
                        </p>
                    </div>
                    <div className="flex gap-2">
                        <Button variant="outline" size="sm" onClick={() => onBearbeiten(z)} aria-label={`Zugang für ${z.lieferantName} bearbeiten`}>
                            <Pencil aria-hidden="true" className="h-4 w-4" />
                            Bearbeiten
                        </Button>
                        <Button variant="outline" size="sm" onClick={() => onLoeschen(z)} disabled={loeschtId === z.lieferantId}
                            aria-label={`Zugang für ${z.lieferantName} löschen`} className="border-slate-200 text-slate-600 hover:bg-red-50 hover:text-red-700">
                            <Trash2 aria-hidden="true" className="h-4 w-4" />
                            Löschen
                        </Button>
                    </div>
                </li>
            ))}
        </ul>
    );
}
