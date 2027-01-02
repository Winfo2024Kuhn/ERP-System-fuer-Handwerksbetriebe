import { useId, useState } from 'react';
import { FileBadge, FileDown, Loader2, Plus } from 'lucide-react';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { WarnHinweis } from '../../components/pdfDialog/WarnHinweis';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { ListenStand } from './ListenStand';
import { OffeneVorschlaegeDialog } from './OffeneVorschlaegeDialog';
import { OhneZeugnisListe } from './OhneZeugnisListe';
import { ProjektZeugnisTabelle } from './ProjektZeugnisTabelle';
import type { ProjektZeugnisseStand } from './useProjektZeugnisse';
import { ZeugnisHinzufuegenDialog } from './ZeugnisHinzufuegenDialog';
import { ladeAlleAlsPdf } from './zeugnisApi';
import { neuAufteilenText, wartendeText } from './zeugnisTexte';
import type { ProjektZeugnis } from './zeugnisTypen';

/** Werkstoffzeugnisse eines Projekts im Ordner „Zertifizierungsunterlagen“, über den hochgeladenen Dateien. */
export function ProjektZeugnisse({ stand, projektId }: { stand: ProjektZeugnisseStand; projektId: number }) {
    const titelId = useId();
    const toast = useToast();
    const { liste, darfBearbeiten, offeneVorschlaege, rechnungenNeuAufteilen = 0, positionenOhneZeugnis, ansicht, aktualisiere } = stand;
    const [dialog, setDialog] = useState<'hinzufuegen' | 'zuordnen' | null>(null);
    const [vorschau, setVorschau] = useState<ProjektZeugnis | null>(null);
    const [pdfLaedt, setPdfLaedt] = useState(false);
    const keine = liste.gesamt === 0;

    const allePdf = () => {
        setPdfLaedt(true);
        ladeAlleAlsPdf(projektId)
            .catch((err: unknown) => toast.error(fehlerText(err, 'Die Zeugnisse konnten nicht zusammengestellt werden.')))
            .finally(() => setPdfLaedt(false));
    };

    return (
        <section aria-labelledby={titelId} className="space-y-3 border-b border-slate-200 p-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-1.5">
                    <h4 id={titelId} className="font-semibold text-slate-900">Werkstoffzeugnisse</h4>
                    <HintergrundInfo
                        titel="Werkstoffzeugnisse im Projekt"
                        hintergrund="Die Zeugnisse kommen von selbst über die Rechnungen, die auf dieses Projekt gebucht sind. Sie werden nur verknüpft, nicht kopiert. Ist eine Rechnung nach Prozent oder Betrag aufgeteilt, erscheinen alle Zeugnisse der Lieferung."
                        wirkung="Kommt ein Zeugnis später, steht es ohne dein Zutun hier. Für Lagerware und Reststücke fügst du das Zeugnis von Hand hinzu. Ob ein Zeugnis nötig ist, entscheidest du. Das Programm warnt nicht."
                    />
                </div>
                <div className="flex flex-wrap gap-2">
                    <Button type="button" variant="outline" size="sm" onClick={allePdf} disabled={keine || pdfLaedt} title={keine ? 'Es sind noch keine Zeugnisse da.' : 'Alle Zeugnisse in einer Datei herunterladen'}>
                        {pdfLaedt ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <FileDown className="h-4 w-4" aria-hidden="true" />}
                        Alle als PDF
                    </Button>
                    {darfBearbeiten && (
                        <Button type="button" variant="outline" size="sm" onClick={() => setDialog('hinzufuegen')}>
                            <Plus className="h-4 w-4" aria-hidden="true" />
                            Zeugnis hinzufügen
                        </Button>
                    )}
                </div>
            </div>

            {rechnungenNeuAufteilen > 0 && <WarnHinweis text={neuAufteilenText(rechnungenNeuAufteilen)} />}

            {offeneVorschlaege > 0 && (
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-200 bg-slate-50 px-4 py-2 text-sm text-slate-800">
                    <span>{wartendeText(offeneVorschlaege)}</span>
                    {darfBearbeiten && <Button type="button" size="sm" onClick={() => setDialog('zuordnen')}>Zuordnen</Button>}
                </div>
            )}

            {positionenOhneZeugnis !== null && (
                <SegmentAuswahl
                    beschriftung="Was angezeigt wird" wert={ansicht} onChange={stand.setAnsicht}
                    optionen={[{ wert: 'da', text: `Zeugnisse (${liste.gesamt})` }, { wert: 'ohne', text: `Kein Zeugnis (${positionenOhneZeugnis})` }]}
                />
            )}

            {ansicht === 'ohne' ? <OhneZeugnisListe liste={stand.ohne} /> : (
                <ListenStand liste={liste} leer={(
                    <div className="rounded-lg border border-dashed border-slate-300 px-4 py-6 text-center text-sm">
                        <FileBadge className="mx-auto mb-2 h-6 w-6 text-slate-400" aria-hidden="true" />
                        <p className="font-medium text-slate-800">Noch keine Werkstoffzeugnisse in diesem Projekt.</p>
                        <p className="mt-1 text-slate-600">Sie erscheinen von selbst, sobald eine Rechnung mit Zeugnis auf das Projekt gebucht ist.</p>
                    </div>
                )}>
                    <ProjektZeugnisTabelle zeugnisse={liste.eintraege} darfBearbeiten={darfBearbeiten} entfernt={stand.entfernt} onOeffnen={setVorschau} onEntfernen={z => void stand.entferne(z)} />
                </ListenStand>
            )}

            {dialog === 'hinzufuegen' && <ZeugnisHinzufuegenDialog projektId={projektId} onHinzugefuegt={aktualisiere} onSchliessen={() => setDialog(null)} />}
            {dialog === 'zuordnen' && <OffeneVorschlaegeDialog projektId={projektId} onGeaendert={aktualisiere} onSchliessen={() => setDialog(null)} />}
            {vorschau && <DocumentPreviewModal isPdf doc={{ url: vorschau.pdfUrl, title: `Werkstoffzeugnis ${vorschau.material}` }} onClose={() => setVorschau(null)} />}
        </section>
    );
}
