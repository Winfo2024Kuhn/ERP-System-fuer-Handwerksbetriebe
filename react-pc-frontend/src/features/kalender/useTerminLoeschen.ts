import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { leseFehlermeldung } from '../../lib/apiFehler';
import type { Termin } from './kalenderTypen';
import { datumKurz } from './kalenderZeit';

/** Löscht einen Termin nach Rückfrage; Erfolg und Fehler kommen als Meldung. */
export function useTerminLoeschen(onGeloescht: () => void) {
    const bestaetigen = useConfirm();
    const toast = useToast();
    const [loescht, setLoescht] = useState(false);

    const loeschen = async (termin: Termin) => {
        const ok = await bestaetigen({
            title: 'Termin löschen',
            message: `„${termin.titel}“ am ${datumKurz(termin.datum)} wird gelöscht. Das lässt sich nicht rückgängig machen.`,
            variant: 'danger',
            confirmLabel: 'Termin löschen',
            standardFokus: 'abbrechen',
        });
        if (!ok) return;
        setLoescht(true);
        try {
            const res = await fetch(`/api/kalender/${termin.id}`, { method: 'DELETE' });
            if (!res.ok) {
                toast.error(await leseFehlermeldung(res, 'Termin konnte nicht gelöscht werden.'));
                return;
            }
            toast.success(`Termin „${termin.titel}“ gelöscht.`);
            onGeloescht();
        } catch {
            toast.error('Termin konnte nicht gelöscht werden. Bitte die Verbindung prüfen.');
        } finally {
            setLoescht(false);
        }
    };

    return { loeschen, loescht };
}
