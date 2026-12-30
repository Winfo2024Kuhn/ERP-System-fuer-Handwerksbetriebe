import { useCallback, useLayoutEffect, useRef } from 'react';

/** Gibt eine Funktion zurück, die immer gleich bleibt, aber stets die neueste Fassung ruft. Nur für Ereignisse. */
export function useEreignis<A extends unknown[], R>(funktion: (...argumente: A) => R): (...argumente: A) => R {
  const aktuell = useRef(funktion);
  useLayoutEffect(() => { aktuell.current = funktion; });
  return useCallback((...argumente: A) => aktuell.current(...argumente), []);
}
