import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import type { Zeitkontenmodell, ZeitkontoStatus } from '../../types/zeitkonto';
import { ladeZeitkonto } from './zeitkontoApi';

interface Anlass {
    bearbeitenOffen: boolean;
    arbeitszeitOffen: boolean;
    mitarbeiterId: number | undefined;
    /** Recht „Zeiterfassung sehen“ (null = wird geprüft). Ohne Recht wird nichts geladen. */
    darfZeiterfassung: boolean | null;
}

/**
 * Zeitkonto-Stand und Arbeitszeit-Vorlagen der Person im Bearbeiten-Dialog.
 * Lädt beim Öffnen des Dialogs oder für eine andere Person und verwirft den Stand,
 * sobald beide Dialoge zu sind.
 */
export function useZeitkontoStand(anlass: Anlass) {
    const { bearbeitenOffen, arbeitszeitOffen, mitarbeiterId, darfZeiterfassung } = anlass;
    const toast = useToast();
    const [status, setStatus] = useState<ZeitkontoStatus | null>(null);
    const [modelle, setModelle] = useState<Zeitkontenmodell[]>([]);
    const [laedt, setLaedt] = useState(false);

    // Promise-Kette: Zustand wird erst gesetzt, wenn die Antworten da sind.
    const laden = useCallback((id: number) => ladeZeitkonto(id)
        .then((stand) => {
            setStatus(stand.status);
            setModelle(stand.modelle);
        })
        .catch((error) => {
            setStatus(null);
            toast.error(error instanceof Error ? error.message : 'Arbeitszeit konnte nicht geladen werden.');
        })
        .finally(() => {
            setLaedt(false);
        }), [toast]);

    // Dialog geöffnet/geschlossen oder anderer Mitarbeiter: Ladeanzeige an bzw.
    // Arbeitszeit-Daten verwerfen, bevor der Effekt unten neu lädt.
    const [vorher, setVorher] = useState(anlass);
    if (vorher.bearbeitenOffen !== bearbeitenOffen
        || vorher.arbeitszeitOffen !== arbeitszeitOffen
        || vorher.mitarbeiterId !== mitarbeiterId
        || vorher.darfZeiterfassung !== darfZeiterfassung) {
        setVorher({ bearbeitenOffen, arbeitszeitOffen, mitarbeiterId, darfZeiterfassung });
        if (bearbeitenOffen && mitarbeiterId) {
            if (darfZeiterfassung === true) setLaedt(true);
        } else if (!bearbeitenOffen && !arbeitszeitOffen) {
            setStatus(null);
        }
    }

    // Nur beim Öffnen oder für einen anderen Mitarbeiter erneut laden.
    useEffect(() => {
        if (bearbeitenOffen && mitarbeiterId && darfZeiterfassung === true) void laden(mitarbeiterId);
    }, [bearbeitenOffen, arbeitszeitOffen, mitarbeiterId, darfZeiterfassung, laden]);

    return { status, setStatus, modelle, laedt };
}
