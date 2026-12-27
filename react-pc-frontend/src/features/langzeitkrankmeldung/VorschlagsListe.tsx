import { Stethoscope } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { formatDatum } from '../../lib/datum';
import { vornameNachname } from './ablauf';
import type { Vorschlag } from './useVorschlaege';

/** Wer seit vier Wochen krank ist und noch keine lange Krankheit hat. Der Knopf öffnet das ausgefüllte Formular. */
export function VorschlagsListe({ vorschlaege, onEintragen }: { vorschlaege: Vorschlag[]; onEintragen: (vorschlag: Vorschlag) => void }) {
    if (vorschlaege.length === 0) return null;
    return (
        <section aria-label="Schon lange krank" className="mb-6 rounded-lg border border-amber-200 bg-amber-50 p-4">
            <h2 className="text-sm font-semibold text-amber-900">Schon lange krank, aber noch nicht eingetragen</h2>
            <ul className="mt-2 flex flex-col gap-3">
                {vorschlaege.map((vorschlag) => {
                    const name = vornameNachname(vorschlag.mitarbeiterName);
                    return (
                        <li key={vorschlag.mitarbeiterId} className="flex flex-col gap-2 md:flex-row md:items-center md:justify-between">
                            <span className="flex min-w-0 items-start gap-2 text-sm text-amber-900">
                                <Stethoscope aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" />
                                <span className="min-w-0 [overflow-wrap:anywhere]">{`${name} ist seit ${formatDatum(vorschlag.beginn)} krank (${vorschlag.tage.toLocaleString('de-DE')} Tage).`}</span>
                            </span>
                            <Button size="sm" variant="outline" aria-label={`Neue lange Krankheit für ${name}`} onClick={() => onEintragen(vorschlag)}>
                                Neue lange Krankheit
                            </Button>
                        </li>
                    );
                })}
            </ul>
        </section>
    );
}
