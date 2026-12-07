import { useCallback, useId, useState } from 'react';
import { FileText, Loader2 } from 'lucide-react';
import DocumentPreviewModal from '../../../components/DocumentPreviewModal';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { SeitenLeiste } from '../../../components/ui/seiten-leiste';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { formatDatumUhrzeit } from '../../../lib/datum';
import { formatEur, formatProzent } from '../../../lib/dezimalZahl';
import { fassungPdfUrl, ladeFassungen } from './bgBeitragApi';
import { FassungenInfo } from './bgInfos';
import type { BgBescheid, BgFassung } from './bgBeitragTypen';

const SEITEN_GROESSE = 10;

/** „Frühere Fassungen“ eines Bescheids: Stände vor jeder Korrektur, seitenweise, je mit PDF. */
export function BgFassungenDialog({ bescheid, onSchliessen }: { bescheid: BgBescheid; onSchliessen: () => void }) {
    const id = useId();
    const zeigeFehler = useToast().error;
    const [seite, setSeite] = useState(0);
    const [vorschau, setVorschau] = useState<BgFassung | null>(null);
    const lader = useCallback((signal: AbortSignal) => ladeFassungen(bescheid.id, seite, SEITEN_GROESSE, signal), [bescheid.id, seite]);
    const geladen = useGeladeneDaten(`bg-fassungen-${bescheid.id}-${seite}`, lader, zeigeFehler, 'Die früheren Fassungen konnten nicht geladen werden.');
    const daten = geladen.daten;

    return (
        <Dialog open onOpenChange={offen => { if (!offen) onSchliessen(); }} aria-labelledby={`${id}-titel`} className="w-full max-w-2xl">
            <DialogContent>
                <DialogHeader className="pr-10">
                    <div className="flex items-center gap-1">
                        <DialogTitle id={`${id}-titel`}>Frühere Fassungen {bescheid.jahr}</DialogTitle>
                        <FassungenInfo />
                    </div>
                    <DialogDescription>So stand der Bescheid vor jeder Korrektur. Aktuell gilt {formatEur(bescheid.beitrag)}.</DialogDescription>
                </DialogHeader>
                <div className="min-h-0 flex-1 overflow-y-auto">
                    {!daten && geladen.laedt && (
                        <p role="status" className="flex items-center gap-2 text-sm text-slate-600">
                            <Loader2 aria-hidden className="h-4 w-4 motion-safe:animate-spin" />
                            Frühere Fassungen werden geladen …
                        </p>
                    )}
                    {!daten && geladen.fehler && <p role="alert" className="text-sm text-rose-700">{geladen.fehler}</p>}
                    {daten && daten.eintraege.length === 0 && <p className="text-sm text-slate-600">Keine früheren Fassungen.</p>}
                    {daten && daten.eintraege.length > 0 && (
                        <ul aria-label="Frühere Fassungen" className="space-y-2">
                            {daten.eintraege.map(f => <FassungZeile key={f.id} fassung={f} onPdf={() => setVorschau(f)} />)}
                        </ul>
                    )}
                </div>
                <DialogFooter className="items-center justify-between gap-2 sm:justify-between">
                    {daten ? <SeitenLeiste seite={seite} seitenGroesse={SEITEN_GROESSE} gesamt={daten.gesamt}
                        einheit={daten.gesamt === 1 ? 'Fassung' : 'Fassungen'} laedt={geladen.laedt} onSeite={setSeite} className="flex-1" /> : <span />}
                    <Button variant="outline" onClick={onSchliessen}>Schließen</Button>
                </DialogFooter>
                {vorschau && (
                    <DocumentPreviewModal isPdf onClose={() => setVorschau(null)}
                        doc={{ url: fassungPdfUrl(vorschau.id), title: vorschau.pdfName ?? `BG-Bescheid ${vorschau.jahr} (frühere Fassung)` }} />
                )}
            </DialogContent>
        </Dialog>
    );
}

function FassungZeile({ fassung: f, onPdf }: { fassung: BgFassung; onPdf: () => void }) {
    return (
        <li className="flex flex-wrap items-center gap-3 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm">
            <div className="min-w-0 flex-1">
                <p className="font-medium text-slate-900 tabular-nums">Ersetzt am {formatDatumUhrzeit(f.ersetztAm)}{f.ersetztVon ? ` von ${f.ersetztVon}` : ''}</p>
                <p className="text-slate-700 tabular-nums">
                    Beitrag {formatEur(f.beitrag)} · Lohnsumme {formatEur(f.lohnsumme)} · Satz {formatProzent(f.satzProzent)}
                </p>
            </div>
            <Button variant="ghost" size="sm" onClick={onPdf} aria-label={`PDF der Fassung vom ${formatDatumUhrzeit(f.ersetztAm)} öffnen`}>
                <FileText aria-hidden className="h-4 w-4" />
                PDF öffnen
            </Button>
        </li>
    );
}
