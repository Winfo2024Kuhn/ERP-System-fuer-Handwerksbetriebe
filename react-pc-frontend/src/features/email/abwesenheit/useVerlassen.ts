import { useCallback, useContext } from 'react';
import { UngespeichertContext } from '../../../components/themen/useUngespeichert';

/** Führt einen Wechsel innerhalb des Reiters aus, fragt vorher bei Ungespeichertem. */
export function useVerlassen() {
    const darfVerlassen = useContext(UngespeichertContext)?.darfVerlassen;
    return useCallback((dann: () => void) => {
        void Promise.resolve(darfVerlassen?.('thema') ?? true).then((weiter) => { if (weiter) dann(); });
    }, [darfVerlassen]);
}
