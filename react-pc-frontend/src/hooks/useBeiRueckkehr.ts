import { useEffect, useLayoutEffect, useRef } from 'react';

const WARTE_MS = 300;

/**
 * Ruft `funktion`, wenn man aus einem anderen Tab, Fenster oder Programm zurückkommt, zum Beispiel um Daten nachzuladen.
 * Browser melden dabei Fokus und Sichtbarkeit; beides zusammen zählt als eine Rückkehr.
 */
export function useBeiRueckkehr(funktion: () => void): void {
  const aktuell = useRef(funktion);
  useLayoutEffect(() => { aktuell.current = funktion; });

  useEffect(() => {
    let warWeg = false;
    let uhr: number | undefined;
    const geht = () => { warWeg = true; };
    const kommt = () => {
      if (!warWeg) return;
      warWeg = false;
      window.clearTimeout(uhr);
      uhr = window.setTimeout(() => aktuell.current(), WARTE_MS);
    };
    const wechselt = () => { if (document.visibilityState === 'visible') kommt(); else geht(); };
    window.addEventListener('blur', geht);
    window.addEventListener('focus', kommt);
    document.addEventListener('visibilitychange', wechselt);
    return () => {
      window.clearTimeout(uhr);
      window.removeEventListener('blur', geht);
      window.removeEventListener('focus', kommt);
      document.removeEventListener('visibilitychange', wechselt);
    };
  }, []);
}
