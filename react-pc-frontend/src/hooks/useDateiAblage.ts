import { useEffect, useRef, useState } from 'react';

const hatDateien = (event: DragEvent) => Array.from(event.dataTransfer?.types ?? []).includes('Files');
const alles = () => true;
/** Beim Ziehen nennt der Browser nur die Dateitypen, nicht jeder tut das. */
const passtWohl = (event: DragEvent, nimmt: (typ: string) => boolean) => {
    const typen = Array.from(event.dataTransfer?.items ?? []).filter((i) => i.kind === 'file').map((i) => i.type);
    return typen.length === 0 || typen.some(nimmt);
};

/**
 * Dateien irgendwo im Fenster ablegen, z. B. in einem offenen Dialog: Solange `aktiv`, hört der Hook am
 * `document` zu, meldet mit `drueber`, dass gerade eine Datei darübergezogen wird, und gibt die erste
 * abgelegte Datei an `onDatei`. Der Browser öffnet abgelegte Dateien dabei nie selbst (auch nicht daneben).
 * Teilen sich mehrere Felder das Fenster, sagt `nimmt` je Dateityp, wer zuständig ist; als zweiten Wert
 * bekommt `onDatei` alle passenden Dateien.
 * `gesperrt` (z. B. während des Speicherns) nimmt nichts an, hält den Browser aber weiter davon ab.
 */
export function useDateiAblage({ aktiv, gesperrt = false, nimmt = alles, onDatei }: { aktiv: boolean; gesperrt?: boolean; nimmt?: (typ: string) => boolean; onDatei: (datei: File, alle: File[]) => void }) {
    const [drueber, setDrueber] = useState(false);
    const onDateiRef = useRef(onDatei);
    const gesperrtRef = useRef(gesperrt);
    const nimmtRef = useRef(nimmt);
    useEffect(() => {
        onDateiRef.current = onDatei;
        gesperrtRef.current = gesperrt;
        nimmtRef.current = nimmt;
    });

    useEffect(() => {
        if (!aktiv) return;
        const ziehen = (event: DragEvent) => {
            if (!hatDateien(event)) return;
            event.preventDefault();
            if (event.dataTransfer) event.dataTransfer.dropEffect = gesperrtRef.current ? 'none' : 'copy';
            setDrueber(!gesperrtRef.current && passtWohl(event, nimmtRef.current));
        };
        const verlassen = (event: DragEvent) => {
            // relatedTarget null: Die Datei hat das Fenster verlassen.
            if (!event.relatedTarget) setDrueber(false);
        };
        const ablegen = (event: DragEvent) => {
            if (!hatDateien(event)) return;
            event.preventDefault();
            setDrueber(false);
            const dateien = Array.from(event.dataTransfer?.files ?? []).filter((d) => nimmtRef.current(d.type));
            if (dateien.length > 0 && !gesperrtRef.current) onDateiRef.current(dateien[0], dateien);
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
