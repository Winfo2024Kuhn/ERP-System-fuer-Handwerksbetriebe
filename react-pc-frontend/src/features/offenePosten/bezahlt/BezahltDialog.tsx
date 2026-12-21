import { useId, useState } from 'react';
import { AlertTriangle, Loader2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { formatDatum } from '../../../lib/datum';
import { formatEur, formatProzent } from '../../../lib/dezimalZahl';
import type { Eingangsrechnung } from '../eingangsrechnung';
import { betragEntwurf, mehrAlsRechnung, pruefeGezahlt, skontoWahl, vorbelegung, type BezahltModus } from './gezahltBetrag';
import { SkontoSchnellwahl } from './SkontoSchnellwahl';

interface Props {
    rechnung: Eingangsrechnung;
    modus: BezahltModus;
    speichert: boolean;
    /** Liefert true, wenn gespeichert wurde; dann schließt der Dialog. */
    onSpeichern: (gezahltBrutto: number) => Promise<boolean>;
    onSchliessen: () => void;
}

/**
 * „Wie viel hast du bezahlt?“ – kommt bei jedem Haken „Bezahlt“ einer Eingangsrechnung und beim
 * Ändern des gezahlten Betrags. Vorbelegt mit dem Vorschlag des Servers; bei Skonto mit Schnellwahl.
 */
export function BezahltDialog({ rechnung, modus, speichert, onSpeichern, onSchliessen }: Props) {
    const id = useId();
    const [entwurf, setEntwurf] = useState(() => vorbelegung(rechnung, modus));
    const [versucht, setVersucht] = useState(false);
    const geprueft = pruefeGezahlt(entwurf);
    const wert = 'wert' in geprueft ? geprueft.wert : null;
    const fehler = versucht && 'fehler' in geprueft ? geprueft.fehler : null;
    const wahl = skontoWahl(rechnung);
    const bestaetigen = modus === 'aendern' && rechnung.gezahltBestaetigen === true;
    const knopfText = modus === 'bezahlt' ? 'Als bezahlt markieren' : bestaetigen ? 'Betrag bestätigen' : 'Betrag speichern';

    const fokussiereFeld = () => document.getElementById(`${id}-betrag`)?.focus();
    const schliessen = (auf: boolean) => { if (!auf && !speichert) onSchliessen(); };
    const speichern = async () => {
        setVersucht(true);
        if (wert === null) { fokussiereFeld(); return; }
        if (speichert) return;
        if (await onSpeichern(wert)) onSchliessen();
    };

    return (
        <Dialog open onOpenChange={schliessen} aria-labelledby={`${id}-titel`} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader className="pr-8">
                    <DialogTitle id={`${id}-titel`}>Wie viel hast du bezahlt?</DialogTitle>
                    <DialogDescription>
                        Rechnung {rechnung.dokumentNummer || rechnung.id} · {rechnung.lieferantName || 'Lieferant unbekannt'}
                    </DialogDescription>
                </DialogHeader>
                {bestaetigen && (
                    <p className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
                        <AlertTriangle aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
                        Die Rechnung wurde automatisch als bezahlt markiert. Weil Skonto möglich war, prüfe bitte den Betrag.
                    </p>
                )}
                <form id={`${id}-form`} noValidate className="space-y-3" onSubmit={e => { e.preventDefault(); void speichern(); }}>
                    <div className="flex items-center gap-1">
                        <label htmlFor={`${id}-betrag`} className="text-sm font-medium text-slate-700">Gezahlter Betrag (brutto)</label>
                        <HintergrundInfo
                            titel="Gezahlter Betrag"
                            hintergrund="Der Betrag wird an der Rechnung gespeichert."
                            wirkung="Die Erfolgsanalyse rechnet mit dem, was wirklich bezahlt wurde (auf netto zurückgerechnet), nicht mit dem Rechnungsbetrag. Du kannst ihn später in der Zeile ändern. Nimmst du den Haken heraus, wird er zurückgesetzt."
                        />
                    </div>
                    <div className="relative">
                        <DecimalInput
                            id={`${id}-betrag`}
                            aria-label="Gezahlter Betrag (brutto)"
                            value={entwurf}
                            onChange={setEntwurf}
                            error={fehler ?? undefined}
                            autoFocus
                            className="h-11 pr-8 text-right text-lg font-semibold tabular-nums"
                        />
                        <span aria-hidden className="pointer-events-none absolute right-3 top-0 flex h-11 items-center text-slate-500">€</span>
                    </div>
                    {wert !== null && mehrAlsRechnung(wert, rechnung.betragBrutto) && (
                        <p role="status" className="flex items-start gap-2 text-sm text-amber-800">
                            <AlertTriangle aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
                            Mehr als der Rechnungsbetrag ({formatEur(rechnung.betragBrutto ?? 0)}), z. B. mit Mahngebühr. Speichern geht trotzdem.
                        </p>
                    )}
                    {wahl && (
                        <div className="space-y-2 rounded-lg bg-slate-50 px-3 py-3">
                            <p className="text-sm text-slate-700 tabular-nums">
                                <span className="whitespace-nowrap">{`Rechnungsbetrag ${formatEur(wahl.brutto)}`}</span>
                                {' · '}
                                <span className="whitespace-nowrap">{`mit ${formatProzent(wahl.prozent)} Skonto ${formatEur(wahl.mitSkonto)}`}</span>
                            </p>
                            {wahl.fristAbgelaufen && wahl.frist && (
                                <p className="text-xs text-slate-500">{`Skontofrist ist am ${formatDatum(wahl.frist)} abgelaufen.`}</p>
                            )}
                            <SkontoSchnellwahl
                                mitSkonto={wahl.mitSkonto}
                                brutto={wahl.brutto}
                                wert={wert}
                                onWaehle={betrag => { setEntwurf(betragEntwurf(betrag)); fokussiereFeld(); }}
                            />
                        </div>
                    )}
                </form>
                <DialogFooter className="gap-2">
                    <Button type="button" variant="outline" disabled={speichert} onClick={() => schliessen(false)}>Abbrechen</Button>
                    <Button type="submit" form={`${id}-form`} disabled={speichert}>
                        {speichert && <Loader2 aria-hidden className="mr-2 h-4 w-4 motion-safe:animate-spin" />}
                        {speichert ? 'Speichert …' : knopfText}
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
