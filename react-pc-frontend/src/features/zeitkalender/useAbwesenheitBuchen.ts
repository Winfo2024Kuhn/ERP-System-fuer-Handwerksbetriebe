import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { leseFehlermeldung } from '../../lib/apiFehler';
import type { AbwesenheitTyp } from './kalenderTypen';

/** Bucht eine Abwesenheit für mehrere Tage nacheinander und meldet, was nicht geklappt hat. */
export function useAbwesenheitBuchen(mitarbeiterId: number | null) {
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);

    /** `onGebucht` läuft, sobald mindestens ein Tag gebucht wurde, noch vor den Meldungen. */
    const buchen = async (typ: AbwesenheitTyp, halberTag: boolean, tage: string[], onGebucht: () => void) => {
        if (!mitarbeiterId) return;
        setLaeuft(true);
        let gebucht = 0;
        let fehler = '';
        for (const datum of tage) {
            try {
                const res = await fetch('/api/abwesenheit', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ mitarbeiterId, datum, typ, halberTag }),
                });
                if (res.ok) gebucht++;
                // Der Server meldet z. B. „Dieser Monat ist bereits festgeschrieben …“ (409) als { message }.
                else if (!fehler) fehler = await leseFehlermeldung(res, 'Die Abwesenheit konnte nicht gebucht werden.');
            } catch (err) {
                console.error('Fehler:', err);
                if (!fehler) fehler = 'Server nicht erreichbar. Bitte später erneut versuchen.';
            }
        }
        if (gebucht > 0) onGebucht();
        if (fehler) {
            if (gebucht === 0) toast.error(fehler);
            else toast.warning(`${gebucht} von ${tage.length} Tagen gebucht. Fehler: ${fehler}`);
        }
        setLaeuft(false);
    };

    return { laeuft, buchen };
}
