import { Minus, Plus } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Input } from '../../../components/ui/input';
import { Schalter } from '../../../components/ui/schalter';
import { heuteIso } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';
import { FormFeld } from '../buchen/FormFeld';
import type { Zaehlung } from './useZaehlung';
import { mitStueck, STUECKE, stueckName } from './zaehlung';

/** Zählzettel: je Schein und Münze die Stückzahl, darunter live der Vergleich mit dem Kassenbuch. */
export function ZaehlFelder({ z, mitTag }: { z: Zaehlung; mitTag: boolean }) {
    const { anzahlen, setAnzahlen, gezaehlt, erwartet, differenz } = z;
    const abweichung = differenz !== null && differenz !== 0 && z.beruehrt;
    return (
        <div className="space-y-5">
            {mitTag && (
                <FormFeld titel="Für welchen Tag?" hinweis="Abends gezählt und erst am nächsten Tag eingetragen? Dann wähl den Vortag.">
                    <DatePicker aria-label="Für welchen Tag?" value={z.stichtag} onChange={z.setStichtag} max={heuteIso()} />
                </FormFeld>
            )}
            <ul aria-label="Scheine und Münzen" className="grid gap-x-6 gap-y-1.5 sm:grid-cols-2">
                {STUECKE.map((wert) => {
                    const name = stueckName(wert);
                    return (
                        <li key={wert} className="flex items-center gap-2">
                            <span className="w-14 shrink-0 text-right text-sm font-medium tabular-nums text-slate-900">{name}</span>
                            <Button type="button" variant="outline" size="sm" aria-label={`${name} weniger`} className="h-10 w-10 shrink-0 p-0 max-sm:h-11 max-sm:w-11" onClick={() => setAnzahlen(mitStueck(anzahlen, wert, -1))}><Minus className="h-4 w-4" aria-hidden="true" /></Button>
                            <DecimalInput aria-label={`Anzahl ${name}`} integer min={0} placeholder="0" value={anzahlen[String(wert)] ?? ''} onChange={(text) => setAnzahlen({ ...anzahlen, [String(wert)]: text })} className="h-10 min-w-0 text-center tabular-nums max-sm:h-11" />
                            <Button type="button" variant="outline" size="sm" aria-label={`${name} mehr`} className="h-10 w-10 shrink-0 p-0 max-sm:h-11 max-sm:w-11" onClick={() => setAnzahlen(mitStueck(anzahlen, wert, 1))}><Plus className="h-4 w-4" aria-hidden="true" /></Button>
                        </li>
                    );
                })}
            </ul>
            <dl aria-live="polite" className="divide-y divide-slate-200 rounded-lg bg-slate-50 px-3 text-sm tabular-nums">
                <div className="flex justify-between py-2"><dt className="text-slate-600">Gezählt</dt><dd className="font-semibold text-slate-900">{gezaehlt === null ? '–' : formatEur(gezaehlt)}</dd></div>
                <div className="flex justify-between py-2"><dt className="text-slate-600">Laut Kassenbuch</dt><dd className="text-slate-900">{erwartet === null ? '–' : formatEur(erwartet)}</dd></div>
                <div className="flex justify-between py-2"><dt className="text-slate-600">Unterschied</dt>
                    <dd className={cn('font-semibold', !z.beruehrt || differenz === null ? 'text-slate-900' : abweichung ? 'text-amber-800' : 'text-emerald-700')}>{!z.beruehrt || differenz === null ? '–' : differenz === 0 ? 'keiner' : formatEur(differenz)}</dd></div>
            </dl>
            {abweichung && (
                <div className="space-y-3 rounded-lg border border-amber-200 bg-amber-50 p-3">
                    <p className="text-sm text-amber-950"><strong>{differenz < 0 ? `Es fehlen ${formatEur(-differenz)}.` : `Es liegen ${formatEur(differenz)} zu viel in der Kasse.`}</strong> {differenz < 0 ? 'Fehlt vielleicht noch ein Bon?' : 'Fehlt vielleicht noch eine Einnahme?'}</p>
                    <FormFeld titel="Woran liegt das?"><Input aria-label="Woran liegt das?" value={z.grund} maxLength={1000} onChange={(e) => z.setGrund(e.target.value)} placeholder="z. B. Wechselgeld verzählt" /></FormFeld>
                    <Schalter an={z.ausbuchen} onChange={z.setAusbuchen} beschriftung="Beim Speichern wird der Unterschied ausgebucht." />
                </div>
            )}
        </div>
    );
}
