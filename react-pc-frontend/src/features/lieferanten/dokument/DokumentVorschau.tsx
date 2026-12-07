import { PdfEinbettung } from '../../../components/PdfEinbettung';
import type { LieferantDokument } from '../../../types';
import { ERechnungHinweis } from '../dokumente/ERechnungHinweis';

interface Props {
    pdfBlobUrl: string | null;
    pdfFehler: string | null;
    /** Der angezeigte Beleg: Bei einer E-Rechnung steht über dem PDF das Kennzeichen mit dem Download der Original-XML. */
    dokument?: LieferantDokument | null;
}

/** Linke Spalte des Dialogs: eingebettetes PDF, Fehlertext oder Ladeanzeige. */
export function DokumentVorschau({ pdfBlobUrl, pdfFehler, dokument }: Props) {
    return (
        <div className="flex min-w-0 flex-1 flex-col bg-slate-800">
            <ERechnungHinweis
                originalXmlUrl={dokument?.originalXmlUrl}
                lesefassung={dokument?.lesefassung}
                dateiname={dokument?.originalDateiname}
                knopf="text"
                className="shrink-0 border-b border-slate-200 bg-white px-4 py-2"
            />
            <div className="min-h-0 flex-1">
                <PdfEinbettung url={pdfBlobUrl} fehler={pdfFehler} />
            </div>
        </div>
    );
}
