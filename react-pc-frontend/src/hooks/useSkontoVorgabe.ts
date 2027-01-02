import { useToast } from '../components/ui/toast';
import { ladeSkontoVorgabe } from '../lib/skontoApi';
import type { SkontoVorgabe } from '../lib/skonto';
import { useGeladeneDaten } from './useGeladeneDaten';

/**
 * Skonto-Einstellung des Betriebs; `null`, solange sie lädt oder nicht geladen werden konnte (dann mit Toast).
 * `noetig = false` lädt nichts, z. B. bei einem Angebot.
 */
export function useSkontoVorgabe(noetig = true): SkontoVorgabe | null {
    const toast = useToast();
    return useGeladeneDaten(noetig ? 'skonto-vorgabe' : null, ladeSkontoVorgabe, toast.error).daten;
}
