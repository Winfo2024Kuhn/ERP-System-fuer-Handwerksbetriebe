import { useId, useState } from 'react';
import { Check, Loader2, Save } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { DatePicker } from '../../components/ui/datepicker';
import { Dialog, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { Input } from '../../components/ui/input';
import { Schalter } from '../../components/ui/schalter';
import { TimeInput } from '../../components/ui/time-input';
import { useToast } from '../../components/ui/toast';
import { leseFehlermeldung } from '../../lib/apiFehler';
import { cn } from '../../lib/utils';
import { TERMIN_FARBEN } from './kalenderArten';
import type { MitarbeiterKurz, Termin } from './kalenderTypen';
import { datumLang } from './kalenderZeit';
import { TeilnehmerAuswahl } from './TeilnehmerAuswahl';
import { anfangsEntwurf, endeFehler, speichernGesperrtGrund, terminAnfrage, type TerminEntwurf } from './terminEntwurf';
import { TerminVerknuepfungen } from './TerminVerknuepfungen';

interface TerminDialogProps {
    /** Vorgeschlagenes Datum für einen neuen Termin (`YYYY-MM-DD`). */
    datum: string;
    /** Bestehender Termin zum Bearbeiten, `null` für einen neuen. */
    termin: Termin | null;
    mitarbeiter: MitarbeiterKurz[];
    eigeneMitarbeiterId: number | null;
    onSchliessen: () => void;
    onGespeichert: () => void;
}

const FELD_BESCHRIFTUNG = 'mb-1 block text-sm font-medium text-slate-700';
const SPALTEN_TITEL = 'mb-1 text-xs font-semibold uppercase tracking-wide text-slate-500';

/** Termin anlegen oder bearbeiten. Während des Speicherns ist alles gesperrt. */
export function TerminDialog({ datum, termin, mitarbeiter, eigeneMitarbeiterId, onSchliessen, onGespeichert }: TerminDialogProps) {
    const toast = useToast();
    const titelId = useId();
    const feldId = useId();
    const [entwurf, setEntwurf] = useState<TerminEntwurf>(() => anfangsEntwurf(termin, datum, eigeneMitarbeiterId));
    const [speichert, setSpeichert] = useState(false);
    const aendern = <K extends keyof TerminEntwurf>(feld: K, wert: TerminEntwurf[K]) => setEntwurf(e => ({ ...e, [feld]: wert }));
    const gesperrtGrund = speichernGesperrtGrund(entwurf);
    const fehlerAmEnde = endeFehler(entwurf);

    const speichern = async () => {
        const anfrage = terminAnfrage(entwurf);
        if (!anfrage.ok) { toast.error(anfrage.fehler); return; }
        setSpeichert(true);
        try {
            const res = await fetch(termin ? `/api/kalender/${termin.id}` : '/api/kalender', {
                method: termin ? 'PUT' : 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(anfrage.body),
            });
            if (!res.ok) {
                toast.error(await leseFehlermeldung(res, 'Termin konnte nicht gespeichert werden.'));
                return;
            }
            toast.success(termin ? 'Termin gespeichert.' : 'Termin angelegt.');
            onGespeichert();
        } catch {
            toast.error('Termin konnte nicht gespeichert werden. Bitte die Verbindung prüfen.');
        } finally {
            setSpeichert(false);
        }
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen && !speichert) onSchliessen(); }} aria-labelledby={titelId} className="w-full max-w-5xl p-0">
            <DialogHeader className="border-b border-slate-200 px-6 py-5 pr-14">
                <DialogTitle id={titelId} className="text-xl text-slate-900">{termin ? 'Termin bearbeiten' : 'Neuer Termin'}</DialogTitle>
                <DialogDescription>{entwurf.datum ? datumLang(entwurf.datum) : 'Datum wählen'}</DialogDescription>
            </DialogHeader>

            {/* Nur dieser Bereich scrollt (kleine Fenster); Kopf und Fuß bleiben stehen. */}
            <div data-testid="termin-dialog-inhalt" className="min-h-0 flex-1 overflow-y-auto">
                <fieldset disabled={speichert} className="grid min-w-0 gap-x-8 gap-y-5 px-6 py-5 min-[900px]:grid-cols-2">
                    <legend className="sr-only">Angaben zum Termin</legend>
                    <fieldset className="min-w-0 space-y-4">
                        <legend className={SPALTEN_TITEL}>Was und wann</legend>
                        <div>
                            <label htmlFor={`${feldId}-titel`} className={FELD_BESCHRIFTUNG}>Titel <span className="text-rose-600">*</span></label>
                            <Input id={`${feldId}-titel`} value={entwurf.titel} onChange={e => aendern('titel', e.target.value)}
                                placeholder="z. B. Montage, Aufmaß, Besprechung" autoFocus />
                        </div>

                        <div className="grid grid-cols-[1fr_auto] items-end gap-4">
                            <div>
                                <label htmlFor={`${feldId}-datum`} className={FELD_BESCHRIFTUNG}>Datum</label>
                                <DatePicker id={`${feldId}-datum`} value={entwurf.datum} onChange={wert => aendern('datum', wert)} className="w-full" />
                            </div>
                            <Schalter an={entwurf.ganztaegig} onChange={an => aendern('ganztaegig', an)} beschriftung="Ganztägig" className="mb-1" />
                        </div>

                        {!entwurf.ganztaegig && (
                            <div className="grid grid-cols-2 gap-4">
                                <div>
                                    <label htmlFor={`${feldId}-von`} className={FELD_BESCHRIFTUNG}>Von</label>
                                    <TimeInput id={`${feldId}-von`} aria-label="Von" required kompakt value={entwurf.startZeit} onChange={wert => aendern('startZeit', wert)} />
                                </div>
                                <div>
                                    <label htmlFor={`${feldId}-bis`} className={FELD_BESCHRIFTUNG}>Bis</label>
                                    <TimeInput id={`${feldId}-bis`} aria-label="Bis" required kompakt value={entwurf.endeZeit} onChange={wert => aendern('endeZeit', wert)}
                                        error={fehlerAmEnde || undefined} />
                                </div>
                            </div>
                        )}

                        <div>
                            <p className={FELD_BESCHRIFTUNG}>Farbe</p>
                            <div className="flex flex-wrap gap-2" role="group" aria-label="Farbe">
                                {TERMIN_FARBEN.map(f => {
                                    const gewaehlt = entwurf.farbe === f.wert;
                                    return (
                                        <button key={f.wert} type="button" aria-label={f.name} aria-pressed={gewaehlt} title={f.name}
                                            onClick={() => aendern('farbe', f.wert)}
                                            className={cn(
                                                'flex h-8 w-8 items-center justify-center rounded-full transition-shadow focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2',
                                                gewaehlt && 'ring-2 ring-slate-900 ring-offset-2',
                                            )}
                                            style={{ backgroundColor: f.wert }}>
                                            {gewaehlt && <Check aria-hidden="true" className="h-4 w-4 text-white" />}
                                        </button>
                                    );
                                })}
                            </div>
                        </div>

                        <div>
                            <label htmlFor={`${feldId}-beschreibung`} className={FELD_BESCHRIFTUNG}>Beschreibung</label>
                            <textarea id={`${feldId}-beschreibung`} value={entwurf.beschreibung} onChange={e => aendern('beschreibung', e.target.value)}
                                placeholder="Was ist zu tun, was mitnehmen …" rows={3} maxLength={2000}
                                className="w-full resize-none rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-rose-500 focus:outline-none focus:ring-2 focus:ring-rose-500" />
                        </div>
                    </fieldset>

                    <fieldset className="min-w-0 space-y-5">
                        <legend className={SPALTEN_TITEL}>Mit wem und wozu</legend>
                        <TerminVerknuepfungen entwurf={entwurf} termin={termin} onAendern={aendern} />
                        <TeilnehmerAuswahl mitarbeiter={mitarbeiter} ausgewaehlt={entwurf.teilnehmerIds} onAendern={ids => aendern('teilnehmerIds', ids)} />
                    </fieldset>
                </fieldset>
            </div>

            <DialogFooter className="gap-2 border-t border-slate-200 bg-slate-50 px-6 py-4 rounded-b-2xl">
                <Button variant="outline" size="sm" onClick={onSchliessen} disabled={speichert}>Abbrechen</Button>
                <span title={gesperrtGrund}>
                    <Button size="sm" onClick={() => void speichern()} disabled={!!gesperrtGrund || speichert}>
                        {speichert
                            ? <Loader2 aria-hidden="true" className="mr-1.5 h-4 w-4 motion-safe:animate-spin" />
                            : <Save aria-hidden="true" className="mr-1.5 h-4 w-4" />}
                        Speichern
                    </Button>
                </span>
            </DialogFooter>
        </Dialog>
    );
}
