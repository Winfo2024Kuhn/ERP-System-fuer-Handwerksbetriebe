// Striche wie im PDF (LinienZeichner im Backend), Maße in Millimetern bei Faktor 1.
import type { Verbindung } from '../typen';

export const LINIEN_STAERKE = 0.5;
export const LINIEN_RUNDUNG = 1.5;
export const LINIEN_FARBE = '#94a3b8';

export function strichMuster(linie: Verbindung['linie'], f: number, faktor = 1): string | undefined {
  return linie === 'GESTRICHELT' ? `${2 * f * faktor} ${1.4 * f * faktor}` : undefined;
}
