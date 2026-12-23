import { useEffect, useId, useState } from 'react';
import { AlertTriangle, Loader2, RefreshCw, Save } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { HintergrundInfo } from '../../components/ui/info-button';
import { useToast } from '../../components/ui/toast';
import { useNavigationsSperre } from '../../hooks/useNavigationsSperre';
import { AufschlagListe } from './AufschlagListe';
import { ALLE_ARTIKEL, feldId, type ZeilenId } from './aufschlagRechnung';
import { useAufschlaege } from './useAufschlaege';
import { useAufschlagBaum } from './useAufschlagBaum';

interface Props {
    onSchliessen: () => void;
    /** Alles gespeichert: Fenster schließen und Preise neu laden. */
    onGespeichert: () => void;
}

/**
 * Fenster „Aufschläge“ der Artikelübersicht: ein Aufschlag für alle Artikel und je Ordner ein eigener, gespeichert in einem Rutsch.
 * Aufschläge einzelner Artikel stehen auf der Artikelseite. Nur mit dem Recht „Aufschläge ändern“ einbinden.
 */
export function AufschlaegeDialog({ onSchliessen, onGespeichert }: Props) {
    const titelId = useId();
    const toast = useToast();
    const confirm = useConfirm();
    const { geladen, laedt, fehler, neuLaden, baum, auswertung, setzeEingabe, speichert, speichern } = useAufschlaege(onGespeichert);
    const ansicht = useAufschlagBaum(baum);
    // Als Objekt, damit derselbe Sprung zweimal hintereinander wirkt.
    const [sprung, setSprung] = useState<{ id: ZeilenId } | null>(null);
    useEffect(() => { if (sprung) document.getElementById(feldId(sprung.id))?.focus(); }, [sprung]);

    const { geaendert, ungueltig } = auswertung;
    const laedtNeu = geladen && laedt;
    const sichtbar = new Set<ZeilenId>([ALLE_ARTIKEL, ...ansicht.zeilen.map((z) => z.ordner.id)]);
    const ausgeblendet = geaendert.filter((id) => !sichtbar.has(id));
    const springeZu = (ids: ZeilenId[]) => {
        ansicht.zeige(ids);
        setSprung({ id: ids[0] });
    };

    const ungespeichert = geaendert.length > 0;
    /** Darf das Fenster zu? Beim Speichern nie, mit Änderungen erst nach Rückfrage. */
    const darfVerlassen = async () => {
        if (speichert) return false;
        if (!ungespeichert) return true;
        const vorher = document.activeElement as HTMLElement | null;
        const verwerfen = await confirm({
            title: 'Änderungen verwerfen?',
            message: `${anzahlText(geaendert.length)} noch nicht gespeichert.`,
            confirmLabel: 'Verwerfen',
            cancelLabel: 'Weiter bearbeiten',
            variant: 'warning',
            standardFokus: 'abbrechen',
        });
        if (!verwerfen) vorher?.focus();
        return verwerfen;
    };
    const schliessen = async () => { if (await darfVerlassen()) onSchliessen(); };
    // Nur Seitenwechsel: Filter der Artikelliste in der Adresse lassen das Fenster stehen.
    useNavigationsSperre({
        sperren: ({ currentLocation, nextLocation }) => ungespeichert && currentLocation.pathname !== nextLocation.pathname,
        entscheiden: darfVerlassen,
        beimSchliessenWarnen: ungespeichert,
    });

    const pruefenUndSpeichern = () => {
        if (ungueltig.length === 0) { void speichern(); return; }
        const [id] = ungueltig;
        const name = id === ALLE_ARTIKEL ? 'Alle Artikel' : baum.byId.get(id)?.name;
        toast.error(`Nicht gespeichert: Beim Aufschlag für „${name}“ stimmt etwas nicht.`);
        springeZu(ungueltig);
    };

    return (
        <Dialog open onOpenChange={() => void schliessen()} className="h-[min(90vh,54rem)] w-full max-w-5xl" aria-labelledby={titelId}>
            <DialogContent>
                <DialogHeader>
                    <div className="flex items-center gap-1.5">
                        <DialogTitle id={titelId}>Aufschläge</DialogTitle>
                        <HintergrundInfo
                            titel="Aufschläge"
                            hintergrund="Aus Einkaufspreis und Aufschlag macht das Programm den vorgeschlagenen Verkaufspreis. Zuerst zählt der Aufschlag am Artikel, dann der vom Ordner, dann der vom Ordner darüber, zuletzt der für alle Artikel. Die Ordner sind deine Artikelkategorien."
                            wirkung="Nach dem Speichern gilt der neue Preisvorschlag auf der Artikelseite und beim Einfügen von Material in Angebote und Rechnungen. Positionen, die schon in Angeboten oder Rechnungen stehen, bleiben, wie sie sind. Das gilt auch für Aufschläge, die direkt am Artikel stehen."
                        />
                    </div>
                    <DialogDescription className="text-slate-600">So viel kommt auf den Einkaufspreis drauf. Der Aufschlag eines Ordners gilt für alles darin.</DialogDescription>
                </DialogHeader>

                {geladen && <AufschlagListe baum={baum} auswertung={auswertung} ansicht={ansicht} gesperrt={speichert} onEingabe={setzeEingabe} />}
                {!geladen && laedt && <Platzhalter />}
                {!geladen && !laedt && <Ladefehler grund={fehler} onNeuLaden={neuLaden} />}

                <div className="shrink-0 space-y-3">
                    <div className="text-sm text-slate-600">
                        <p>Feld leer: Es gilt der Aufschlag vom Ordner darüber.</p>
                        <p>Einzelne Artikel änderst du auf der Artikelseite unter „Für Angebote“. Ihr Aufschlag geht immer vor.</p>
                    </div>
                    <div className="flex items-center justify-end gap-2 border-t border-slate-200 pt-4">
                        <div className="mr-auto flex items-center gap-2 text-sm text-slate-700">
                            <span aria-live="polite">{ungespeichert && (geaendert.length === 1 ? '1 Änderung' : `${geaendert.length} Änderungen`)}</span>
                            {ausgeblendet.length > 0 && (
                                <Button type="button" variant="ghost" size="sm" onClick={() => springeZu(ausgeblendet)}>{ausgeblendet.length} davon ausgeblendet, anzeigen</Button>
                            )}
                        </div>
                        <Button type="button" variant="outline" disabled={speichert} onClick={() => void schliessen()}>Abbrechen</Button>
                        <Button type="button" disabled={speichert || laedtNeu || !ungespeichert} title={laedtNeu ? 'Die Ordner werden neu geladen' : ungespeichert ? undefined : 'Nichts geändert'} onClick={pruefenUndSpeichern}>
                            {speichert ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <Save className="h-4 w-4" aria-hidden="true" />}
                            {speichert ? 'Speichert …' : 'Speichern'}
                        </Button>
                    </div>
                </div>
            </DialogContent>
        </Dialog>
    );
}

const anzahlText = (n: number) => (n === 1 ? 'Eine Änderung ist' : `${n} Änderungen sind`);

function Platzhalter() {
    return (
        <div role="status" aria-label="Aufschläge werden geladen" className="min-h-0 flex-1 space-y-3 overflow-hidden rounded-lg border border-slate-200 p-4">
            {Array.from({ length: 8 }, (_, i) => <div key={i} className="h-8 rounded bg-slate-100 motion-safe:animate-pulse" />)}
        </div>
    );
}

function Ladefehler({ grund, onNeuLaden }: { grund: string | null; onNeuLaden: () => void }) {
    return (
        <div className="flex min-h-0 flex-1 flex-col items-center justify-center gap-3 rounded-lg border border-slate-200 p-6 text-center text-sm text-slate-700">
            <AlertTriangle className="h-6 w-6 text-red-600" aria-hidden="true" />
            <p>{grund}</p>
            <Button type="button" variant="outline" size="sm" onClick={onNeuLaden}><RefreshCw className="h-4 w-4" aria-hidden="true" />Neu laden</Button>
        </div>
    );
}
