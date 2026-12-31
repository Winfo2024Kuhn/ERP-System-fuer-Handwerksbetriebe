import { useId } from 'react';
import { formatMenge, type DokumentPosition, type ZielSchluessel } from './positionen';
import { teilbarGrund, type TeilMenge } from './teilmengen';

/** Welche Menge einer aufgeteilten Position wohin geht. */
export function TeilmengenListe({ teile, einheit, zielNamen }: { teile: TeilMenge[]; einheit: string | null; zielNamen: ReadonlyMap<ZielSchluessel, { name: string }> }) {
    return (
        <ul className="space-y-0.5 text-xs text-slate-700">
            {teile.map(teil => (
                <li key={teil.ziel} className="flex gap-2">
                    <span className="shrink-0 font-medium tabular-nums">{formatMenge(teil.menge)}{einheit ? ` ${einheit}` : ''}</span>
                    <span className="min-w-0 break-words">{zielNamen.get(teil.ziel)?.name ?? '–'}</span>
                </li>
            ))}
        </ul>
    );
}

interface AufteilenKnopfProps {
    position: DokumentPosition;
    aufgeteilt: boolean;
    /** Grund, warum noch gar nichts zugeordnet werden kann. */
    zielFehlt?: string;
    genugZiele: boolean;
    onKlick: () => void;
}

/** „Auf mehrere aufteilen“ in der Zeile; gesperrt mit Grund, z. B. ohne Menge. */
export function AufteilenKnopf({ position, aufgeteilt, zielFehlt, genugZiele, onKlick }: AufteilenKnopfProps) {
    const grundId = useId();
    const grund = zielFehlt ?? teilbarGrund(position.menge) ?? (genugZiele ? null : 'Füg oben erst ein zweites Projekt oder eine zweite Kostenstelle hinzu.');
    return (
        <span title={grund ?? undefined} className="mt-1 inline-block text-xs">
            <button
                type="button"
                onClick={onKlick}
                disabled={!!grund && !aufgeteilt}
                aria-label={aufgeteilt ? `Aufteilung von Position ${position.positionNr} bearbeiten` : `Position ${position.positionNr} auf mehrere aufteilen`}
                aria-describedby={grund ? grundId : undefined}
                className="rounded font-medium text-rose-700 underline underline-offset-2 hover:text-rose-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:text-slate-500 disabled:no-underline"
            >
                {aufgeteilt ? 'Aufteilung bearbeiten' : 'Auf mehrere aufteilen'}
            </button>
            {grund && <span id={grundId} className="sr-only">{grund}</span>}
        </span>
    );
}
