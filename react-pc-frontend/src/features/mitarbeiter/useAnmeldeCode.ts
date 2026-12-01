import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { MITARBEITER_API, type Mitarbeiter } from './mitarbeiterTypen';

/**
 * Anmelde-Code (QR-Code) für die Handy-App: erstellen bzw. ersetzen, kopieren,
 * herunterladen. `onNeuerCode` übernimmt den neuen Code in Seite und Liste.
 */
export function useAnmeldeCode(mitarbeiter: Mitarbeiter | null, onNeuerCode: (m: Mitarbeiter, code: string) => void) {
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [erneuert, setErneuert] = useState(false);
    const [kopiert, setKopiert] = useState(false);

    const erstellen = async () => {
        if (!mitarbeiter) return;
        setErneuert(true);
        try {
            const res = await fetch(`${MITARBEITER_API}/${mitarbeiter.id}/regenerate-token`, { method: 'POST' });
            if (!res.ok) throw new Error('Zugangscode konnte nicht erneuert werden.');
            const code = await res.text();
            setKopiert(false);
            onNeuerCode(mitarbeiter, code);
        } catch (error) {
            console.error('Error regenerating token', error);
            toast.error('Zugangscode konnte nicht erneuert werden.');
        } finally {
            setErneuert(false);
        }
    };

    // Ersetzt einen bestehenden Code: Das alte Handy meldet sich danach nicht mehr an.
    const ersetzen = async () => {
        if (!mitarbeiter) return;
        const name = mitarbeiter.vorname?.trim() || 'Der Mitarbeiter';
        if (!await confirmDialog({
            title: 'Neuen QR-Code erstellen?',
            message: `Der bisherige QR-Code funktioniert danach nicht mehr. ${name} muss die Handy-App mit dem neuen Code neu einrichten.`,
            variant: 'warning',
            confirmLabel: 'Neuen Code erstellen',
        })) return;
        await erstellen();
    };

    // Fallback, wenn die Handy-Kamera den QR-Code nicht lesen kann: Code abtippen oder weiterschicken.
    const kopieren = async (code: string) => {
        try {
            await navigator.clipboard.writeText(code);
            setKopiert(true);
            setTimeout(() => setKopiert(false), 2000);
        } catch {
            toast.error('Code konnte nicht kopiert werden. Bitte von Hand markieren und kopieren.');
        }
    };

    const herunterladen = () => {
        if (!mitarbeiter) return;
        window.open(`${MITARBEITER_API}/${mitarbeiter.id}/qr-code?width=600&height=600`, '_blank');
    };

    return { erneuert, kopiert, erstellen, ersetzen, kopieren, herunterladen };
}

export type AnmeldeCode = ReturnType<typeof useAnmeldeCode>;
