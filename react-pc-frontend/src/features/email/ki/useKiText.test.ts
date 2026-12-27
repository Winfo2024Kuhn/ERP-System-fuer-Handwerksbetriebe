/** Ablauf „Text verbessern“: jedes Ergebnis führt zu neuem Text oder einer Meldung. DSGVO: nur Dummy-Daten. */
import { act, renderHook } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useKiText } from './useKiText';

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn(), schliessen: vi.fn() }));
vi.mock('../../../components/ui/toast', () => ({ useToast: () => toast }));
const ki = vi.hoisted(() => ({ formuliereMitKi: vi.fn() }));
vi.mock('./kiFormulierung', async (original) => ({ ...(await original<typeof import('./kiFormulierung')>()), formuliereMitKi: ki.formuliereMitKi }));

function mitEditor(html: string) {
    const ref: { current: HTMLDivElement | null } = { current: document.createElement('div') };
    ref.current!.innerHTML = html;
    const onGeaendert = vi.fn();
    const setFehler = vi.fn();
    const { result } = renderHook(() => useKiText({
        editorRef: ref, body: '<p>gemerkt</p>', signatur: '<p>Max</p>', bezug: { lieferantId: 3 }, onGeaendert, setFehler,
    }));
    return { result, ref, onGeaendert, setFehler };
}
beforeEach(() => vi.clearAllMocks());

describe('useKiText', () => {
    it('schickt Text, Bezug, Signatur und Stil und setzt den Vorschlag mit „Rückgängig“ ein', async () => {
        ki.formuliereMitKi.mockResolvedValue({ status: 'ok', html: '<p>Guten Tag</p>' });
        const { result, ref, onGeaendert } = mitEditor('<p>Hallo</p>');
        await act(() => result.current.formuliere('FOERMLICH'));
        expect(ki.formuliereMitKi).toHaveBeenCalledWith('<p>Hallo</p>', { bezug: { lieferantId: 3 }, ersatzSignaturHtml: '<p>Max</p>', stil: 'FOERMLICH' });
        expect(ref.current!.innerHTML).toBe('<p>Guten Tag</p>');
        expect(onGeaendert).toHaveBeenCalledWith('<p>Guten Tag</p>');
        expect(toast.success).toHaveBeenCalledWith('Text verbessert.', expect.anything());
        expect(result.current.laeuft).toBe(false);
    });
    it('nimmt den gemerkten Text, wenn das Feld leer ist', async () => {
        ki.formuliereMitKi.mockResolvedValue({ status: 'kein-text', nurVorlage: false });
        const { result } = mitEditor('');
        await act(() => result.current.formuliere());
        expect(ki.formuliereMitKi.mock.calls[0][0]).toBe('<p>gemerkt</p>');
    });
    it('zeigt jede Meldung im Formular und als Toast und lässt den Text stehen', async () => {
        const { result, ref, setFehler, onGeaendert } = mitEditor('<p>Hallo</p>');
        ki.formuliereMitKi.mockResolvedValueOnce({ status: 'unvollstaendig', punkte: ['300 €'] });
        await act(() => result.current.formuliere());
        const text = 'Die KI hat etwas weggelassen. Dein Text bleibt, wie er ist. Es fehlte: „300 €“';
        expect(toast.warning).toHaveBeenCalledWith(text, expect.anything());
        expect(setFehler).toHaveBeenLastCalledWith(text);

        vi.spyOn(console, 'error').mockImplementation(() => {});
        ki.formuliereMitKi.mockRejectedValueOnce(new Error('HTTP 502'));
        await act(() => result.current.formuliere());
        expect(toast.error).toHaveBeenCalledWith('Der Text konnte nicht verbessert werden. Versuch es noch einmal.');
        expect(ref.current!.innerHTML).toBe('<p>Hallo</p>');
        expect(onGeaendert).not.toHaveBeenCalled();
    });
    it('überschreibt nichts, was sich inzwischen geändert hat, und schweigt nach dem Schließen', async () => {
        let fertig: (wert: unknown) => void = () => {};
        ki.formuliereMitKi.mockImplementation(() => new Promise(r => { fertig = r; }));
        const { result, ref } = mitEditor('<p>Hallo</p>');
        let lauf = Promise.resolve();
        act(() => { lauf = result.current.formuliere(); });
        expect(result.current.laeuft).toBe(true);
        ref.current!.innerHTML = '<p>Hallo Welt</p>';
        await act(async () => { fertig({ status: 'ok', html: '<p>Neu</p>' }); await lauf; });
        expect(ref.current!.innerHTML).toBe('<p>Hallo Welt</p>');
        expect(toast.warning).toHaveBeenCalledWith('Der Text hat sich inzwischen geändert. Der Vorschlag wurde nicht übernommen.');

        vi.clearAllMocks();
        act(() => { lauf = result.current.formuliere(); });
        ref.current = null;
        await act(async () => { fertig({ status: 'ok', html: '<p>Neu</p>' }); await lauf; });
        expect(toast.success).not.toHaveBeenCalled();
        expect(toast.warning).not.toHaveBeenCalled();
    });
});
