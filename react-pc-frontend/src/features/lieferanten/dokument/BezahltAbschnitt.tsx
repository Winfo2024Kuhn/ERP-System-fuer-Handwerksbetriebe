import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Select } from '../../../components/ui/select-custom';
import { formatEur } from '../../../lib/dezimalZahl';
import { heuteIso } from '../../../lib/datum';
import { ZAHLUNGSARTEN } from '../../../lib/zahlungsart';
import { BezahltHaken } from '../BezahltHaken';
import { berechne, setzeBezahlt } from './dokumentFormular';
import type { AbschnittProps } from './abschnittProps';

interface Props extends AbschnittProps {
    /** Gespeicherter Stand: beim Eingang automatisch als bezahlt erkannt. */
    automatischErkannt: boolean;
    gespeicherteZahlungsart: string | null | undefined;
}

/** Auswahl der Zahlungsarten; ein gespeicherter freier Text bleibt als eigene Möglichkeit erhalten. */
function zahlungsartOptionen(aktuell: string) {
    const optionen: { value: string; label: string }[] = [{ value: '', label: 'Keine Angabe' }, ...ZAHLUNGSARTEN];
    if (aktuell && !optionen.some(o => o.value === aktuell)) optionen.push({ value: aktuell, label: aktuell });
    return optionen;
}

/** Haken „Bereits bezahlt“ und, wenn gesetzt, wann, wie und wie viel bezahlt wurde. */
export function BezahltAbschnitt({ formular, setFormular, gesperrt, fehler, automatischErkannt, gespeicherteZahlungsart }: Props) {
    const b = berechne(formular);
    const mitSkontoMoeglich = formular.skontoProzent.trim() !== '';

    return (
        <section className="space-y-3">
            <BezahltHaken
                bezahlt={formular.bezahlt}
                onChange={bezahlt => setFormular(f => setzeBezahlt(f, bezahlt, heuteIso()))}
                disabled={gesperrt}
                automatischErkannt={automatischErkannt}
                zahlungsart={gespeicherteZahlungsart}
            />
            {formular.bezahlt && (
                <div className="space-y-3 pl-6">
                    <div className="grid grid-cols-2 gap-3">
                        <div>
                            <span className="mb-1 block text-sm font-medium text-slate-700">Bezahlt am</span>
                            <DatePicker value={formular.bezahltAm} onChange={wert => setFormular(f => ({ ...f, bezahltAm: wert }))}
                                aria-label="Bezahlt am" disabled={gesperrt} />
                            {!formular.bezahltAm && <p className="mt-1 text-xs text-slate-500">Leer lassen = heute</p>}
                        </div>
                        <div>
                            <span className="mb-1 block text-sm font-medium text-slate-700">Zahlungsart</span>
                            <Select value={formular.zahlungsart} onChange={wert => setFormular(f => ({ ...f, zahlungsart: wert }))}
                                options={zahlungsartOptionen(formular.zahlungsart)} aria-label="Zahlungsart" disabled={gesperrt} />
                        </div>
                    </div>
                    {mitSkontoMoeglich && (
                        <label className="flex cursor-pointer items-center gap-2 text-sm text-slate-700">
                            <input type="checkbox" checked={formular.mitSkonto} disabled={gesperrt}
                                onChange={e => setFormular(f => ({ ...f, mitSkonto: e.target.checked }))}
                                className="h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500" />
                            Mit Skonto bezahlt
                        </label>
                    )}
                    {formular.gezahltAbweichend ? (
                        <div className="flex items-start gap-2">
                            <div className="w-40">
                                <DecimalInput label="Gezahlter Betrag" value={formular.gezahltBetrag} placeholder="0,00" disabled={gesperrt}
                                    error={fehler.gezahltBetrag} className="text-right tabular-nums"
                                    onChange={wert => setFormular(f => ({ ...f, gezahltBetrag: wert }))} />
                            </div>
                            <button type="button" disabled={gesperrt}
                                onClick={() => setFormular(f => ({ ...f, gezahltAbweichend: false, gezahltBetrag: '' }))}
                                className="mt-8 text-sm text-rose-700 hover:underline disabled:cursor-not-allowed disabled:opacity-50">
                                Wieder berechnen
                            </button>
                        </div>
                    ) : (
                        <p className="flex flex-wrap items-center gap-2 text-sm text-slate-700">
                            {b.gezahlt != null && <span className="tabular-nums">Gezahlt: {formatEur(b.gezahlt)}</span>}
                            <button type="button" disabled={gesperrt}
                                onClick={() => setFormular(f => ({ ...f, gezahltAbweichend: true, gezahltBetrag: '' }))}
                                className="text-rose-700 hover:underline disabled:cursor-not-allowed disabled:opacity-50">
                                Betrag weicht ab
                            </button>
                        </p>
                    )}
                </div>
            )}
        </section>
    );
}
