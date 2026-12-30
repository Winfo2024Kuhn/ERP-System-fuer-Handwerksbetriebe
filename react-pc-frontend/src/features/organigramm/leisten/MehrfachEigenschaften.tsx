import {
  AlignCenterHorizontal, AlignCenterVertical, AlignEndHorizontal, AlignEndVertical, AlignHorizontalDistributeCenter, AlignStartHorizontal,
  AlignStartVertical, AlignVerticalDistributeCenter, type LucideIcon,
} from 'lucide-react';
import { richteAus, verteile, type Ausrichtung } from '../bearbeiten';
import type { EditorAktionen } from '../useEditorAktionen';
import { gemeinsamerStil } from '../stil';
import type { Karte, OrganigrammInhalt } from '../typen';
import { FarbWahl } from './FarbWahl';
import { GroessenFelder } from './GroessenFelder';
import { Gruppe } from './Gruppe';
import { FestsetzenKnopf, LoeschenKnopf } from './KartenEigenschaften';

const AUSRICHTEN: [Ausrichtung, string, LucideIcon][] = [
  ['LINKS', 'Links ausrichten', AlignStartVertical], ['MITTE_X', 'Senkrechte Mitte ausrichten', AlignCenterVertical], ['RECHTS', 'Rechts ausrichten', AlignEndVertical],
  ['OBEN', 'Oben ausrichten', AlignStartHorizontal], ['MITTE_Y', 'Waagerechte Mitte ausrichten', AlignCenterHorizontal], ['UNTEN', 'Unten ausrichten', AlignEndHorizontal],
];

function SymbolKnopf({ text, symbol: Symbol, grund, onClick }: { text: string; symbol: LucideIcon; grund?: string | null; onClick: () => void }) {
  return (
    <button
      type="button" aria-label={text} title={grund ?? text} disabled={!!grund} onClick={onClick}
      className="grid h-9 w-9 place-items-center rounded-lg border border-slate-200 bg-white text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:opacity-50"
    >
      <Symbol className="h-4 w-4" aria-hidden="true" />
    </button>
  );
}

const gleich = (werte: number[]) => (werte.every((w) => Math.abs(w - werte[0]) < 0.05) ? werte[0] : null);

interface MehrfachEigenschaftenProps {
  karten: Karte[];
  aktionen: EditorAktionen;
  onAendere: (bezeichnung: string, aenderung: (alt: OrganigrammInhalt) => OrganigrammInhalt) => void;
  onGroesse: (groesse: { breite?: number; hoehe?: number }) => void;
  onUngueltig: (text: string) => void;
}

/** Mehrere Karten gewählt: ausrichten, gleich verteilen, gemeinsam gestalten. */
export function MehrfachEigenschaften({ karten, aktionen, onAendere, onGroesse, onUngueltig }: MehrfachEigenschaftenProps) {
  const ids = karten.map((k) => k.id);
  const alleFest = karten.every((k) => k.gesperrt);
  const zuWenige = karten.filter((k) => !k.gesperrt).length < 3 ? 'Dafür wählst du mindestens drei Karten.' : null;
  return (
    <div className="space-y-5">
      <Gruppe titel="Farbe">
        <FarbWahl beschriftung="Farbe" wert={gemeinsamerStil(karten)} onChange={(stil) => aktionen.aendereAuswahl('Farbe geändert', (k) => ({ ...k, stil }))} />
      </Gruppe>
      <Gruppe titel="Ausrichten">
        <div className="flex flex-wrap gap-1.5">
          {AUSRICHTEN.map(([wie, text, symbol]) => (
            <SymbolKnopf key={wie} text={text} symbol={symbol} onClick={() => onAendere('Karten ausgerichtet', (alt) => richteAus(alt, ids, wie))} />
          ))}
        </div>
      </Gruppe>
      <Gruppe titel="Gleiche Abstände">
        <div className="flex gap-1.5">
          <SymbolKnopf text="Waagerecht verteilen" symbol={AlignHorizontalDistributeCenter} grund={zuWenige} onClick={() => onAendere('Karten verteilt', (alt) => verteile(alt, ids, 'WAAGERECHT'))} />
          <SymbolKnopf text="Senkrecht verteilen" symbol={AlignVerticalDistributeCenter} grund={zuWenige} onClick={() => onAendere('Karten verteilt', (alt) => verteile(alt, ids, 'SENKRECHT'))} />
        </div>
      </Gruppe>
      <Gruppe titel="Größe">
        <GroessenFelder breite={gleich(karten.map((k) => k.breite))} hoehe={gleich(karten.map((k) => k.hoehe))} gesperrt={alleFest} onGroesse={onGroesse} onUngueltig={onUngueltig} />
      </Gruppe>
      <div className="space-y-2 border-t border-slate-200 pt-4">
        <FestsetzenKnopf fest={alleFest} onChange={(gesperrt) => aktionen.aendereAuswahl(gesperrt ? 'Karten festgesetzt' : 'Schloss gelöst', (k) => ({ ...k, gesperrt }))} />
        <LoeschenKnopf text={`${karten.length} Karten löschen`} grund={alleFest ? 'Die Karten sind festgesetzt. Löse erst das Schloss.' : null} onClick={aktionen.loescheAuswahl} />
      </div>
    </div>
  );
}
