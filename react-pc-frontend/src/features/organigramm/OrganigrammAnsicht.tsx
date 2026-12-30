import { ReactFlowProvider } from '@xyflow/react';
import { ArrowLeft, FileText, Loader2, Network } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { Button } from '../../components/ui/button';
import { useBlattLogo } from './blatt/useBlattLogo';
import { useBlattEinpassen } from './flaeche/useBlattEinpassen';
import { KEINE_AUSWAHL, Zeichenflaeche } from './flaeche/Zeichenflaeche';
import { ZoomLeiste } from './leisten/EditorFuss';
import type { OrganigrammFirma, OrganigrammInhalt } from './typen';
import { useOrganigrammPdf } from './useOrganigrammPdf';

interface OrganigrammAnsichtProps {
  inhalt: OrganigrammInhalt;
  firma: OrganigrammFirma;
  zurueck: string;
  /** Zeile über dem Blatt, z. B. warum hier nicht bearbeitet werden kann. */
  hinweis?: ReactNode;
  /** Bei ungespeicherten Änderungen druckt der Editor den aktuellen Stand. */
  pdfQuelle?: Parameters<ReturnType<typeof useOrganigrammPdf>['zeige']>[0];
}

/** Das Organigramm nur zum Ansehen: zoomen, verschieben, PDF. */
export function OrganigrammAnsicht(props: OrganigrammAnsichtProps) {
  return <ReactFlowProvider><Ansicht {...props} /></ReactFlowProvider>;
}

function Ansicht({ inhalt, firma, zurueck, hinweis, pdfQuelle = 'gespeichert' }: OrganigrammAnsichtProps) {
  const logo = useBlattLogo(firma.logoVorhanden);
  const einpassen = useBlattEinpassen(inhalt.format, inhalt.ausrichtung);
  const pdf = useOrganigrammPdf();
  return (
    <div className="flex h-dvh flex-col bg-slate-100">
      <header className="flex min-h-14 shrink-0 items-center gap-3 border-b border-slate-200 bg-white px-3">
        <Link to={zurueck} className="inline-flex h-9 items-center gap-1.5 rounded-lg px-2 text-sm text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />Zurück
        </Link>
        <h1 className="flex items-center gap-2 text-base font-semibold text-slate-900"><Network className="h-4 w-4 text-rose-600" aria-hidden="true" />Organigramm</h1>
        <Button size="sm" className="ml-auto h-9 rounded-lg" onClick={() => void pdf.zeige(pdfQuelle, inhalt.titel)} disabled={pdf.laedt} aria-busy={pdf.laedt}>
          {pdf.laedt ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <FileText className="h-4 w-4" aria-hidden="true" />}PDF öffnen
        </Button>
      </header>
      {hinweis && <div role="status" className="shrink-0 border-b border-slate-200 bg-slate-50 px-4 py-2 text-sm text-slate-700">{hinweis}</div>}
      <div className="min-h-0 flex-1">
        <Zeichenflaeche inhalt={inhalt} firma={firma} logo={logo} auswahl={KEINE_AUSWAHL} onAuswahl={() => {}} bearbeitung={null} />
      </div>
      <footer className="flex h-11 shrink-0 items-center justify-end border-t border-slate-200 bg-white px-4"><ZoomLeiste onEinpassen={einpassen} /></footer>
      {pdf.vorschau && <DocumentPreviewModal doc={pdf.vorschau} onClose={pdf.schliesse} isPdf />}
    </div>
  );
}
