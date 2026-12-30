import '@fontsource/open-sans/latin-400.css';
import '@fontsource/open-sans/latin-700.css';
import '@fontsource/montserrat/latin-600.css';
import { useEffect, useSyncExternalStore } from 'react';
import { MESS_GROESSE, SCHRIFTEN, vergissBreiten } from '../kartenText';

// Dieselben Schriften wie im PDF. Erst wenn sie geladen sind, stimmen die gemessenen Breiten.
let geladen = false;
let laeuft: Promise<void> | null = null;
const zuhoerer = new Set<() => void>();

function lade() {
  if (laeuft || !document.fonts) return;
  laeuft = Promise.all(Object.values(SCHRIFTEN).map((s) => document.fonts.load(`${s.gewicht} ${MESS_GROESSE}px ${s.familie}`))).then(() => {
    vergissBreiten();
    geladen = true;
    zuhoerer.forEach((melde) => melde());
  }, () => { laeuft = null; });
}

const abonniere = (melde: () => void) => {
  zuhoerer.add(melde);
  return () => { zuhoerer.delete(melde); };
};

/** Lädt die Schriften des Blatts und sagt, ob sie da sind; danach wird der Text neu gesetzt. */
export function useBlattSchrift(): boolean {
  useEffect(lade, []);
  return useSyncExternalStore(abonniere, () => geladen);
}
