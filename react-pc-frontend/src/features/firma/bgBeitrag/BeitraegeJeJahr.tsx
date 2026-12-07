import { useState } from 'react';
import { Plus } from 'lucide-react';
import DocumentPreviewModal from '../../../components/DocumentPreviewModal';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { bescheidPdfUrl } from './bgBeitragApi';
import { BeitraegeTabelle } from './BeitraegeTabelle';
import { BgBescheidDialog, type BgDialogModus } from './BgBescheidDialog';
import { BgFassungenDialog } from './BgFassungenDialog';
import { BeitraegeJeJahrInfo } from './bgInfos';
import type { BgBescheid } from './bgBeitragTypen';
import type { BgBeitraege } from './useBgBeitraege';

/** Karte „Beiträge je Jahr“: Tabelle, „Bescheid eintragen“, Korrigieren, PDF und frühere Fassungen. */
export function BeitraegeJeJahr({ bg }: { bg: BgBeitraege }) {
    const [dialog, setDialog] = useState<BgDialogModus | null>(null);
    const [pdf, setPdf] = useState<BgBescheid | null>(null);
    const [fassungen, setFassungen] = useState<BgBescheid | null>(null);

    return (
        <Card className="space-y-4 p-6">
            <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                    <div className="flex items-center gap-1">
                        <h3 className="text-lg font-semibold text-slate-900">Beiträge je Jahr</h3>
                        <BeitraegeJeJahrInfo />
                    </div>
                    <p className="mt-1 text-sm text-slate-600">Hochgerechnet für die Kalkulation und tatsächlich laut Bescheid der Berufsgenossenschaft.</p>
                </div>
                <Button onClick={() => setDialog({ art: 'eintragen', jahr: null })}>
                    <Plus aria-hidden className="h-4 w-4" />
                    Bescheid eintragen
                </Button>
            </div>
            <BeitraegeTabelle
                daten={bg.jahre.daten}
                seite={bg.seite}
                laedt={bg.jahre.laedt}
                fehler={bg.jahre.fehler}
                onErneut={bg.jahre.neuLaden}
                onSeite={bg.setSeite}
                onEintragen={jahr => setDialog({ art: 'eintragen', jahr })}
                onKorrigieren={bescheid => setDialog({ art: 'korrigieren', bescheid })}
                onPdf={setPdf}
                onFassungen={setFassungen}
            />
            {dialog && (
                <BgBescheidDialog modus={dialog} onGespeichert={bg.neuLaden} onSchliessen={() => setDialog(null)} />
            )}
            {fassungen && <BgFassungenDialog bescheid={fassungen} onSchliessen={() => setFassungen(null)} />}
            {pdf && (
                <DocumentPreviewModal isPdf onClose={() => setPdf(null)}
                    doc={{ url: bescheidPdfUrl(pdf.id), title: pdf.pdfName ?? `BG-Bescheid ${pdf.jahr}` }} />
            )}
        </Card>
    );
}
