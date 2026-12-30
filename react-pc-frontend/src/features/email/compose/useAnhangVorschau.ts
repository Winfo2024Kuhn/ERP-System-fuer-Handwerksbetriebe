import { useEffect, useRef, useState } from 'react';
import { toSafeResourceUrl } from '../../../lib/htmlSanitizer';
import type { AnhangVorschau } from '../EmailAnhangVorschau';
import { isPdfAttachment, rasterbildTyp } from './anhangGrenze';

/**
 * Offene Vorschau eines Anhangs im Formular (Bild oder PDF, Blob-Adresse der Datei). Die
 * Blob-Adresse wird beim Schließen, beim Wechsel und beim Abbauen wieder freigegeben.
 */
export function useAnhangVorschau() {
    const [vorschau, setVorschau] = useState<AnhangVorschau | null>(null);
    const adresse = useRef<string | null>(null);

    const freigeben = () => {
        if (adresse.current) URL.revokeObjectURL(adresse.current);
        adresse.current = null;
    };
    useEffect(() => freigeben, []);

    return {
        vorschau,
        /** Öffnet Bilder und PDFs; für andere Dateien gibt es keine Vorschau. */
        zeigeDatei: (datei: File) => {
            const bildTyp = rasterbildTyp(datei);
            const typ = bildTyp ?? (isPdfAttachment(datei) ? 'application/pdf' : null);
            if (!typ) return;
            freigeben();
            // Typ selbst festlegen: „Neuer Tab“ und „Herunterladen“ dürfen keine als Bild oder PDF
            // benannte Webseite im Programm öffnen.
            adresse.current = URL.createObjectURL(new Blob([datei], { type: typ }));
            setVorschau({ url: toSafeResourceUrl(adresse.current), type: bildTyp ? 'image' : 'pdf', name: datei.name });
        },
        schliessen: () => { freigeben(); setVorschau(null); },
    };
}

export type AnhangVorschauStand = ReturnType<typeof useAnhangVorschau>;
