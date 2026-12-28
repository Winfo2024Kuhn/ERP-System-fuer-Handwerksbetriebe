import { useId, useState } from 'react';
import { Loader2, type LucideIcon } from 'lucide-react';
import { Button, type ButtonProps } from '../../../components/ui/button';
import {
    Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from '../../../components/ui/dialog';
import { Label } from '../../../components/ui/label';
import { Select } from '../../../components/ui/select-custom';
import type { ZugangSteuerung } from './useAnfrageZugang';

interface FreigebenKnopfProps extends Omit<ButtonProps, 'onClick' | 'children'> {
    steuerung: ZugangSteuerung;
    /** Adressen zur Auswahl; die erste ist vorgewählt. */
    adressen: string[];
    verlaengern?: boolean;
    symbol: LucideIcon;
    beschriftung: string;
}

/** Knopf samt Dialog zum Freigeben oder Verlängern: Der Dialog zeigt vorher, welche Adresse freigeschaltet wird. */
export function FreigebenKnopf({ steuerung, adressen, verlaengern = false, symbol: Symbol, beschriftung, disabled, ...knopf }: FreigebenKnopfProps) {
    const [offen, setOffen] = useState(false);
    return (
        <>
            <Button variant="outline" {...knopf} disabled={disabled || steuerung.beschaeftigt} onClick={() => setOffen(true)}>
                <Symbol aria-hidden="true" className="w-4 h-4" /> {beschriftung}
            </Button>
            {offen && (
                <FreigebenDialog steuerung={steuerung} adressen={adressen} verlaengern={verlaengern} onSchliessen={() => setOffen(false)} />
            )}
        </>
    );
}

interface FreigebenDialogProps {
    steuerung: ZugangSteuerung;
    adressen: string[];
    verlaengern: boolean;
    onSchliessen: () => void;
}

function FreigebenDialog({ steuerung, adressen, verlaengern, onSchliessen }: FreigebenDialogProps) {
    const id = useId();
    const [email, setEmail] = useState(adressen[0]);
    const { beschaeftigt, zugang: { bezeichnung }, freigeben } = steuerung;
    const titel = `${bezeichnung} ${verlaengern ? 'verlängern' : 'freigeben'}`;

    const bestaetigen = async () => {
        if (await freigeben(email, verlaengern)) onSchliessen();
    };

    return (
        <Dialog open onOpenChange={() => { if (!beschaeftigt) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`} className="pr-10">{titel}</DialogTitle>
                    <DialogDescription>
                        {verlaengern
                            ? 'Der Zugang für diese Adresse bekommt ein neues Datum. Ist eine Mail mit der Anleitung vorgesehen, geht sie danach automatisch noch einmal raus.'
                            : 'Diese Adresse wird freigeschaltet. Ist eine Mail mit der Anleitung vorgesehen, geht sie danach automatisch raus.'}
                    </DialogDescription>
                </DialogHeader>
                {adressen.length > 1 ? (
                    <div className="space-y-2">
                        <Label htmlFor={`${id}-email`}>E-Mail-Adresse</Label>
                        <Select
                            id={`${id}-email`}
                            value={email}
                            onChange={setEmail}
                            options={adressen.map(adresse => ({ value: adresse, label: adresse }))}
                            disabled={beschaeftigt}
                        />
                    </div>
                ) : (
                    <p className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm font-medium text-slate-900 [overflow-wrap:anywhere]">{email}</p>
                )}
                <DialogFooter>
                    <Button variant="outline" disabled={beschaeftigt} onClick={onSchliessen}>Abbrechen</Button>
                    <Button disabled={beschaeftigt} aria-busy={beschaeftigt} onClick={() => void bestaetigen()}>
                        {beschaeftigt && <Loader2 aria-hidden="true" className="w-4 h-4 motion-safe:animate-spin" />}
                        {titel}
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
