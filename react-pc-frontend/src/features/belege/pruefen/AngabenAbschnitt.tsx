import { useState, type ReactNode } from 'react';
import { ChevronDown, Lock } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Input } from '../../../components/ui/input';
import { Textarea } from '../../../components/ui/textarea';
import { formatDatum } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import { nettoAusBrutto } from '../../../lib/mwst';
import { validateDecimalInput } from '../../../lib/numberInput';
import { cn } from '../../../lib/utils';
import type { Beleg } from '../../../types';
import { belegName } from '../belegName';
import { bruttoVon, mitBetraegen, mitMwstSatz, mitNetto, type FeldFehler, type PruefFormular } from './pruefFormular';

interface Props {
    beleg: Beleg;
    f: PruefFormular;
    setze: (teil: Partial<PruefFormular>) => void;
    fest: boolean;
    fehler: FeldFehler;
    /** Absage des Servers, z. B. abgeschlossener Monat: Datum und Notiz klappen auf, dort liegt der Ausweg. */
    absage?: string | null;
}

const SAETZE = [19, 7, 0];

function Feld({ titel, vonKi, breit, children }: { titel: string; vonKi?: boolean; breit?: boolean; children: ReactNode }) {
    return (
        <div className={cn(breit && 'sm:col-span-2')}>
            <p className="mb-1 flex items-center justify-between gap-2 text-sm font-medium text-slate-900">
                {titel}{vonKi && <span className="text-xs font-normal text-slate-600">von der KI gelesen</span>}
            </p>
            {children}
        </div>
    );
}

const satzVon = (f: PruefFormular) => {
    const geprueft = validateDecimalInput(f.mwstSatz, { label: 'MwSt-Satz' });
    return geprueft.valid ? geprueft.value : null;
};

/** Was auf dem Beleg steht, erst als Zusammenfassung zum Vergleichen, auf Klick zum Bearbeiten. */
export function AngabenAbschnitt({ beleg, f, setze, fest, fehler, absage = null }: Props) {
    const [aufgeklappt, setOffen] = useState(!fest && (!f.betragBrutto.trim() || !f.belegDatum));
    const [gesehen, setGesehen] = useState(absage);
    if (absage !== gesehen) {
        setGesehen(absage);
        if (absage) setOffen(true);
    }
    // Ein Fehler am Feld bleibt sichtbar, bis er behoben ist.
    const offen = aufgeklappt || Object.keys(fehler).length > 0;
    const brutto = bruttoVon(f);
    const satz = satzVon(f);
    const netto = brutto !== null && satz !== null ? nettoAusBrutto(brutto, satz) : null;
    const art = [f.belegNummer && `Nr. ${f.belegNummer}`, f.belegDatum && `vom ${formatDatum(f.belegDatum)}`].filter(Boolean).join(' ');

    return (
        <section aria-label="Angaben">
            <div className="flex items-start justify-between gap-4">
                <div className="min-w-0">
                    <p className="break-words text-lg font-semibold leading-snug text-slate-900">{f.lieferantName || belegName(beleg)}</p>
                    <p className="mt-0.5 text-sm text-slate-600">{art || 'Ohne Datum'}</p>
                    {f.beschreibung && f.beschreibung !== belegName(beleg) && <p className="mt-0.5 text-sm text-slate-600">{f.beschreibung}</p>}
                </div>
                <div className="shrink-0 text-right">
                    <p className="text-xl font-semibold tabular-nums text-slate-900">{brutto === null ? 'Betrag fehlt' : formatEur(brutto)}</p>
                    {netto !== null && <p className="mt-0.5 text-sm tabular-nums text-slate-600">netto {formatEur(netto)}, {f.mwstSatz} % MwSt</p>}
                </div>
            </div>
            <Button type="button" variant="ghost" size="sm" aria-expanded={offen} onClick={() => setOffen(!offen)} className="-ml-3 mt-1 text-rose-700 max-lg:min-h-11">
                <ChevronDown className={cn('h-4 w-4', offen && 'rotate-180')} aria-hidden="true" />{offen ? 'Angaben zuklappen' : fest ? 'Angaben ansehen' : 'Angaben bearbeiten'}
            </Button>
            {offen && (
                <div className="mt-2 grid gap-3 rounded-lg border border-slate-200 p-3 sm:grid-cols-2">
                    <Feld titel="Betrag" vonKi={beleg.kiBetragBrutto != null && beleg.kiBetragBrutto === brutto}>
                        <DecimalInput aria-label="Betrag" error={fehler.betragBrutto} value={f.betragBrutto} disabled={fest} onChange={(betragBrutto) => setze(mitBetraegen(beleg, f, { betragBrutto }))} className="font-semibold tabular-nums disabled:bg-slate-100" />
                    </Feld>
                    <Feld titel="Datum auf dem Beleg" vonKi={Boolean(beleg.kiBelegdatum) && beleg.kiBelegdatum === f.belegDatum}>
                        <DatePicker aria-label="Datum auf dem Beleg" error={fehler.belegDatum} value={f.belegDatum} disabled={fest} onChange={(belegDatum) => setze({ belegDatum })} />
                    </Feld>
                    <Feld titel="MwSt-Satz (%)">
                        <div className="flex items-center gap-1.5">
                            {SAETZE.map((s) => (
                                <button key={s} type="button" disabled={fest} aria-pressed={satz === s} onClick={() => setze(mitMwstSatz(f, s))}
                                    className={cn('min-h-9 whitespace-nowrap rounded-lg border px-2.5 text-sm transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:opacity-60 max-lg:min-h-11',
                                        satz === s ? 'border-rose-300 bg-rose-50 font-semibold text-rose-700' : 'border-slate-200 text-slate-700 enabled:hover:border-rose-300')}>{s} %</button>
                            ))}
                            <DecimalInput aria-label="MwSt-Satz (%)" error={fehler.mwstSatz} value={f.mwstSatz} disabled={fest} nullBehalten onChange={(mwstSatz) => setze(mitBetraegen(beleg, f, { mwstSatz }))} className="min-w-0 disabled:bg-slate-100" />
                        </div>
                    </Feld>
                    <Feld titel="Netto">
                        <DecimalInput aria-label="Netto" error={fehler.betragNetto} value={f.betragNetto} disabled={fest} onChange={(betragNetto) => setze(mitNetto(f, betragNetto))} className="tabular-nums disabled:bg-slate-100" />
                    </Feld>
                    <Feld titel="Nummer auf dem Beleg">
                        <Input aria-label="Nummer auf dem Beleg" value={f.belegNummer} disabled={fest} onChange={(e) => setze({ belegNummer: e.target.value })} className="disabled:bg-slate-100" />
                    </Feld>
                    <Feld titel="Beschreibung">
                        <Input aria-label="Beschreibung" value={f.beschreibung} disabled={fest} onChange={(e) => setze({ beschreibung: e.target.value })} placeholder="z. B. Schrauben, Tanken" className="disabled:bg-slate-100" />
                    </Feld>
                    <Feld titel="Notiz" breit>
                        <Textarea aria-label="Notiz" value={f.notiz} onChange={(e) => setze({ notiz: e.target.value })} />
                    </Feld>
                    {fest && <p className="flex gap-1.5 text-sm text-slate-600 sm:col-span-2"><Lock className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />Der Monat ist abgeschlossen. Hier lässt sich nur noch die Notiz bearbeiten.</p>}
                </div>
            )}
        </section>
    );
}
