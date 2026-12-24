import { useState } from 'react';
import { Plus } from 'lucide-react';
import DocumentPreviewModal from '../../../components/DocumentPreviewModal';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { bescheidPdfUrl } from './bgBeitragApi';
import { BeitraegeTabelle } from './BeitraegeTabelle';
import { BgBescheidDialog, type BgDialogModus } from './BgBescheidDialog';
import { BgFassungenDialog } from './BgFassungenDialog';
import { BeitraegeJeJahrInfo } from './bgInfos';
import type { BgBescheid } from './bgBeitragTypen';
import type { BgBeitraege } from './useBgBeitraege';

/** Thema „Beiträge je Jahr“: Tabelle, „Bescheid eintragen“, Korrigieren, PDF und frühere Fassungen. */
export function BeitraegeJeJahr({ bg }: { bg: BgBeitraege }) {
    const [dialog, setDialog] = useState<BgDialogModus | null>(null);
    const [pdf, setPdf] = useState<BgBescheid | null>(null);
    const [fassungen, setFassungen] = useState<BgBescheid | null>(null);

    return (
        <ThemenKarte
            titel="Beiträge je Jahr"
            info={<BeitraegeJeJahrInfo />}
            satz="Hochgerechnet für die Kalkulation und tatsächlich laut Bescheid der Berufsgenossenschaft."
            aktion={(
                <Button onClick={() => setDialog({ art: 'eintragen', jahr: null })}>
                    <Plus aria-hidden className="h-4 w-4" />
                    Bescheid eintragen
                </Button>
            )}
        >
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
        </ThemenKarte>
    );
}
