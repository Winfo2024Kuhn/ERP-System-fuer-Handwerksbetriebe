import { useId, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '../ui/button';
import { DatePicker } from '../ui/datepicker';
import { DecimalInput } from '../ui/decimal-input';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../ui/dialog';
import { Label } from '../ui/label';
import { useToast } from '../ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { pruefeGrenzeEntwurf, speichereMinijobGrenze, type MinijobGrenzeEntwurf } from '../../features/mitarbeiter/minijobGrenzen';

interface Props {
    entwurf: MinijobGrenzeEntwurf;
    onSchliessen: () => void;
    onGespeichert: () => void;
}

/** Dialog „Minijob-Grenze eintragen“ bzw. „… ändern“: Datum und Betrag im Monat. */
export function MinijobGrenzeDialog({ entwurf: start, onSchliessen, onGespeichert }: Props) {
    const id = useId();
    const toast = useToast();
    const [entwurf, setEntwurf] = useState(start);
    const [speichert, setSpeichert] = useState(false);
    const titel = entwurf.id == null ? 'Minijob-Grenze eintragen' : 'Minijob-Grenze ändern';

    const speichern = async () => {
        const pruefung = pruefeGrenzeEntwurf(entwurf);
        if (!pruefung.ok) { toast.error(pruefung.meldung); return; }
        setSpeichert(true);
        try {
            await speichereMinijobGrenze(pruefung.anfrage, entwurf.id);
            toast.success('Minijob-Grenze gespeichert.');
            onGespeichert();
        } catch (err) {
            toast.error(fehlerText(err, 'Die Minijob-Grenze konnte nicht gespeichert werden.'));
        } finally {
            setSpeichert(false);
        }
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen && !speichert) onSchliessen(); }} aria-labelledby={`${id}-titel`}>
            <DialogContent className="max-w-md">
                <DialogHeader><DialogTitle id={`${id}-titel`}>{titel}</DialogTitle></DialogHeader>
                <div className="grid grid-cols-2 gap-4 py-4">
                    <div className="space-y-1.5">
                        <Label htmlFor={`${id}-ab`}>Gültig ab</Label>
                        <DatePicker id={`${id}-ab`} aria-label="Gültig ab" value={entwurf.gueltigAb} onChange={gueltigAb => setEntwurf(e => ({ ...e, gueltigAb }))} />
                    </div>
                    <div className="space-y-1.5">
                        <Label htmlFor={`${id}-betrag`}>Betrag im Monat (€)</Label>
                        <DecimalInput id={`${id}-betrag`} aria-label="Betrag im Monat (€)" placeholder="603,00" value={entwurf.betrag} onChange={betrag => setEntwurf(e => ({ ...e, betrag }))} />
                    </div>
                </div>
                <DialogFooter>
                    <Button variant="outline" disabled={speichert} onClick={onSchliessen}>Abbrechen</Button>
                    <Button disabled={speichert} onClick={() => void speichern()}>
                        {speichert && <Loader2 aria-hidden="true" className="mr-2 h-4 w-4 motion-safe:animate-spin" />}
                        Speichern
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
