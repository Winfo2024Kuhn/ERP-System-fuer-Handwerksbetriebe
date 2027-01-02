import { useCallback, useState } from 'react';
import { formatEur } from '../../../lib/dezimalZahl';
import type { Eingangsrechnung } from '../eingangsrechnung';
import type { BezahltModus } from './gezahltBetrag';
import { useDialogSpeichern } from './useDialogSpeichern';

const BASIS = '/api/offene-posten/eingang';

/**
 * Dialog „Wie viel hast du bezahlt?“: welche Rechnung offen ist und das Speichern
 * (`PUT …/bezahlt` beim Haken, `PATCH …/gezahlt` beim Ändern). Nach Erfolg Toast und neu laden.
 */
export function useBezahltDialog(neuLaden: () => Promise<void>) {
    const [offen, setOffen] = useState<{ rechnung: Eingangsrechnung; modus: BezahltModus } | null>(null);
    const { speichert, speichern: sende } = useDialogSpeichern(neuLaden);

    const oeffnen = useCallback((rechnung: Eingangsrechnung, modus: BezahltModus) => setOffen({ rechnung, modus }), []);
    const schliessen = useCallback(() => setOffen(null), []);

    const speichern = async (gezahltBrutto: number): Promise<boolean> => {
        if (!offen) return false;
        const { rechnung, modus } = offen;
        const nummer = rechnung.dokumentNummer || String(rechnung.id);
        return modus === 'bezahlt'
            ? sende({
                url: `${BASIS}/${rechnung.id}/bezahlt`,
                method: 'PUT',
                body: { bezahlt: true, gezahltBrutto },
                erfolg: `Rechnung ${nummer} als bezahlt markiert (${formatEur(gezahltBrutto)}).`,
                ersatz: 'Die Rechnung konnte nicht als bezahlt markiert werden.',
            })
            : sende({
                url: `${BASIS}/${rechnung.id}/gezahlt`,
                method: 'PATCH',
                body: { gezahltBrutto },
                erfolg: `Gezahlter Betrag für ${nummer} gespeichert (${formatEur(gezahltBrutto)}).`,
                ersatz: 'Der gezahlte Betrag konnte nicht gespeichert werden.',
            });
    };

    return { offen, speichert, oeffnen, schliessen, speichern };
}
