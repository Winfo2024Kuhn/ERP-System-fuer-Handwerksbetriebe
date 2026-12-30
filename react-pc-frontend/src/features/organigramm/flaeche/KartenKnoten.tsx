import { Handle, type NodeProps } from '@xyflow/react';
import { Lock, Plus } from 'lucide-react';
import { memo, useRef, useState, type KeyboardEvent } from 'react';
import { KartenBild } from '../blatt/KartenBild';
import { PX_JE_MM } from '../einrasten';
import { anzeigeName, anzeigeRolle, istUnbesetzt, TEXT_MAX } from '../karten';
import type { Karte, KartenSeite } from '../typen';
import { useKartenAktionen } from './aktionen';
import { GroessenGriffe } from './GroessenGriffe';
import { SEITEN, type KartenKnotenTyp } from './knoten';

const ALLE_SEITEN = Object.keys(SEITEN) as KartenSeite[];

/** Eingabefeld direkt auf der Karte. Bei offenen Stellen wird die Rolle bearbeitet, der Name steht dort fest. */
function NamensEingabe({ karte, schriftPt }: { karte: Karte; schriftPt: number }) {
  const { umbenannt } = useKartenAktionen();
  const start = istUnbesetzt(karte) ? anzeigeRolle(karte) ?? '' : anzeigeName(karte);
  const [text, setText] = useState(start);
  const fertig = useRef(false);
  const schliesse = (wert: string | null) => {
    if (fertig.current) return;
    fertig.current = true;
    umbenannt(karte.id, wert === start ? null : wert);
  };
  const taste = (e: KeyboardEvent<HTMLInputElement>) => {
    e.stopPropagation();
    if (e.key === 'Enter') schliesse(text);
    if (e.key === 'Escape') schliesse(null);
  };
  return (
    <input
      autoFocus value={text} maxLength={TEXT_MAX} aria-label={istUnbesetzt(karte) ? 'Rolle auf der Karte' : 'Name auf der Karte'}
      onFocus={(e) => e.currentTarget.select()} onChange={(e) => setText(e.target.value)} onBlur={() => schliesse(text)} onKeyDown={taste}
      className="nodrag nopan nokey absolute inset-[6%] w-[88%] rounded border border-rose-500 bg-white px-1 text-center font-semibold text-slate-900 outline-none"
      style={{ fontSize: schriftPt * PX_JE_MM * (25.4 / 72) }}
    />
  );
}

/** Eine Karte auf der Zeichenfläche: Bild, Anfasspunkte, Schloss, Griffe und das Plus darunter. */
export const KartenKnoten = memo(function KartenKnoten({ data, selected }: NodeProps<KartenKnotenTyp>) {
  const { karte, schriftPt, f, nurLesen, einzeln, umbenennen, markiert, ablageZiel } = data;
  const { darunter } = useKartenAktionen();
  return (
    <div className="org-karte h-full w-full" data-gewaehlt={selected || undefined} data-markiert={markiert || undefined} data-ziel={ablageZiel || undefined}>
      <svg viewBox={`0 0 ${karte.breite} ${karte.hoehe}`} width="100%" height="100%" overflow="visible" aria-hidden="true" className="block select-none">
        <KartenBild karte={karte} schriftPt={schriftPt} f={f} ohneText={umbenennen} />
      </svg>
      {umbenennen && <NamensEingabe karte={karte} schriftPt={schriftPt} />}
      {karte.gesperrt && !nurLesen && (
        <span className="org-schloss" title="Festgesetzt"><Lock aria-hidden="true" /></span>
      )}
      {!nurLesen && (
        <>
          {ALLE_SEITEN.map((seite) => (
            <Handle key={seite} id={seite} type="source" position={SEITEN[seite]} className="org-anfasspunkt" aria-hidden="true" tabIndex={-1} />
          ))}
          {einzeln && !karte.gesperrt && !umbenennen && <GroessenGriffe karte={karte} />}
          {einzeln && !umbenennen && (
            <button
              type="button" className="org-plus nodrag nopan" aria-label="Darunter hinzufügen" title="Darunter hinzufügen"
              onClick={(e) => { e.stopPropagation(); darunter(karte.id); }} onDoubleClick={(e) => e.stopPropagation()}
            >
              <Plus aria-hidden="true" />
            </button>
          )}
        </>
      )}
    </div>
  );
});
