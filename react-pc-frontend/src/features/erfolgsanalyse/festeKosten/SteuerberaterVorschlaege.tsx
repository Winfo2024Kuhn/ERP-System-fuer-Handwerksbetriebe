import { useId } from 'react';
import { AlertTriangle, Loader2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { formatEur } from '../../../lib/dezimalZahl';
import { monatsName } from '../../../lib/datum';
import type { FesteKostenVorschlag, VorschlaegeAntwort } from './festeKostenTypen';

interface Props {
    antwort: VorschlaegeAntwort | null;
    onUebernehmen: (vorschlag: FesteKostenVorschlag, jahr: number) => void;
    uebernimmtGerade: (kontonummer: string) => boolean;
}

/**
 * „Vorschläge von deinem Steuerberater“: Konten aus seiner neuesten Auswertung, die noch
 * nicht als feste Kosten eingetragen sind. Ohne Vorschläge bleibt der Bereich weg.
 */
export function SteuerberaterVorschlaege({ antwort, onUebernehmen, uebernimmtGerade }: Props) {
    const titelId = useId();
    const quelle = antwort?.quelle;
    if (!quelle || !antwort.vorschlaege.length) return null;
    const bisMonat = monatsName(quelle.bisMonat);

    return (
        <section aria-labelledby={titelId} className="rounded-lg border border-slate-200 bg-slate-50 p-3">
            <h4 id={titelId} className="text-sm font-semibold text-slate-900">
                Vorschläge von deinem Steuerberater
                <span className="font-normal text-slate-600"> (Auswertung bis {bisMonat} {quelle.jahr})</span>
            </h4>
            <ul className="mt-2 divide-y divide-slate-200">
                {antwort.vorschlaege.map((v) => {
                    const laeuft = uebernimmtGerade(v.kontonummer);
                    return (
                        <li key={v.kontonummer} aria-label={v.bezeichnung} className="flex flex-wrap items-center gap-x-3 gap-y-1 py-2">
                            <div className="min-w-0 flex-1">
                                <p className="text-sm font-medium text-slate-900">{v.bezeichnung}</p>
                                <p className="text-sm tabular-nums text-slate-600">
                                    bis {bisMonat}: {formatEur(v.betragBisher)} → ca. {formatEur(v.betragJeMonat)} im Monat
                                </p>
                                {v.meistMitRechnung && (
                                    <p className="mt-1 flex items-center gap-1.5 text-xs text-amber-800">
                                        <AlertTriangle className="h-3.5 w-3.5 shrink-0 text-amber-600" aria-hidden />
                                        Kommt meist als Rechnung oder Kassenbon. Nur speichern, wenn beides nicht im Programm ist.
                                    </p>
                                )}
                            </div>
                            <Button type="button" variant="outline" size="sm" disabled={laeuft} aria-busy={laeuft || undefined} onClick={() => onUebernehmen(v, quelle.jahr)}>
                                {laeuft && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden />}
                                Speichern
                            </Button>
                        </li>
                    );
                })}
            </ul>
        </section>
    );
}
