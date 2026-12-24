import { act, renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useEinstellung } from './useEinstellung';
import { useEntwurf } from './useEntwurf';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../ui/toast', () => ({ useToast: () => toast }));

type Regel = { tag: number };

function starte(lade: () => Promise<Regel>, onSaved?: () => void) {
    return renderHook(() => {
        const einstellung = useEinstellung('regel', lade, 'Konnte nicht geladen werden.');
        return { einstellung, formular: useEntwurf(einstellung, { onSaved }) };
    });
}

describe('useEinstellung und useEntwurf', () => {
    beforeEach(() => vi.clearAllMocks());

    it('lädt einmal, hält den Entwurf getrennt und zieht den Stand erst nach dem Speichern nach', async () => {
        const lade = vi.fn(async () => ({ tag: 31 }));
        const onSaved = vi.fn();
        const { result } = starte(lade, onSaved);
        await waitFor(() => expect(result.current.einstellung.wert).toEqual({ tag: 31 }));
        expect(result.current.formular.geaendert).toBe(false);

        act(() => result.current.formular.aendern({ tag: 30 }));
        expect(result.current.formular.geaendert).toBe(true);
        expect(result.current.einstellung.wert).toEqual({ tag: 31 });

        await act(() => result.current.formular.speichern(async (w) => w, { erfolg: 'Gespeichert.', fehler: 'Fehler.' }));
        expect(result.current.einstellung.wert).toEqual({ tag: 30 });
        expect(result.current.formular.geaendert).toBe(false);
        expect(toast.success).toHaveBeenCalledWith('Gespeichert.');
        expect(onSaved).toHaveBeenCalledTimes(1);
        expect(lade).toHaveBeenCalledTimes(1);
    });

    it('gilt nicht als geändert, wenn der Ausgangswert wieder eingestellt ist', async () => {
        const { result } = starte(async () => ({ tag: 31 }));
        await waitFor(() => expect(result.current.einstellung.wert).not.toBeNull());
        act(() => result.current.formular.aendern({ tag: 1 }));
        act(() => result.current.formular.aendern({ tag: 31 }));
        expect(result.current.formular.geaendert).toBe(false);
    });

    it('behält den Entwurf bei einem Speicherfehler und meldet ihn', async () => {
        const { result } = starte(async () => ({ tag: 31 }));
        await waitFor(() => expect(result.current.einstellung.wert).not.toBeNull());
        act(() => result.current.formular.aendern({ tag: 30 }));
        await act(() => result.current.formular.speichern(async () => { throw new Error('Diesen Tag gibt es nicht.'); }, { erfolg: 'x', fehler: 'Fehler.' }));
        expect(toast.error).toHaveBeenCalledWith('Diesen Tag gibt es nicht.');
        expect(result.current.formular.fehler).toBe('Diesen Tag gibt es nicht.');
        expect(result.current.formular.wert).toEqual({ tag: 30 });
        act(() => result.current.formular.aendern({ tag: 29 }));
        expect(result.current.formular.fehler).toBe('');
        act(() => result.current.formular.verwerfen());
        expect(result.current.formular.wert).toEqual({ tag: 31 });
    });

    it('meldet einen Ladefehler nur im Stand und lädt auf Wunsch neu', async () => {
        const lade = vi.fn<() => Promise<Regel>>().mockRejectedValueOnce(new Error('Server weg.')).mockResolvedValue({ tag: 5 });
        const { result } = starte(lade);
        await waitFor(() => expect(result.current.einstellung.fehler).toBe('Server weg.'));
        expect(toast.error).not.toHaveBeenCalled();
        act(() => result.current.einstellung.neuLaden());
        await waitFor(() => expect(result.current.einstellung.wert).toEqual({ tag: 5 }));
        expect(result.current.einstellung.fehler).toBeNull();
    });

    it('rechnet beim Übernehmen vom neuesten Stand aus, auch aus einer älteren Funktion und nach dem Neuladen', async () => {
        const lade = vi.fn<() => Promise<Regel[]>>().mockResolvedValueOnce([{ tag: 1 }, { tag: 2 }]).mockResolvedValue([{ tag: 5 }, { tag: 6 }]);
        const { result } = renderHook(() => useEinstellung('liste', lade, 'Fehler.'));
        const ersetze = (i: number, tag: number) => (bisher: Regel[]) => bisher.map((r, j) => (i === j ? { tag } : r));
        await waitFor(() => expect(result.current.wert).toHaveLength(2));
        const { setWert } = result.current;
        act(() => setWert(ersetze(0, 11)));
        act(() => setWert(ersetze(1, 12)));
        expect(result.current.wert).toEqual([{ tag: 11 }, { tag: 12 }]);
        act(() => result.current.neuLaden());
        await waitFor(() => expect(result.current.wert).toEqual([{ tag: 5 }, { tag: 6 }]));
        act(() => setWert(ersetze(0, 7)));
        expect(result.current.wert).toEqual([{ tag: 7 }, { tag: 6 }]);
    });

    it('lässt einen Stand, der noch nicht geladen ist, beim Übernehmen leer', async () => {
        const { result } = renderHook(() => useEinstellung<Regel[]>('liste', () => new Promise(() => {}), 'Fehler.'));
        act(() => result.current.setWert((bisher) => bisher.map((r) => r)));
        expect(result.current.wert).toBeNull();
    });
});
