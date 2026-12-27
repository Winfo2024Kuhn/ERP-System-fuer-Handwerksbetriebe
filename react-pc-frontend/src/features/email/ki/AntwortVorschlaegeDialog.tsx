import { useId, useState } from 'react';
import { AlertTriangle, Check, RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { Label } from '../../../components/ui/label';
import { sanitizeHtml } from '../../../lib/htmlSanitizer';
import { MAX_STICHWORTE, type AntwortVorschlag } from './kiAntworten';

interface Props {
    startStichworte: string;
    laedt: boolean;
    fehler: string | null;
    vorschlaege: AntwortVorschlag[];
    onNeu: (stichworte: string) => void;
    onUebernehmen: (vorschlag: AntwortVorschlag) => void;
    onSchliessen: () => void;
}

const KARTE = 'flex min-w-0 flex-col rounded-lg border border-slate-200 bg-white p-4 shadow-sm';
/** Feste Klassen je Anzahl, damit ein einzelner Vorschlag nicht in einer schmalen Spalte steht. */
const SPALTEN = ['', '', 'md:grid-cols-2', 'md:grid-cols-3'];

function LadeKarten() {
    return (
        <div role="status" className="grid gap-4 md:grid-cols-3">
            <span className="sr-only">Die KI schreibt Vorschläge …</span>
            {[0, 1, 2].map(nr => (
                <div key={nr} aria-hidden="true" className={`${KARTE} gap-3 motion-safe:animate-pulse`}>
                    <div className="h-4 w-1/2 rounded bg-slate-200" />
                    {['w-2/3', 'w-full', 'w-full', 'w-5/6', 'w-1/2'].map((breite, i) => <div key={i} className={`h-3 rounded bg-slate-100 ${breite}`} />)}
                    <div className="mt-6 h-8 w-full rounded bg-slate-100" />
                </div>
            ))}
        </div>
    );
}

function VorschlagKarte({ vorschlag, onUebernehmen }: { vorschlag: AntwortVorschlag; onUebernehmen: () => void }) {
    return (
        <li className={KARTE}>
            <h4 className="mb-2 text-sm font-semibold text-slate-900">{vorschlag.titel}</h4>
            <div
                className="mb-4 flex-1 break-words text-sm text-slate-700 [&_a]:text-rose-700 [&_a]:underline [&_ol]:my-1 [&_ol]:list-decimal [&_ol]:pl-5 [&_p+p]:mt-2 [&_p]:min-h-[1.25em] [&_ul]:my-1 [&_ul]:list-disc [&_ul]:pl-5"
                dangerouslySetInnerHTML={{ __html: sanitizeHtml(vorschlag.body) }}
            />
            <Button variant="outline" size="sm" aria-label={`Übernehmen: ${vorschlag.titel}`} onClick={onUebernehmen} className="w-full">
                <Check aria-hidden="true" className="h-4 w-4" />
                Übernehmen
            </Button>
        </li>
    );
}

/** Fenster mit fertigen Antworten zur Auswahl; mit Stichworten lassen sich neue holen. */
export function AntwortVorschlaegeDialog({ startStichworte, laedt, fehler, vorschlaege, onNeu, onUebernehmen, onSchliessen }: Props) {
    const id = useId();
    const [stichworte, setStichworte] = useState(startStichworte);
    return (
        <Dialog open onOpenChange={offen => { if (!offen) onSchliessen(); }} aria-labelledby={`${id}-titel`} aria-describedby={`${id}-text`} className="w-full max-w-5xl">
            <DialogContent>
                <DialogHeader className="pr-10">
                    <DialogTitle id={`${id}-titel`} className="text-slate-900">Antwort schreiben</DialogTitle>
                    <DialogDescription id={`${id}-text`}>Such dir eine Antwort aus. Du kannst sie danach noch ändern.</DialogDescription>
                </DialogHeader>
                <div className="min-h-0 flex-1 overflow-y-auto">
                    {fehler && !laedt && (
                        <p role="alert" className="mb-4 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700">
                            <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                            {fehler}
                        </p>
                    )}
                    {laedt && <LadeKarten />}
                    {!laedt && vorschlaege.length > 0 && (
                        <ul aria-label="Vorschläge" className={`grid gap-4 ${SPALTEN[vorschlaege.length]}`}>
                            {vorschlaege.map((vorschlag, nr) => (
                                <VorschlagKarte key={nr} vorschlag={vorschlag} onUebernehmen={() => onUebernehmen(vorschlag)} />
                            ))}
                        </ul>
                    )}
                    {!laedt && !fehler && vorschlaege.length === 0 && (
                        <p className="rounded-lg border border-dashed border-slate-300 bg-slate-50 px-4 py-8 text-center text-sm text-slate-600">
                            Die KI hat keinen brauchbaren Vorschlag geliefert. Gib ihr ein paar Stichworte und versuch es noch einmal.
                        </p>
                    )}
                </div>
                <form
                    className="shrink-0 border-t border-slate-200 pt-4"
                    onSubmit={event => { event.preventDefault(); onNeu(stichworte); }}
                >
                    <Label htmlFor={`${id}-stichworte`}>Stichworte (freiwillig)</Label>
                    <div className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-start">
                        <textarea
                            id={`${id}-stichworte`}
                            rows={2}
                            maxLength={MAX_STICHWORTE}
                            value={stichworte}
                            onChange={event => setStichworte(event.target.value)}
                            placeholder="z. B. Dienstag 8 Uhr passt"
                            className="min-w-0 flex-1 resize-none rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 placeholder:text-slate-500 focus:border-rose-500 focus:outline-none focus:ring-2 focus:ring-rose-500/30"
                        />
                        <Button type="submit" variant="secondary" disabled={laedt} className="shrink-0">
                            <RefreshCw aria-hidden="true" className={`h-4 w-4 ${laedt ? 'motion-safe:animate-spin' : ''}`} />
                            Neue Vorschläge
                        </Button>
                    </div>
                </form>
                <DialogFooter>
                    <Button variant="ghost" onClick={onSchliessen}>Abbrechen</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
