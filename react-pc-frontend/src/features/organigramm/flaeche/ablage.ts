import type { DragEvent } from 'react';
import type { BausteinEintrag } from '../bausteine';
import { istUnbesetzt } from '../karten';
import type { OrganigrammInhalt, Punkt } from '../typen';

/** Ziehen aus der Bausteinleiste auf das Blatt (Drag-and-drop des Browsers). */

const TYP = 'application/x-organigramm-baustein';
/** Eigener Typ, weil der Browser beim Ziehen nur die Typen verrät, nicht den Inhalt. */
const TYP_MITARBEITER = 'application/x-organigramm-mitarbeiter';

export function beginneAblage(event: DragEvent, eintrag: BausteinEintrag): void {
  event.dataTransfer.effectAllowed = 'copy';
  event.dataTransfer.setData(TYP, eintrag.schluessel);
  if (eintrag.baustein.art === 'MITARBEITER') event.dataTransfer.setData(TYP_MITARBEITER, '1');
}

export const istBaustein = (event: DragEvent) => event.dataTransfer.types.includes(TYP);
export const istMitarbeiter = (event: DragEvent) => event.dataTransfer.types.includes(TYP_MITARBEITER);
export const bausteinSchluessel = (event: DragEvent) => event.dataTransfer.getData(TYP);

/** Oberste offene Stelle an diesem Punkt (mm), auf die sich ein Mitarbeiter setzen lässt. */
export function offeneStelleBei(inhalt: Pick<OrganigrammInhalt, 'karten'>, p: Punkt): string | null {
  const treffer = inhalt.karten.filter((k) => istUnbesetzt(k)
    && p.x >= k.x && p.x <= k.x + k.breite && p.y >= k.y && p.y <= k.y + k.hoehe);
  return treffer[treffer.length - 1]?.id ?? null;
}
