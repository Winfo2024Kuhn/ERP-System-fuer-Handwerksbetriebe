import { useId } from 'react';
import { AlertTriangle, Scissors } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { HintergrundInfo } from '../../components/ui/info-button';
import { zeitraumText } from './buchungZeiten';
import { buchungKurzname } from './buchungProjekt';
import type { Arbeitsgang, Buchung, Projekt } from './kalenderTypen';
import type { Hindernis, Kuerzung, Ueberschneidung } from './ueberschneidungen';

interface Props {
    paare: Ueberschneidung[];
    kuerzung: Kuerzung;
    /** Zwei Einträge würden mit demselben Beginn gespeichert: Das lehnt der Server ab. */
    gleicherBeginn: boolean;
    projekte: Projekt[];
    arbeitsgaenge: Arbeitsgang[];
    onKuerzen: () => void;
    onTrotzdem: () => void;
    onAbbrechen: () => void;
}

/** „07:00–12:15 Musterhaus · Montage“ */
type Beschriften = (buchung: Buchung) => string;

function hindernisText({ art, buchung, durch }: Hindernis, text: Beschriften): string {
    if (art === 'zeitgleich' && durch) return `${text(buchung)} und ${text(durch)} liegen auf genau derselben Zeit. Ändere bei einem der beiden die Uhrzeit oder lösch ihn.`;
    if (art === 'in-pause' && durch) return `${text(buchung)} liegt ganz in der Pause ${zeitraumText(durch)}. Ändere die Uhrzeit oder lösch den Eintrag.`;
    return `${text(buchung)} wird ganz von anderen Einträgen überdeckt. Ändere die Uhrzeit oder lösch den Eintrag.`;
}

/** „a“, „a und b“, „a, b und c“ */
const AUFZAEHLUNG = new Intl.ListFormat('de');

/** Rückfrage vor dem Speichern: Welche Einträge überschneiden sich, und was soll damit passieren? */
export function UeberschneidungDialog({ paare, kuerzung, gleicherBeginn, projekte, arbeitsgaenge, onKuerzen, onTrotzdem, onAbbrechen }: Props) {
    const id = useId();
    const titelId = `${id}-titel`;
    const grundId = `${id}-grund`;
    const trotzdemId = `${id}-trotzdem`;
    const gesperrt = kuerzung.hindernisse.length > 0;
    const text: Beschriften = b => `${zeitraumText(b)} ${buchungKurzname(b, projekte, arbeitsgaenge)}`;

    const eintrag = (b: Buchung) => (
        <p className="flex gap-3 text-sm">
            <span className="w-24 shrink-0 font-medium tabular-nums text-slate-900">{zeitraumText(b)}</span>{' '}
            <span className="min-w-0 break-words text-slate-700">{buchungKurzname(b, projekte, arbeitsgaenge)}</span>
        </p>
    );

    return (
        <Dialog open onOpenChange={offen => { if (!offen) onAbbrechen(); }} aria-labelledby={titelId} className="w-full max-w-3xl">
            <DialogContent>
                <DialogHeader className="pr-10">
                    <DialogTitle id={titelId}>Buchungen überschneiden sich</DialogTitle>
                    <DialogDescription>Diese Zeiten sind doppelt gebucht. Noch ist nichts gespeichert.</DialogDescription>
                </DialogHeader>

                <div className="-mx-1 min-h-0 flex-1 space-y-5 overflow-y-auto px-1">
                    <ul aria-label="Überschneidungen" className="space-y-2">
                        {paare.map(({ frueher, spaeter, minuten }) => (
                            <li key={`${frueher.id}-${spaeter.id}`} className="flex items-center gap-4 rounded-lg border border-slate-200 bg-slate-50 px-4 py-3">
                                <div className="min-w-0 flex-1 space-y-1">
                                    {eintrag(frueher)}
                                    {eintrag(spaeter)}
                                </div>
                                <span className="inline-flex shrink-0 items-center gap-1 rounded bg-amber-100 px-2 py-1 text-xs font-medium tabular-nums text-amber-900">
                                    <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
                                    {minuten} Min. doppelt
                                </span>
                            </li>
                        ))}
                    </ul>

                    <section>
                        <div className="flex items-center gap-1">
                            <h4 className="text-sm font-semibold text-slate-900">{gesperrt ? 'Kürzen geht hier nicht automatisch' : 'So wird gekürzt'}</h4>
                            <HintergrundInfo
                                titel="Passend kürzen"
                                hintergrund="Beim Kürzen passt das Programm die Uhrzeiten so an, dass jede Minute nur einmal gebucht ist. Überschneiden sich Arbeit und Pause, bleibt die Pause, wie sie ist. Liegt ein Eintrag mitten in einem anderen, wird der längere geteilt."
                                wirkung="Doppelt gebuchte Zeit zählt doppelt in die Stunden. Nach dem Kürzen stimmt die Summe wieder. Jede Änderung steht im Verlauf der Buchung."
                            />
                        </div>
                        {gesperrt ? (
                            <ul id={grundId} className="mt-2 space-y-2 rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
                                {kuerzung.hindernisse.map(h => <li key={h.buchung.id}>{hindernisText(h, text)}</li>)}
                            </ul>
                        ) : (
                            <ul aria-label="Nach dem Kürzen" className="mt-2 space-y-2">
                                {kuerzung.zeilen.map(({ vorher, teile }) => (
                                    <li key={vorher.id} className="text-sm">
                                        <p className="tabular-nums text-slate-900">
                                            {zeitraumText(vorher)} wird <span className="font-semibold">{AUFZAEHLUNG.format(teile.map(zeitraumText))}</span>
                                        </p>
                                        <p className="break-words text-slate-500">{buchungKurzname(vorher, projekte, arbeitsgaenge)}</p>
                                    </li>
                                ))}
                            </ul>
                        )}
                    </section>
                </div>

                <p id={trotzdemId} className="shrink-0 text-sm text-slate-600">
                    {gleicherBeginn
                        ? '„Trotzdem speichern“ geht hier nicht: Zwei Einträge können nicht zur gleichen Zeit beginnen.'
                        : 'Bei „Trotzdem speichern“ zählt die doppelte Zeit doppelt in die Stunden.'}
                </p>
                <DialogFooter>
                    <Button variant="secondary" onClick={onAbbrechen} autoFocus={gesperrt}>Abbrechen</Button>
                    <Button variant="outline" onClick={onTrotzdem} disabled={gleicherBeginn} aria-describedby={trotzdemId}>Trotzdem speichern</Button>
                    <Button onClick={onKuerzen} disabled={gesperrt} autoFocus={!gesperrt} aria-describedby={gesperrt ? grundId : undefined}>
                        <Scissors className="h-4 w-4" aria-hidden="true" />
                        Kürzen und speichern
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
