import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import type { UngespeichertWache } from '../../../components/themen/useUngespeichert';
import type { Zeitraum } from './abwesenheitApi';

/**
 * Übernimmt einen Zeitraum aus der Adresse (Vorschlag der Glocke), auch wenn die
 * Seite schon offen ist. Ungespeichertes geht dabei nur nach Rückfrage verloren.
 * `nr` wechselt mit jeder Übernahme: Als `key` beginnt die Ansicht damit von vorn.
 */
export function useVorbelegung(vorschlag: Zeitraum | null, darfVerlassen: UngespeichertWache['darfVerlassen'], onUebernommen: () => void, onFertig?: () => void) {
    const [stand, setStand] = useState<{ nr: number; zeitraum: Zeitraum | null }>({ nr: 0, zeitraum: null });
    const { von, bis } = vorschlag ?? {};
    const aktuell = useRef({ darfVerlassen, onUebernommen, onFertig });
    useLayoutEffect(() => { aktuell.current = { darfVerlassen, onUebernommen, onFertig }; });

    useEffect(() => {
        if (!von || !bis) return;
        let gilt = true;
        void Promise.resolve(aktuell.current.darfVerlassen('thema')).then((weiter) => {
            if (!gilt) return;
            if (weiter) {
                setStand((alt) => ({ nr: alt.nr + 1, zeitraum: { von, bis } }));
                aktuell.current.onUebernommen();
            }
            aktuell.current.onFertig?.();
        });
        return () => { gilt = false; };
    }, [von, bis]);
    return stand;
}
