import { useCallback } from 'react';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { useHakenSpeichern } from '../../../hooks/useHakenSpeichern';
import type { OffenerPosten } from '../../../types';
import { hatZahlung } from './kundenzahlung';
import { bezahltUrl } from './useKundenzahlung';

/** Nimmt den Haken „Bezahlt“ heraus. Fragt vorher, wenn dabei Datum oder Betrag der Zahlung verloren gehen. */
export function useZahlungZuruecknehmen(neuLaden: () => Promise<void>) {
    const confirm = useConfirm();
    const toast = useToast();
    const { inArbeit, speichern } = useHakenSpeichern(neuLaden);

    const zuruecknehmen = useCallback(async (rechnung: OffenerPosten) => {
        if (hatZahlung(rechnung) && !await confirm({
            title: 'Rechnung wieder offen?',
            message: `Rechnung ${rechnung.rechnungsnummer || rechnung.id} steht dann wieder in den offenen Posten. Datum und Betrag der Zahlung werden gelöscht.`,
            confirmLabel: 'Wieder offen', cancelLabel: 'Abbrechen', variant: 'warning', standardFokus: 'abbrechen',
        })) return;
        let gespeichert = false;
        await speichern({
            id: rechnung.id,
            senden: async () => {
                const res = await fetch(bezahltUrl(rechnung.id), {
                    method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ bezahlt: false }),
                });
                gespeichert = res.ok;
                return res;
            },
            fehlertext: 'Die Rechnung konnte nicht wieder auf offen gesetzt werden.',
        });
        if (gespeichert) toast.success('Die Rechnung ist wieder offen.');
    }, [confirm, speichern, toast]);

    return { inArbeit, zuruecknehmen };
}
