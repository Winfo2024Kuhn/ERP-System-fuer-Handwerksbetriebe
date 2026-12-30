import { useId } from 'react';
import { Button, LinkKnopf } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { lieferungPfad } from '../../bestellungen/wareneingang/lieferungPfad';
import { zurueckstellungVon, type Eingangsrechnung } from '../eingangsrechnung';

interface Props {
    rechnung: Eingangsrechnung;
    onTrotzdem: () => void;
    onSchliessen: () => void;
}

/** Rückfrage vor „Bezahlt“, wenn mit der Ware noch etwas nicht stimmt. Zuerst die Lieferung, bezahlen geht trotzdem. */
export function TrotzdemBezahlenDialog({ rechnung, onTrotzdem, onSchliessen }: Props) {
    const titelId = useId();
    const grund = zurueckstellungVon(rechnung);
    if (!grund) return null;
    return (
        <Dialog open onOpenChange={auf => { if (!auf) onSchliessen(); }} aria-labelledby={titelId} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader className="pr-8">
                    <DialogTitle id={titelId} className="leading-6 [overflow-wrap:anywhere]">{`Rechnung ${rechnung.dokumentNummer || rechnung.id} ist zurückgestellt`}</DialogTitle>
                    <DialogDescription className="text-slate-700 [overflow-wrap:anywhere]">{grund.text}</DialogDescription>
                </DialogHeader>
                <p className="text-sm text-slate-600">Sieh dir am besten erst die Lieferung an. Dort steht, was noch offen ist. Bezahlen kannst du trotzdem, zum Beispiel wegen Skonto.</p>
                <DialogFooter className="gap-2 sm:flex-row sm:justify-start sm:space-x-0">
                    <LinkKnopf to={lieferungPfad(grund.lieferungId)}>Lieferung ansehen</LinkKnopf>
                    <Button type="button" variant="outline" onClick={onTrotzdem}>Trotzdem bezahlen</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
