import { useId } from 'react';
import { Download, Loader2, QrCode, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { HintergrundInfo } from '../../components/ui/info-button';
import { AnmeldeCodeInhalt } from './AnmeldeCodeInhalt';
import { anmeldeCodeZustand } from './anmeldeCode';
import type { Mitarbeiter } from './mitarbeiterTypen';
import { rufname, type AnmeldeCode } from './useAnmeldeCode';

interface Props {
    mitarbeiter: Mitarbeiter | null;
    code: AnmeldeCode;
}

/** QR-Code und Code zum Abtippen für die Anmeldung in der Handy-App; „Neuen Code erstellen“ bei verlorenem Handy. */
export function QrCodeDialog({ mitarbeiter, code }: Props) {
    const id = useId();
    const name = rufname(mitarbeiter);
    const zustand = code.stand && !code.laedt && !code.fehler ? anmeldeCodeZustand(code.stand) : null;
    // Während ein Code erstellt wird, schließen weder X noch Escape den Dialog.
    const schliessen = (offen: boolean) => { if (!code.erstellt) code.setOffen(offen); };

    return (
        <Dialog open={code.offen} onOpenChange={schliessen} aria-labelledby={`${id}-titel`}>
            <DialogContent className="sm:max-w-md">
                <DialogHeader>
                    <div className="flex items-center gap-1">
                        <DialogTitle id={`${id}-titel`} className="flex items-center gap-2">
                            <QrCode className="h-5 w-5 text-rose-600" aria-hidden />
                            QR-Code für die Handy-App
                        </DialogTitle>
                        <HintergrundInfo
                            titel="Anmelde-Code"
                            hintergrund={`Der Code ist der Schlüssel zur Handy-App von ${name}. Das Programm speichert ihn verschlüsselt.`}
                            wirkung={`Wer den Code oder ein Foto des QR-Codes hat, kann sich als ${name} in der Handy-App anmelden. Sehen können ihn nur Admins und der Mitarbeiter selbst. Er läuft nicht ab und gilt, bis ein neuer Code erstellt wird.`}
                        />
                    </div>
                    <DialogDescription>{mitarbeiter?.vorname} {mitarbeiter?.nachname}</DialogDescription>
                </DialogHeader>
                {mitarbeiter && <AnmeldeCodeInhalt mitarbeiterId={mitarbeiter.id} name={name} code={code} />}
                {zustand && zustand !== 'keiner' && (
                    <DialogFooter className="flex-col gap-2 sm:flex-row sm:items-center">
                        <div className="flex items-center gap-1">
                            <Button variant="outline" onClick={() => void code.ersetzen()} disabled={code.erstellt} className="w-full sm:w-auto">
                                {code.erstellt
                                    ? <Loader2 className="mr-2 h-4 w-4 motion-safe:animate-spin" />
                                    : <RefreshCw className="mr-2 h-4 w-4" />}
                                Neuen Code erstellen
                            </Button>
                            <HintergrundInfo
                                titel="Neuen Code erstellen"
                                hintergrund="Das Programm erstellt einen neuen Code. Der bisherige wird sofort ungültig."
                                wirkung="Jedes Handy mit dem alten Code ist abgemeldet und kann nichts mehr abrufen oder buchen, zum Beispiel ein verlorenes Handy. Gebuchte Zeiten bleiben erhalten. Zeiten, die auf dem alten Handy noch nicht übertragen waren, kommen nicht mehr an."
                            />
                        </div>
                        {zustand === 'anzeigbar' ? (
                            <Button onClick={code.herunterladen} className="w-full sm:w-auto">
                                <Download className="mr-2 h-4 w-4" /> Herunterladen
                            </Button>
                        ) : (
                            <Button variant="secondary" onClick={() => schliessen(false)} disabled={code.erstellt} className="w-full sm:w-auto">
                                Schließen
                            </Button>
                        )}
                    </DialogFooter>
                )}
            </DialogContent>
        </Dialog>
    );
}
