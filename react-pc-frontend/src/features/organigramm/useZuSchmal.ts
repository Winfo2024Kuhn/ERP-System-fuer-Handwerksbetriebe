import { useCallback, useSyncExternalStore } from 'react';
import { schliesseEingabeAb } from './eingabeAbschliessen';

/** Ist das Browserfenster schmaler als `grenze`? Dann kommt die Ansicht statt des Editors; eine offene Eingabe zählt vorher noch. */
export function useZuSchmal(grenze: number): boolean {
  const abonniere = useCallback((rueckruf: () => void) => {
    const beiGroesse = () => {
      if (window.innerWidth < grenze) schliesseEingabeAb();
      rueckruf();
    };
    window.addEventListener('resize', beiGroesse);
    return () => window.removeEventListener('resize', beiGroesse);
  }, [grenze]);
  return useSyncExternalStore(abonniere, () => window.innerWidth < grenze);
}
