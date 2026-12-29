import { useId } from 'react';
import { WarnHinweis } from '../../pdfDialog/WarnHinweis';
import { Button } from '../../ui/button';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../ui/dialog';
import { formatBytes } from '../../../lib/dateiGroesse';
import { passendeDateien, speicherHinweis, summeGroesse } from './dateiStaende';
import { StaendeInfo } from './StaendeInfo';

/** So viele Dateien stehen einzeln da, der Rest als „und n weitere“. */
const SICHTBARE_DATEIEN = 5;

interface Props {
    /** Alle Dateien der Auswahl, auch solche ohne Stände (PDF, Bilder). */
    dateien: File[];
    onHochladen: (mitStaenden: boolean) => void;
    onAbbrechen: () => void;
}

/** Fragt beim Hochladen einmal für alle passenden Dateien, ob frühere Stände aufgehoben werden. */
export function StaendeHochladenDialog({ dateien, onHochladen, onAbbrechen }: Props) {
    const titelId = useId();
    const passende = passendeDateien(dateien);
    const weitere = passende.length - SICHTBARE_DATEIEN;
    const uebrige = dateien.length - passende.length;

    return (
        <Dialog open onOpenChange={offen => { if (!offen) onAbbrechen(); }} aria-labelledby={titelId} className="w-full max-w-xl">
            <DialogContent>
                <DialogHeader className="pr-10">
                    <div className="flex items-center gap-1.5">
                        <DialogTitle id={titelId}>Frühere Stände aufheben?</DialogTitle>
                        <StaendeInfo />
                    </div>
                </DialogHeader>
                <div className="space-y-4 text-sm text-slate-700">
                    <p>Das Programm hebt die fünf letzten Stände auf, damit du nach einem Fehler zurückkannst.</p>
                    <div className="rounded-lg border border-slate-200">
                        <ul className="divide-y divide-slate-100">
                            {passende.slice(0, SICHTBARE_DATEIEN).map((datei, i) => (
                                <li key={`${i}-${datei.name}`} className="flex items-start justify-between gap-4 px-3 py-2">
                                    <span className="min-w-0 text-slate-900 [overflow-wrap:anywhere]">{datei.name}</span>
                                    <span className="shrink-0 tabular-nums text-slate-600">{formatBytes(datei.size)}</span>
                                </li>
                            ))}
                        </ul>
                        {weitere > 0 && <p className="border-t border-slate-100 px-3 py-2 text-slate-600">und {weitere} weitere</p>}
                    </div>
                    {uebrige > 0 && (
                        <p className="text-slate-600">
                            {uebrige === 1 ? 'Die übrige Datei wird' : `Die übrigen ${uebrige} Dateien werden`} normal mit hochgeladen.
                        </p>
                    )}
                    <WarnHinweis text={speicherHinweis(summeGroesse(passende))} />
                </div>
                <DialogFooter>
                    <Button variant="ghost" className="text-slate-700 hover:bg-slate-100" onClick={onAbbrechen}>Abbrechen</Button>
                    <Button variant="outline" onClick={() => onHochladen(false)}>Ohne Stände hochladen</Button>
                    <Button autoFocus onClick={() => onHochladen(true)}>Stände aufheben</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
