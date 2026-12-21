import { useId, useState } from 'react';
import { Button } from '../../components/ui/button';
import { DecimalInput } from '../../components/ui/decimal-input';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { useToast } from '../../components/ui/toast';
import { KOSTENGRUPPEN } from './bwaFormat';
import { leererZeilenEntwurf, pruefeZeile, zeilenEntwurfAus, type ZeilenEntwurf } from './bwaZeileEntwurf';
import type { BwaKostengruppe, BwaPosition, BwaPositionAnfrage } from './bwaTypen';

interface BwaZeileDialogProps {
    /** `null` = neue Zeile. */
    position: BwaPosition | null;
    onSpeichern: (anfrage: BwaPositionAnfrage) => Promise<boolean>;
    onSchliessen: () => void;
}

/** Formular „Zeile hinzufügen“ bzw. „Zeile ändern“. Wird pro Öffnen neu gemountet. */
export function BwaZeileDialog({ position, onSpeichern, onSchliessen }: BwaZeileDialogProps) {
    const id = useId();
    const toast = useToast();
    const [entwurf, setEntwurf] = useState<ZeilenEntwurf>(() => (position ? zeilenEntwurfAus(position) : leererZeilenEntwurf()));
    const [speichert, setSpeichert] = useState(false);
    const setze = (teil: Partial<ZeilenEntwurf>) => setEntwurf(alt => ({ ...alt, ...teil }));
    const titel = position ? 'Zeile bearbeiten' : 'Zeile hinzufügen';

    const speichern = async () => {
        const pruefung = pruefeZeile(entwurf);
        if (!pruefung.gueltig) { toast.error(pruefung.meldung); return; }
        setSpeichert(true);
        const ok = await onSpeichern(pruefung.anfrage);
        setSpeichert(false);
        if (ok) onSchliessen();
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen && !speichert) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-lg">
            <DialogContent>
                <DialogHeader><DialogTitle id={`${id}-titel`}>{titel}</DialogTitle></DialogHeader>
                <form className="grid gap-4" onSubmit={event => { event.preventDefault(); void speichern(); }}>
                    <div className="grid grid-cols-[8rem_minmax(0,1fr)] gap-3">
                        <div>
                            <Label htmlFor={`${id}-konto`}>Konto</Label>
                            <Input id={`${id}-konto`} value={entwurf.kontonummer} maxLength={10} placeholder="z. B. 4360"
                                onChange={e => setze({ kontonummer: e.target.value })} />
                        </div>
                        <div>
                            <Label htmlFor={`${id}-bezeichnung`}>Bezeichnung</Label>
                            <Input id={`${id}-bezeichnung`} value={entwurf.bezeichnung} maxLength={200} required placeholder="z. B. Kammerbeitrag"
                                onChange={e => setze({ bezeichnung: e.target.value })} />
                        </div>
                    </div>
                    <div>
                        <p className="mb-1.5 text-sm text-slate-800">Kostengruppe</p>
                        <Select aria-label="Kostengruppe" options={KOSTENGRUPPEN} value={entwurf.kostengruppe}
                            onChange={wert => setze({ kostengruppe: wert as BwaKostengruppe })} />
                    </div>
                    <div className="grid grid-cols-2 gap-3">
                        <DecimalInput label="Betrag im Monat" value={entwurf.betragMonat} onChange={wert => setze({ betragMonat: wert })} placeholder="in €" />
                        <DecimalInput label="Betrag bis Monat" value={entwurf.betragKumuliert} onChange={wert => setze({ betragKumuliert: wert })} placeholder="in €" />
                    </div>
                    <p className="text-xs text-slate-500">Mindestens einen Betrag eintragen. Gutschriften mit Minus.</p>
                    <DialogFooter className="gap-2">
                        <Button type="button" variant="outline" onClick={onSchliessen} disabled={speichert}>Abbrechen</Button>
                        <Button type="submit" disabled={speichert}>{speichert ? 'Speichert …' : 'Zeile speichern'}</Button>
                    </DialogFooter>
                </form>
            </DialogContent>
        </Dialog>
    );
}
