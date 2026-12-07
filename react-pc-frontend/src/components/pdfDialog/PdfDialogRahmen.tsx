import { useId, type ReactNode } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '../ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../ui/dialog';

interface Props {
    titel: string;
    beschreibung: string;
    sendet: boolean;
    /** Grund, warum „Speichern“ gesperrt ist (Tooltip), sonst `null`. */
    sperrgrund: string | null;
    onSpeichern: () => void;
    onSchliessen: () => void;
    /** Linke Spalte (Formular); bekommt die ID-Basis für Felder. */
    formular: (id: string) => ReactNode;
    /** Rechte Spalte: Ablage oder PDF-Vorschau. */
    pdfSpalte: ReactNode;
    /** Beschriftung des Speichern-Knopfs, z. B. „Lohnabrechnung speichern“. */
    speichernText: string;
}

/**
 * Gemeinsamer Rahmen für Dialoge mit PDF daneben („Lohnabrechnung nachtragen“, „bearbeiten“, „Sammel-PDF zuordnen“,
 * „BG-Bescheid eintragen“): links das Formular, rechts die PDF,
 * damit man den Betrag direkt daneben ablesen kann. Auf schmalen Fenstern untereinander.
 * Während des Speicherns sind Abbrechen, X und Escape gesperrt.
 */
export function PdfDialogRahmen({ titel, beschreibung, sendet, sperrgrund, onSpeichern, onSchliessen, formular, pdfSpalte,
    speichernText }: Props) {
    const id = useId();
    return (
        <Dialog open onOpenChange={offen => { if (!offen && !sendet) onSchliessen(); }} aria-labelledby={`${id}-titel`}
            className="w-full max-w-6xl lg:h-[min(52rem,calc(100vh-2rem))]">
            <DialogContent>
                <DialogHeader className="pr-10">
                    <DialogTitle id={`${id}-titel`}>{titel}</DialogTitle>
                    <DialogDescription>{beschreibung}</DialogDescription>
                </DialogHeader>
                <div className="grid min-h-0 flex-1 gap-6 overflow-y-auto lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)] lg:overflow-hidden">
                    {/* -m-1 p-1: Fokus-Ringe der Felder nicht am Scrollrand abschneiden. */}
                    <div className="-m-1 min-h-0 space-y-4 p-1 lg:overflow-y-auto">{formular(id)}</div>
                    <div className="min-h-0">{pdfSpalte}</div>
                </div>
                <DialogFooter className="gap-2">
                    <Button variant="outline" onClick={onSchliessen} disabled={sendet}>Abbrechen</Button>
                    <Button onClick={onSpeichern} disabled={!!sperrgrund || sendet} title={sperrgrund ?? undefined}>
                        {sendet && <Loader2 aria-hidden className="h-4 w-4 motion-safe:animate-spin" />}
                        {speichernText}
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
