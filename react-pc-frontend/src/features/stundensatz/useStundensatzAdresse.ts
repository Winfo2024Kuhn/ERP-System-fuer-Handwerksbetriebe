import { useCallback } from 'react';
import { useSearchParams } from 'react-router-dom';
import { aktuellesJahr } from '../../lib/datum';
import { leseJahr, leseSchritt, type SchrittId } from './schritte';

/**
 * Jahr und Schritt stehen in der Adresse (`?jahr=2026&schritt=kosten`). Jeder
 * Wechsel ist ein eigener Eintrag im Verlauf, damit „Zurück“ im Browser greift.
 */
export function useStundensatzAdresse() {
    const [parameter, setParameter] = useSearchParams();
    const jahr = leseJahr(parameter.get('jahr'), aktuellesJahr());
    const schritt = leseSchritt(parameter.get('schritt'));

    const setze = useCallback((teil: { jahr?: number; schritt?: SchrittId }) => setParameter(alt => {
        const neu = new URLSearchParams(alt);
        if (teil.jahr !== undefined) neu.set('jahr', String(teil.jahr));
        if (teil.schritt !== undefined) neu.set('schritt', teil.schritt);
        return neu;
    }), [setParameter]);

    return {
        jahr,
        schritt,
        setJahr: useCallback((wert: number) => setze({ jahr: wert }), [setze]),
        setSchritt: useCallback((wert: SchrittId) => setze({ schritt: wert }), [setze]),
    };
}
