import { useId } from 'react';
import { AlertCircle, Plus, RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { useToast } from '../../../components/ui/toast';
import { formatEur } from '../../../lib/dezimalZahl';
import { SCHNELLKNOEPFE } from './festeKostenRegeln';
import { FesteKostenZeile, ZEILEN_RASTER } from './FesteKostenZeile';
import { SteuerberaterVorschlaege } from './SteuerberaterVorschlaege';
import { useFesteKostenDaten } from './useFesteKostenDaten';
import { useFesteKostenZeilen } from './useFesteKostenZeilen';

interface Props {
    offen: boolean;
    onOffenChange: (offen: boolean) => void;
    /** Etwas wurde gespeichert, gelöscht oder übernommen: die Erfolgsanalyse rechnet neu. */
    onGeaendert: () => void;
}

const TITEL = 'Was zahlst du regelmäßig ohne Rechnung?';

/** Dialog für feste Kosten ohne Rechnung (Miete, Versicherungen, Kfz-Steuer …). */
export function FesteKostenDialog({ offen, onOffenChange, onGeaendert }: Props) {
    const titelId = useId();
    const toast = useToast();
    const confirm = useConfirm();
    const { liste, summe, vorschlaege, allesNeuLaden } = useFesteKostenDaten(offen, toast.error);
    const zeilen = useFesteKostenZeilen({ gespeichert: liste.eintraege, neuLaden: allesNeuLaden, onGeaendert });

    const schliessen = async () => {
        if (zeilen.hatUngespeicherte) {
            const verwerfen = await confirm({
                title: 'Eingaben verwerfen?',
                message: 'Es gibt Zeilen, die noch nicht gespeichert sind. Beim Schließen gehen sie verloren.',
                confirmLabel: 'Verwerfen',
                cancelLabel: 'Weiter bearbeiten',
                variant: 'warning',
                standardFokus: 'abbrechen',
            });
            if (!verwerfen) return;
        }
        zeilen.verwerfen();
        onOffenChange(false);
    };

    const ersteLadung = liste.laedt && !liste.eintraege.length;
    const leer = !liste.laedt && !liste.fehler && !zeilen.zeilen.length;

    return (
        <Dialog open={offen} onOpenChange={(o) => { if (!o) void schliessen(); }} aria-labelledby={titelId} className="max-w-5xl">
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={titelId}>{TITEL}</DialogTitle>
                    <p className="text-sm text-slate-600">
                        Trag hier ein, was regelmäßig vom Konto abgeht, ohne dass eine Rechnung oder ein Kassenbon ins Programm kommt.
                        Strom, Tanken oder Telefon nicht eintragen, wenn die Rechnung oder der Kassenbon schon im Programm ist.
                    </p>
                </DialogHeader>

                <div className="flex min-h-0 flex-1 flex-col gap-4 overflow-y-auto pr-1">
                    <div role="group" aria-label="Schnell hinzufügen" className="flex flex-wrap gap-2">
                        {SCHNELLKNOEPFE.map((k) => (
                            <Button key={k.name} type="button" variant="secondary" size="sm" onClick={() => zeilen.neueZeile(k)}>
                                <Plus className="h-3.5 w-3.5" aria-hidden />
                                {k.name}
                            </Button>
                        ))}
                    </div>

                    <SteuerberaterVorschlaege antwort={vorschlaege.daten} onUebernehmen={zeilen.uebernimm} uebernimmtGerade={zeilen.uebernimmtGerade} />

                    <section aria-label="Deine festen Kosten" aria-busy={liste.laedt || undefined}>
                        {zeilen.zeilen.length > 0 && (
                            <div className={`${ZEILEN_RASTER} hidden border-b border-slate-200 pb-1 text-xs font-semibold uppercase text-slate-600 lg:grid`} aria-hidden>
                                <span>Wofür</span><span className="text-right">Betrag</span><span>Wie oft</span><span>Ab</span><span>Bis</span><span />
                            </div>
                        )}
                        {zeilen.zeilen.map((z) => (
                            <FesteKostenZeile key={z.entwurf.schluessel} zeile={z} onAendern={zeilen.aendere} onSpeichern={zeilen.speichere} onLoeschen={zeilen.loesche} />
                        ))}
                        {ersteLadung && <LadeZeilen />}
                        {liste.fehler && !liste.eintraege.length && <FehlerZustand text={liste.fehler} onErneut={liste.neuLaden} />}
                        {leer && (
                            <p className="rounded-lg border border-dashed border-slate-300 px-4 py-6 text-center text-sm text-slate-600">
                                Noch keine festen Kosten eingetragen. Wähl oben aus, was du regelmäßig zahlst.
                            </p>
                        )}
                        {liste.gesamt > liste.eintraege.length && (
                            <MehrLadenLeiste className="mt-2" angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
                        )}
                    </section>
                </div>

                <DialogFooter className="items-center sm:justify-between">
                    <p className="text-sm text-slate-700" aria-live="polite">
                        {typeof summe.daten === 'number'
                            ? <>Zusammen: ca. <strong className="tabular-nums text-slate-900">{formatEur(summe.daten)}</strong> im Monat</>
                            : 'Zusammen: –'}
                    </p>
                    <Button type="button" variant="outline" onClick={() => void schliessen()}>Schließen</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}

function LadeZeilen() {
    return (
        <div role="status" aria-label="Feste Kosten werden geladen" className="flex flex-col gap-2 py-2">
            {[0, 1, 2].map((i) => <div key={i} className="h-10 rounded bg-slate-100 motion-safe:animate-pulse" />)}
        </div>
    );
}

function FehlerZustand({ text, onErneut }: { text: string; onErneut: () => void }) {
    return (
        <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
            <AlertCircle className="h-4 w-4 shrink-0 text-red-600" aria-hidden />
            <span className="min-w-0 flex-1">{text}</span>
            <Button type="button" variant="outline" size="sm" onClick={onErneut}>
                <RefreshCw className="h-3.5 w-3.5" aria-hidden />
                Erneut versuchen
            </Button>
        </div>
    );
}
