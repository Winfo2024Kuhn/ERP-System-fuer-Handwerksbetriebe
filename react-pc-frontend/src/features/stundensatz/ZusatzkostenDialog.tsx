import { useId, useState } from 'react';
import { Button } from '../../components/ui/button';
import { DecimalInput } from '../../components/ui/decimal-input';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { useToast } from '../../components/ui/toast';
import { formatDecimalInput } from '../../lib/numberInput';
import { pruefeZusatzkosten } from './kostenEntwurf';
import type { Zusatzkosten, ZusatzkostenAnfrage } from './stundensatzTypen';

interface ZusatzkostenDialogProps {
    /** `null` = neu anlegen. */
    kosten: Zusatzkosten | null;
    onSpeichern: (anfrage: ZusatzkostenAnfrage) => Promise<boolean>;
    onSchliessen: () => void;
}

/** „Zusätzliche Kosten“ anlegen oder ändern. Wird pro Öffnen neu gemountet. */
export function ZusatzkostenDialog({ kosten, onSpeichern, onSchliessen }: ZusatzkostenDialogProps) {
    const id = useId();
    const toast = useToast();
    const [bezeichnung, setBezeichnung] = useState(kosten?.bezeichnung ?? '');
    const [betrag, setBetrag] = useState(kosten ? formatDecimalInput(kosten.betragJahr) : '');
    const [speichert, setSpeichert] = useState(false);

    const speichern = async () => {
        const pruefung = pruefeZusatzkosten(bezeichnung, betrag);
        if (!pruefung.gueltig) { toast.error(pruefung.meldung); return; }
        setSpeichert(true);
        const ok = await onSpeichern(pruefung.anfrage);
        setSpeichert(false);
        if (ok) onSchliessen();
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen && !speichert) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`}>{kosten ? 'Kosten bearbeiten' : 'Zusätzliche Kosten eintragen'}</DialogTitle>
                </DialogHeader>
                <form className="grid gap-4" onSubmit={event => { event.preventDefault(); void speichern(); }}>
                    <div>
                        <Label htmlFor={`${id}-bezeichnung`}>Bezeichnung</Label>
                        <Input id={`${id}-bezeichnung`} value={bezeichnung} maxLength={120} placeholder="z. B. Versicherung, privat bezahlt"
                            onChange={e => setBezeichnung(e.target.value)} />
                    </div>
                    <DecimalInput label="Betrag pro Jahr in €" value={betrag} onChange={setBetrag} placeholder="z. B. 220,32" />
                    <DialogFooter className="gap-2">
                        <Button type="button" variant="outline" onClick={onSchliessen} disabled={speichert}>Abbrechen</Button>
                        <Button type="submit" disabled={speichert}>{speichert ? 'Speichert …' : 'Kosten speichern'}</Button>
                    </DialogFooter>
                </form>
            </DialogContent>
        </Dialog>
    );
}
