import { useId, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { DatePicker } from '../../components/ui/datepicker';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Label } from '../../components/ui/label';
import { formatDatum, heuteIso, plusTage } from '../../lib/datum';
import type { Krankmeldung } from './krankmeldung';

interface Props {
    meldung: Krankmeldung;
    speichert: boolean;
    onUmstellen: (vonDatum: string) => void;
    onSchliessen: () => void;
}

/** Fragt, ab wann die Krankenkasse zahlt. Vorgabe ist der Tag nach der Lohnfortzahlung, sonst heute. */
export function KrankengeldDialog({ meldung, speichert, onUmstellen, onSchliessen }: Props) {
    const id = useId();
    const [vonDatum, setVonDatum] = useState(() => plusTage(meldung.lohnfortzahlungBis, 1) ?? heuteIso());
    // Während des Speicherns schließt weder Abbrechen noch X noch Escape.
    const schliessen = () => { if (!speichert) onSchliessen(); };

    return (
        <Dialog open onOpenChange={schliessen} aria-labelledby={`${id}-titel`} className="w-full max-w-[480px]">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`}>Auf Krankengeld umstellen</DialogTitle>
                    <DialogDescription>{meldung.mitarbeiterName}: Ab wann zahlt die Krankenkasse?</DialogDescription>
                </DialogHeader>
                <div className="py-2">
                    <div className="flex items-center gap-1">
                        <Label htmlFor={`${id}-ab`}>Krankengeld ab</Label>
                        <HintergrundInfo
                            titel="Krankengeld ab"
                            hintergrund="Die Lohnfortzahlung endet automatisch am Tag vor dem gewählten Beginn, du musst sie nicht von Hand abschließen. Ab dem Beginn führt das Programm den Mitarbeiter unter „Krankengeld“."
                            wirkung="Vorgabe ist der Tag nach Ende der Lohnfortzahlung (in der Regel nach 6 Wochen). Ein späterer Stufenplan zur Wiedereingliederung schließt daran an. Bereits abgeschlossene Monate bleiben unverändert."
                        />
                    </div>
                    <DatePicker id={`${id}-ab`} aria-label="Krankengeld ab" value={vonDatum} onChange={setVonDatum} placeholder="Beginn wählen" disabled={speichert} />
                    {meldung.lohnfortzahlungBis && (
                        <p className="mt-1 text-xs text-slate-500">
                            Lohnfortzahlung bis {formatDatum(meldung.lohnfortzahlungBis)}. Vorgeschlagen ist der Tag danach.
                        </p>
                    )}
                </div>
                <DialogFooter className="gap-2 sm:gap-0">
                    <Button variant="outline" size="sm" onClick={schliessen} disabled={speichert}>Abbrechen</Button>
                    <Button
                        size="sm"
                        onClick={() => onUmstellen(vonDatum)}
                        disabled={speichert || !vonDatum}
                        title={vonDatum ? undefined : 'Bitte den Beginn des Krankengelds wählen.'}
                    >
                        {speichert && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />}
                        Umstellen
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
