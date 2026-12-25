import { useImperativeHandle, useState, type ReactNode, type Ref } from 'react';
import { AlertCircle, CheckCircle2, RefreshCw, SearchX, Sparkles, Truck } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogDescription, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { SuchFeld } from '../../../components/ui/such-feld';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { formatDatum } from '../../../lib/datum';
import { formatBetrag } from '../../../lib/dezimalZahl';
import { BELEGKOSTEN_SUCHE_MAX, belegTitel, ladeOffeneBelege, type OffenerBeleg } from './belegkostenApi';

export interface BelegkostenDialogGriff { neuLaden: () => void }

interface Props {
    ref?: Ref<BelegkostenDialogGriff>;
    /** Beleg einer Kostenstelle zuordnen. */
    onZuordnen: (beleg: OffenerBeleg) => void;
    /** Beleg im Prüf-Fenster öffnen; fehlt ohne Recht auf „Belege & Kasse“. */
    onPruefen?: (beleg: OffenerBeleg) => void;
    onClose: () => void;
    /** Fenster, das über diesem Dialog liegt (Prüf-Fenster). */
    children?: ReactNode;
}

function Zustand({ icon, text, children }: { icon: ReactNode; text: string; children?: ReactNode }) {
    return (
        <div className="flex flex-col items-center gap-3 px-4 py-12 text-center text-sm text-slate-600">
            {icon}
            <p>{text}</p>
            {children}
        </div>
    );
}

function Skelett() {
    return (
        <div role="status" aria-label="Belege werden geladen" className="divide-y divide-slate-100 motion-safe:animate-pulse">
            {Array.from({ length: 5 }, (_, i) => (
                <div key={i} className="flex items-center gap-4 px-6 py-4">
                    <div className="flex-1 space-y-2"><div className="h-4 w-1/3 rounded bg-slate-200" /><div className="h-3 w-1/2 rounded bg-slate-100" /></div>
                    <div className="h-4 w-20 rounded bg-slate-200" />
                </div>
            ))}
        </div>
    );
}

function Zeile({ beleg, onZuordnen, onPruefen }: { beleg: OffenerBeleg } & Pick<Props, 'onZuordnen' | 'onPruefen'>) {
    const titel = belegTitel(beleg);
    const netto = beleg.betragNetto != null;
    return (
        <li className="flex items-center gap-3 pr-6 transition-colors hover:bg-rose-50">
            <button type="button" aria-label={`${titel} zuordnen`} onClick={() => onZuordnen(beleg)}
                className="flex min-w-0 flex-1 items-center justify-between gap-4 py-3 pl-6 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500">
                <span className="min-w-0">
                    <span className="block truncate font-medium text-slate-900" title={titel} data-kuerzung-erlaubt="">{titel}</span>
                    <span className="block truncate text-sm text-slate-600" title={beleg.beschreibung ?? undefined} data-kuerzung-erlaubt="">
                        {[beleg.lieferantName, formatDatum(beleg.belegDatum), beleg.beschreibung || 'Keine Beschreibung'].filter(Boolean).join(' · ')}
                    </span>
                    {beleg.vorschlagKostenstelle && (
                        <span className="mt-0.5 flex items-center gap-1 text-xs text-rose-700">
                            <Sparkles className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                            <span className="truncate" data-kuerzung-erlaubt="">Vorschlag: {beleg.vorschlagKostenstelle.bezeichnung}</span>
                        </span>
                    )}
                </span>
                <span className="shrink-0 text-right">
                    <span className="block font-semibold tabular-nums text-slate-900">{formatBetrag(netto ? beleg.betragNetto : beleg.betragBrutto)} €</span>
                    <span className="block text-xs text-slate-500">{netto ? 'Netto' : 'Brutto'}</span>
                </span>
            </button>
            {onPruefen && (
                <Button size="sm" variant="outline" className="shrink-0 text-slate-700 border-slate-300 hover:bg-rose-50 hover:text-rose-700 hover:border-rose-300" onClick={() => onPruefen(beleg)}
                    aria-label={beleg.lieferantName ? `${titel} prüfen` : `Lieferant für ${titel} eintragen`}>
                    <Truck className="h-4 w-4" aria-hidden="true" />
                    {beleg.lieferantName ? 'Beleg prüfen' : 'Lieferant eintragen'}
                </Button>
            )}
        </li>
    );
}

/** Offene Belege ohne Lieferant: suchen, seitenweise nachladen, einer Kostenstelle zuordnen oder den Lieferanten eintragen. */
export function BelegkostenDialog({ ref, onZuordnen, onPruefen, onClose, children }: Props) {
    const toast = useToast();
    const [suche, setSuche] = useState('');
    const begriff = suche.trim();
    const { eintraege, gesamt, laedt, laedtMehr, fehler, mehrLaden, neuLaden } =
        useNachladeListe(begriff, (seite, signal) => ladeOffeneBelege(begriff, seite, signal), toast.error);
    useImperativeHandle(ref, () => ({ neuLaden }), [neuLaden]);

    const inhalt = () => {
        if (eintraege.length > 0) {
            return (
                <ul aria-label="Offene Belege" className="divide-y divide-slate-100">
                    {eintraege.map(b => <Zeile key={b.id} beleg={b} onZuordnen={onZuordnen} onPruefen={onPruefen} />)}
                </ul>
            );
        }
        if (laedt) return <Skelett />;
        if (fehler) {
            return (
                <Zustand icon={<AlertCircle className="h-8 w-8 text-amber-600" aria-hidden="true" />} text={fehler}>
                    <Button size="sm" variant="outline" onClick={neuLaden}><RefreshCw className="h-4 w-4" aria-hidden="true" />Neu laden</Button>
                </Zustand>
            );
        }
        return begriff
            ? <Zustand icon={<SearchX className="h-8 w-8 text-slate-400" aria-hidden="true" />} text={`Keine Treffer für „${begriff}“.`} />
            : <Zustand icon={<CheckCircle2 className="h-8 w-8 text-emerald-600" aria-hidden="true" />} text="Alles zugeordnet. Es gibt keine offenen Belege." />;
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen) onClose(); }} aria-labelledby="belegkosten-titel" className="w-full max-w-3xl p-0 overflow-hidden">
            <DialogHeader className="px-6 pb-4 pt-5 pr-16">
                <div className="flex items-center gap-1.5">
                    <DialogTitle id="belegkosten-titel">Belegkosten zuordnen</DialogTitle>
                    <HintergrundInfo
                        titel="Belegkosten zuordnen"
                        hintergrund="Hier stehen Belege ohne Lieferant, denen noch keine Kostenstelle zugeordnet ist."
                        wirkung="Soll ein Beleg auf ein Projekt, trag zuerst den Lieferanten ein. Dann steht er unten in der Liste."
                    />
                </div>
                <DialogDescription>Belege ohne Lieferant, zum Beispiel Tankquittungen</DialogDescription>
                <SuchFeld wert={suche} onSuche={setSuche} beschriftung="Belege durchsuchen" platzhalter="Nummer, Beschreibung oder Dateiname"
                    maxLaenge={BELEGKOSTEN_SUCHE_MAX} className="pt-2" />
            </DialogHeader>
            <div className="min-h-[18rem] flex-1 overflow-y-auto border-t border-slate-200" aria-busy={laedt}>{inhalt()}</div>
            {eintraege.length > 0 && (
                <MehrLadenLeiste angezeigt={eintraege.length} gesamt={gesamt} laedtMehr={laedtMehr} onMehrLaden={mehrLaden}
                    zaehlerText={`${eintraege.length} von ${gesamt}`} className="border-t border-slate-200 bg-slate-50 px-6 py-3" />
            )}
            {children}
        </Dialog>
    );
}
