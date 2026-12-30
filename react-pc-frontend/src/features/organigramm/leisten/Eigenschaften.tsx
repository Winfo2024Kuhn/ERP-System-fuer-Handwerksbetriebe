import { PanelRightClose } from 'lucide-react';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { setzeGroesseAlle } from '../bearbeiten';
import { blattFarben } from '../blatt/blattFarben';
import type { Auswahl } from '../flaeche/Zeichenflaeche';
import type { LinienArt, OrganigrammBausteine } from '../typen';
import type { EditorAktionen } from '../useEditorAktionen';
import type { EditorVerlauf } from '../useEditorVerlauf';
import { aendereVerbindung } from '../verbinden';
import { BlattEigenschaften } from './BlattEigenschaften';
import { Gruppe } from './Gruppe';
import { KartenEigenschaften, LoeschenKnopf } from './KartenEigenschaften';
import { MehrfachEigenschaften } from './MehrfachEigenschaften';

interface EigenschaftenProps {
  verlauf: EditorVerlauf;
  auswahl: Auswahl;
  bausteine: OrganigrammBausteine;
  aktionen: EditorAktionen;
  /** Firmenfarbe für die Musterkarten in der Farbwahl. */
  farbe: string;
  onUngueltig: (text: string) => void;
  onZuklappen: () => void;
}

/** Rechts: Eigenschaften der gewählten Karte, Karten, Linie oder des ganzen Blatts. */
export function Eigenschaften({ verlauf, auswahl, bausteine, aktionen, farbe, onUngueltig, onZuklappen }: EigenschaftenProps) {
  const { inhalt, aendere } = verlauf;
  const karten = inhalt.karten.filter((k) => auswahl.karten.has(k.id));
  const linien = karten.length ? [] : inhalt.verbindungen.filter((v) => auswahl.linien.has(v.id));
  const linienArt = linien.length && linien.every((l) => l.linie === linien[0].linie) ? linien[0].linie : '';
  const ids = karten.map((k) => k.id);
  const groesse = (neu: { breite?: number; hoehe?: number }) => aendere('Größe geändert', (alt) => setzeGroesseAlle(alt, neu, ids));

  const ueberschrift = karten.length === 1 ? 'Karte' : karten.length ? `${karten.length} Karten`
    : linien.length === 1 ? 'Linie' : linien.length ? `${linien.length} Linien` : 'Blatt';
  return (
    <aside aria-label="Eigenschaften" style={blattFarben(farbe)} className="flex w-[304px] shrink-0 flex-col border-l border-slate-200 bg-white">
      <div className="flex items-center justify-between gap-2 px-4 pb-2 pt-3">
        <h2 className="text-sm font-semibold text-slate-900">{ueberschrift}</h2>
        <button type="button" onClick={onZuklappen} aria-label="Eigenschaften einklappen" title="Einklappen" className="rounded p-1 text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
          <PanelRightClose className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>
      <div className="min-h-0 flex-1 overflow-y-auto px-4 pb-6 pt-1">
        {karten.length === 1 && (
          <KartenEigenschaften
            key={karten[0].id} karte={karten[0]} inhalt={inhalt} bausteine={bausteine} aktionen={aktionen} onAendere={aendere} onGroesse={groesse} onUngueltig={onUngueltig}
          />
        )}
        {karten.length > 1 && <MehrfachEigenschaften key={ids.join(' ')} karten={karten} aktionen={aktionen} onAendere={aendere} onGroesse={groesse} onUngueltig={onUngueltig} />}
        {linien.length > 0 && (
          <div className="space-y-5">
            <Gruppe titel="Linie">
              <SegmentAuswahl
                beschriftung="Art der Linie" wert={linienArt}
                optionen={[{ wert: 'DURCHGEZOGEN', text: 'Durchgezogen' }, { wert: 'GESTRICHELT', text: 'Gestrichelt' }]}
                onChange={(linie) => aendere('Linie geändert', (alt) => aendereVerbindung(alt, linien.map((l) => l.id), { linie: linie as LinienArt }))}
              />
            </Gruppe>
            <p className="text-sm text-slate-500">Zieh ein Ende auf eine andere Karte, um die Linie umzuhängen.</p>
            <LoeschenKnopf text={linien.length === 1 ? 'Linie löschen' : 'Linien löschen'} onClick={aktionen.loescheAuswahl} />
          </div>
        )}
        {karten.length === 0 && linien.length === 0 && <BlattEigenschaften inhalt={inhalt} onAendere={aendere} onUngueltig={onUngueltig} />}
      </div>
    </aside>
  );
}
