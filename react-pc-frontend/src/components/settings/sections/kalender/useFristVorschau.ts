import { useEffect, useState } from 'react';
import { kalenderEinstellungenApi } from './kalenderEinstellungenApi';

/** Wartezeit nach dem letzten Tastendruck, bevor das Beispiel neu berechnet wird. */
const WARTEN_MS = 250;

export type Vorschau = { stand: 'laedt' } | { stand: 'da'; datum: string } | { stand: 'fehlt' };

/**
 * Beispiel-Datum für „Kommt heute eine Anfrage, …“ zur eingetippten Frist.
 * Rechnet der Server (Werktage ohne Feiertage); `null` = Frist ungültig, kein Beispiel.
 * Späte Antworten älterer Eingaben werden verworfen.
 */
export function useFristVorschau(bisWerktage: number | null): Vorschau | null {
    const [ergebnis, setErgebnis] = useState<{ fuer: number; vorschau: Vorschau } | null>(null);

    useEffect(() => {
        if (bisWerktage === null) return;
        const abbruch = new AbortController();
        const zeitgeber = setTimeout(() => {
            kalenderEinstellungenApi.vorschau(bisWerktage, abbruch.signal)
                .then(datum => setErgebnis({ fuer: bisWerktage, vorschau: { stand: 'da', datum } }))
                // Nur ein Beispiel: kein Toast, die Karte sagt still „kein Beispiel“.
                .catch(() => { if (!abbruch.signal.aborted) setErgebnis({ fuer: bisWerktage, vorschau: { stand: 'fehlt' } }); });
        }, WARTEN_MS);
        return () => {
            clearTimeout(zeitgeber);
            abbruch.abort();
        };
    }, [bisWerktage]);

    if (bisWerktage === null) return null;
    return ergebnis?.fuer === bisWerktage ? ergebnis.vorschau : { stand: 'laedt' };
}
