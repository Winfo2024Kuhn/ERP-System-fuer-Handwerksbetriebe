import { useState } from 'react';
import { CircleCheck, Printer } from 'lucide-react';
import { AuswahlKarten } from '../../../components/ui/auswahl-karten';
import { Button, LinkKnopf } from '../../../components/ui/button';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { DatePicker } from '../../../components/ui/datepicker';
import { Dialog, DialogTitle } from '../../../components/ui/dialog';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { heuteIso } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import { druckePdfAusUrl } from '../../../lib/pdfDrucken';
import { cn } from '../../../lib/utils';
import type { BelegAnhang } from '../../../types';
import { AnhaengeInfo, BelegAnhaenge } from '../../belege/BelegAnhaenge';
import { belegDateiUrl } from '../../belege/belegeApi';
import { KasseFehler } from '../anfrage';
import { bargeldLuecke } from '../bargeld';
import { BuchungsDialog } from '../buchen/BuchungsDialog';
import { FormFeld } from '../buchen/FormFeld';
import { HANDY_VOLLBILD } from '../../../components/ui/fensterMasse';
import { uebergibGehalt, ueberweiseGehalt } from '../kasseApi';
import type { FaelligesGehalt, FehlbetragQuelle } from '../kasseTypen';
import { monatsText } from '../monat';
import { useKassenstand } from '../useKassenstand';
import { EhegattengehaltInfo } from './EhegattengehaltInfo';

interface Props {
    gehalt: FaelligesGehalt;
    onClose: () => void;
    /** Gebucht oder Quittung angehängt: Zahlen und Kassenbuch neu laden. */
    onGeaendert: () => void;
}

/** Ehegattengehalt eintragen, nachdem das Geld wirklich geflossen ist; bei Bargeld danach die Lohnquittung. */
export function GehaltDialog({ gehalt, onClose, onGeaendert }: Props) {
    // Nach dem Buchen meldet die Kasse schon den nächsten Monat; das Fenster bleibt bei seinem.
    const [fest] = useState(gehalt);
    const [lohnBelegId, setLohnBelegId] = useState<number | null>(null);
    if (lohnBelegId !== null) return <Quittung belegId={lohnBelegId} gehalt={fest} onClose={onClose} onGeaendert={onGeaendert} />;
    return <Uebergabe gehalt={fest} onClose={onClose} onGebucht={(id) => { onGeaendert(); if (id === null) onClose(); else setLohnBelegId(id); }} />;
}

function Uebergabe({ gehalt, onClose, onGebucht }: { gehalt: FaelligesGehalt; onClose: () => void; onGebucht: (lohnBelegId: number | null) => void }) {
    const toast = useToast();
    const confirm = useConfirm();
    // Vorbelegt ist die Einstellung. Einmal anders gezahlt ändert nur diesen Monat.
    const [zahlweg, setZahlweg] = useState(gehalt.zahlweg);
    const bar = zahlweg === 'BAR';
    const { stand } = useKassenstand(bar);
    const [datum, setDatum] = useState(heuteIso());
    const [quelle, setQuelle] = useState<FehlbetragQuelle | null>(null);
    /** Vom Server, gilt nur für Bargeld. `null`: Die Einstellung ist Überweisung, also hier ausrechnen. */
    const [gemeldet, setGemeldet] = useState(gehalt.zahlweg === 'BAR' ? gehalt.fehlbetrag : null);
    const [speichert, setSpeichert] = useState(false);
    const fehlbetrag = gemeldet ?? (stand && gehalt.betrag !== null ? bargeldLuecke({ jetzt: stand.saldo, danach: stand.saldo - gehalt.betrag, mindestbestand: stand.mindestbestand })?.fehlt ?? 0 : 0);
    const fehlt = bar && fehlbetrag > 0;
    const danach = !bar ? undefined : stand && gehalt.betrag !== null ? stand.saldo - gehalt.betrag + (fehlt && quelle ? fehlbetrag : 0) : null;
    const name = gehalt.name ?? 'Noch nicht ausgewählt';
    const grund = gehalt.hindernis ? 'Klär das zuerst, dann kannst du das Gehalt eintragen.'
        : !datum ? 'Das Datum fehlt noch.' : datum > heuteIso() ? 'Das Datum liegt in der Zukunft. Trag das Gehalt ein, wenn es gezahlt ist.'
        : fehlt && !quelle ? 'Sag zuerst, woher das fehlende Geld kam.' : null;

    const fehler = (err: unknown) => {
        setSpeichert(false);
        if (err instanceof KasseFehler && err.fehlbetrag !== null) setGemeldet(err.fehlbetrag);
        toast.error(fehlerText(err, 'Das Gehalt konnte nicht eingetragen werden.'));
    };
    const speichern = async () => {
        if (!bar && !await confirm({
            title: 'Überweisung eintragen?', confirmLabel: 'Überweisung eintragen', variant: 'info',
            message: `Du bestätigst die Überweisung von ${formatEur(gehalt.betrag ?? 0)} an ${name} für ${monatsText(gehalt.monat)}. Das lässt sich nicht zurücknehmen.`,
        })) return;
        setSpeichert(true);
        if (bar) {
            uebergibGehalt(gehalt.monat, datum, fehlt ? quelle : null).then(({ lohnBeleg, neuerBestand }) => {
                toast.success(`Gehalt an ${name} eingetragen. In der Kasse sind jetzt ${formatEur(neuerBestand)}.`);
                onGebucht(lohnBeleg.id);
            }, fehler);
        } else {
            ueberweiseGehalt(gehalt.monat, datum).then(() => {
                toast.success(`Überweisung an ${name} eingetragen. In der Kasse ändert sich nichts.`);
                onGebucht(null);
            }, fehler);
        }
    };

    return (
        <BuchungsDialog titel={bar ? 'Ehegattengehalt übergeben' : 'Ehegattengehalt überwiesen'} info={<EhegattengehaltInfo />} danach={danach} grund={grund} speichert={speichert}
            knopf={bar ? 'Geld ist übergeben' : 'Als überwiesen eintragen'} ungespeichert={quelle !== null} onSpeichern={() => void speichern()} onClose={onClose}
            untertitel={bar ? 'Danach druckst du die Lohnquittung, lässt sie unterschreiben und hängst ein Foto an die Buchung.' : 'Trag die Überweisung ein, sobald sie raus ist. Der Kontoauszug ist der Nachweis.'}>
            <dl className="divide-y divide-slate-100 rounded-lg border border-slate-200 px-3 text-sm">
                <div className="flex justify-between gap-4 py-2.5"><dt className="text-slate-600">An wen</dt><dd className="font-medium text-slate-900">{name}</dd></div>
                <div className="flex justify-between gap-4 py-2.5"><dt className="text-slate-600">Für</dt><dd className="font-medium text-slate-900">{monatsText(gehalt.monat)}</dd></div>
                <div className="flex justify-between gap-4 py-2.5"><dt className="text-slate-600">Betrag</dt><dd className="font-semibold tabular-nums text-slate-900">{gehalt.betrag === null ? 'fehlt' : formatEur(gehalt.betrag)}</dd></div>
                <div className="flex items-center justify-between gap-4 py-1.5">
                    <dt className="text-slate-600">Wie</dt>
                    <dd className="flex flex-wrap items-center justify-end gap-x-1 font-medium text-slate-900">
                        {bar ? 'Bar aus der Kasse' : 'Überweisung'}
                        <Button type="button" variant="ghost" size="sm" className="-mr-3 text-rose-700 max-sm:min-h-11" disabled={speichert} onClick={() => { setZahlweg(bar ? 'UEBERWEISUNG' : 'BAR'); setQuelle(null); }}>{bar ? 'Doch überwiesen' : 'Doch bar gegeben'}</Button>
                    </dd>
                </div>
            </dl>
            {zahlweg !== gehalt.zahlweg && <p role="status" className="text-sm text-slate-600">Gilt nur für {monatsText(gehalt.monat)}. Deine Einstellung bleibt, wie sie ist.</p>}
            {gehalt.hindernis && (
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
                    <p>{gehalt.hindernis}</p>
                    <LinkKnopf to="/mitarbeiter" variant="outline" size="sm">Zu den Mitarbeitern</LinkKnopf>
                </div>
            )}
            <FormFeld titel={bar ? 'Übergeben am' : 'Überwiesen am'}><DatePicker aria-label={bar ? 'Übergeben am' : 'Überwiesen am'} value={datum} onChange={setDatum} max={heuteIso()} /></FormFeld>
            {fehlt && !gehalt.hindernis && (
                <div className="space-y-3 rounded-lg border border-amber-200 bg-amber-50 p-3">
                    <p className="text-sm text-amber-950"><strong>In der Kasse fehlen {formatEur(fehlbetrag)}.</strong> Woher kam das fehlende Geld? Trag nur ein, was wirklich passiert ist.</p>
                    <AuswahlKarten untereinander beschriftung="Woher kam das fehlende Geld?" wert={quelle} onChange={setQuelle} optionen={[
                        { wert: 'EIGENES_GELD', titel: 'Eigenes Geld eingelegt', text: 'Du hast privates Geld dazugelegt.' },
                        { wert: 'VON_DER_BANK', titel: 'Von der Bank geholt', text: 'Du hast es vom Geschäftskonto abgehoben.' },
                    ]} />
                </div>
            )}
        </BuchungsDialog>
    );
}

function Quittung({ belegId, gehalt, onClose, onGeaendert }: { belegId: number; gehalt: FaelligesGehalt; onClose: () => void; onGeaendert: () => void }) {
    const toast = useToast();
    const [anhaenge, setAnhaenge] = useState<BelegAnhang[]>([]);
    const url = belegDateiUrl(belegId);
    return (
        <Dialog open onOpenChange={(offen) => { if (!offen) onClose(); }} aria-label="Lohnquittung" className={cn('w-full max-w-lg p-0', HANDY_VOLLBILD)}>
            <header className="flex shrink-0 items-center gap-2 border-b border-slate-200 px-6 py-4 pr-14">
                <CircleCheck className="h-5 w-5 text-emerald-600" aria-hidden="true" />
                <DialogTitle className="leading-snug text-slate-900">Gehalt für {monatsText(gehalt.monat)} ist eingetragen</DialogTitle>
            </header>
            <ol className="min-h-0 flex-1 space-y-5 overflow-y-auto px-6 py-5 text-sm text-slate-700">
                <li className="space-y-2">
                    <p><strong className="text-slate-900">1. Lohnquittung drucken</strong> und von {gehalt.name ?? 'der Person'} unterschreiben lassen.</p>
                    <Button type="button" className="min-h-11" onClick={() => druckePdfAusUrl(url).catch((err: unknown) => toast.error(fehlerText(err, 'Die Lohnquittung konnte nicht gedruckt werden.')))}><Printer className="h-4 w-4" aria-hidden="true" />Lohnquittung drucken</Button>
                    <a href={url} target="_blank" rel="noopener noreferrer" className="ml-3 inline-flex min-h-11 items-center font-medium text-rose-700 underline">Nur ansehen</a>
                </li>
                <li className="space-y-2">
                    <p><strong className="text-slate-900">2. Unterschriebene Quittung fotografieren</strong> und anhängen. Das geht auch später: Klick dazu im Kassenbuch auf die Buchung. <AnhaengeInfo /></p>
                    <BelegAnhaenge belegId={belegId} anhaenge={anhaenge} knopf="Foto der unterschriebenen Quittung anhängen" onAngehaengt={(neu) => { setAnhaenge((alt) => [...alt, neu]); onGeaendert(); }} />
                </li>
            </ol>
            <footer className="flex shrink-0 justify-end border-t border-slate-200 bg-slate-50 px-6 py-4 sm:rounded-b-2xl">
                <Button type="button" variant="outline" className="min-h-11 max-sm:w-full" onClick={onClose}>{anhaenge.length > 0 ? 'Schließen' : 'Foto später anhängen'}</Button>
            </footer>
        </Dialog>
    );
}
