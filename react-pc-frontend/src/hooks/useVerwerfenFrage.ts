import { useCallback, useRef } from 'react';
import { useConfirm } from '../components/ui/confirm-dialog';

/** Rückfrage vor dem Wegwerfen von Eingaben. Fragt nie doppelt, solange sie schon offen ist. */
export function useVerwerfenFrage(): () => Promise<boolean> {
    const confirm = useConfirm();
    const offen = useRef(false);
    return useCallback(async () => {
        if (offen.current) return false;
        offen.current = true;
        try {
            return await confirm({
                title: 'Änderungen verwerfen?', message: 'Deine Eingaben sind noch nicht gespeichert.',
                confirmLabel: 'Verwerfen', cancelLabel: 'Weiter bearbeiten', variant: 'danger',
                // Enter darf keine Eingaben wegwerfen.
                standardFokus: 'abbrechen',
            });
        } finally {
            offen.current = false;
        }
    }, [confirm]);
}
