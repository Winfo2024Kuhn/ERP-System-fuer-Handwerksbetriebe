import { useId, useState, type ReactNode } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogTitle } from '../../components/ui/dialog';
import { Input } from '../../components/ui/input';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { formatEur } from '../../lib/dezimalZahl';
import type { Beleg } from '../../types';
import { storniereBeleg, verwerfeBeleg, type StornoAntwort } from './belegeApi';

interface GrundProps<T> {
    titel: string;
    platzhalter: string;
    /** Häufige Gründe zum Anklicken. */
    vorschlaege: string[];
    knopf: string;
    ersatzFehler: string;
    senden: (grund: string) => Promise<T>;
    onClose: () => void;
    onFertig: (antwort: T) => void;
    children: ReactNode;
}

/** Rückfrage mit Pflicht-Grund: Er steht dauerhaft im Protokoll, sonst wüsste später niemand, warum. */
function GrundDialog<T>({ titel, platzhalter, vorschlaege, knopf, ersatzFehler, senden, onClose, onFertig, children }: GrundProps<T>) {
    const toast = useToast();
    const id = useId();
    const [grund, setGrund] = useState('');
    const [sendet, setSendet] = useState(false);
    const absenden = () => {
        if (!grund.trim() || sendet) return;
        setSendet(true);
        senden(grund.trim()).then(onFertig, (err: unknown) => { setSendet(false); toast.error(fehlerText(err, ersatzFehler)); });
    };
    return (
        <Dialog open onOpenChange={(offen) => { if (!offen && !sendet) onClose(); }} aria-labelledby={id} className="w-full max-w-md">
            <DialogTitle id={id} className="pr-10 leading-snug text-slate-900">{titel}</DialogTitle>
            <div className="mt-2 text-sm text-slate-700">{children}</div>
            <form noValidate className="mt-4" onSubmit={(e) => { e.preventDefault(); e.stopPropagation(); absenden(); }}>
                <label htmlFor={`${id}-grund`} className="text-sm font-medium text-slate-900">Warum?</label>
                <Input id={`${id}-grund`} value={grund} maxLength={500} autoFocus placeholder={platzhalter} aria-describedby={`${id}-hinweis`} onChange={(e) => setGrund(e.target.value)} className="mt-1.5" />
                <div className="mt-2 flex flex-wrap gap-2">
                    {vorschlaege.map((v) => <Button key={v} type="button" variant="outline" size="sm" className="max-sm:min-h-11" onClick={() => setGrund(v)}>{v}</Button>)}
                </div>
                <p id={`${id}-hinweis`} role="status" className="mt-3 text-sm text-slate-600">{grund.trim() ? 'Der Grund bleibt dauerhaft im Protokoll.' : 'Schreib kurz dazu, warum.'}</p>
                <div className="mt-4 flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
                    <Button type="button" variant="outline" className="max-sm:min-h-11" onClick={onClose} disabled={sendet}>Abbrechen</Button>
                    <Button type="submit" disabled={!grund.trim() || sendet} className="border-red-600 bg-red-600 hover:bg-red-700 max-sm:min-h-11">
                        {sendet && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}{knopf}
                    </Button>
                </div>
            </form>
        </Dialog>
    );
}

/** Nur die Zahlung zu einer Kundenrechnung öffnet sie wieder. Ob sie anders erledigt ist, weiß erst der Server. */
const oeffnetRechnung = (beleg: Beleg) => beleg.ausgangsrechnungId != null && beleg.belegKategorie === 'KASSE_EINNAHME';

export function VerwerfenDialog({ beleg, name, onClose, onVerworfen }: { beleg: Beleg; name?: string | null; onClose: () => void; onVerworfen: () => void }) {
    return (
        <GrundDialog titel="Beleg verwerfen?" platzhalter="z. B. doppelt gescannt" knopf="Beleg verwerfen" ersatzFehler="Der Beleg konnte nicht verworfen werden."
            vorschlaege={['Doppelt gescannt', 'Foto unlesbar', 'Ist privat']} senden={(grund) => verwerfeBeleg(beleg.id, grund)} onClose={onClose} onFertig={onVerworfen}>
            {name && <p className="font-medium text-slate-900">{name}</p>}
            <p>Der Beleg zählt danach nirgends mehr mit. Die Datei bleibt aufgehoben.</p>
            {oeffnetRechnung(beleg) && <p className="mt-2">Die Kundenrechnung dazu ist danach wieder offen, außer sie ist inzwischen anders erledigt.</p>}
        </GrundDialog>
    );
}

export function StornoDialog({ belegId, name, betrag, onClose, onStorniert }: { belegId: number; name?: string | null; betrag: number | null; onClose: () => void; onStorniert: (antwort: StornoAntwort) => void }) {
    return (
        <GrundDialog titel="Buchung stornieren?" platzhalter="z. B. doppelt eingetragen" knopf="Buchung stornieren" ersatzFehler="Die Buchung konnte nicht storniert werden."
            vorschlaege={['Doppelt eingetragen', 'Falscher Betrag', 'Ist privat']} senden={(grund) => storniereBeleg(belegId, grund)} onClose={onClose} onFertig={onStorniert}>
            {name && <p className="font-medium text-slate-900">{name}</p>}
            <p>Das Original bleibt sichtbar. Eine Gegenbuchung{betrag === null ? '' : ` über ${formatEur(Math.abs(betrag))}`} hebt es auf.</p>
        </GrundDialog>
    );
}
