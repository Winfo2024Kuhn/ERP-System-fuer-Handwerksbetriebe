/**
 * KI-Formulierung im Bestell-Dialog: jedes Ergebnis von `formuliereMitKi`
 * führt zu genau einer sichtbaren Reaktion (neuer Text oder Toast).
 * DSGVO: nur Dummy-Daten.
 */
import { act, renderHook } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useBestellungKiText } from './useBestellungKiText';

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn() }));
vi.mock('../../../components/ui/toast', () => ({ useToast: () => toast }));
const ki = vi.hoisted(() => ({ formuliereMitKi: vi.fn() }));
vi.mock('../../email/mailEditorHtml', async (original) => ({
    ...(await original<typeof import('../../email/mailEditorHtml')>()),
    formuliereMitKi: ki.formuliereMitKi,
}));

function mitEditor(html: string) {
    const editor = document.createElement('div');
    editor.innerHTML = html;
    const setBody = vi.fn();
    const { result } = renderHook(() => useBestellungKiText({
        editorRef: { current: editor }, body: '<p>alt</p>', signatur: '<p>Max Mustermann</p>',
        lieferantName: 'Mustermann Stahlhandel', setBody,
    }));
    return { result, editor, setBody };
}

beforeEach(() => vi.clearAllMocks());

describe('useBestellungKiText', () => {
    it('schickt den Editor-Inhalt mit Kontext und Signatur und setzt das Ergebnis ein', async () => {
        ki.formuliereMitKi.mockResolvedValue({ status: 'ok', html: '<p>Guten Tag</p>' });
        const { result, editor, setBody } = mitEditor('<p>Hallo</p>');

        await act(() => result.current.formulieren());

        expect(ki.formuliereMitKi).toHaveBeenCalledWith('<p>Hallo</p>', {
            kontext: 'Bestellung beim Lieferanten Mustermann Stahlhandel',
            ersatzSignaturHtml: '<p>Max Mustermann</p>',
        });
        expect(editor.innerHTML).toBe('<p>Guten Tag</p>');
        expect(setBody).toHaveBeenCalledWith('<p>Guten Tag</p>');
        expect(result.current.formuliert).toBe(false);
    });

    it('nimmt den gemerkten Text, wenn der Editor leer ist', async () => {
        ki.formuliereMitKi.mockResolvedValue({ status: 'kein-text' });
        const { result } = mitEditor('');
        await act(() => result.current.formulieren());
        expect(ki.formuliereMitKi.mock.calls[0][0]).toBe('<p>alt</p>');
        expect(toast.warning).toHaveBeenCalledWith('Bitte zuerst eine Nachricht schreiben.');
    });

    it('meldet fehlenden Vorschlag, Ablehnung und Fehler und lässt den Text stehen', async () => {
        const { result, setBody } = mitEditor('<p>Hallo</p>');

        ki.formuliereMitKi.mockResolvedValueOnce({ status: 'kein-vorschlag' });
        await act(() => result.current.formulieren());
        expect(toast.warning).toHaveBeenCalledWith('Die KI hat keine andere Formulierung geliefert.');

        ki.formuliereMitKi.mockResolvedValueOnce({ status: 'abgelehnt', meldung: 'Unbekannter Schreibstil.' });
        await act(() => result.current.formulieren());
        expect(toast.error).toHaveBeenCalledWith('Unbekannter Schreibstil.');

        vi.spyOn(console, 'error').mockImplementation(() => {});
        ki.formuliereMitKi.mockRejectedValueOnce(new Error('HTTP 502'));
        await act(() => result.current.formulieren());
        expect(toast.error).toHaveBeenCalledWith('Formulierung fehlgeschlagen. Bitte erneut versuchen.');

        expect(setBody).not.toHaveBeenCalled();
        expect(result.current.formuliert).toBe(false);
    });

    it('zeigt den Ladezustand, solange die KI arbeitet', async () => {
        let fertig: (wert: unknown) => void = () => {};
        ki.formuliereMitKi.mockReturnValue(new Promise(r => { fertig = r; }));
        const { result } = mitEditor('<p>Hallo</p>');

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.formulieren(); });
        expect(result.current.formuliert).toBe(true);

        await act(async () => { fertig({ status: 'kein-vorschlag' }); await lauf; });
        expect(result.current.formuliert).toBe(false);
    });
});
