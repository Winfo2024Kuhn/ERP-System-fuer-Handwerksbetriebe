import { createContext, useContext } from 'react';

/**
 * Was beim Ziehen gerade passiert – für die Einfügelinie zwischen den Karten
 * und das Hervorheben des Ziel-Bauabschnitts. Kommt aus dem DndContext des
 * Editors, damit Karten in Bauabschnitten es ohne Durchreichen lesen können.
 */
export interface ZiehZustand {
    /** Block, der gerade gezogen wird. */
    aktivId: string | null;
    /** Block (oder Ablagefläche), über dem losgelassen würde. */
    ueberId: string | null;
    /** true = hinter `ueberId` einfügen, sonst davor. */
    danach: boolean;
    /** `'root'` oder Id des Bauabschnitts, in dem der Block landen würde. */
    zielBehaelter: string | null;
}

export const KEIN_ZIEHEN: ZiehZustand = { aktivId: null, ueberId: null, danach: false, zielBehaelter: null };

export const ZiehZustandContext = createContext<ZiehZustand>(KEIN_ZIEHEN);

export function useZiehZustand(): ZiehZustand {
    return useContext(ZiehZustandContext);
}
