import { useMemo } from 'react';
import { Calculator, ChevronLeft, ChevronRight, Lock } from 'lucide-react';
import { baueJournal } from '../../components/kasse/journalSaldo';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { StatusChip } from '../../components/ui/status-chip';
import { SuchFeld } from '../../components/ui/such-feld';
import { formatDatum, heuteIso } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import type { Kassenbuch } from '../../types';
import { abschlussMonat } from './abschluss/abschluss';
import { KassenbuchTabelle } from './KassenbuchTabelle';
import { monatsText, monatsWort, verschiebeMonat, type Monat } from './monat';

interface Props {
    monat: Monat;
    suche: string;
    kassenbuch: Kassenbuch | null;
    veraltet: boolean;
    fehler: string | null;
    onMonat: (monat: Monat) => void;
    onSuche: (text: string) => void;
    onOeffne: (belegId: number) => void;
    onZaehlen: () => void;
    onAbschluss: () => void;
    onNeuLaden: () => void;
}

/** Das Kassenbuch eines Monats mit Monatswechsel, Suche, Zählen und Abschluss. */
export function KassenbuchKarte({ monat, suche, kassenbuch, veraltet, fehler, onMonat, onSuche, onOeffne, onZaehlen, onAbschluss, onNeuLaden }: Props) {
    const zeilen = useMemo(() => baueJournal(kassenbuch?.bewegungen ?? [], suche).reverse(), [kassenbuch, suche]);
    const letzter = kassenbuch?.letzterAbschluss ?? null;
    const zu = letzter !== null && monat <= letzter;
    const naechster = abschlussMonat(letzter, heuteIso());
    return (
        <Card className="min-w-0 overflow-hidden">
            <div className="flex flex-wrap items-center gap-x-4 gap-y-3 border-b border-slate-200 p-4">
                <h2 className="text-lg font-semibold text-slate-900">Kassenbuch</h2>
                <div className="flex items-center gap-1">
                    <Button type="button" variant="ghost" size="sm" aria-label="Voriger Monat" title="Voriger Monat" className="h-10 w-10 p-0 max-sm:h-11 max-sm:w-11" onClick={() => onMonat(verschiebeMonat(monat, -1))}><ChevronLeft className="h-5 w-5" aria-hidden="true" /></Button>
                    <span aria-live="polite" className="min-w-32 text-center font-medium text-slate-900">{monatsText(monat)}</span>
                    <Button type="button" variant="ghost" size="sm" aria-label="Nächster Monat" title="Nächster Monat" className="h-10 w-10 p-0 max-sm:h-11 max-sm:w-11" onClick={() => onMonat(verschiebeMonat(monat, 1))}><ChevronRight className="h-5 w-5" aria-hidden="true" /></Button>
                </div>
                {zu && <StatusChip art="neutral" symbol={Lock}>Abgeschlossen</StatusChip>}
                <SuchFeld wert={suche} onSuche={onSuche} beschriftung="Kassenbuch durchsuchen" platzhalter="Laden, Kunde, Zweck" className="min-w-0 flex-1 basis-52 lg:max-w-xs" />
                <div className="flex flex-wrap gap-2 max-sm:w-full lg:ml-auto">
                    <Button type="button" variant="outline" size="sm" className="max-sm:min-h-11 max-sm:flex-1" onClick={onZaehlen}><Calculator className="h-4 w-4" aria-hidden="true" />Kasse zählen</Button>
                    <Button type="button" variant="outline" size="sm" className="max-sm:min-h-11 max-sm:flex-1" disabled={!kassenbuch || naechster.abWann !== null} aria-describedby="abschluss-ab" onClick={onAbschluss}><Lock className="h-4 w-4" aria-hidden="true" />{kassenbuch ? `${monatsWort(naechster.monat)} abschließen` : 'Monat abschließen'}</Button>
                </div>
                {kassenbuch && (
                    <p id="abschluss-ab" className="w-full text-sm text-slate-600">
                        {letzter ? `Abgeschlossen bis ${monatsText(letzter)}.` : 'Noch kein Monat abgeschlossen.'}
                        {naechster.abWann && ` ${monatsWort(naechster.monat)} kannst du ab ${formatDatum(naechster.abWann)} abschließen.`}
                    </p>
                )}
            </div>
            {!kassenbuch ? (fehler ? <div className="p-8"><VerbindungsHinweis text={fehler} onErneut={onNeuLaden} /></div> : <Platzhalter />) : (
                <>
                    {suche.trim() && <p role="status" className="border-b border-slate-100 bg-slate-50 px-4 py-2 text-sm text-slate-700"><strong className="font-medium">{zeilen.length} von {kassenbuch.bewegungen.length} Buchungen</strong>. Die Summen unten gelten für den ganzen Monat.</p>}
                    <KassenbuchTabelle zeilen={zeilen} veraltet={veraltet} onOeffne={onOeffne} leer={suche.trim()
                        ? <><p className="font-medium text-slate-900">Keine Buchung gefunden.</p><Button type="button" variant="outline" size="sm" className="mt-3" onClick={() => onSuche('')}>Suche leeren</Button></>
                        : <><p className="font-medium text-slate-900">Im {monatsText(monat)} gibt es noch keine Buchung.</p><p className="mt-1">Hier steht, was du bar ausgibst und einnimmst. Trag es oben mit „Geld ausgegeben“ oder „Geld eingenommen“ ein.</p></>} />
                    <dl className="grid grid-cols-2 gap-4 border-t border-slate-200 bg-slate-50 p-4 tabular-nums lg:grid-cols-4">
                        <Summe titel={`Anfang ${monatsWort(monat)}`} wert={kassenbuch.saldoStart} />
                        <Summe titel="Eingenommen" wert={kassenbuch.summeEinnahmen + kassenbuch.summePrivateinlagen} />
                        <Summe titel="Ausgegeben" wert={kassenbuch.summeAusgaben + kassenbuch.summePrivatentnahmen} />
                        <Summe titel={`Ende ${monatsWort(monat)}`} wert={kassenbuch.saldoEnde} fett />
                    </dl>
                </>
            )}
        </Card>
    );
}

const Summe = ({ titel, wert, fett }: { titel: string; wert: number; fett?: boolean }) => (
    <div className="min-w-0"><dt className="text-sm text-slate-600">{titel}</dt><dd className={fett ? 'font-bold text-slate-900' : 'font-medium text-slate-900'}>{formatEur(wert)}</dd></div>
);

const Platzhalter = () => (
    <div role="status" aria-label="Kassenbuch wird geladen" className="space-y-3 p-4">
        {Array.from({ length: 5 }, (_, i) => <div key={i} className="h-9 rounded bg-slate-100 motion-safe:animate-pulse" />)}
    </div>
);
