import { useCallback, useState } from 'react';
import { formatEur } from '../../../lib/dezimalZahl';
import type { OffenerPosten } from '../../../types';
import { useDialogSpeichern } from '../bezahlt/useDialogSpeichern';

export interface Kundenzahlung {
    /** Tag des Geldeingangs (`yyyy-MM-dd`). */
    bezahltAm: string;
    gezahltBrutto: number;
    /** Was fehlt und nicht durch Skonto gedeckt ist, wird nicht mehr verlangt. */
    restErlassen: boolean;
}

export const bezahltUrl = (id: number) => `/api/projekte/dokumente/${id}/bezahlt`;

/** Fenster „Rechnung bezahlt?“ der Kundenrechnungen: welche Rechnung offen ist und das Speichern der Zahlung. */
export function useKundenzahlung(neuLaden: () => Promise<void>) {
    const [offen, setOffen] = useState<OffenerPosten | null>(null);
    const { speichert, speichern: sende } = useDialogSpeichern(neuLaden);
    const schliessen = useCallback(() => setOffen(null), []);

    const speichern = async (zahlung: Kundenzahlung): Promise<boolean> => {
        if (!offen) return false;
        const nummer = offen.rechnungsnummer || String(offen.id);
        const betrag = formatEur(zahlung.gezahltBrutto);
        return sende({
            url: bezahltUrl(offen.id),
            method: 'PUT',
            body: { bezahlt: true, ...zahlung },
            erfolg: offen.bezahlt
                ? `Zahlung für ${nummer} gespeichert (${betrag}).`
                : `Rechnung ${nummer} als bezahlt markiert (${betrag}). Über „Bezahlte anzeigen“ kannst du die Zahlung bearbeiten oder den Haken herausnehmen.`,
            ersatz: offen.bezahlt
                ? 'Die Zahlung konnte nicht gespeichert werden.'
                : 'Die Rechnung konnte nicht als bezahlt markiert werden.',
        });
    };

    return { offen, speichert, oeffnen: setOffen, schliessen, speichern };
}
