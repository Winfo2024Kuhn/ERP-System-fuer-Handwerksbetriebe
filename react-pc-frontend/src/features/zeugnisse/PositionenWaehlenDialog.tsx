import { useId, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogEbene, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { SuchFeld } from '../../components/ui/such-feld';
import { useToast } from '../../components/ui/toast';
import { useNachladeListe } from '../../hooks/useNachladeListe';
import { ListenStand } from './ListenStand';
import { ladePositionen, SUCHE_BIS } from './zeugnisApi';
import { angabenText, positionText } from './zeugnisTexte';
import type { PositionRef, Zeile } from './zeugnisTypen';

/** „Dokument bearbeiten“ liegt mit z-50 fest über der Seite, dieser Dialog muss darüber liegen. */
const UEBER_DOKUMENT_Z_INDEX = 50;
/** So viele Positionen nimmt der Server je Zeile an. */
const MAX_POSITIONEN = 50;

interface Props {
    zeile: Zeile;
    speichert: boolean;
    onSpeichern: (positionIds: number[]) => void;
    onSchliessen: () => void;
}

/** Eine oder mehrere Positionen der Lieferung für eine Zeugnis-Zeile suchen; passende stehen oben. */
export function PositionenWaehlenDialog({ zeile, speichert, onSpeichern, onSchliessen }: Props) {
    const id = useId();
    const toast = useToast();
    const [suche, setSuche] = useState('');
    const [gewaehlt, setGewaehlt] = useState<PositionRef[]>(zeile.zuordnung.positionen);
    const liste = useNachladeListe(`${zeile.id}|${suche}`, (seite, signal) => ladePositionen(zeile.id, suche, seite, signal), toast.error, p => p.positionId);

    const ids = new Set(gewaehlt.map(p => p.positionId));
    const schalte = (position: PositionRef, an: boolean) =>
        setGewaehlt(alt => (an ? [...alt, position] : alt.filter(p => p.positionId !== position.positionId)));
    // Schon gewählte, die gerade nicht in der Trefferliste stehen, bleiben oben sichtbar und abwählbar.
    const sichtbar = new Set(liste.eintraege.map(p => p.positionId));
    const nichtInListe = gewaehlt.filter(p => !sichtbar.has(p.positionId));
    const grund = gewaehlt.length === 0 ? 'Wähl mindestens eine Position.'
        : gewaehlt.length > MAX_POSITIONEN ? `Höchstens ${MAX_POSITIONEN} Positionen auf einmal.` : null;

    return (
        <DialogEbene ueberZIndex={UEBER_DOKUMENT_Z_INDEX}>
            <Dialog open onOpenChange={offen => { if (!offen && !speichert) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-2xl">
                <DialogContent>
                    <DialogHeader className="pr-8">
                        <DialogTitle id={`${id}-titel`}>Position auswählen</DialogTitle>
                        <DialogDescription>{[zeile.bezeichnung, angabenText(zeile)].filter(Boolean).join(' · ')}</DialogDescription>
                    </DialogHeader>
                    <SuchFeld wert={suche} onSuche={setSuche} beschriftung="Positionen suchen" platzhalter="Bezeichnung, Artikelnummer, Charge …" maxLaenge={SUCHE_BIS} />
                    {/* -m-1 p-1: Fokus-Ringe am Scrollrand nicht abschneiden */}
                    <div className="-m-1 min-h-48 flex-1 space-y-3 overflow-y-auto p-1">
                        {!liste.laedt && nichtInListe.length > 0 && <PositionsListe name="Schon ausgewählt" positionen={nichtInListe} gewaehlt={ids} onSchalte={schalte} />}
                        <ListenStand liste={liste} leer={<p className="py-6 text-center text-sm text-slate-500">
                            {suche.trim() ? 'Keine Position gefunden.' : 'Zu diesem Zeugnis gibt es noch keinen Lieferschein und keine Rechnung mit Positionen.'}
                        </p>}>
                            <PositionsListe name="Positionen" positionen={liste.eintraege} gewaehlt={ids} onSchalte={schalte} />
                        </ListenStand>
                    </div>
                    <DialogFooter className="items-center gap-2">
                        <p aria-live="polite" className="text-sm tabular-nums text-slate-600 sm:mr-auto">{gewaehlt.length} ausgewählt</p>
                        <Button type="button" variant="outline" onClick={onSchliessen} disabled={speichert}>Abbrechen</Button>
                        <Button type="button" onClick={() => onSpeichern(gewaehlt.map(p => p.positionId))} disabled={!!grund || speichert} title={grund ?? undefined}>
                            {speichert && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}
                            Speichern
                        </Button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>
        </DialogEbene>
    );
}

interface PositionsListeProps {
    name: string;
    positionen: PositionRef[];
    gewaehlt: ReadonlySet<number>;
    onSchalte: (position: PositionRef, an: boolean) => void;
}

function PositionsListe({ name, positionen, gewaehlt, onSchalte }: PositionsListeProps) {
    return (
        <ul aria-label={name} className="divide-y divide-slate-100 rounded-lg border border-slate-200 text-sm">
            {positionen.map(p => (
                <li key={p.positionId}>
                    <label className="flex cursor-pointer items-start gap-3 px-3 py-2 hover:bg-slate-50">
                        <input type="checkbox" checked={gewaehlt.has(p.positionId)} onChange={e => onSchalte(p, e.target.checked)} aria-label={positionText(p)}
                            className="mt-0.5 h-4 w-4 shrink-0 accent-rose-600" />
                        <span className="min-w-0 break-words">
                            <span className="text-slate-900">{positionText(p)}</span>
                            <span className="block text-slate-500">{[p.artikelnummer && `Art.-Nr. ${p.artikelnummer}`, angabenText(p)].filter(Boolean).join(' · ')}</span>
                        </span>
                    </label>
                </li>
            ))}
        </ul>
    );
}
