import { useCallback, useRef } from 'react';
import { useConfirm } from '../components/ui/confirm-dialog';

/** Eigener Wortlaut, wenn mehr als die offenen Felder verloren geht (z. B. Rest einer Sammel-PDF). */
export interface FrageTexte { title: string; message: string }

const EINGABEN: FrageTexte = { title: 'Änderungen verwerfen?', message: 'Deine Eingaben sind noch nicht gespeichert.' };

/** Rückfrage vor dem Wegwerfen von Eingaben. Fragt nie doppelt, solange sie schon offen ist. */
export function useVerwerfenFrage(): (texte?: FrageTexte) => Promise<boolean> {
    const confirm = useConfirm();
    const offen = useRef(false);
    return useCallback(async (texte: FrageTexte = EINGABEN) => {
        if (offen.current) return false;
        offen.current = true;
        try {
            return await confirm({
                ...texte,
                confirmLabel: 'Verwerfen', cancelLabel: 'Weiter bearbeiten', variant: 'danger',
                // Enter darf keine Eingaben wegwerfen.
                standardFokus: 'abbrechen',
            });
        } finally {
            offen.current = false;
        }
    }, [confirm]);
}
