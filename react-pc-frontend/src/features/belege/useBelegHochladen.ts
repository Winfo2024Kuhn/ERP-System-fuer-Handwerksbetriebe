import { useCallback, useRef, useState, type ChangeEvent } from 'react';
import { useToast } from '../../components/ui/toast';

/**
 * Beleg aus einer Datei hochladen (Bild oder PDF). `dateiFeld` gehört an ein verstecktes
 * `<input type="file">`, `waehleDatei` öffnet die Auswahl. Nach Erfolg ruft der Hook
 * `nachErfolg` (Liste und Eingang-Zahl neu laden), Fehler erscheinen als Toast.
 */
export function useBelegHochladen(nachErfolg: () => void) {
    const toast = useToast();
    const dateiFeld = useRef<HTMLInputElement>(null);
    const [laedtHoch, setLaedtHoch] = useState(false);

    const waehleDatei = useCallback(() => dateiFeld.current?.click(), []);

    const beiDatei = useCallback(async (e: ChangeEvent<HTMLInputElement>) => {
        const datei = e.target.files?.[0];
        if (!datei) return;
        setLaedtHoch(true);
        try {
            const daten = new FormData();
            daten.append('datei', datei);
            const res = await fetch('/api/buchhaltung/belege', { method: 'POST', body: daten });
            if (!res.ok) {
                const meldung = await res.text().catch(() => '');
                toast.error('Upload fehlgeschlagen: ' + meldung);
            } else {
                nachErfolg();
            }
        } catch {
            toast.error('Netzwerkfehler beim Upload');
        } finally {
            setLaedtHoch(false);
            if (dateiFeld.current) dateiFeld.current.value = '';
        }
    }, [nachErfolg, toast]);

    return { dateiFeld, laedtHoch, waehleDatei, beiDatei };
}
