import { useCallback, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { apiJson, fehlerText } from '../../../lib/apiFehler';
import { formatEur } from '../../../lib/dezimalZahl';
import type { Eingangsrechnung } from '../eingangsrechnung';
import type { BezahltModus } from './gezahltBetrag';

const BASIS = '/api/offene-posten/eingang';
const JSON_HEADER = { 'Content-Type': 'application/json' };

/**
 * Dialog „Wie viel hast du bezahlt?“: welche Rechnung offen ist und das Speichern
 * (`PUT …/bezahlt` beim Haken, `PATCH …/gezahlt` beim Ändern). Nach Erfolg Toast und neu laden.
 */
export function useBezahltDialog(neuLaden: () => Promise<void>) {
    const toast = useToast();
    const [offen, setOffen] = useState<{ rechnung: Eingangsrechnung; modus: BezahltModus } | null>(null);
    const [speichert, setSpeichert] = useState(false);
    const laeuft = useRef(false);

    const oeffnen = useCallback((rechnung: Eingangsrechnung, modus: BezahltModus) => setOffen({ rechnung, modus }), []);
    const schliessen = useCallback(() => setOffen(null), []);

    const speichern = async (gezahltBrutto: number): Promise<boolean> => {
        if (!offen || laeuft.current) return false;
        laeuft.current = true;
        setSpeichert(true);
        const { rechnung, modus } = offen;
        const nummer = rechnung.dokumentNummer || String(rechnung.id);
        const ersatz = modus === 'bezahlt'
            ? 'Die Rechnung konnte nicht als bezahlt markiert werden.'
            : 'Der gezahlte Betrag konnte nicht gespeichert werden.';
        try {
            await apiJson<Eingangsrechnung>(
                modus === 'bezahlt' ? `${BASIS}/${rechnung.id}/bezahlt` : `${BASIS}/${rechnung.id}/gezahlt`,
                {
                    method: modus === 'bezahlt' ? 'PUT' : 'PATCH',
                    headers: JSON_HEADER,
                    body: JSON.stringify(modus === 'bezahlt' ? { bezahlt: true, gezahltBrutto } : { gezahltBrutto }),
                },
                ersatz,
            );
            toast.success(modus === 'bezahlt'
                ? `Rechnung ${nummer} als bezahlt markiert (${formatEur(gezahltBrutto)}).`
                : `Gezahlter Betrag für ${nummer} gespeichert (${formatEur(gezahltBrutto)}).`);
            await neuLaden();
            return true;
        } catch (err) {
            toast.error(fehlerText(err, ersatz));
            return false;
        } finally {
            laeuft.current = false;
            setSpeichert(false);
        }
    };

    return { offen, speichert, oeffnen, schliessen, speichern };
}
