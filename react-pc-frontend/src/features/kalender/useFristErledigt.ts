import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiJson, fehlerText } from '../../lib/apiFehler';
import type { Termin } from './kalenderTypen';

const FEHLER = 'Die Rückmeldung konnte nicht gespeichert werden.';

/**
 * Markiert den Rückmelde-Termin einer Website-Anfrage als erledigt oder öffnet
 * ihn wieder (`PUT /api/kalender/{id}/erledigt`). Erfolg und Fehler kommen als
 * Meldung; der neue Stand vom Server geht an `onGeaendert`.
 */
export function useFristErledigt(onGeaendert: (termin: Termin) => void) {
    const toast = useToast();
    const [speichert, setSpeichert] = useState(false);

    const setzeErledigt = async (termin: Termin, erledigt: boolean) => {
        setSpeichert(true);
        try {
            const neu = await apiJson<Termin>(`/api/kalender/${encodeURIComponent(termin.id)}/erledigt`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ erledigt }),
            }, FEHLER);
            toast.success(erledigt ? 'Rückmeldung als erledigt markiert.' : 'Rückmeldung wieder offen.');
            onGeaendert(neu);
        } catch (err) {
            toast.error(fehlerText(err, FEHLER));
        } finally {
            setSpeichert(false);
        }
    };

    return { setzeErledigt, speichert };
}
