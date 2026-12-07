import { useEffect, useRef, useState } from 'react';

const hatDateien = (event: DragEvent) => Array.from(event.dataTransfer?.types ?? []).includes('Files');

/**
 * Dateien irgendwo im Fenster ablegen, z. B. in einem offenen Dialog: Solange `aktiv`, hört der Hook am
 * `document` zu, meldet mit `drueber`, dass gerade eine Datei darübergezogen wird, und gibt die erste
 * abgelegte Datei an `onDatei`. Der Browser öffnet abgelegte Dateien dabei nie selbst (auch nicht daneben).
 * `gesperrt` (z. B. während des Speicherns) nimmt nichts an, hält den Browser aber weiter davon ab.
 */
export function useDateiAblage({ aktiv, gesperrt = false, onDatei }: { aktiv: boolean; gesperrt?: boolean; onDatei: (datei: File) => void }) {
    const [drueber, setDrueber] = useState(false);
    const onDateiRef = useRef(onDatei);
    const gesperrtRef = useRef(gesperrt);
    useEffect(() => {
        onDateiRef.current = onDatei;
        gesperrtRef.current = gesperrt;
    });

    useEffect(() => {
        if (!aktiv) return;
        const ziehen = (event: DragEvent) => {
            if (!hatDateien(event)) return;
            event.preventDefault();
            if (event.dataTransfer) event.dataTransfer.dropEffect = gesperrtRef.current ? 'none' : 'copy';
            setDrueber(!gesperrtRef.current);
        };
        const verlassen = (event: DragEvent) => {
            // relatedTarget null: Die Datei hat das Fenster verlassen.
            if (!event.relatedTarget) setDrueber(false);
        };
        const ablegen = (event: DragEvent) => {
            if (!hatDateien(event)) return;
            event.preventDefault();
            setDrueber(false);
            const datei = event.dataTransfer?.files?.[0];
            if (datei && !gesperrtRef.current) onDateiRef.current(datei);
        };
        const ende = () => setDrueber(false);
        document.addEventListener('dragenter', ziehen);
        document.addEventListener('dragover', ziehen);
        document.addEventListener('dragleave', verlassen);
        document.addEventListener('drop', ablegen);
        document.addEventListener('dragend', ende);
        return () => {
            document.removeEventListener('dragenter', ziehen);
            document.removeEventListener('dragover', ziehen);
            document.removeEventListener('dragleave', verlassen);
            document.removeEventListener('drop', ablegen);
            document.removeEventListener('dragend', ende);
            setDrueber(false);
        };
    }, [aktiv]);

    return { drueber: aktiv && drueber };
}
