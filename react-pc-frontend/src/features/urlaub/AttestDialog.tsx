import { useId } from 'react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import type { Urlaubsantrag } from './genehmigenApi';

interface Props {
    antrag: Urlaubsantrag;
    /** `true`: Attest liegt vor, die Urlaubstage kommen zurück. */
    onAntwort: (urlaubZurueck: boolean) => void;
    onAbbrechen: () => void;
}

/** Krank im Urlaub: Vor dem Genehmigen muss klar sein, ob die Urlaubstage zurückkommen. */
export function AttestDialog({ antrag, onAntwort, onAbbrechen }: Props) {
    const titelId = useId();
    const tage = antrag.urlaubstageImZeitraum;
    return (
        <Dialog open onOpenChange={onAbbrechen} aria-labelledby={titelId} className="w-full max-w-[520px]">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={titelId}>Liegt ein Attest vor?</DialogTitle>
                    <DialogDescription>
                        {`${antrag.mitarbeiterName} hat in diesem Zeitraum ${tage.toLocaleString('de-DE')} ${tage === 1 ? 'Urlaubstag' : 'Urlaubstage'}. Mit Attest werden daraus Krankheitstage, und der Resturlaub steigt wieder.`}
                    </DialogDescription>
                </DialogHeader>
                <DialogFooter className="gap-2 sm:gap-0">
                    <Button variant="outline" size="sm" onClick={onAbbrechen}>Abbrechen</Button>
                    <Button variant="outline" size="sm" onClick={() => onAntwort(false)}>Nein, Urlaub bleibt</Button>
                    <Button size="sm" onClick={() => onAntwort(true)}>Ja, Urlaub zurückgeben</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
