import { useId, useState } from 'react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { Select } from '../../components/ui/select-custom';
import { MONAT_OPTIONEN, jahrOptionen } from './bwaFormat';

interface BwaMonatJahrDialogProps {
    titel: string;
    beschreibung: string;
    bestaetigenText: string;
    jahr: number;
    /** Jahr nicht änderbar (z. B. im Rechner, der schon ein Jahr gewählt hat). */
    jahrFest?: boolean;
    onBestaetigen: (jahr: number, monat: number | null) => Promise<boolean>;
    onSchliessen: () => void;
}

/** Kleiner Dialog für Monat und Jahr einer BWA (Hochladen ohne erkennbares Datum, BWA von Hand). */
export function BwaMonatJahrDialog({ titel, beschreibung, bestaetigenText, jahr: startJahr, jahrFest, onBestaetigen, onSchliessen }: BwaMonatJahrDialogProps) {
    const id = useId();
    const [jahr, setJahr] = useState(startJahr);
    const [monat, setMonat] = useState('');
    const [sendet, setSendet] = useState(false);

    const bestaetigen = async () => {
        setSendet(true);
        const ok = await onBestaetigen(jahr, monat ? Number(monat) : null);
        setSendet(false);
        if (ok) onSchliessen();
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen && !sendet) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`}>{titel}</DialogTitle>
                    <DialogDescription>{beschreibung}</DialogDescription>
                </DialogHeader>
                <div className="grid grid-cols-2 gap-3">
                    <div>
                        <p className="mb-1.5 text-sm text-slate-800">Monat</p>
                        <Select aria-label="Monat" options={MONAT_OPTIONEN} value={monat} onChange={setMonat} />
                    </div>
                    <div>
                        <p className="mb-1.5 text-sm text-slate-800">Jahr</p>
                        <Select aria-label="Jahr" options={jahrOptionen(startJahr)} value={String(jahr)} disabled={jahrFest} onChange={wert => setJahr(Number(wert))} />
                    </div>
                </div>
                <DialogFooter className="gap-2">
                    <Button variant="outline" onClick={onSchliessen} disabled={sendet}>Abbrechen</Button>
                    <Button onClick={() => void bestaetigen()} disabled={sendet}>{sendet ? 'Bitte warten …' : bestaetigenText}</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
