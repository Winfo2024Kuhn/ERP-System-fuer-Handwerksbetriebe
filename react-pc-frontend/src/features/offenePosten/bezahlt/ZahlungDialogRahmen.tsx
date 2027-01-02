import { useId, type FormEvent, type ReactNode } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';

interface Props {
    titel: string;
    /** Welche Rechnung, von wem. */
    beschreibung: string;
    /** Hinweis über dem Formular. */
    hinweis?: ReactNode;
    knopfText: string;
    gesperrt?: boolean;
    speichert: boolean;
    onSpeichern: () => void;
    onSchliessen: () => void;
    children: ReactNode;
}

/** Gemeinsames Fenster für Zahlungen an Lieferanten und von Kunden: Kopf, Formular, „Abbrechen“ und Speichern-Knopf. */
export function ZahlungDialogRahmen({ titel, beschreibung, hinweis, knopfText, gesperrt, speichert, onSpeichern, onSchliessen, children }: Props) {
    const id = useId();
    const schliessen = () => { if (!speichert) onSchliessen(); };
    const absenden = (e: FormEvent) => {
        e.preventDefault();
        if (!speichert && !gesperrt) onSpeichern();
    };
    return (
        <Dialog open onOpenChange={auf => { if (!auf) schliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader className="pr-8">
                    <DialogTitle id={`${id}-titel`}>{titel}</DialogTitle>
                    <DialogDescription>{beschreibung}</DialogDescription>
                </DialogHeader>
                {hinweis}
                <form id={`${id}-form`} noValidate className="-mx-1 min-h-0 space-y-3 overflow-y-auto px-1 pb-1" onSubmit={absenden}>
                    {children}
                </form>
                <DialogFooter className="gap-2">
                    <Button type="button" variant="outline" disabled={speichert} onClick={schliessen}>Abbrechen</Button>
                    <Button type="submit" form={`${id}-form`} disabled={speichert || gesperrt}>
                        {speichert && <Loader2 aria-hidden className="mr-2 h-4 w-4 motion-safe:animate-spin" />}
                        {speichert ? 'Speichert …' : knopfText}
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
