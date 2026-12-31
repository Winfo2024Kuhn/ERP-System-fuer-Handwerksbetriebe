import type { NachladeListe } from '../../hooks/useNachladeListe';
import { ListenStand } from './ListenStand';
import { angabenText, belegPositionText } from './zeugnisTexte';
import type { PositionOhneZeugnis } from './zeugnisTypen';

/** Rechnungspositionen des Projekts, zu denen kein Zeugnis da ist. Reine Auskunft, keine Warnung. */
export function OhneZeugnisListe({ liste }: { liste: NachladeListe<PositionOhneZeugnis> }) {
    return (
        <ListenStand liste={liste} leer={<p className="py-4 text-center text-sm text-slate-500">Zu jeder Position ist ein Zeugnis da.</p>}>
            <ul aria-label="Positionen ohne Zeugnis" className="divide-y divide-slate-100 rounded-lg border border-slate-200">
                {liste.eintraege.map(({ position, lieferantName }) => (
                    <li key={position.positionId} className="flex items-baseline justify-between gap-4 px-3 py-2 text-sm">
                        <div className="min-w-0">
                            <p className="font-medium text-slate-900">{position.bezeichnung}</p>
                            <p className="text-slate-500">{angabenText(position)}</p>
                        </div>
                        <p className="shrink-0 text-right text-slate-600">
                            {lieferantName}<br />
                            <span className="text-slate-500">{belegPositionText(position)}</span>
                        </p>
                    </li>
                ))}
            </ul>
        </ListenStand>
    );
}
