import { flushSync } from 'react-dom';

/**
 * Schließt die Eingabe im gerade offenen Feld ab, als hätte man es verlassen, und wartet, bis der neue Stand gezeichnet
 * ist. Nötig vor allem, was das Feld abbaut oder einer anderen Karte zuordnet: React meldet einem Feld, das es selbst
 * entfernt, kein `blur` mehr, und das Getippte wäre weg. Gibt das Feld zurück, falls eines offen war.
 */
export function schliesseEingabeAb(): HTMLInputElement | HTMLTextAreaElement | null {
  const feld = document.activeElement;
  if (!(feld instanceof HTMLInputElement || feld instanceof HTMLTextAreaElement)) return null;
  flushSync(() => feld.blur());
  return feld;
}
