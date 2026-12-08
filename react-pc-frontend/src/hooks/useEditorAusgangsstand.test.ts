import { act, renderHook } from '@testing-library/react';
import type { Editor } from '@tiptap/react';
import { describe, expect, it, vi } from 'vitest';
import { useEditorAusgangsstand } from './useEditorAusgangsstand';

describe('useEditorAusgangsstand', () => {
    it('zählt den Editor-Schlüssel bei jedem neuen Stand hoch', () => {
        const { result } = renderHook(() => useEditorAusgangsstand(vi.fn()));
        expect(result.current.editorKey).toBe(0);
        act(() => result.current.neuLaden());
        act(() => result.current.neuLaden());
        expect(result.current.editorKey).toBe(2);
    });

    it('übernimmt das HTML des bereiten Editors und übergeht einen fehlenden Editor', () => {
        const uebernimm = vi.fn();
        const { result } = renderHook(() => useEditorAusgangsstand(uebernimm));
        result.current.editorBereit(null);
        expect(uebernimm).not.toHaveBeenCalled();
        result.current.editorBereit({ getHTML: () => '<p>Max Mustermann</p>' } as unknown as Editor);
        expect(uebernimm).toHaveBeenCalledWith('<p>Max Mustermann</p>');
    });

    it('liefert über Renders dieselben Funktionen, solange „uebernimm“ gleich bleibt', () => {
        const uebernimm = vi.fn();
        const { result, rerender } = renderHook(() => useEditorAusgangsstand(uebernimm));
        const { editorBereit, neuLaden } = result.current;
        rerender();
        act(() => result.current.neuLaden());
        expect(result.current.editorBereit).toBe(editorBereit);
        expect(result.current.neuLaden).toBe(neuLaden);
    });
});
