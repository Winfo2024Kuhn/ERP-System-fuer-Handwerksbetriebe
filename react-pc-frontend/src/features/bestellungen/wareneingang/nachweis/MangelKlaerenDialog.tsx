import { useId, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { AuswahlKarten, type AuswahlKartenOption } from '../../../../components/ui/auswahl-karten';
import { Button } from '../../../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../../components/ui/dialog';
import { Textarea } from '../../../../components/ui/textarea';
import { MAX_TEXT } from '../berichtigung';
import { ergebnisSatz, gutschriftHinweis, rechnungsFolge } from '../ergebnis';
import type { KlaerungErgebnis, Nachweis } from '../wareneingangTypen';
import type { Klaerung, Speichern } from './useNachweis';

const MOEGLICHKEITEN: AuswahlKartenOption<KlaerungErgebnis>[] = [
    { wert: 'NACHGELIEFERT', titel: 'Nachgeliefert', text: 'Die fehlende oder richtige Ware ist inzwischen da.' },
    { wert: 'GUTSCHRIFT', titel: 'Gutschrift', text: 'Es kommt nichts mehr. Der Lieferant schreibt den Betrag gut.' },
    { wert: 'SO_BEHALTEN', titel: 'So behalten', text: 'Du nimmst die Ware, wie sie ist.' },
];

interface Props {
    nachweis: Nachweis;
    onSpeichern: Speichern<Klaerung>;
    onSchliessen: () => void;
}

/** Wie ist der Mangel ausgegangen? Sagt vor dem Speichern, was danach passiert. */
export function MangelKlaerenDialog({ nachweis, onSpeichern, onSchliessen }: Props) {
    const id = useId();
    const [ergebnis, setErgebnis] = useState<KlaerungErgebnis | null>(null);
    const [bemerkung, setBemerkung] = useState('');
    const [fehler, setFehler] = useState<string | null>(null);
    const [speichert, setSpeichert] = useState(false);
    const abziehen = ergebnis === 'GUTSCHRIFT' ? gutschriftHinweis(nachweis.dokumente) : null;
    const schliessen = () => { if (!speichert) onSchliessen(); };

    const speichern = async () => {
        if (speichert) return;
        if (!ergebnis) {
            setFehler('Wähl aus, wie der Mangel ausgegangen ist.');
            document.getElementById(`${id}-form`)?.querySelector('input')?.focus();
            return;
        }
        setFehler(null);
        setSpeichert(true);
        const problem = await onSpeichern({ ergebnis, bemerkung: bemerkung.trim() || null });
        setSpeichert(false);
        if (problem) setFehler(problem);
        else onSchliessen();
    };

    return (
        <Dialog open onOpenChange={auf => { if (!auf) schliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-lg">
            <DialogContent>
                <DialogHeader className="pr-8">
                    <DialogTitle id={`${id}-titel`}>Mangel klären</DialogTitle>
                    <DialogDescription className="[overflow-wrap:anywhere]">{ergebnisSatz(nachweis)}</DialogDescription>
                </DialogHeader>
                <form id={`${id}-form`} noValidate className="-mx-1 min-h-0 space-y-4 overflow-y-auto px-1 pb-1" onSubmit={e => { e.preventDefault(); void speichern(); }}>
                    <div className="space-y-2">
                        <p className="text-sm font-medium text-slate-700">Wie ist es ausgegangen?</p>
                        <AuswahlKarten beschriftung="Wie ist es ausgegangen?" optionen={MOEGLICHKEITEN} wert={ergebnis} untereinander disabled={speichert}
                            onChange={wert => { setErgebnis(wert); setFehler(null); }} />
                    </div>
                    <div>
                        <label htmlFor={`${id}-bemerkung`} className="mb-1 block text-sm font-medium text-slate-700">Bemerkung (freiwillig)</label>
                        <Textarea id={`${id}-bemerkung`} maxLength={MAX_TEXT} value={bemerkung} disabled={speichert} onChange={e => setBemerkung(e.target.value)}
                            placeholder="z. B. am Telefon mit dem Lieferanten geklärt" />
                    </div>
                    <div className="rounded-lg bg-slate-50 px-4 py-3 text-sm text-slate-700">
                        <p className="font-medium text-slate-900">Das passiert beim Speichern</p>
                        <ul aria-live="polite" className="mt-1 list-disc space-y-1 pl-5">
                            {rechnungsFolge(nachweis.dokumente).danach.map(satz => <li key={satz}>{satz}</li>)}
                            {abziehen && <li>{abziehen}</li>}
                            <li>Die Reklamation wird abgeschlossen. An den Lieferanten geht nichts raus.</li>
                        </ul>
                    </div>
                    {fehler && <p role="alert" className="text-sm text-red-700">{fehler}</p>}
                </form>
                <DialogFooter className="gap-2">
                    <Button type="button" variant="outline" disabled={speichert} onClick={schliessen}>Abbrechen</Button>
                    <Button type="submit" form={`${id}-form`} disabled={speichert}>
                        {speichert && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />}
                        {speichert ? 'Speichert …' : 'Speichern'}
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
