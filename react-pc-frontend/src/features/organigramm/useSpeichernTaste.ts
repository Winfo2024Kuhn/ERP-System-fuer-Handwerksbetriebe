import { useCallback, useEffect, useRef } from 'react';
import { schliesseEingabeAb } from './eingabeAbschliessen';
import { useEreignis } from './flaeche/useEreignis';

/**
 * Strg/Cmd + S speichert von überall im Editor, auch aus einem Eingabefeld heraus. Das Getippte gilt vorher als
 * abgeschlossen, damit es mitgespeichert wird. Gibt den Melder für abgelehnte Eingaben zurück: Dann wird nicht gespeichert.
 */
export function useSpeichernTaste(speichern: () => void, melde: (text: string) => void, aktiv: boolean): (text: string) => void {
  const abgelehnt = useRef(false);
  const jetztSpeichern = useEreignis(speichern);

  useEffect(() => {
    if (!aktiv) return;
    const taste = (e: KeyboardEvent) => {
      if (!(e.metaKey || e.ctrlKey) || e.altKey || e.shiftKey || e.key.toLowerCase() !== 's') return;
      // Immer, sonst öffnet der Browser seinen eigenen Speichern-Dialog.
      e.preventDefault();
      if (e.repeat || document.querySelector('[role="dialog"], [role="menu"]')) return;
      abgelehnt.current = false;
      const feld = schliesseEingabeAb();
      if (feld?.isConnected) feld.focus();
      if (!abgelehnt.current) jetztSpeichern();
    };
    // Vor allen anderen: Das Feld auf der Karte hält seine Tasten sonst fest.
    window.addEventListener('keydown', taste, true);
    return () => window.removeEventListener('keydown', taste, true);
  }, [aktiv, jetztSpeichern]);

  return useCallback((text: string) => {
    abgelehnt.current = true;
    melde(text);
  }, [melde]);
}
