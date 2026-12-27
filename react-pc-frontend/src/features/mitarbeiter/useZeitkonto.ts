import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import type { ZeitkontoStatus } from '../../types/zeitkonto';
import { useArbeitszeitWechsel } from './useArbeitszeitWechsel';
import { useZeitkontoStand } from './useZeitkontoStand';
import { zeitkontoAusschalten } from './zeitkontoApi';

interface Optionen {
    bearbeitenOffen: boolean;
    setBearbeitenOffen: (offen: boolean) => void;
    mitarbeiterId: number | undefined;
    /** Nur Admins; für alle anderen lädt der Hook nichts. */
    istAdmin: boolean;
    /** Neuer Stand von „Arbeitszeit erfassen“ für Formular, Detailansicht und Liste. */
    onStatus: (status: ZeitkontoStatus) => void;
}

/**
 * Arbeitszeit und Zeitkonto am Mitarbeiter: Stand im Bearbeiten-Dialog, der Dialog
 * „Arbeitszeit ändern“ (ersetzt den Bearbeiten-Dialog, solange er offen ist) und
 * „Arbeitszeit ausschalten“.
 */
export function useZeitkonto({ bearbeitenOffen, setBearbeitenOffen, mitarbeiterId, istAdmin, onStatus }: Optionen) {
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [arbeitszeitOffen, setArbeitszeitOffen] = useState(false);
    const stand = useZeitkontoStand({ bearbeitenOffen, arbeitszeitOffen, mitarbeiterId, istAdmin });

    const uebernimmStatus = (status: ZeitkontoStatus) => {
        stand.setStatus(status);
        onStatus(status);
    };

    const wechsel = useArbeitszeitWechsel({
        status: stand.status, modelle: stand.modelle, bearbeitenOffen, arbeitszeitOffen, onStatus: uebernimmStatus,
    });

    const oeffnen = () => {
        wechsel.vorbereiten();
        setArbeitszeitOffen(true);
        setBearbeitenOffen(false);
    };

    /** X, Escape oder Klick daneben: zurück in den Bearbeiten-Dialog. „Abbrechen“ schließt nur. */
    const aendereOffen = (offen: boolean) => {
        setArbeitszeitOffen(offen);
        if (!offen) {
            wechsel.invalidiere();
            setBearbeitenOffen(true);
        }
    };

    const ausschalten = async () => {
        const status = stand.status;
        if (!status) return;
        if (!await confirmDialog({ title: 'Arbeitszeit ausschalten', message: 'Diese Person führt dann kein Zeitkonto mehr. Bereits erfasste Stunden bleiben erhalten.', variant: 'danger', confirmLabel: 'Ausschalten' })) return;
        wechsel.setLaedt(true);
        try {
            uebernimmStatus(await zeitkontoAusschalten(status));
            toast.success('Arbeitszeit ist ausgeschaltet.');
        } catch (error) {
            toast.error(error instanceof Error ? error.message : 'Arbeitszeit konnte nicht ausgeschaltet werden.');
        } finally {
            wechsel.setLaedt(false);
        }
    };

    return {
        status: stand.status, modelle: stand.modelle, laedt: stand.laedt,
        arbeitszeitOffen, schliessen: () => setArbeitszeitOffen(false), aendereOffen, oeffnen, ausschalten, wechsel,
    };
}

export type Zeitkonto = ReturnType<typeof useZeitkonto>;
