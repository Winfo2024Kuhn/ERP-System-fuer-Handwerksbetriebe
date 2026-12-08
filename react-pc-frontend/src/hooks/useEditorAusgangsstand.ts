import { useCallback, useState } from 'react';
import type { Editor } from '@tiptap/react';

/**
 * Für Formulare mit `TiptapEditor`, die „Nicht gespeichert“ über einen Vergleich
 * mit dem Ausgangsstand erkennen.
 *
 * Der Editor formt gespeichertes HTML um (Klartext → `<p>…</p>`, Attribute in
 * fester Reihenfolge). Setzt man ihm einen neuen Text über `value`, meldet er
 * diese Umformung per `onChange` zurück – das sah wie eine Eingabe aus. Deshalb:
 * - `neuLaden()` beim Laden eines neuen Stands rufen; `editorKey` als `key` am
 *   Editor sorgt für einen frischen Editor, der nichts zurückmeldet.
 * - `editorBereit` an `onEditorReady` geben: das HTML des frischen Editors geht an
 *   `uebernimm`, das es in Entwurf UND Ausgangsstand schreibt.
 *
 * `uebernimm` muss stabil sein (`useCallback`), sonst überschreibt jeder Render
 * die Eingaben des Nutzers.
 */
export function useEditorAusgangsstand(uebernimm: (html: string) => void) {
    const [editorKey, setEditorKey] = useState(0);
    const neuLaden = useCallback(() => setEditorKey((n) => n + 1), []);
    const editorBereit = useCallback((editor: Editor | null) => {
        if (editor) uebernimm(editor.getHTML());
    }, [uebernimm]);
    return { editorKey, neuLaden, editorBereit };
}
