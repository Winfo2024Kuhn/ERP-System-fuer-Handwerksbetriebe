import { useRef, useState } from 'react';

/**
 * „Fertig“ mit Speichern davor: erst offene Änderungen sichern, dann freigeben.
 * Scheitert das Speichern, bleibt die Sperre gehalten und die Bearbeitung offen;
 * den Grund meldet `speichern` selbst. Weitere Klicks währenddessen tun nichts.
 */
export function useFertigMitSpeichern(speichern: () => Promise<boolean>, freigeben: () => void) {
    // Ref statt State: Ein Doppelklick kommt vor dem nächsten Render an.
    const laeuftRef = useRef(false);
    const [laeuft, setLaeuft] = useState(false);

    const fertig = async () => {
        if (laeuftRef.current) return;
        laeuftRef.current = true;
        setLaeuft(true);
        try {
            if (await speichern()) freigeben();
        } finally {
            laeuftRef.current = false;
            setLaeuft(false);
        }
    };

    return { laeuft, fertig };
}
