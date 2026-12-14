import { HintergrundInfo } from '../../components/ui/info-button';
import { cn } from '../../lib/utils';
import type { MitarbeiterKurz } from './kalenderTypen';

interface TeilnehmerAuswahlProps {
    mitarbeiter: MitarbeiterKurz[];
    ausgewaehlt: number[];
    onAendern: (ids: number[]) => void;
}

/** Mitarbeiter zum Termin einladen: Haken je Person, Zähler darunter. */
export function TeilnehmerAuswahl({ mitarbeiter, ausgewaehlt, onAendern }: TeilnehmerAuswahlProps) {
    if (mitarbeiter.length === 0) return null;
    const umschalten = (id: number, an: boolean) => onAendern(an ? [...ausgewaehlt, id] : ausgewaehlt.filter(x => x !== id));
    return (
        <fieldset className="min-w-0">
            <legend className="mb-2 flex items-center gap-1 text-sm font-medium text-slate-700">
                Teilnehmer einladen
                <HintergrundInfo
                    titel="Teilnehmer"
                    hintergrund="Den Termin sehen nur du (als Ersteller) und die angehakten Teilnehmer. Termine ohne Ersteller und ohne Teilnehmer sind Firmentermine und für alle sichtbar."
                    wirkung="Ändern und löschen dürfen den Termin der Ersteller, alle Teilnehmer und Admins. Wer nur zuschaut, sieht den Termin, kann ihn aber nicht verändern. Entfernst du einen Teilnehmer, verschwindet der Termin aus dessen Kalender."
                />
            </legend>
            {/* Bei vielen Mitarbeitern scrollt nur die Liste, nie der ganze Dialog. p-1 hält Fokus-Ringe sichtbar. */}
            <div data-testid="teilnehmer-liste" className="-m-1 grid max-h-48 grid-cols-2 gap-2 overflow-y-auto p-1">
                {mitarbeiter.map(m => {
                    const an = ausgewaehlt.includes(m.id);
                    return (
                        <label
                            key={m.id}
                            className={cn(
                                'flex cursor-pointer items-center gap-2 rounded-lg border px-3 py-2 text-sm transition-colors',
                                an ? 'border-rose-200 bg-rose-50 text-slate-900' : 'border-slate-200 text-slate-700 hover:bg-slate-50',
                            )}
                        >
                            <input
                                type="checkbox"
                                checked={an}
                                onChange={e => umschalten(m.id, e.target.checked)}
                                className="h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                            />
                            {m.vorname} {m.nachname}
                        </label>
                    );
                })}
            </div>
            <p className="mt-2 text-xs text-slate-500">
                {ausgewaehlt.length > 0 ? `${ausgewaehlt.length} Teilnehmer ausgewählt` : 'Keine Teilnehmer ausgewählt'}
            </p>
        </fieldset>
    );
}
