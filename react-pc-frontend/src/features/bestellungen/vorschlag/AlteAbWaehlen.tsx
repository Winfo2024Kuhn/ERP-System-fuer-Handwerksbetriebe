import { useId, useLayoutEffect, useRef, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { SuchFeld } from '../../../components/ui/such-feld';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { formatDatum } from '../../../lib/datum';
import { cn } from '../../../lib/utils';
import { belegBetrag } from '../belegAngaben';
import type { KetteDokument } from '../ketteTypen';
import { holeFassungsKandidaten, type FassungsKandidat } from './vorschlaegeApi';
import { belegKurz } from './vorschlagTexte';

/** Länger ist keine Belegnummer. */
const SUCHE_MAX = 100;

interface Props {
    neu: KetteDokument;
    gewaehlt: KetteDokument | null;
    onWaehlen: (alt: KetteDokument | null) => void;
    /** Eine neue Zahl lädt die Liste frisch, die Suche bleibt stehen. */
    stand: number;
    /** Solange gespeichert wird, bleibt die Auswahl, wie sie ist. */
    gesperrt: boolean;
}

/** Ältere ABs desselben Lieferanten, seitenweise, mit Suche nach der Nummer. */
export function AlteAbWaehlen({ neu, gewaehlt, onWaehlen, stand, gesperrt }: Props) {
    const toast = useToast();
    const gruppe = useId();
    const [suche, setSuche] = useState('');
    const begriff = suche.trim();
    const liste = useNachladeListe(`${neu.id}|${stand}|${begriff}`, (seite, signal) => holeFassungsKandidaten(neu.id, begriff, seite, signal), toast.error, k => k.dokument.id);
    // Das Suchfeld meldet sich verzögert, vielleicht erst nach dem Klick auf „Speichern“
    const gesperrtRef = useRef(gesperrt);
    useLayoutEffect(() => { gesperrtRef.current = gesperrt; });
    const suchen = (neueSuche: string) => {
        setSuche(neueSuche);
        if (!gesperrtRef.current) onWaehlen(null);
    };
    return (
        <>
            <div className="space-y-2 border-b border-slate-200 p-3">
                <p className="text-sm font-medium text-slate-900">Welche AB ist überholt?</p>
                <SuchFeld wert={suche} onSuche={suchen} beschriftung="Auftragsbestätigung suchen" platzhalter="Nummer der alten AB" maxLaenge={SUCHE_MAX} />
            </div>
            <div className="min-h-0 flex-1 space-y-3 overflow-y-auto p-3" aria-busy={liste.laedt}>
                {liste.laedt && liste.eintraege.length === 0 && (
                    <div role="status" aria-label="Auftragsbestätigungen werden geladen" className="space-y-2 motion-safe:animate-pulse">
                        {[0, 1, 2, 3].map(i => <div key={i} className="h-20 rounded-lg bg-slate-100" />)}
                    </div>
                )}
                {liste.fehler && liste.eintraege.length === 0 && (
                    <div className="flex flex-col items-center gap-3 py-10 text-center text-sm text-slate-700">
                        <p>{liste.fehler}</p>
                        <Button size="sm" variant="outline" onClick={liste.neuLaden}><RefreshCw className="h-4 w-4" aria-hidden="true" />Neu laden</Button>
                    </div>
                )}
                {!liste.laedt && !liste.fehler && liste.eintraege.length === 0 && (
                    <p className="break-words py-10 text-center text-sm text-slate-600">
                        {begriff ? `Keine Auftragsbestätigung mit „${begriff}“ gefunden.` : 'Von diesem Lieferanten gibt es keine andere Auftragsbestätigung.'}
                    </p>
                )}
                {liste.eintraege.length > 0 && (
                    <>
                        <ul className="space-y-2" aria-label="Ältere Auftragsbestätigungen">
                            {liste.eintraege.map(kandidat => (
                                <Zeile key={kandidat.dokument.id} gruppe={gruppe} neu={neu} kandidat={kandidat}
                                    gewaehlt={gewaehlt?.id === kandidat.dokument.id} onWaehlen={() => onWaehlen(kandidat.dokument)} />
                            ))}
                        </ul>
                        <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
                    </>
                )}
            </div>
        </>
    );
}

interface ZeileProps {
    gruppe: string;
    neu: KetteDokument;
    kandidat: FassungsKandidat;
    gewaehlt: boolean;
    onWaehlen: () => void;
}

/** Die ganze Zeile wählt aus. Die Unterschiede beschreiben die neue AB, nicht die in dieser Zeile. */
function Zeile({ gruppe, neu, kandidat: { dokument, unterschiede }, gewaehlt, onWaehlen }: ZeileProps) {
    const id = `${gruppe}-${dokument.id}`;
    return (
        <li>
            <label className={cn(
                'flex cursor-pointer items-start gap-3 rounded-lg border p-3 text-sm leading-5 transition-colors has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-rose-500 has-[:disabled]:cursor-not-allowed has-[:disabled]:opacity-60',
                gewaehlt ? 'border-rose-400 bg-rose-50' : 'border-slate-200 bg-white hover:bg-slate-50',
            )}>
                <input type="radio" name={gruppe} checked={gewaehlt} onChange={onWaehlen} aria-labelledby={`${id}-nummer`} aria-describedby={`${id}-angaben`}
                    className="mt-0.5 h-4 w-4 shrink-0 accent-rose-600 focus-visible:outline-none" />
                <span className="min-w-0 flex-1">
                    <span id={`${id}-nummer`} className="block break-words font-semibold text-slate-900">{belegKurz(dokument)}</span>
                    <span id={`${id}-angaben`} className="block">
                        <span className="flex flex-wrap justify-between gap-x-3 tabular-nums text-slate-600">
                            <span>{formatDatum(dokument.dokumentDatum) || 'Ohne Datum'}</span>
                            <span className="font-medium">{belegBetrag(dokument)}</span>
                        </span>
                        {unterschiede.length > 0 && <span className="mt-1 block break-words text-[13px] text-slate-600">In {belegKurz(neu)}: {unterschiede.join(', ')}</span>}
                    </span>
                </span>
            </label>
        </li>
    );
}
