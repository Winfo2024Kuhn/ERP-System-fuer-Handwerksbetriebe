import { useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { RECHNUNGS_DATEI_ACCEPT, istErlaubteRechnungsDatei, rechnungHochladen, type KettenBeleg } from './rechnungsVorschlag';

/** Warum das Hochladen gesperrt ist, wenn es kein Bestelldokument gibt. */
export const HOCHLADEN_GESPERRT = 'Zu dieser Bestellung gibt es noch keine Auftragsbestätigung und keinen Lieferschein.';

/**
 * „Rechnung hochladen“: `oeffnen` zeigt die Dateiauswahl (PDF, JPG, PNG), danach lädt der Hook hoch
 * und hängt die Rechnung sofort an die Bestellung. `eingabe` muss mit in die Seite gerendert werden.
 */
export function useRechnungHochladen(bestellDokumentId: number | null, onHochgeladen: (rechnung: KettenBeleg) => void) {
    const toast = useToast();
    const eingabeRef = useRef<HTMLInputElement>(null);
    const [laedt, setLaedt] = useState(false);

    const dateiGewaehlt = async (datei: File | undefined) => {
        if (eingabeRef.current) eingabeRef.current.value = '';
        if (!datei || bestellDokumentId == null) return;
        if (!istErlaubteRechnungsDatei(datei)) {
            toast.error('Bitte eine PDF-, JPG- oder PNG-Datei wählen.');
            return;
        }
        setLaedt(true);
        try {
            const rechnung = await rechnungHochladen(bestellDokumentId, datei);
            toast.success('Rechnung hochgeladen und zugeordnet. Die Daten werden im Hintergrund ausgelesen.');
            onHochgeladen(rechnung);
        } catch (err) {
            toast.error(err instanceof Error ? err.message : 'Die Rechnung konnte nicht hochgeladen werden.');
        } finally {
            setLaedt(false);
        }
    };

    const eingabe = (
        <input
            ref={eingabeRef}
            type="file"
            accept={RECHNUNGS_DATEI_ACCEPT}
            className="hidden"
            aria-hidden="true"
            tabIndex={-1}
            data-testid="rechnung-datei"
            onChange={e => void dateiGewaehlt(e.target.files?.[0])}
        />
    );
    return { eingabe, laedt, oeffnen: () => eingabeRef.current?.click() };
}
