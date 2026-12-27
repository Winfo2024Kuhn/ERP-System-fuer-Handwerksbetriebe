import { useId, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { WarnHinweis } from '../../components/pdfDialog/WarnHinweis';
import { Button } from '../../components/ui/button';
import { DatePicker } from '../../components/ui/datepicker';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Label } from '../../components/ui/label';
import { formatDatum, heuteIso, plusTage } from '../../lib/datum';
import { ersterArbeitstagVorgabe, fehlerErsterArbeitstag, hinweisOhneKrankengeld, letzterKrankheitstag, spaetesterArbeitstag, type Krankmeldung } from './krankmeldung';

interface Props {
    meldung: Krankmeldung;
    speichert: boolean;
    /** Bekommt den letzten Krankheitstag, also den Tag vor dem ersten Arbeitstag. */
    onAbschliessen: (letzterTag: string) => void;
    onSchliessen: () => void;
}

function urlaubsHinweis(tage: number): string {
    return tage === 1
        ? '1 Urlaubstag liegt noch in der Krankheit. Gib ihn zuerst zurück, wenn ein Attest vorliegt.'
        : `${tage.toLocaleString('de-DE')} Urlaubstage liegen noch in der Krankheit. Gib sie zuerst zurück, wenn ein Attest vorliegt.`;
}

/** „Wieder voll im Einsatz“: fragt nach dem ersten Arbeitstag und schließt die Krankmeldung zum Vortag ab. */
export function BeendenDialog({ meldung, speichert, onAbschliessen, onSchliessen }: Props) {
    const id = useId();
    const heute = heuteIso();
    const spaetestens = spaetesterArbeitstag(heute);
    const [ersterArbeitstag, setErsterArbeitstag] = useState(() => ersterArbeitstagVorgabe(meldung.beginn, heute));
    const fehler = fehlerErsterArbeitstag(ersterArbeitstag, meldung.beginn, heute);
    const letzterTag = fehler ? null : letzterKrankheitstag(ersterArbeitstag);
    const warnung = hinweisOhneKrankengeld(meldung, letzterTag);
    // Während des Speicherns schließt weder Abbrechen noch X noch Escape.
    const schliessen = () => { if (!speichert) onSchliessen(); };

    return (
        <Dialog open onOpenChange={schliessen} aria-labelledby={`${id}-titel`} className="w-full max-w-[480px]">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={`${id}-titel`}>Wieder voll im Einsatz</DialogTitle>
                    <DialogDescription>{meldung.mitarbeiterName}: Ab wann wird wieder normal gearbeitet?</DialogDescription>
                </DialogHeader>
                <div className="flex flex-col gap-4 py-2">
                    <div>
                        <div className="flex items-center gap-1">
                            <Label htmlFor={`${id}-tag`}>Erster Arbeitstag *</Label>
                            <HintergrundInfo
                                titel="Erster Arbeitstag"
                                hintergrund="Die Krankmeldung endet am Tag davor. Geplante Abschnitte danach, zum Beispiel ein Stufenplan, fallen weg."
                                wirkung="Ab dem ersten Arbeitstag gelten wieder die normalen Arbeitsstunden. Bereits abgeschlossene Monate bleiben unverändert. Muss dabei ein automatisch eingetragener Krankheitstag in einem abgeschlossenen Monat weg, geht das Abschließen erst, wenn der Monat wieder offen ist. Mit „Doch noch krank“ kannst du die Krankmeldung wieder öffnen, einen weggefallenen Stufenplan trägst du dann neu ein."
                            />
                        </div>
                        <DatePicker
                            id={`${id}-tag`}
                            aria-label="Erster Arbeitstag"
                            aria-describedby={`${id}-hinweis`}
                            required
                            value={ersterArbeitstag}
                            onChange={setErsterArbeitstag}
                            min={plusTage(meldung.beginn, 1) ?? undefined}
                            max={spaetestens}
                            error={fehler ?? undefined}
                            disabled={speichert}
                        />
                        <p id={`${id}-hinweis`} className="mt-1 text-xs text-slate-500">
                            Krank seit {formatDatum(meldung.beginn)}. Der erste Arbeitstag muss danach liegen, spätestens am {formatDatum(spaetestens)}.
                        </p>
                    </div>
                    {letzterTag && (
                        <p aria-live="polite" className="text-sm font-medium text-slate-700">{`Letzter Krankheitstag: ${formatDatum(letzterTag)}`}</p>
                    )}
                    {meldung.urlaubInKrankheit && <WarnHinweis text={urlaubsHinweis(meldung.urlaubInKrankheit.tage)} />}
                    {warnung && <WarnHinweis ansage text={warnung} />}
                </div>
                <DialogFooter className="gap-2 sm:gap-0">
                    <Button variant="outline" size="sm" onClick={schliessen} disabled={speichert}>Abbrechen</Button>
                    <Button
                        size="sm"
                        onClick={() => { if (letzterTag) onAbschliessen(letzterTag); }}
                        disabled={speichert || letzterTag === null}
                        title={fehler ?? undefined}
                    >
                        {speichert && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />}
                        Krankmeldung abschließen
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
