import type { useToast } from '../../../components/ui/toast';
import type { SpeicherMeldung } from './speicherMeldung';

/** Meldung nach dem Speichern, mit Sprung dorthin, wo der Beleg jetzt steht. */
export const zeigeMeldung = (toast: ReturnType<typeof useToast>, { art, text, ziel }: SpeicherMeldung, springe: ((pfad: string) => void) | null) =>
    toast[art](text, ziel && springe ? { aktion: { label: ziel.label, onClick: () => springe(ziel.pfad) } } : undefined);
