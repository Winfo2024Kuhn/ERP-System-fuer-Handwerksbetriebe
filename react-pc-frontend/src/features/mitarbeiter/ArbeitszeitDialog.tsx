import { Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { DatePicker } from '../../components/ui/datepicker';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { ArbeitszeitFelder } from '../zeitkonto/ArbeitszeitFelder';
import { BUCHUNGSZEIT_LABELS } from '../zeitkonto/arbeitszeitInput';
import type { ZeitkontoWechselErgebnis } from '../../types/zeitkonto';
import type { Zeitkonto } from './useZeitkonto';

const stunden = (wert: number) => wert.toLocaleString('de-DE', { minimumFractionDigits: 2 });

/** Dialog „Arbeitszeit ändern/einrichten“: Stichtag, Vorlage, eigene Zeiten, Vorschau und Übernehmen. */
export function ArbeitszeitDialog({ zeitkonto }: { zeitkonto: Zeitkonto }) {
    const { status, modelle, wechsel } = zeitkonto;
    const { vorlageId, abweichung, vorschau, laedt } = wechsel;
    return (
        <Dialog open={zeitkonto.arbeitszeitOffen} onOpenChange={zeitkonto.aendereOffen}>
            <DialogContent className="max-w-3xl max-h-[90vh] overflow-hidden flex flex-col">
                <DialogHeader>
                    <DialogTitle>Arbeitszeit {status?.eingerichtet ? 'ändern' : 'einrichten'}</DialogTitle>
                </DialogHeader>
                <div className="min-h-0 flex-1 overflow-y-auto pr-1 space-y-5 py-2">
                    <div className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
                        Der Stichtag entscheidet, ab wann die neue Arbeitszeit gilt. Abgeschlossene Monate bleiben unverändert; offene Monate werden danach neu gerechnet.
                    </div>
                    {status?.fuehrtZeitkonto === false && (
                        <p className="rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
                            Beim Einschalten beginnt die Arbeitszeit heute. Frühere Zeiträume bleiben unverändert.
                        </p>
                    )}
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                        <div className="space-y-1">
                            <Label className="text-xs">Gültig ab</Label>
                            <DatePicker value={wechsel.stichtag} onChange={wechsel.waehleStichtag} disabled={status?.fuehrtZeitkonto === false} />
                        </div>
                        <div className="space-y-1">
                            <Label className="text-xs">Arbeitszeit-Vorlage</Label>
                            <Select
                                value={vorlageId}
                                onChange={wechsel.waehleVorlage}
                                placeholder="Vorlage auswählen"
                                options={[
                                    ...modelle.map(modell => ({ value: String(modell.id), label: modell.bezeichnung })),
                                    { value: 'individuell', label: 'Eigene Arbeitszeit festlegen' },
                                ]}
                            />
                        </div>
                    </div>
                    {vorlageId && vorlageId !== 'individuell' && (
                        <label className="flex items-start gap-3 rounded-lg border border-slate-200 p-3 cursor-pointer hover:bg-slate-50">
                            <input type="checkbox" checked={abweichung}
                                onChange={e => wechsel.waehleAbweichung(e.target.checked)}
                                className="mt-0.5 h-5 w-5 rounded border-slate-300 text-rose-600 focus:ring-rose-500" />
                            <span className="text-sm text-slate-700">Diese Vorlage für diese Person individuell anpassen</span>
                        </label>
                    )}
                    {(vorlageId === 'individuell' || abweichung) && (
                        <div className="rounded-lg border border-slate-200 bg-slate-50 p-4 space-y-4">
                            <div>
                                <p className="text-sm font-medium text-slate-800">{abweichung ? 'Individuelle Abweichung' : 'Eigene Arbeitszeit'}</p>
                                <p className="text-xs text-slate-500 mt-1">{abweichung ? 'Die ausgewählte Vorlage bleibt als Herkunft erhalten. Diese Person erhält dafür eigene Werte.' : 'Diese Werte werden als persönlicher Zeitabschnitt gespeichert.'}</p>
                            </div>
                            <ArbeitszeitFelder value={wechsel.arbeitszeit}
                                zeitfenster={BUCHUNGSZEIT_LABELS} kompakt optionalHinweis
                                onChange={wechsel.aendereArbeitszeit} />
                        </div>
                    )}
                    {!vorlageId && (
                        <p className="rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">Bitte eine Arbeitszeit-Vorlage wählen oder eigene Zeiten festlegen.</p>
                    )}
                    {wechsel.fehler && <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">{wechsel.fehler}</p>}
                    {vorschau && <WechselVorschau vorschau={vorschau} />}
                </div>
                <DialogFooter className="shrink-0 border-t pt-4">
                    <Button variant="outline" onClick={zeitkonto.schliessen}>Abbrechen</Button>
                    {!vorschau?.gespeichert && (
                        <Button type="button" variant={vorschau ? "outline" : "default"} onClick={() => void wechsel.ladeVorschau()} disabled={laedt || !vorlageId} className={vorschau ? "border-rose-300 text-rose-700 hover:bg-rose-50" : "bg-rose-600 text-white hover:bg-rose-700"}>
                            {laedt ? <Loader2 className="w-4 h-4 mr-2 animate-spin" /> : null} Vorschau anzeigen
                        </Button>
                    )}
                    {vorschau && !vorschau.gespeichert && (
                        <Button type="button" onClick={() => void wechsel.uebernehmen()} disabled={laedt} className="bg-rose-600 text-white hover:bg-rose-700">
                            {laedt ? <Loader2 className="w-4 h-4 mr-2 animate-spin" /> : null} Jetzt übernehmen
                        </Button>
                    )}
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}

function WechselVorschau({ vorschau }: { vorschau: ZeitkontoWechselErgebnis }) {
    return (
        <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-3">
            <div>
                <p className="text-sm font-semibold text-slate-900">{vorschau.gespeichert ? 'Übernommen' : 'Vorschau'}</p>
                <p className="mt-1 text-sm text-slate-600">{vorschau.hinweis}</p>
                {vorschau.bestehendeAbwesenheiten > 0 && <p className="mt-1 text-xs text-amber-800">{vorschau.bestehendeAbwesenheiten} gebuchte Abwesenheit(en) behalten ihre bisherigen Stunden.</p>}
            </div>
            <ul className="divide-y divide-slate-100 text-sm">
                {vorschau.monate.map(monat => (
                    <li key={`${monat.jahr}-${monat.monat}`} className="flex flex-wrap justify-between gap-2 py-2 text-slate-700">
                        <span>{new Date(monat.jahr, monat.monat - 1).toLocaleDateString('de-DE', { month: 'long', year: 'numeric' })}{monat.abgeschlossen ? ' · abgeschlossen' : ''}</span>
                        <span className={monat.geaendert ? 'font-medium text-rose-700' : 'text-slate-500'}>
                            {monat.saldoNachher == null ? `${stunden(monat.saldoVorher)} Std.` : `${stunden(monat.saldoVorher)} → ${stunden(monat.saldoNachher)} Std.`}
                        </span>
                    </li>
                ))}
            </ul>
        </div>
    );
}
