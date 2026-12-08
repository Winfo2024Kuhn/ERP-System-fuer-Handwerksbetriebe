import { useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { ladeDarfLohnSehen } from './lohnabrechnungApi';

/**
 * Darf der angemeldete Benutzer Lohndaten sehen (Admin, Geschäftsführer oder Abteilung mit Lohn-Recht)?
 * Fragt einmal beim Server nach. `null` = wird noch geprüft; bei einem Fehler `false`.
 */
export function useDarfLohnSehen(): boolean | null {
    const { error: zeigeFehler } = useToast();
    const [darf, setDarf] = useState<boolean | null>(null);

    useEffect(() => {
        const abbruch = new AbortController();
        ladeDarfLohnSehen(abbruch.signal)
            .then(setDarf)
            .catch(err => {
                if (abbruch.signal.aborted) return;
                setDarf(false);
                zeigeFehler(fehlerText(err, 'Das Recht für Lohndaten konnte nicht geprüft werden.'));
            });
        return () => abbruch.abort();
    }, [zeigeFehler]);

    return darf;
}
