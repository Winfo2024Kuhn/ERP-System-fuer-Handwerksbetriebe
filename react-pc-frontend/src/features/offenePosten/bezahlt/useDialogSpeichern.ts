import { useCallback, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { apiAnfrage, fehlerText } from '../../../lib/apiFehler';

interface Auftrag {
    url: string;
    method: 'PUT' | 'PATCH';
    body: unknown;
    /** Toast nach dem Speichern. */
    erfolg: string;
    /** Falls der Server keine eigene Meldung mitschickt. */
    ersatz: string;
}

/**
 * Speichern aus einem Zahlungs-Fenster: kein doppeltes Absenden, Toast bei Erfolg und Fehler, danach neu laden.
 * Liefert `false`, wenn nichts gespeichert wurde; dann bleibt das Fenster mit den Eingaben offen.
 */
export function useDialogSpeichern(neuLaden: () => Promise<void>) {
    const toast = useToast();
    const [speichert, setSpeichert] = useState(false);
    const laeuft = useRef(false);

    const speichern = useCallback(async ({ url, method, body, erfolg, ersatz }: Auftrag): Promise<boolean> => {
        if (laeuft.current) return false;
        laeuft.current = true;
        setSpeichert(true);
        try {
            await apiAnfrage(url, { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }, ersatz);
            toast.success(erfolg, 6000);
            await neuLaden();
            return true;
        } catch (err) {
            toast.error(fehlerText(err, ersatz));
            return false;
        } finally {
            laeuft.current = false;
            setSpeichert(false);
        }
    }, [neuLaden, toast]);

    return { speichert, speichern };
}
