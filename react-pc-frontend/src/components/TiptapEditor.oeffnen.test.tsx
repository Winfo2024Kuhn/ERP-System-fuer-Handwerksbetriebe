import { act, render, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { Editor } from '@tiptap/react';
import { TiptapEditor } from './TiptapEditor';

/** Öffnen und Sperren ändern keinen Text – also darf der Editor auch keine Änderung melden. */
describe('TiptapEditor – meldet nur echte Änderungen', () => {
    it.each(['', 'Nur Text ohne Tag', '<ul><li>Punkt</li></ul>'])('schweigt beim Öffnen und Umschalten von „%s“', async (value) => {
        const onChange = vi.fn();
        let editor: Editor | null = null;
        const baum = (readOnly: boolean) => <TiptapEditor value={value} onChange={onChange} readOnly={readOnly} onEditorReady={(e) => { editor = e; }} />;
        const { rerender } = render(baum(false));
        await waitFor(() => expect(editor).not.toBeNull());
        rerender(baum(true));
        rerender(baum(false));
        expect(onChange).not.toHaveBeenCalled();

        act(() => { editor!.commands.insertContent('Neu'); });
        expect(onChange).toHaveBeenCalledTimes(1);
    });
});
