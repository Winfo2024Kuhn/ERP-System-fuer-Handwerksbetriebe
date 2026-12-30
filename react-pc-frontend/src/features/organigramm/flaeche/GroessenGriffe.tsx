import { useRef, type PointerEvent } from 'react';
import type { Karte, Rechteck } from '../typen';
import { useKartenAktionen, type Ecke } from './aktionen';

const ECKEN: readonly Ecke[] = ['OL', 'OR', 'UL', 'UR'];

/** Vier Griffe an den Ecken der gewählten Karte. */
export function GroessenGriffe({ karte }: { karte: Karte }) {
  const { groesseBeginnt, groesseZieht, groesseEndet } = useKartenAktionen();
  const zug = useRef<{ x: number; y: number; start: Rechteck } | null>(null);

  const beginne = (e: PointerEvent<HTMLSpanElement>) => {
    if (e.button !== 0) return;
    e.stopPropagation();
    e.currentTarget.setPointerCapture(e.pointerId);
    zug.current = { x: e.clientX, y: e.clientY, start: { x: karte.x, y: karte.y, breite: karte.breite, hoehe: karte.hoehe } };
    groesseBeginnt(karte.id);
  };
  const ziehe = (ecke: Ecke) => (e: PointerEvent<HTMLSpanElement>) => {
    if (!zug.current) return;
    groesseZieht(ecke, zug.current.start, e.clientX - zug.current.x, e.clientY - zug.current.y, e.altKey);
  };
  const beende = () => {
    if (!zug.current) return;
    zug.current = null;
    groesseEndet();
  };
  return ECKEN.map((ecke) => (
    <span
      key={ecke} data-ecke={ecke} data-testid={`griff-${ecke}`} className="org-griff nodrag nopan" aria-hidden="true"
      onPointerDown={beginne} onPointerMove={ziehe(ecke)} onPointerUp={beende} onPointerCancel={beende}
    />
  ));
}
