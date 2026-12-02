import { useEffect } from 'react';
import { useDatensatzLock } from '../../../components/lock/useDatensatzLock';
import { useIdleTimer } from '../../../hooks/useIdleTimer';
import { useToast } from '../../../components/ui/toast';

// Wortlaut für Hinweis UND Toast identisch, damit derselbe Fehler nicht zweimal anders klingt.
export const LOCK_FEHLER_TEXT = 'Sperre konnte nicht geholt werden — bitte neu laden.';

/**
 * Soft-Lock des Dialogs „Dokument bearbeiten“: genau ein Nutzer darf bearbeiten.
 * Die ID geht nur bei sichtbarem Dialog an den Hook, sonst hielte ein dauerhaft
 * eingebundener Dialog heimlich Sperren.
 */
export function useDokumentSperre(dokumentId: number | null) {
    const toast = useToast();
    const lock = useDatensatzLock('EINGANG', dokumentId);

    // Nur beim Übergang in "error" melden; toast ist als Objekt instabil und feuerte sonst bei jedem Toast.
    useEffect(() => {
        if (lock.status === 'error') toast.error(LOCK_FEHLER_TEXT);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [lock.status]);

    // Nur beim Bearbeiten läuft der Untätigkeits-Timer. Bewusst kein automatisches Speichern:
    // halb ausgefüllte Zahlungsdaten sollen nie ohne Bestätigung übernommen werden.
    const idleTimer = useIdleTimer({
        enabled: lock.modus === 'bearbeiten',
        onIdle: () => { void lock.freigeben(); },
    });

    const wer = lock.halterName?.trim() || 'Ein Kollege';
    const gesperrtTooltip = lock.status === 'locked-by-other'
        ? `${wer} bearbeitet dieses Dokument gerade — Speichern erst nach Übernahme möglich.`
        : lock.status === 'error' ? LOCK_FEHLER_TEXT : 'Erst „Bearbeiten“ klicken, um Änderungen zu speichern.';
    const bearbeitenGesperrtGrund = lock.status === 'loading' ? 'Sperre wird gerade geholt …'
        : lock.status === 'error' ? LOCK_FEHLER_TEXT : undefined;

    return {
        lock,
        idleTimer,
        /** Formular nur im Bearbeiten-Modus frei – deckt gesperrt, Laden und Fehler ab. */
        formGesperrt: lock.modus !== 'bearbeiten',
        gesperrtTooltip,
        bearbeitenGesperrtGrund,
        /** Ruhiger Hinweis nur ohne fremden Halter und ohne dringendere Meldung. */
        zeigeNurLesenHinweis: lock.status === 'idle',
    };
}

export type DokumentSperre = ReturnType<typeof useDokumentSperre>;
