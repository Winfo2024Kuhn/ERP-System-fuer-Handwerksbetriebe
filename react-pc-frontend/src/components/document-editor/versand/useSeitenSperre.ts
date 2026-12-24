import { useState } from 'react';
import { useNavigationsSperre } from '../../../hooks/useNavigationsSperre';
import { useToast } from '../../ui/toast';
import { PDF_ENTSTEHT } from '../kopf/MenueEintrag';

/**
 * Hält die Seite des Editors fest, solange ein PDF zum Herunterladen oder Mailen
 * entsteht: „Zurück“ bleibt mit Hinweis stehen, beim Schließen des Tabs warnt der
 * Browser. `setVersandLaeuft` bekommt der Editor als `onVersandLaeuft`.
 */
export function useSeitenSperre() {
    const toast = useToast();
    const [versandLaeuft, setVersandLaeuft] = useState(false);

    useNavigationsSperre({
        // Ein neues Dokument bekommt mitten im Lauf seine Nummer in die Adresse, das muss durch.
        sperren: ({ currentLocation, nextLocation }) => versandLaeuft && !(currentLocation.pathname === nextLocation.pathname
            && !new URLSearchParams(currentLocation.search).has('dokumentId')),
        entscheiden: async () => {
            toast.info(PDF_ENTSTEHT);
            return false;
        },
        beimSchliessenWarnen: versandLaeuft,
    });

    return { setVersandLaeuft, sperrgrund: versandLaeuft ? PDF_ENTSTEHT : undefined };
}
