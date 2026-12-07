import { useId, useState } from 'react';
import { Calendar, FileDown, FileText } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { Select } from '../../components/ui/select-custom';
import { Feld } from './Feld';

const MONATE = [
    'Januar', 'Februar', 'März', 'April', 'Mai', 'Juni',
    'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember',
];

/**
 * Auswahl für den PDF-Monatsexport des Kassenbuchs: ein PDF pro Kalendermonat, gedacht für
 * den Steuerberater zusammen mit dem Ordner der Belegfotos. Vorgabe ist der Vormonat.
 */
export function MonatsExportDialog({ offen, onClose }: { offen: boolean; onClose: () => void }) {
    const id = useId();
    const heute = new Date();
    const [jahr, setJahr] = useState(heute.getMonth() === 0 ? heute.getFullYear() - 1 : heute.getFullYear());
    const [monat, setMonat] = useState(heute.getMonth() === 0 ? 12 : heute.getMonth());
    const jahre = Array.from({ length: 7 }, (_, i) => heute.getFullYear() + 1 - i);

    const exportieren = () => {
        window.open(`/api/buchhaltung/auswertung/monat/pdf?jahr=${encodeURIComponent(jahr)}&monat=${encodeURIComponent(monat)}`, '_blank');
        onClose();
    };

    return (
        <Dialog open={offen} onOpenChange={(o) => { if (!o) onClose(); }} aria-labelledby={`${id}-titel`}>
            <DialogContent className="max-w-md">
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`} className="flex items-center gap-2">
                        <FileDown className="w-5 h-5 text-rose-600" aria-hidden="true" />
                        Kassenbuch-Export (Steuerberater)
                    </DialogTitle>
                    <DialogDescription>Kassen-Konto im T-Konto-Format für einen Kalendermonat</DialogDescription>
                </DialogHeader>
                <div className="space-y-4">
                    <div className="bg-rose-50/60 border border-rose-100 rounded-lg p-3 text-xs text-slate-600 flex items-start gap-2">
                        <Calendar className="w-4 h-4 text-rose-600 flex-shrink-0 mt-0.5" aria-hidden="true" />
                        <span>
                            Das PDF zeigt das Kassen-Konto als T-Konto (Eingang | Ausgang) mit Anfangs- und
                            Endsaldo. Übergeben Sie es zusammen mit dem Ordner der Belegfotos an den Steuerberater.
                        </span>
                    </div>
                    <div className="grid grid-cols-2 gap-3">
                        <Feld label="Monat">
                            <Select aria-label="Monat" value={String(monat)} onChange={(v) => setMonat(Number(v))}
                                options={MONATE.map((label, i) => ({ value: String(i + 1), label }))} />
                        </Feld>
                        <Feld label="Jahr">
                            <Select aria-label="Jahr" value={String(jahr)} onChange={(v) => setJahr(Number(v))}
                                options={jahre.map((j) => ({ value: String(j), label: String(j) }))} />
                        </Feld>
                    </div>
                </div>
                <DialogFooter>
                    <Button variant="outline" onClick={onClose}>Abbrechen</Button>
                    <Button onClick={exportieren}>
                        <FileText className="w-4 h-4 mr-2" aria-hidden="true" />
                        PDF erstellen
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
