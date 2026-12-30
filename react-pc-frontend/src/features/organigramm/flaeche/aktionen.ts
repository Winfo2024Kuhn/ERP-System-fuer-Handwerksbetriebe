import { createContext, use } from 'react';
import type { Rechteck } from '../typen';

export type Ecke = 'OL' | 'OR' | 'UL' | 'UR';

/** Was eine Karte auf der Zeichenfläche auslösen kann. Alle Funktionen bleiben über die Zeit dieselben. */
export interface KartenAktionen {
  /** null = Eingabe verworfen. */
  umbenannt: (id: string, text: string | null) => void;
  darunter: (id: string) => void;
  groesseBeginnt: (id: string) => void;
  groesseZieht: (ecke: Ecke, start: Rechteck, dxPx: number, dyPx: number, frei: boolean) => void;
  groesseEndet: () => void;
}

export const KartenAktionenKontext = createContext<KartenAktionen | null>(null);

export function useKartenAktionen(): KartenAktionen {
  const aktionen = use(KartenAktionenKontext);
  if (!aktionen) throw new Error('KartenAktionenKontext fehlt');
  return aktionen;
}
