import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { ChevronLeft, ChevronRight, CircleCheck } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogTitle } from '../../../components/ui/dialog';
import { LadenOderFehler } from '../../../components/ui/laden-oder-fehler';
import { useToast } from '../../../components/ui/toast';
import { formatEur } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';
import type { Beleg } from '../../../types';
import { HANDY_VOLLBILD } from '../../kasse/buchen/fensterMasse';
import { useVerwerfenFrage } from '../../kasse/buchen/useVerwerfenFrage';
import { WechselSperre } from '../../kasse/buchen/WechselSperre';
import { useKassenstand } from '../../kasse/useKassenstand';
import type { BelegAnsicht } from '../belegeApi';
import { PruefBeleg, type PruefStammdaten } from './PruefBeleg';
import { speicherMeldung, type SpeicherMeldung } from './speicherMeldung';
import { useBelegDetail } from './useBelegDetail';
import type { Gespeichert } from './usePruefFormular';
import { usePruefStapel } from './usePruefStapel';

/** Rahmen und Schutz vor Datenverlust, gleich für den Stapel und den einzelnen Beleg. */
function usePruefRahmen(onClose: () => void) {
    const frage = useVerwerfenFrage();
    const [ungespeichert, setUngespeichert] = useState(false);
    /** Gilt sofort, auch bevor React neu zeichnet: Sonst hielte die Sperre das eigene Schließen auf. */
    const offen = useRef(false);
    const merke = (wert: boolean) => { offen.current = wert; setUngespeichert(wert); };
    const erstFragen = async (danach: () => void) => {
        if (offen.current && !await frage()) return;
        merke(false);
        danach();
    };
    return {
        merke, erstFragen,
        schliesse: () => void erstFragen(onClose),
        sperre: ungespeichert ? <WechselSperre aktiv={() => offen.current} frage={frage} /> : null,
    };
}

function Rahmen({ titel, kopf, grund, sperre, onClose, children }: { titel: string; kopf?: ReactNode; grund?: string; sperre: ReactNode; onClose: () => void; children: ReactNode }) {
    const id = useId();
    return (
        <Dialog open onOpenChange={(offen) => { if (!offen) onClose(); }} aria-labelledby={id} className={cn('h-[calc(100vh-2rem)] w-full max-w-[1500px] overflow-hidden p-0', HANDY_VOLLBILD)}>
            {sperre}
            <header className="flex shrink-0 flex-wrap items-center gap-x-6 gap-y-2 border-b border-slate-200 px-5 py-3 pr-14">
                <DialogTitle id={id} className="leading-snug text-slate-900">{titel}</DialogTitle>
                {kopf}
                {grund && <p className="w-full text-sm text-slate-700">{grund}</p>}
            </header>
            {children}
        </Dialog>
    );
}

function Fortschritt({ erledigt, gesamt, onBlaettern }: { erledigt: number; gesamt: number; onBlaettern: ((richtung: 1 | -1) => void) | null }) {
    const text = `${erledigt} von ${gesamt} erledigt`;
    return (
        <div className="flex min-w-0 flex-1 items-center gap-3">
            <div role="progressbar" aria-label="Fortschritt" aria-valuemin={0} aria-valuemax={gesamt} aria-valuenow={erledigt} aria-valuetext={text} className="h-1.5 max-w-60 flex-1 overflow-hidden rounded-full bg-slate-200">
                <div className="h-full rounded-full bg-emerald-600" style={{ width: `${gesamt ? (erledigt / gesamt) * 100 : 0}%` }} />
            </div>
            <span className="whitespace-nowrap text-sm tabular-nums text-slate-700">{text}</span>
            {onBlaettern && (
                <div className="ml-auto flex gap-1 max-sm:hidden">
                    <Button type="button" variant="outline" size="sm" aria-label="Vorheriger Beleg" title="Vorheriger Beleg" className="max-lg:min-h-11 max-lg:min-w-11" onClick={() => onBlaettern(-1)}><ChevronLeft className="h-4 w-4" aria-hidden="true" /></Button>
                    <Button type="button" variant="outline" size="sm" aria-label="Nächster Beleg" title="Nächster Beleg" className="max-lg:min-h-11 max-lg:min-w-11" onClick={() => onBlaettern(1)}><ChevronRight className="h-4 w-4" aria-hidden="true" /></Button>
                </div>
            )}
        </div>
    );
}

function Fertig({ titel, erledigt, summe, bestand, knopf, onClose }: { titel: string; erledigt: number; summe: number | null; bestand: number | null; knopf: string; onClose: () => void }) {
    const knopfRef = useRef<HTMLButtonElement>(null);
    useEffect(() => { knopfRef.current?.focus(); }, []);
    return (
        <div className="flex flex-1 flex-col items-center justify-center gap-3 p-8 text-center">
            <CircleCheck className="h-14 w-14 text-emerald-600" aria-hidden="true" />
            <div role="status" className="space-y-3">
            <h3 className="text-xl font-semibold text-slate-900">{titel}</h3>
            {erledigt > 0 && <p className="text-slate-700">{erledigt} erledigt{summe !== null && `, zusammen ${formatEur(summe)}`}.{bestand !== null && ` In der Kasse sind jetzt ${formatEur(bestand)}.`}</p>}
            </div>
            <Button ref={knopfRef} type="button" className="mt-2 min-h-11" onClick={onClose}>{knopf}</Button>
        </div>
    );
}

/** Was mit dem vorigen Beleg passiert ist. Steht im Kopf statt als Einblendung, die sonst den nächsten Beleg verdeckt. */
function VorigerBeleg({ text }: { text: string }) {
    return (
        <p role="status" className={cn('min-w-0 items-center gap-2 text-sm text-emerald-800', text ? 'flex max-sm:w-full' : 'sr-only')}>
            {text && <CircleCheck className="h-4 w-4 shrink-0" aria-hidden="true" />}{text}
        </p>
    );
}

const zeigeMeldung = (toast: ReturnType<typeof useToast>, { art, text, ziel }: SpeicherMeldung, springe: ((pfad: string) => void) | null) =>
    toast[art](text, ziel && springe ? { aktion: { label: ziel.label, onClick: () => springe(ziel.pfad) } } : undefined);

const OHNE_DATUM_GRUND = 'Ohne Datum gehört ein Beleg in keinen Monat. Trag es ein, dann geht der Abschluss weiter.';

interface StapelProps {
    titel: string;
    quellen: BelegAnsicht[];
    /** Beleg, mit dem es losgeht; ohne Angabe der oberste. */
    start?: number;
    stammdaten: PruefStammdaten;
    fertigKnopf?: string;
    /** Der offene Beleg hat gewechselt (steht in der Adresse). */
    onAktiv?: (id: number) => void;
    onClose: () => void;
    /** Ein Beleg ist gespeichert oder verworfen: Zahlen und Listen dahinter neu laden. */
    onGeaendert: () => void;
    onSpringe?: (pfad: string) => void;
}

/** „Der Reihe nach prüfen“: führt durch alle offenen Belege, mit Fortschritt und klarem Ende. */
export function PruefFenster({ titel, quellen, start, stammdaten, fertigKnopf = 'Schließen', onAktiv, onClose, onGeaendert, onSpringe }: StapelProps) {
    const toast = useToast();
    const rahmen = usePruefRahmen(onClose);
    const { stapel, aktuell, offen, laedt, fehler, erneut, weiter, erledigt } = usePruefStapel(quellen, start);
    const detail = useBelegDetail(aktuell?.id ?? null);
    const { stand, neuLaden: standNeu } = useKassenstand();
    const [vorigerBeleg, setVorigerBeleg] = useState('');
    const bar = quellen.includes('bar');
    /** Vom Abschluss aus: Hier zählt nur das Datum, geprüft kann der Beleg schon sein. */
    const ohneDatum = quellen.includes('ohnedatum');
    const aktivId = aktuell?.id;
    const meldeAktiv = useRef(onAktiv);
    useEffect(() => { meldeAktiv.current = onAktiv; });
    useEffect(() => { if (aktivId !== undefined) meldeAktiv.current?.(aktivId); }, [aktivId]);

    const nachher = (beleg: Beleg, zaehlt: boolean) => { erledigt(beleg, zaehlt); standNeu(); onGeaendert(); };
    const gespeichert = (ergebnis: Gespeichert) => {
        const meldung = speicherMeldung(ergebnis.beleg, ergebnis);
        // Zwischendurch keinen Sprung anbieten, der den Stapel verlässt.
        const imKopf = offen > 1 && meldung.art === 'success';
        setVorigerBeleg(imKopf ? meldung.text : '');
        if (!imKopf) zeigeMeldung(toast, meldung, offen <= 1 && onSpringe ? onSpringe : null);
        // Nur zwischengespeichert: bleibt offen, der nächste kommt trotzdem dran.
        if (ergebnis.geprueft || (ohneDatum && ergebnis.beleg.belegDatum)) nachher(ergebnis.beleg, !ergebnis.verlaesstKasse); else { weiter(1); onGeaendert(); }
    };

    const fertig = stapel !== null && !laedt && !fehler && aktuell === null;
    return (
        <Rahmen titel={titel} grund={ohneDatum && !fertig ? OHNE_DATUM_GRUND : undefined} sperre={rahmen.sperre} onClose={rahmen.schliesse}
            kopf={stapel && stapel.gesamt > 0 && <><Fortschritt erledigt={stapel.erledigt.length} gesamt={stapel.gesamt} onBlaettern={offen > 1 ? (r) => void rahmen.erstFragen(() => weiter(r)) : null} /><VorigerBeleg text={fertig ? '' : vorigerBeleg} /></>}>
            {fertig ? <Fertig titel={bar ? 'Alle Bar-Bons sind geprüft' : ohneDatum ? 'Alle Belege ohne Datum sind erledigt' : 'Alle Belege sind geprüft'}
                erledigt={stapel.erledigt.length} summe={ohneDatum ? null : stapel.summe} bestand={bar ? stand?.saldo ?? null : null} knopf={fertigKnopf} onClose={onClose} />
                : detail.beleg ? (
                    <PruefBeleg key={detail.beleg.id} beleg={detail.beleg} stammdaten={stammdaten} stand={stand} onStandNeu={() => { standNeu(); onGeaendert(); }} weitere={offen > 1} gemischt={ohneDatum}
                        onUeberspringen={() => void rahmen.erstFragen(offen > 1 ? () => weiter(1) : onClose)}
                        onUngespeichert={rahmen.merke} onGespeichert={gespeichert} onVerworfen={(beleg) => { setVorigerBeleg(''); toast.success('Beleg verworfen.'); nachher(beleg, false); }} />
                ) : <div className="flex-1 p-6"><LadenOderFehler text="Beleg wird geladen" fehler={fehler ?? detail.fehler} onErneut={fehler ? erneut : detail.neuLaden} /></div>}
        </Rahmen>
    );
}

interface EinzelProps extends Pick<StapelProps, 'stammdaten' | 'onClose' | 'onGeaendert' | 'onSpringe'> {
    belegId: number;
}

/** Einen schon geprüften Beleg noch einmal bearbeiten, im selben Fenster ohne Stapel. */
export function BelegBearbeitenFenster({ belegId, stammdaten, onClose, onGeaendert, onSpringe }: EinzelProps) {
    const toast = useToast();
    const rahmen = usePruefRahmen(onClose);
    const { beleg, fehler, neuLaden } = useBelegDetail(belegId);
    const { stand, neuLaden: standNeu } = useKassenstand();
    const gespeichert = (ergebnis: Gespeichert) => {
        zeigeMeldung(toast, speicherMeldung(ergebnis.beleg, ergebnis), onSpringe ?? null);
        onGeaendert();
        onClose();
    };
    return (
        <Rahmen titel="Beleg bearbeiten" sperre={rahmen.sperre} onClose={rahmen.schliesse}>
            {beleg ? (
                <PruefBeleg key={beleg.id} beleg={beleg} stammdaten={stammdaten} stand={stand} onStandNeu={() => { standNeu(); onGeaendert(); }} weitere={null} onUeberspringen={onClose}
                    onUngespeichert={rahmen.merke} onGespeichert={gespeichert} onVerworfen={() => { toast.success('Beleg verworfen.'); onGeaendert(); onClose(); }} />
            ) : <div className="flex-1 p-6"><LadenOderFehler text="Beleg wird geladen" fehler={fehler} onErneut={neuLaden} /></div>}
        </Rahmen>
    );
}
