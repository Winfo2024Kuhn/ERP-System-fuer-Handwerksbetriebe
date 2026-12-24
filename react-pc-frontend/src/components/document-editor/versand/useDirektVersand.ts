import { useEffect, useRef, useState } from 'react';

/**
 * Versand ohne Formatfenster. `vorbereiten` läuft beim Klick (neues Dokument
 * speichern, Fragen ermitteln). Liefert es `true`, startet `aktion` erst nach dem
 * nächsten Rendern: Sie sieht dann das eben gespeicherte Dokument mit Nummer.
 * Solange etwas läuft, macht ein weiterer Klick nichts.
 */
export function useDirektVersand(aktion: () => Promise<void>) {
    const [auftrag, setAuftrag] = useState(0);
    const [laeuft, setLaeuft] = useState(false);
    // Ref, weil ein Doppelklick schneller ist als das nächste Rendern.
    const laeuftRef = useRef(false);
    const aktionRef = useRef(aktion);

    const setzeLaeuft = (wert: boolean) => {
        laeuftRef.current = wert;
        setLaeuft(wert);
    };

    // Reihenfolge zählt: erst die neue Fassung merken, dann starten.
    useEffect(() => { aktionRef.current = aktion; });
    useEffect(() => {
        if (auftrag === 0) return;
        void aktionRef.current().finally(() => {
            laeuftRef.current = false;
            setLaeuft(false);
        });
    }, [auftrag]);

    const starte = async (vorbereiten: () => Promise<boolean>) => {
        if (laeuftRef.current) return;
        setzeLaeuft(true);
        let direkt = false;
        try {
            direkt = await vorbereiten();
        } finally {
            if (direkt) setAuftrag(nummer => nummer + 1);
            else setzeLaeuft(false);
        }
    };

    return { laeuft, starte };
}
