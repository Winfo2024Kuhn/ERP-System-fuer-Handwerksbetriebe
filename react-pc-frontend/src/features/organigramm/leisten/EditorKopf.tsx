import { ArrowLeft, Bell, Check, CircleDot, FileText, History, Loader2, MoreHorizontal, Network, Redo2, Save, LayoutTemplate, Undo2, Workflow, type LucideIcon } from 'lucide-react';
import { Link } from 'react-router-dom';
import { Button } from '../../../components/ui/button';
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '../../../components/ui/dropdown-menu';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { BLATT_FORMATE } from '../blatt';
import type { BlattAusrichtung, BlattFormat, OrganigrammInhalt } from '../typen';
import type { EditorVerlauf } from '../useEditorVerlauf';

function SymbolKnopf({ text, symbol: Symbol, disabled, onClick }: { text: string; symbol: LucideIcon; disabled?: boolean; onClick: () => void }) {
  return (
    <button
      type="button" onClick={onClick} disabled={disabled} aria-label={text} title={text}
      className="grid h-9 w-9 place-items-center rounded-lg text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:text-slate-300 disabled:hover:bg-transparent"
    >
      <Symbol className="h-4 w-4" aria-hidden="true" />
    </button>
  );
}

const LEISTENKNOPF = 'h-9 border-transparent bg-transparent px-2.5 hover:bg-slate-100';

interface EditorKopfProps {
  zurueck: string;
  verlauf: EditorVerlauf;
  inhalt: OrganigrammInhalt;
  speichert: boolean;
  /** Änderungen in den Stammdaten, die das Speichern bestätigen würde. */
  zuBestaetigen: boolean;
  pdfLaedt: boolean;
  onBlatt: (format: BlattFormat, ausrichtung: BlattAusrichtung) => void;
  onOrdne: () => void;
  onVorschlag: () => void;
  onStaende: () => void;
  onPdf: () => void;
  onSpeichern: () => void;
}

/** Obere Leiste des Editors: Verlauf, Blatt, Anordnen, Stände, PDF und Speichern. */
export function EditorKopf({ zurueck, verlauf, inhalt, speichert, zuBestaetigen, pdfLaedt, onBlatt, onOrdne, onVorschlag, onStaende, onPdf, onSpeichern }: EditorKopfProps) {
  const { ungespeichert, rueckgaengigText, wiederholenText } = verlauf;
  const leer = inhalt.karten.length === 0;
  const kannSpeichern = ungespeichert || zuBestaetigen;
  return (
    <header className="flex h-14 shrink-0 items-center gap-3 border-b border-slate-200 bg-white px-3">
      <Link to={zurueck} className="inline-flex h-9 items-center gap-1.5 rounded-lg px-2 text-sm text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
        <ArrowLeft className="h-4 w-4" aria-hidden="true" />Zurück
      </Link>
      <h1 className="flex items-center gap-2 text-base font-semibold text-slate-900"><Network className="h-4 w-4 text-rose-600" aria-hidden="true" />Organigramm</h1>
      <span role="status" className="inline-flex w-[9.5rem] items-center gap-1.5 whitespace-nowrap text-sm text-slate-500">
        {speichert ? <><Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />Speichert …</>
          : ungespeichert ? <><CircleDot className="h-4 w-4 text-amber-600" aria-hidden="true" />Nicht gespeichert</>
            : zuBestaetigen ? <><Bell className="h-4 w-4 text-amber-600" aria-hidden="true" />Noch zu bestätigen</>
              : <><Check className="h-4 w-4 text-emerald-600" aria-hidden="true" />Alles gespeichert</>}
      </span>
      <div className="flex items-center">
        <SymbolKnopf text={rueckgaengigText ? `Rückgängig: ${rueckgaengigText}` : 'Rückgängig'} symbol={Undo2} disabled={!rueckgaengigText} onClick={verlauf.rueckgaengig} />
        <SymbolKnopf text={wiederholenText ? `Wiederholen: ${wiederholenText}` : 'Wiederholen'} symbol={Redo2} disabled={!wiederholenText} onClick={verlauf.wiederhole} />
      </div>
      <div className="flex flex-1 items-center justify-center gap-2">
        <SegmentAuswahl
          beschriftung="Blattgröße" wert={inhalt.format} optionen={BLATT_FORMATE.map((f) => ({ wert: f, text: f }))} className="flex-nowrap border-0 bg-slate-100"
          onChange={(format) => onBlatt(format as BlattFormat, inhalt.ausrichtung)}
        />
        <SegmentAuswahl
          beschriftung="Ausrichtung" wert={inhalt.ausrichtung} optionen={[{ wert: 'QUER', text: 'Quer' }, { wert: 'HOCH', text: 'Hoch' }]} className="flex-nowrap border-0 bg-slate-100"
          onChange={(ausrichtung) => onBlatt(inhalt.format, ausrichtung as BlattAusrichtung)}
        />
      </div>
      <div className="flex items-center gap-1">
        <Button variant="secondary" size="sm" className={LEISTENKNOPF} onClick={onOrdne} disabled={leer} title={leer ? 'Setz erst Karten ein' : 'Ordnet die Karten nach den Linien'}>
          <Workflow className="h-4 w-4" aria-hidden="true" />Neu ordnen
        </Button>
        <Button variant="secondary" size="sm" className={LEISTENKNOPF} onClick={onStaende}><History className="h-4 w-4" aria-hidden="true" />Stände</Button>
        <Button variant="secondary" size="sm" className={LEISTENKNOPF} onClick={onPdf} disabled={leer || pdfLaedt} aria-busy={pdfLaedt} title={leer ? 'Setz erst Karten ein' : 'PDF ansehen, drucken und herunterladen'}>
          {pdfLaedt ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <FileText className="h-4 w-4" aria-hidden="true" />}PDF
        </Button>
        <DropdownMenu>
          <DropdownMenuTrigger aria-label="Weitere Aktionen" title="Weitere Aktionen" className="grid h-9 w-9 place-items-center rounded-lg text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
            <MoreHorizontal className="h-4 w-4" aria-hidden="true" />
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end">
            <DropdownMenuItem onSelect={onVorschlag}><LayoutTemplate aria-hidden="true" />Vorschlag erstellen</DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      </div>
      <Button size="sm" className="h-9 rounded-lg" onClick={onSpeichern} disabled={!kannSpeichern || speichert} title={ungespeichert ? 'Speichern (Strg+S)' : zuBestaetigen ? 'Bestätigt die Änderungen im Betrieb (Strg+S)' : 'Es gibt nichts zu speichern'}>
        <Save className="h-4 w-4" aria-hidden="true" />Speichern
      </Button>
    </header>
  );
}
