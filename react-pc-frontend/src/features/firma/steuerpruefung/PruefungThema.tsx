import { CheckCircle2, Loader2, ShieldCheck, XCircle } from 'lucide-react';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { cn } from '../../../lib/utils';
import type { Manipulationspruefung, PruefBericht } from './useManipulationspruefung';

/** Thema „Auf Manipulation prüfen“: rechnet die Hash-Kette aller mitgeschriebenen Aktionen nach. */
export function PruefungThema({ pruefung }: { pruefung: Manipulationspruefung }) {
    const { bericht, prueft, pruefen } = pruefung;
    return (
        <ThemenKarte
            titel="Auf Manipulation prüfen"
            info={(
                <HintergrundInfo
                    titel="Auf Manipulation prüfen"
                    hintergrund="Jede mitgeschriebene Aktion trägt eine Prüfsumme, in der auch die Aktion davor steckt (Hash-Kette). Die Prüfung rechnet alle nach, seit Inbetriebnahme."
                    wirkung="Wurde am Protokoll oder an den Buchungen etwas verändert, reißt die Kette an dieser Stelle und der Bericht nennt das Dokument. Die Prüfung selbst ändert nichts."
                />
            )}
            satz="Prüft, ob jemand das Protokoll oder die Buchungen nachträglich verändert hat."
            aktion={(
                <Button onClick={() => void pruefen()} disabled={prueft}>
                    {prueft ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <ShieldCheck aria-hidden="true" className="h-4 w-4" />}
                    Jetzt prüfen
                </Button>
            )}
        >
            {bericht
                ? <Bericht bericht={bericht} />
                : <p role="status" className="rounded-lg border border-dashed border-slate-200 bg-slate-50 px-4 py-8 text-center text-sm text-slate-600">{prueft ? 'Einträge werden geprüft …' : 'Auf dieser Seite noch nicht geprüft.'}</p>}
        </ThemenKarte>
    );
}

function Bericht({ bericht }: { bericht: PruefBericht }) {
    const { intakt } = bericht;
    const Symbol = intakt ? CheckCircle2 : XCircle;
    return (
        <div role="status" className={cn('flex items-start gap-3 rounded-lg border p-4', intakt ? 'border-emerald-200 bg-emerald-50 text-emerald-900' : 'border-red-200 bg-red-50 text-red-900')}>
            <Symbol aria-hidden="true" className={cn('mt-0.5 h-5 w-5 shrink-0', intakt ? 'text-emerald-600' : 'text-red-600')} />
            <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold">
                    {intakt ? `Nichts verändert: ${bericht.gesamtAnzahl.toLocaleString('de-DE')} Einträge geprüft` : 'Die Kette ist unterbrochen: Jemand hat Daten verändert'}
                </p>
                {intakt && bericht.letzterEntryHash && (
                    <p className="mt-1 text-xs">
                        Letzte Prüfsumme (Hash-Kette, Eintrag {bericht.letzterChainIndex}): <span className="break-all font-mono">{bericht.letzterEntryHash}</span>
                    </p>
                )}
                {!intakt && bericht.fehler.length > 0 && (
                    <ul className="mt-2 space-y-1 text-sm">
                        {bericht.fehler.map(f => (
                            <li key={`${f.auditId}-${f.typ}`}>
                                <strong className="[overflow-wrap:anywhere]">{f.dokumentNummer}</strong> (Eintrag {f.chainIndex ?? '–'}): {f.beschreibung}
                            </li>
                        ))}
                    </ul>
                )}
            </div>
        </div>
    );
}
