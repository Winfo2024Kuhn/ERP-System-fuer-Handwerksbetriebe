import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';

/** Öffnet einen abgeschlossenen Monat wieder; `onOffen` lädt danach neu und gibt den Tag frei. */
export function useMonatsabschlussZuruecksetzen(mitarbeiterId: number | null, schluessel: string, onOffen: () => Promise<void>) {
    const toast = useToast();
    const bestaetige = useConfirm();
    const [laeuft, setLaeuft] = useState(false);

    /** `bestaetigt`: Der Nutzer hat schon in einem Dialog zugestimmt, nicht noch einmal fragen. */
    const zuruecksetzen = async (bestaetigt = false) => {
        if (!mitarbeiterId) return;
        if (!bestaetigt && !await bestaetige({
            title: 'Monatsabschluss zurücksetzen?',
            message: 'Der abgeschlossene Monat wird wieder zur Bearbeitung freigegeben. Das wird im Abschlussverlauf festgehalten.',
            confirmLabel: 'Zurücksetzen',
            variant: 'warning',
        })) return;
        setLaeuft(true);
        try {
            const res = await fetch(`/api/zeitverwaltung/monatsabschluesse/${schluessel}/oeffnen`, { method: 'POST' });
            if (!res.ok) {
                const daten = await res.json().catch(() => ({}));
                throw new Error(daten.message || 'Monatsabschluss konnte nicht zurückgesetzt werden.');
            }
            toast.success('Monatsabschluss wurde zurückgesetzt. Zeiten können wieder bearbeitet werden.');
            window.dispatchEvent(new Event('notifications:refresh'));
            await onOffen();
        } catch (err) {
            toast.error(err instanceof Error ? err.message : 'Fehler beim Zurücksetzen des Monatsabschlusses.');
        } finally {
            setLaeuft(false);
        }
    };

    return { laeuft, zuruecksetzen };
}
