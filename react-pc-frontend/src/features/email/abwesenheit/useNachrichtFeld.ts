import { useCallback, useLayoutEffect, useRef } from 'react';
import { setzeEditorHtml } from '../mailEditorHtml';
import { baueChip, chipsSchuetzen, vonEditor, zuEditor, type PlatzhalterName } from './platzhalter';

/**
 * Nachrichtenfeld mit lesbaren Platzhalter-Chips. Befüllt wird es genau einmal
 * beim Einhängen: Danach gehört der Inhalt dem Nutzer, auch wenn der Reiter
 * dazwischen ausgeblendet war.
 */
export function useNachrichtFeld(start: string, onChange: (nachricht: string) => void) {
    const editorRef = useRef<HTMLDivElement>(null);
    const stelle = useRef<Range | null>(null);
    const startRef = useRef(start);

    useLayoutEffect(() => {
        const feld = editorRef.current;
        if (!feld) return;
        setzeEditorHtml(feld, zuEditor(startRef.current));
        chipsSchuetzen(feld);
    }, []);

    /** Merkt die Schreibstelle: Ein Klick auf „Beginn“ nimmt dem Feld den Fokus. */
    const onAuswahl = useCallback(() => {
        const auswahl = window.getSelection();
        if (!auswahl?.rangeCount) return;
        const range = auswahl.getRangeAt(0);
        if (editorRef.current?.contains(range.commonAncestorContainer)) stelle.current = range.cloneRange();
    }, []);

    const onInput = useCallback(() => {
        const feld = editorRef.current;
        if (!feld) return;
        chipsSchuetzen(feld);
        onAuswahl();
        onChange(vonEditor(feld.innerHTML));
    }, [onAuswahl, onChange]);

    /** Setzt den Platzhalter an die Schreibstelle, ohne eine solche ans Ende des letzten Absatzes. */
    const fuegeEin = (name: PlatzhalterName) => {
        const feld = editorRef.current;
        if (!feld) return;
        let range = stelle.current;
        if (!range || !feld.contains(range.commonAncestorContainer)) {
            range = document.createRange();
            range.selectNodeContents(feld.lastElementChild ?? feld);
            range.collapse(false);
        }
        range.deleteContents();
        const chip = baueChip(document, name);
        // Ein Leerzeichen dahinter, damit man gleich weiterschreiben kann.
        const danach = document.createTextNode('\u00a0');
        range.insertNode(danach);
        range.insertNode(chip);
        range.setStartAfter(danach);
        range.collapse(true);
        feld.focus();
        const auswahl = window.getSelection();
        auswahl?.removeAllRanges();
        auswahl?.addRange(range);
        stelle.current = range.cloneRange();
        feld.dispatchEvent(new Event('input', { bubbles: true }));
    };

    return { editorRef, onAuswahl, onInput, fuegeEin };
}
