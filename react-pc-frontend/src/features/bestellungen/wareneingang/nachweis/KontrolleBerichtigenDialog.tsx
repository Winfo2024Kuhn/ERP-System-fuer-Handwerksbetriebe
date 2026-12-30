import { useId, useState } from 'react';
import { AlertTriangle, Loader2 } from 'lucide-react';
import { Button } from '../../../../components/ui/button';
import { useConfirm } from '../../../../components/ui/confirm-dialog';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../../components/ui/dialog';
import { Textarea } from '../../../../components/ui/textarea';
import { berichtigungsFolge, geaenderte, konflikte, MAX_TEXT, ohneFeld, pruefe, setzeFeld, wirksam, type Beruehrt, type Eingaben } from '../berichtigung';
import { teilePositionen } from '../ergebnis';
import { lieferscheinName } from '../stand';
import type { Nachweis } from '../wareneingangTypen';
import { BerichtigenZeile } from './BerichtigenZeile';
import type { Berichtigung, Speichern } from './useNachweis';

interface Props {
    nachweis: Nachweis;
    /** Der Stand wird gerade neu geholt, weil jemand anders schneller war. */
    laedt: boolean;
    onSpeichern: Speichern<Berichtigung>;
    onSchliessen: () => void;
}

/** Hat sich die Werkstatt vertan, ändert das Büro hier Menge, Mangel oder Bemerkung. Ohne Grund geht es nicht. */
export function KontrolleBerichtigenDialog({ nachweis, laedt, onSpeichern, onSchliessen }: Props) {
    const id = useId();
    const confirm = useConfirm();
    const [eingaben, setEingaben] = useState<Eingaben>({});
    const [grund, setGrund] = useState('');
    const [versucht, setVersucht] = useState(false);
    const [fehler, setFehler] = useState<string | null>(null);
    const [speichert, setSpeichert] = useState(false);

    const { auffaellig, passend } = teilePositionen(nachweis.positionen);
    const zeilen = [...auffaellig, ...passend].flatMap(p => (p.id === null ? [] : [{ id: p.id, p, eingabe: wirksam(p, eingaben[p.id]) }]));
    const aenderungen = geaenderte(nachweis.positionen, eingaben);
    const feldFehler = zeilen.some(z => Object.keys(pruefe(z.eingabe)).length > 0);
    const doppelt = konflikte(nachweis.positionen, eingaben);
    const aendere = (positionId: number, neu: (bisher: Beruehrt) => Beruehrt) => setEingaben(alle => ({ ...alle, [positionId]: neu(alle[positionId] ?? {}) }));
    const grundFehlt = versucht && !grund.trim();
    const folge = berichtigungsFolge(nachweis.positionen, eingaben, nachweis.lieferung.stand === 'REKLAMATION_OFFEN', nachweis.nurTeil);

    const schliessen = async () => {
        if (speichert) return;
        const geaendert = aenderungen.length > 0 || grund.trim() !== '' || feldFehler;
        if (geaendert && !await confirm({
            title: 'Änderungen verwerfen?', message: 'Deine Berichtigung ist noch nicht gespeichert.',
            confirmLabel: 'Verwerfen', cancelLabel: 'Weiter bearbeiten', variant: 'warning', standardFokus: 'abbrechen',
        })) return;
        onSchliessen();
    };

    const speichern = async () => {
        if (speichert || laedt) return;
        setVersucht(true);
        setFehler(null);
        if (feldFehler) {
            // Erst nach dem Rendern tragen die Felder ihre Fehlermarkierung
            requestAnimationFrame(() => document.getElementById(`${id}-form`)?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus());
            return;
        }
        if (aenderungen.length === 0) { setFehler('Du hast noch nichts geändert.'); return; }
        if (!grund.trim()) { document.getElementById(`${id}-grund`)?.focus(); return; }
        setSpeichert(true);
        const problem = await onSpeichern({ grund: grund.trim(), positionen: aenderungen });
        setSpeichert(false);
        if (problem) setFehler(problem);
        else onSchliessen();
    };

    return (
        <Dialog open onOpenChange={auf => { if (!auf) void schliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-5xl">
            <DialogContent>
                <DialogHeader className="pr-8">
                    <DialogTitle id={`${id}-titel`}>Kontrolle berichtigen</DialogTitle>
                    <DialogDescription>{lieferscheinName(nachweis.lieferung)} · Ändere nur, was die Werkstatt falsch eingetragen hat.</DialogDescription>
                </DialogHeader>
                <form id={`${id}-form`} noValidate className="flex min-h-0 flex-1 flex-col gap-4" onSubmit={e => { e.preventDefault(); void speichern(); }}>
                    <div className="min-h-0 flex-1 overflow-auto rounded-lg border border-slate-200">
                        <table aria-label="Positionen berichtigen" className="w-full table-fixed text-sm text-slate-700">
                            <colgroup><col /><col className="w-48" /><col className="w-44" /><col className="w-72" /></colgroup>
                            <thead className="sticky top-0 z-10 bg-slate-50 text-left text-slate-600">
                                <tr>
                                    <th scope="col" className="px-4 py-2 font-medium">Position</th>
                                    <th scope="col" className="px-2 py-2 font-medium">Angekommen</th>
                                    <th scope="col" className="px-2 py-2 font-medium">Mangel</th>
                                    <th scope="col" className="py-2 pl-2 pr-4 font-medium">Bemerkung</th>
                                </tr>
                            </thead>
                            <tbody>
                                {zeilen.map(z => (
                                    <BerichtigenZeile key={z.id} position={z.p} eingabe={z.eingabe} fehler={versucht ? pruefe(z.eingabe) : {}} gesperrt={speichert}
                                        onFeld={(feld, wert) => { aendere(z.id, bisher => setzeFeld(z.p, bisher, feld, wert)); setFehler(null); }} />
                                ))}
                            </tbody>
                        </table>
                    </div>
                    <div>
                        <label htmlFor={`${id}-grund`} className="mb-1 block text-sm font-medium text-slate-700">Warum berichtigst du?</label>
                        <Textarea id={`${id}-grund`} maxLength={MAX_TEXT} value={grund} disabled={speichert} required aria-invalid={grundFehlt} aria-describedby={`${id}-grund-hinweis`}
                            onChange={e => setGrund(e.target.value)} placeholder="z. B. falsch gezählt" />
                        <p id={`${id}-grund-hinweis`} className={grundFehlt ? 'text-sm text-red-700' : 'text-sm text-slate-500'}>
                            {grundFehlt ? 'Schreib kurz dazu, warum.' : 'Der Grund steht danach mit deinem Namen im Verlauf.'}
                        </p>
                    </div>
                    {folge && <p role="status" className="rounded-lg bg-slate-50 px-4 py-3 text-sm text-slate-900">{folge}</p>}
                    {doppelt.length > 0 && (
                        <div className="max-h-40 shrink-0 overflow-y-auto rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-slate-900">
                            <p role="status" className="flex items-center gap-2 font-medium"><AlertTriangle aria-hidden="true" className="h-4 w-4 shrink-0 text-amber-600" />Jemand anders hat dasselbe geändert. Beim Speichern gilt deine Eingabe.</p>
                            <ul className="mt-2 space-y-2">
                                {doppelt.map(k => (
                                    <li key={`${k.id}-${k.feld}`} className="flex items-center justify-between gap-4">
                                        <span className="min-w-0 [overflow-wrap:anywhere]">{k.text}</span>
                                        <Button type="button" size="sm" variant="outline" disabled={speichert} className="shrink-0" onClick={() => aendere(k.id, bisher => ohneFeld(bisher, k.feld))}>Neuen Wert übernehmen</Button>
                                    </li>
                                ))}
                            </ul>
                        </div>
                    )}
                    {fehler && <p role="alert" className="text-sm text-red-700">{fehler}</p>}
                </form>
                <DialogFooter className="gap-2">
                    <Button type="button" variant="outline" disabled={speichert} onClick={() => void schliessen()}>Abbrechen</Button>
                    <Button type="submit" form={`${id}-form`} disabled={speichert || laedt}>
                        {(speichert || laedt) && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />}
                        {speichert ? 'Speichert …' : laedt ? 'Neuer Stand wird geladen …' : 'Speichern'}
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
