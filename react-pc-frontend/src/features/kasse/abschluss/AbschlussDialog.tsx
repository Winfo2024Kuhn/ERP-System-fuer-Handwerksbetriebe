import { useCallback, useId, useState, type FormEvent, type ReactNode } from 'react';
import { CircleCheck, Loader2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogTitle } from '../../../components/ui/dialog';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Input } from '../../../components/ui/input';
import { LadeAnzeige, VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { Schrittleiste } from '../../../components/ui/schrittleiste';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { fehlerText } from '../../../lib/apiFehler';
import { heuteIso } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import { cn } from '../../../lib/utils';
import { HANDY_VOLLBILD } from '../../../components/ui/fensterMasse';
import { FormFeld } from '../buchen/FormFeld';
import { useVerwerfenFrage } from '../../../hooks/useVerwerfenFrage';
import { WechselSperre } from '../../../components/WechselSperre';
import { ladeVorschau, schliesseMonatAb } from '../kasseApi';
import type { KasseUebersicht } from '../kasseTypen';
import { monatsText, monatsWort, type Monat } from '../monat';
import { useZaehlung } from '../zaehlen/useZaehlung';
import { ZaehlFelder } from '../zaehlen/ZaehlFelder';
import type { AbschlussStapel } from './abschluss';
import { OffenesKlaeren } from './OffenesKlaeren';

const SCHRITTE = [{ id: 'klaeren', titel: 'Offenes klären' }, { id: 'zaehlen', titel: 'Kasse zählen' }, { id: 'abschliessen', titel: 'Abschließen' }] as const;
type Schritt = typeof SCHRITTE[number]['id'] | 'fertig';

interface Props {
    monat: Monat;
    uebersicht: KasseUebersicht;
    onPruefen: (stapel: AbschlussStapel) => void;
    onGehalt: () => void;
    onZuBelegen: () => void;
    onClose: () => void;
    /** Gezählt oder abgeschlossen: Zahlen und Kassenbuch neu laden. */
    onGeaendert: () => void;
}

/** Monat abschließen als geführter Ablauf: Offenes klären, Kasse zählen, abschließen, fertig. */
export function AbschlussDialog({ monat: gewaehlt, uebersicht, onPruefen, onGehalt, onZuBelegen, onClose, onGeaendert }: Props) {
    const toast = useToast();
    const id = useId();
    const frage = useVerwerfenFrage();
    // Nach dem Abschluss ist für die Seite schon der nächste Monat dran; das Fenster bleibt bei seinem.
    const [monat] = useState(gewaehlt);
    const [schritt, setSchritt] = useState<Schritt>('klaeren');
    const [bemerkung, setBemerkung] = useState('');
    const [schliesst, setSchliesst] = useState(false);
    const { daten: vorschau, laedt, fehler, neuLaden } = useGeladeneDaten(monat, useCallback((signal: AbortSignal) => ladeVorschau(monat, signal), [monat]), toast.error);
    const z = useZaehlung(() => { onGeaendert(); neuLaden(); setSchritt('abschliessen'); });

    const heuteGezaehlt = uebersicht.letzteZaehlung?.am === heuteIso();
    const wort = monatsWort(monat);
    const gesperrt = !vorschau || vorschau.abschlussMoeglich ? null
        : vorschau.anzahlUngeprueftBar > 0 ? 'Prüf zuerst die Bar-Bons.' : vorschau.anzahlUngeprueftSonstige > 0 ? 'Prüf zuerst die übrigen Belege.'
        : vorschau.anzahlOhneDatum > 0 ? 'Trag zuerst das fehlende Datum ein.' : 'Klär zuerst die offenen Punkte.';
    const beschaeftigt = z.speichert || schliesst;
    const ungespeichert = (schritt === 'zaehlen' && z.beruehrt) || (schritt === 'abschliessen' && bemerkung.trim() !== '');

    const schliesseFenster = async () => {
        if (beschaeftigt) return;
        if (!ungespeichert || await frage()) onClose();
    };
    const schliesseAb = () => {
        setSchliesst(true);
        schliesseMonatAb(monat, bemerkung).then(
            () => { setSchliesst(false); setSchritt('fertig'); onGeaendert(); },
            (err: unknown) => { setSchliesst(false); neuLaden(); toast.error(fehlerText(err, 'Der Monat konnte nicht abgeschlossen werden.')); },
        );
    };

    const lage: Record<Schritt, { knopf: string; grund: string | null; tue: () => void; neben: ReactNode }> = {
        klaeren: { knopf: 'Weiter zum Zählen', grund: gesperrt, tue: () => setSchritt('zaehlen'), neben: <Neben onClick={() => void schliesseFenster()}>Abbrechen</Neben> },
        zaehlen: heuteGezaehlt
            ? { knopf: 'Weiter zum Abschließen', grund: null, tue: () => setSchritt('abschliessen'), neben: <Neben onClick={() => setSchritt('klaeren')}>Zurück</Neben> }
            : { knopf: 'Zählung speichern', grund: z.hindernis, tue: z.speichere, neben: <><Neben gesperrt={beschaeftigt} onClick={() => setSchritt('klaeren')}>Zurück</Neben>{!z.beruehrt && <Neben onClick={() => setSchritt('abschliessen')}>Ohne Zählen weiter</Neben>}</> },
        abschliessen: { knopf: `${wort} abschließen`, grund: gesperrt, tue: schliesseAb, neben: <Neben gesperrt={beschaeftigt} onClick={() => setSchritt('zaehlen')}>Zurück</Neben> },
        fertig: { knopf: 'Zu den Belegen', grund: null, tue: onZuBelegen, neben: <Neben onClick={onClose}>Schließen</Neben> },
    };
    const { knopf, grund, tue, neben } = lage[schritt];
    const sperre = !vorschau ? '' : grund;
    const absenden = (e: FormEvent) => { e.preventDefault(); if (sperre === null && !beschaeftigt) tue(); };

    return (
        <Dialog open onOpenChange={(offen) => { if (!offen) void schliesseFenster(); }} aria-labelledby={`${id}-titel`} className={cn('w-full max-w-xl p-0', HANDY_VOLLBILD)}>
            {ungespeichert && <WechselSperre frage={frage} />}
            <form noValidate onSubmit={absenden} className="flex min-h-0 flex-1 flex-col">
                <header className="shrink-0 space-y-3 border-b border-slate-200 px-6 py-4 pr-14">
                    <DialogTitle id={`${id}-titel`} className="leading-snug text-slate-900">{monatsText(monat)} abschließen</DialogTitle>
                    <Schrittleiste kompakt schritte={schritt === 'fertig' ? SCHRITTE.map((s) => ({ ...s, zustand: 'erledigt' as const })) : SCHRITTE} aktiv={schritt} beschriftung="Schritte zum Abschluss" />
                </header>
                <div className="min-h-0 flex-1 space-y-4 overflow-y-auto px-6 py-5">
                    {!vorschau ? (fehler ? <VerbindungsHinweis text={fehler} onErneut={neuLaden} /> : <LadeAnzeige text="Monat wird geprüft" onErneut={neuLaden} />)
                    : schritt === 'klaeren' ? <OffenesKlaeren vorschau={vorschau} gehalt={uebersicht.ehegattengehalt} onPruefen={onPruefen} onGehalt={onGehalt} />
                    : schritt === 'zaehlen' ? (heuteGezaehlt
                        ? <p className="text-sm text-slate-700">Heute schon gezählt. In der Kasse sind <strong className="tabular-nums text-slate-900">{formatEur(uebersicht.bestand)}</strong>.</p>
                        : <><p className="text-sm text-slate-700">Laut Kassenbuch sind <strong className="tabular-nums text-slate-900">{formatEur(uebersicht.bestand)}</strong> in der Kasse. Zähl nach, ob das stimmt.</p><ZaehlFelder z={z} mitTag={false} /></>)
                    : schritt === 'abschliessen' ? (
                        <>
                            <dl className={cn('divide-y divide-slate-100 rounded-lg border border-slate-200 px-3 text-sm tabular-nums', laedt && 'opacity-60')}>
                                <div className="flex justify-between py-2.5"><dt className="text-slate-600">Belege, die ihre feste Nummer bekommen</dt><dd className="font-medium text-slate-900">{vorschau.anzahlFestzuschreiben}</dd></div>
                                <div className="flex justify-between py-2.5"><dt className="text-slate-600">Bargeld am Monatsende</dt><dd className="font-semibold text-slate-900">{formatEur(vorschau.endbestand)}</dd></div>
                            </dl>
                            <div className="flex items-center gap-1.5 text-sm text-slate-900">
                                <strong>Das lässt sich nicht zurücknehmen.</strong>
                                <HintergrundInfo titel="Monat abschließen" hintergrund="Alle geprüften Belege bis zum Monatsende bekommen ihre feste Nummer, auch die, die nicht bar bezahlt sind. Dazu gehören Belege aus früheren Monaten, die du erst nach deren Abschluss geprüft hast."
                                    wirkung="Das lässt sich nicht zurücknehmen. Fehler korrigierst du danach mit einem Storno." />
                            </div>
                            <FormFeld titel="Bemerkung (freiwillig)"><Input aria-label="Bemerkung (freiwillig)" value={bemerkung} maxLength={1000} onChange={(e) => setBemerkung(e.target.value)} /></FormFeld>
                        </>
                    ) : (
                        <div role="status" className="flex flex-col items-center gap-2 py-8 text-center">
                            <CircleCheck className="h-10 w-10 text-emerald-600" aria-hidden="true" />
                            <p className="text-base font-semibold text-slate-900">Die Kasse ist für {wort} abgeschlossen.</p>
                            <p className="text-sm text-slate-600">Die Unterlagen für den Steuerberater bekommst du auf der Seite Belege unter „Für den Steuerberater“.</p>
                        </div>
                    )}
                </div>
                <footer className="shrink-0 space-y-3 border-t border-slate-200 bg-slate-50 px-6 py-4 sm:rounded-b-2xl">
                    {sperre && <p id={`${id}-grund`} role="status" className="text-sm text-slate-600">{sperre}</p>}
                    <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
                        {neben}
                        <Button type="submit" disabled={sperre !== null || beschaeftigt} aria-describedby={sperre ? `${id}-grund` : undefined} className="max-sm:min-h-11">
                            {beschaeftigt && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}{knopf}
                        </Button>
                    </div>
                </footer>
            </form>
        </Dialog>
    );
}

function Neben({ onClick, gesperrt, children }: { onClick: () => void; gesperrt?: boolean; children: ReactNode }) {
    return <Button type="button" variant="outline" disabled={gesperrt} className="max-sm:min-h-11" onClick={onClick}>{children}</Button>;
}
