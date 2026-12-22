import { render } from '@testing-library/react';
import type { ComponentProps } from 'react';
import type { Editor } from '@tiptap/core';
import { vi } from 'vitest';
import { TiptapEditor } from '../TiptapEditor';
import { ToastProvider } from '../ui/toast';

/** Bildadresse fuer Tests; der Inhalt spielt keine Rolle. */
export const BILD_SRC = 'data:image/png;base64,QUJD';

/** Baut den echten TiptapEditor (kein Mock) auf und liefert die Editor-Instanz dazu. */
export function editorAufbauen(props: Partial<ComponentProps<typeof TiptapEditor>> = {}) {
    let erfasst: Editor | null = null;
    const ansicht = render(
        <TiptapEditor
            value="<p>Hallo</p>"
            onChange={vi.fn()}
            onEditorReady={(ed) => { erfasst = ed; }}
            {...props}
        />,
        { wrapper: ToastProvider }, // der E-Mail-Button-Dialog meldet per Toast
    );
    if (!erfasst) throw new Error('onEditorReady wurde nicht aufgerufen');
    return { ...ansicht, editor: erfasst as Editor };
}

/** Attribute aller Bilder im Dokument, von vorn nach hinten. */
export function bilderIm(editor: Editor): Record<string, unknown>[] {
    const bilder: Record<string, unknown>[] = [];
    editor.state.doc.descendants((knoten) => {
        if (knoten.type.name === 'image') bilder.push(knoten.attrs);
    });
    return bilder;
}
