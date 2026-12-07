import { PdfEinbettung } from '../../../components/PdfEinbettung';

/** Linke Spalte des Dialogs: eingebettetes PDF, Fehlertext oder Ladeanzeige. */
export function DokumentVorschau({ pdfBlobUrl, pdfFehler }: { pdfBlobUrl: string | null; pdfFehler: string | null }) {
    return (
        <div className="flex min-w-0 flex-1 flex-col bg-slate-800">
            <PdfEinbettung url={pdfBlobUrl} fehler={pdfFehler} />
        </div>
    );
}
