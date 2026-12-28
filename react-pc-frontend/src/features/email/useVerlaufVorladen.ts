import { useCallback, useEffect, useRef } from 'react';
import { ladeVerlaufVor } from './verlaufVorrat';

/** So lange muss der Zeiger ruhen (bzw. der Fokus bleiben), bis der Verlauf vorgeladen wird. */
export const VORLADEN_NACH_MS = 80;

/**
 * Lädt den Verlauf einer Listenzeile vor, sobald der Zeiger auf ihr ruht oder sie den Fokus behält.
 * Drüberfahren und Durchtabben laden nichts. Die Rückgabe wird auf die Zeile gespreizt.
 */
export function useVerlaufVorladen(emailId: number) {
    const uhr = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
    const absagen = useRef<(() => void) | undefined>(undefined);

    const abbrechen = useCallback(() => {
        clearTimeout(uhr.current);
        absagen.current?.();
        absagen.current = undefined;
    }, []);
    const planen = useCallback(() => {
        abbrechen();
        uhr.current = setTimeout(() => { absagen.current = ladeVerlaufVor(emailId); }, VORLADEN_NACH_MS);
    }, [abbrechen, emailId]);

    useEffect(() => abbrechen, [abbrechen, emailId]);

    return { onMouseEnter: planen, onMouseMove: planen, onMouseLeave: abbrechen, onFocus: planen, onBlur: abbrechen };
}
