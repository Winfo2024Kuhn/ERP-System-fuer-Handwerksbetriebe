import { useCallback, useRef } from 'react';
import type { ChangeEvent } from 'react';
import type { Editor } from '@tiptap/react';
import type { EditorView } from '@tiptap/pm/view';

/** Startbreite eines abgelegten Bildes in Pixel. */
const BREITE_BEIM_ABLEGEN = 300;

const istBild = (typ: string) => typ.startsWith('image/');

/** Liest ein Bild als Data-URL; `onFertig` laeuft nur, wenn etwas gelesen wurde. */
function liesBild(datei: File, onFertig: (src: string) => void): void {
    const reader = new FileReader();
    reader.onload = (e) => {
        const src = e.target?.result as string;
        if (src) onFertig(src);
    };
    reader.readAsDataURL(datei);
}

/** Setzt das Bild an den Cursor, ohne feste Breite. */
function setzeBildAnCursor(editor: Editor, datei: File): void {
    liesBild(datei, (src) => editor.chain().focus().setImage({ src }).run());
}

/**
 * Bilder per Drag & Drop (`handleDrop`): Alle abgelegten Bilder landen an der
 * Mausposition. true = erledigt, ProseMirror macht nichts mehr. Innerhalb des
 * Editors verschobene Inhalte (`verschoben`) bleiben Sache von ProseMirror.
 */
export function legeBilderAb(view: EditorView, event: DragEvent, verschoben: boolean): boolean {
    if (verschoben) return false;
    const bilder = Array.from(event.dataTransfer?.files ?? []).filter((datei) => istBild(datei.type));
    if (bilder.length === 0) return false;

    event.preventDefault();
    bilder.forEach((datei) => liesBild(datei, (src) => {
        const stelle = view.posAtCoords({ left: event.clientX, top: event.clientY });
        const bild = view.state.schema.nodes.image.create({ src, width: BREITE_BEIM_ABLEGEN });
        if (stelle) view.dispatch(view.state.tr.insert(stelle.pos, bild));
    }));
    return true;
}

/** Bild aus der Zwischenablage (`handlePaste`), nur das erste. true = erledigt. */
export function fuegeBildAusZwischenablageEin(event: ClipboardEvent, editor: Editor | null): boolean {
    const eintrag = Array.from(event.clipboardData?.items ?? []).find((item) => istBild(item.type));
    if (!eintrag) return false;

    event.preventDefault();
    const datei = eintrag.getAsFile();
    if (datei && editor) setzeBildAnCursor(editor, datei);
    return true;
}

/** Bilder ueber die Dateiauswahl: verstecktes Dateifeld samt Knopf-Aktion. */
export function useBildEinfuegen(editor: Editor) {
    const dateiFeldRef = useRef<HTMLInputElement>(null);

    const oeffneDateiauswahl = useCallback(() => {
        dateiFeldRef.current?.click();
    }, []);

    const beiDateiauswahl = useCallback((e: ChangeEvent<HTMLInputElement>) => {
        const dateien = e.target.files;
        if (!dateien) return;

        Array.from(dateien)
            .filter((datei) => istBild(datei.type))
            .forEach((datei) => setzeBildAnCursor(editor, datei));

        // Leeren, damit dieselbe Datei noch einmal gewaehlt werden kann.
        e.target.value = '';
    }, [editor]);

    return { dateiFeldRef, oeffneDateiauswahl, beiDateiauswahl };
}
