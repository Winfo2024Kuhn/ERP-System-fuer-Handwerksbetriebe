import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { refreshNotifications } from '../../lib/notificationRefresh';
import { entscheidungUrl, type Entscheidung } from './genehmigenApi';

/**
 * Ein Ablauf für jede Entscheidung am Antrag, damit jede Antwort des Servers sichtbar wird.
 * `nachher` lädt neu, auch wenn der Server ablehnt: Dann war meist ein anderer Admin schneller.
 */
export function useAntragEntscheidung(nachher: () => void) {
    const toast = useToast();
    const [laeuftId, setLaeuftId] = useState<number | null>(null);

    const entscheide = async (id: number, entscheidung: Entscheidung, erfolg: string, ersatzFehler: string, urlaubZurueck?: boolean) => {
        setLaeuftId(id);
        try {
            const res = await fetch(entscheidungUrl(id, entscheidung, urlaubZurueck), { method: 'PUT' });
            if (res.ok) toast.success(erfolg);
            else toast.error(await leseFehlermeldung(res, ersatzFehler));
            nachher();
            refreshNotifications();
        } catch (err) {
            console.error(`Entscheidung ${entscheidung} fehlgeschlagen`, err);
            toast.error(KEINE_VERBINDUNG);
        } finally {
            setLaeuftId(null);
        }
    };
    return { laeuftId, entscheide };
}
