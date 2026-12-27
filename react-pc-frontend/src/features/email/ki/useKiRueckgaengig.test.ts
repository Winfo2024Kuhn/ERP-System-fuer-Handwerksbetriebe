import { act, renderHook } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ToastOptionen } from '../../../components/ui/toast';
import { useKiRueckgaengig } from './useKiRueckgaengig';

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn(), schliessen: vi.fn() }));
vi.mock('../../../components/ui/toast', () => ({ useToast: () => toast }));

function aufbau() {
    const editor = document.createElement('div');
    editor.innerHTML = '<p>alt</p>';
    const h = renderHook(({ inhalt }) => useKiRueckgaengig(() => editor.innerHTML, (html) => { editor.innerHTML = html; }, inhalt), { initialProps: { inhalt: '' } });
    /** Wie im Formular: Der gemerkte Text folgt dem Feld. */
    const abgleich = () => h.rerender({ inhalt: editor.innerHTML });
    return { editor, abgleich, ...h };
}
const klick = (aufruf: ReturnType<typeof vi.fn>) => act(() => (aufruf.mock.calls.at(-1)![1] as ToastOptionen).aktion!.onClick());
beforeEach(() => vi.clearAllMocks());

describe('useKiRueckgaengig', () => {
    it('setzt den neuen Text ein und holt den alten zurück', () => {
        const { editor, result } = aufbau();
        act(() => result.current.einsetzen('<p>neu</p>', 'Text verbessert.'));
        expect(editor.innerHTML).toBe('<p>neu</p>');
        expect(toast.success).toHaveBeenCalledWith('Text verbessert.', expect.objectContaining({ aktion: expect.objectContaining({ label: 'Rückgängig' }) }));
        klick(toast.success);
        expect(editor.innerHTML).toBe('<p>alt</p>');
        expect(toast.info).not.toHaveBeenCalled();
    });
    it('verwirft danach Getipptes nicht still, sondern bietet es zum Zurückholen an', () => {
        const { editor, result } = aufbau();
        act(() => result.current.einsetzen('<p>neu</p>', 'Text verbessert.'));
        editor.innerHTML = '<p>neu und mehr</p>';
        klick(toast.success);
        expect(editor.innerHTML).toBe('<p>alt</p>');
        expect(toast.info).toHaveBeenCalledWith('Dein Text von vorher ist wieder da. Was du danach geschrieben hast, kannst du zurückholen.', expect.anything());
        klick(toast.info);
        expect(editor.innerHTML).toBe('<p>neu und mehr</p>');
    });
    it('schließt die Meldung beim nächsten Vorschlag und beim Verlassen', () => {
        const { result, unmount } = aufbau();
        act(() => result.current.einsetzen('<p>neu</p>', 'Text verbessert.'));
        toast.schliessen.mockClear();
        unmount();
        expect(toast.schliessen).toHaveBeenCalledTimes(1);
    });

    it('bietet „Rückgängig“ auch nach der Meldung an, solange der KI-Text unverändert dasteht', () => {
        const { editor, result, abgleich } = aufbau();
        abgleich();
        expect(result.current.rueckgaengig).toBeNull();
        act(() => result.current.einsetzen('<p>neu</p>', 'Text verbessert.'));
        abgleich();
        toast.schliessen.mockClear();
        act(() => result.current.rueckgaengig!());
        abgleich();
        expect(editor.innerHTML).toBe('<p>alt</p>');
        expect(toast.schliessen).toHaveBeenCalled();
        expect(result.current.rueckgaengig).toBeNull();
    });
    it('nimmt „Rückgängig“ beim Weiterschreiben weg und bezieht es danach auf die nächste KI-Änderung', () => {
        const { editor, result, abgleich } = aufbau();
        act(() => result.current.einsetzen('<p>neu</p>', 'Text verbessert.'));
        editor.innerHTML = '<p>neu und mehr</p>';
        abgleich();
        expect(result.current.rueckgaengig).toBeNull();
        act(() => result.current.einsetzen('<p>noch neuer</p>', 'Text verbessert.'));
        abgleich();
        act(() => result.current.rueckgaengig!());
        expect(editor.innerHTML).toBe('<p>neu und mehr</p>');
    });
});
