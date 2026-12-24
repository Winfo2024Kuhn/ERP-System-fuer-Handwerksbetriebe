import { useId, type ReactNode } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { Input } from '../../../components/ui/input';
import { Label } from '../../../components/ui/label';
import { cn } from '../../../lib/utils';

interface Props {
    titel: string;
    speichert: boolean;
    onSpeichern: () => void;
    onSchliessen: () => void;
    children: ReactNode;
}

/** Dialog zum Anlegen und Bearbeiten eines Eintrags der Lohn-Stammdaten, Felder zweispaltig. */
export function StammdatenDialog({ titel, speichert, onSpeichern, onSchliessen, children }: Props) {
    const titelId = useId();
    return (
        <Dialog open onOpenChange={offen => { if (!offen && !speichert) onSchliessen(); }} aria-labelledby={titelId} className="w-full max-w-xl">
            <DialogContent>
                <DialogHeader><DialogTitle id={titelId}>{titel}</DialogTitle></DialogHeader>
                <div className="grid min-h-0 flex-1 gap-4 overflow-y-auto px-1 py-2 sm:grid-cols-2">{children}</div>
                <DialogFooter>
                    <Button variant="outline" disabled={speichert} onClick={onSchliessen}>Abbrechen</Button>
                    <Button disabled={speichert} onClick={onSpeichern}>
                        {speichert && <Loader2 aria-hidden="true" className="mr-2 h-4 w-4 motion-safe:animate-spin" />}
                        Speichern
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}

/** Beschriftung über einem Feld; `children` bekommt die passende id. */
export function DialogFeld({ label, breit, children }: { label: string; breit?: boolean; children: (id: string) => ReactNode }) {
    const id = useId();
    return (
        <div className={cn('space-y-1.5', breit && 'sm:col-span-2')}>
            <Label htmlFor={id}>{label}</Label>
            {children(id)}
        </div>
    );
}

export function DialogText({ label, breit, wert, onAendern }: { label: string; breit?: boolean; wert?: string | null; onAendern: (wert: string) => void }) {
    return <DialogFeld label={label} breit={breit}>{id => <Input id={id} value={wert ?? ''} onChange={e => onAendern(e.target.value)} />}</DialogFeld>;
}
