import { useReactFlow, useViewportStore } from '@xyflow/react';
import { Maximize, Minus, Plus, type LucideIcon } from 'lucide-react';
import { Schalter } from '../../../components/ui/schalter';
import { TastenHilfe } from './TastenHilfe';

function ZoomKnopf({ text, symbol: Symbol, onClick }: { text: string; symbol: LucideIcon; onClick: () => void }) {
  return (
    <button type="button" onClick={onClick} aria-label={text} title={text} className="grid h-8 w-8 place-items-center rounded-lg text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
      <Symbol className="h-4 w-4" aria-hidden="true" />
    </button>
  );
}

/** Zoom und „Blatt einpassen“, im Editor und in der Ansicht gleich. */
export function ZoomLeiste({ onEinpassen }: { onEinpassen: () => void }) {
  const { zoomIn, zoomOut } = useReactFlow();
  const zoom = useViewportStore((s) => Math.round(s.transform[2] * 100));
  return (
    <div className="flex items-center gap-1">
      <ZoomKnopf text="Verkleinern" symbol={Minus} onClick={() => void zoomOut()} />
      <span className="w-12 text-center text-sm tabular-nums text-slate-700" aria-label="Zoom">{zoom} %</span>
      <ZoomKnopf text="Vergrößern" symbol={Plus} onClick={() => void zoomIn()} />
      <button type="button" onClick={onEinpassen} className="ml-1 inline-flex h-8 items-center gap-1.5 whitespace-nowrap rounded-lg px-2.5 text-sm text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
        <Maximize className="h-4 w-4" aria-hidden="true" />Blatt einpassen
      </button>
    </div>
  );
}

export interface EditorOptionen {
  raster: boolean;
  einrasten: boolean;
  untergebeneMitnehmen: boolean;
}

interface EditorFussProps {
  optionen: EditorOptionen;
  onOptionen: (optionen: EditorOptionen) => void;
  onEinpassen: () => void;
}

/** Untere Leiste: wie sich Karten beim Ziehen verhalten, Zoom und Tastenhilfe. */
export function EditorFuss({ optionen, onOptionen, onEinpassen }: EditorFussProps) {
  return (
    <footer className="flex h-11 shrink-0 items-center gap-5 border-t border-slate-200 bg-white px-4">
      <Schalter an={optionen.untergebeneMitnehmen} onChange={(an) => onOptionen({ ...optionen, untergebeneMitnehmen: an })} beschriftung="Untergebene mitnehmen" title="Beim Verschieben geht alles mit, was unter der Karte hängt" />
      <Schalter an={optionen.einrasten} onChange={(an) => onOptionen({ ...optionen, einrasten: an })} beschriftung="Einrasten" title="Karten schnappen an Kanten, Mitten und gleichen Abständen ein. Mit gedrückter Alt-Taste kurz aus." />
      <Schalter an={optionen.raster} onChange={(an) => onOptionen({ ...optionen, raster: an })} beschriftung="Raster" />
      <div className="ml-auto flex items-center gap-2">
        <ZoomLeiste onEinpassen={onEinpassen} />
        <TastenHilfe />
      </div>
    </footer>
  );
}
