import { useId, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import DocumentPreviewModal from '../../../components/DocumentPreviewModal';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { SuchFeld } from '../../../components/ui/such-feld';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { NeueVersionInfo } from '../bestellungenInfos';
import { geltendeBelege } from '../geltendeBelege';
import type { DokumentenKette, KetteDokument } from '../ketteTypen';
import { AbAuswahl } from './AbAuswahl';
import { holeFassungsKandidaten } from './vorschlaegeApi';
import { belegKurz } from './vorschlagTexte';

/** Länger ist keine Belegnummer. */
const SUCHE_MAX = 100;

interface KandidatenProps {
    neu: KetteDokument;
    gewaehlt: KetteDokument | null;
    onWaehlen: (alt: KetteDokument | null) => void;
    onOeffnen: (dokument: KetteDokument) => void;
}

/** Ältere ABs desselben Lieferanten, seitenweise, mit Suche nach der Nummer. */
function Kandidaten({ neu, gewaehlt, onWaehlen, onOeffnen }: KandidatenProps) {
    const toast = useToast();
    const gruppe = useId();
    const [suche, setSuche] = useState('');
    const begriff = suche.trim();
    const liste = useNachladeListe(`${neu.id}|${begriff}`, (seite, signal) => holeFassungsKandidaten(neu.id, begriff, seite, signal), toast.error, k => k.dokument.id);
    return (
        <div className="space-y-3">
            <p className="text-sm font-medium text-slate-900">Welche AB ist durch {belegKurz(neu)} überholt?</p>
            <SuchFeld wert={suche} onSuche={neueSuche => { setSuche(neueSuche); onWaehlen(null); }} beschriftung="Auftragsbestätigung suchen" platzhalter="Nummer der alten AB" maxLaenge={SUCHE_MAX} />
            <div className="min-h-48" aria-busy={liste.laedt}>
                {liste.laedt && liste.eintraege.length === 0 && (
                    <div role="status" aria-label="Auftragsbestätigungen werden geladen" className="space-y-2 motion-safe:animate-pulse">
                        {[0, 1, 2].map(i => <div key={i} className="h-16 rounded-lg bg-slate-100" />)}
                    </div>
                )}
                {liste.fehler && liste.eintraege.length === 0 && (
                    <div className="flex flex-col items-center gap-3 py-10 text-center text-sm text-slate-700">
                        <p>{liste.fehler}</p>
                        <Button size="sm" variant="outline" onClick={liste.neuLaden}><RefreshCw className="h-4 w-4" aria-hidden="true" />Neu laden</Button>
                    </div>
                )}
                {!liste.laedt && !liste.fehler && liste.eintraege.length === 0 && (
                    <p className="py-10 text-center text-sm text-slate-600">
                        {begriff ? `Keine Auftragsbestätigung mit „${begriff}“ gefunden.` : 'Von diesem Lieferanten gibt es keine andere Auftragsbestätigung.'}
                    </p>
                )}
                <ul className="space-y-2" aria-label="Ältere Auftragsbestätigungen">
                    {liste.eintraege.map(({ dokument, unterschiede }) => (
                        <AbAuswahl key={dokument.id} gruppe={gruppe} dokument={dokument} gewaehlt={gewaehlt?.id === dokument.id} onWaehlen={() => onWaehlen(dokument)} onOeffnen={onOeffnen}>
                            {unterschiede.length > 0 && <p className="break-words text-[13px] leading-5 text-slate-600">In {belegKurz(neu)}: {unterschiede.join(', ')}</p>}
                        </AbAuswahl>
                    ))}
                </ul>
            </div>
            {liste.eintraege.length > 0 && <MehrLadenLeiste angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />}
        </div>
    );
}

interface Props {
    kette: DokumentenKette;
    /** Speichert und meldet das Ergebnis. `false` = nicht geklappt, der Dialog bleibt offen. */
    speichern: (neu: KetteDokument, alt: KetteDokument) => Promise<boolean>;
    onClose: () => void;
}

/** Von Hand sagen, welche AB durch die dieser Bestellung überholt ist. */
export function NeueVersionDialog({ kette, speichern, onClose }: Props) {
    const titelId = useId();
    const gruppe = useId();
    const abs = geltendeBelege(kette.dokumente, 'AUFTRAGSBESTAETIGUNG');
    const [neu, setNeu] = useState<KetteDokument | null>(abs.length === 1 ? abs[0] : null);
    const [alt, setAlt] = useState<KetteDokument | null>(null);
    const [laeuft, setLaeuft] = useState(false);
    const [vorschau, setVorschau] = useState<KetteDokument | null>(null);

    const sichern = async () => {
        if (!neu || !alt) return;
        setLaeuft(true);
        const geklappt = await speichern(neu, alt);
        setLaeuft(false);
        if (geklappt) onClose();
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen && !laeuft) onClose(); }} aria-labelledby={titelId} className="w-full max-w-2xl overflow-hidden p-0">
            <DialogHeader className="px-6 pb-4 pr-16 pt-5">
                <div className="flex items-center gap-1.5">
                    <DialogTitle id={titelId}>Neue Version festlegen</DialogTitle>
                    <NeueVersionInfo />
                </div>
                <DialogDescription>{kette.lieferantName || 'Unbekannter Lieferant'}</DialogDescription>
            </DialogHeader>
            <div className="flex-1 overflow-y-auto border-t border-slate-200 px-6 py-5">
                <fieldset disabled={laeuft} className="min-w-0 space-y-6">
                    {abs.length > 1 && (
                        <div className="space-y-2">
                            <p className="text-sm font-medium text-slate-900">Welche AB ist die neue?</p>
                            <ul className="space-y-2" aria-label="Auftragsbestätigungen dieser Bestellung">
                                {abs.map(ab => (
                                    <AbAuswahl key={ab.id} gruppe={gruppe} dokument={ab} gewaehlt={neu?.id === ab.id} onOeffnen={setVorschau}
                                        onWaehlen={() => { setNeu(ab); setAlt(null); }} />
                                ))}
                            </ul>
                        </div>
                    )}
                    {neu && <Kandidaten key={neu.id} neu={neu} gewaehlt={alt} onWaehlen={setAlt} onOeffnen={setVorschau} />}
                </fieldset>
            </div>
            <DialogFooter className="border-t border-slate-200 bg-slate-50 px-6 py-4">
                <Button variant="outline" onClick={onClose} disabled={laeuft}>Abbrechen</Button>
                <span title={neu && alt ? undefined : neu ? 'Wähl zuerst die alte AB.' : 'Wähl zuerst die neue AB.'}>
                    <Button onClick={() => void sichern()} disabled={!neu || !alt || laeuft} aria-busy={laeuft}>
                        {laeuft && <RefreshCw className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}
                        Speichern
                    </Button>
                </span>
            </DialogFooter>
            {vorschau?.pdfUrl && <DocumentPreviewModal doc={{ url: vorschau.pdfUrl, title: belegKurz(vorschau) }} onClose={() => setVorschau(null)} />}
        </Dialog>
    );
}
