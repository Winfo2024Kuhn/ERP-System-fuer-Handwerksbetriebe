import { act, renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useHervorgehobenerEintrag } from './useHervorgehobenerEintrag';

type Eintrag = { id: number; text: string };
const e = (id: number, text = ''): Eintrag => ({ id, text });

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

interface Stand { id: number | null; eintraege: Eintrag[]; laedt: boolean }

function zeige(start: Stand, ladeEinzeln: (id: number, signal: AbortSignal) => Promise<Eintrag>) {
    const ersetze = vi.fn();
    const hook = renderHook(
        ({ id, eintraege, laedt }: Stand) => useHervorgehobenerEintrag(id, { eintraege, laedt, fehler: null, ersetze }, ladeEinzeln),
        { initialProps: start, wrapper: huelle },
    );
    return { ...hook, ersetze };
}

describe('useHervorgehobenerEintrag', () => {
    it('holt nichts einzeln, wenn der Eintrag auf der ersten Seite steht', async () => {
        const ladeEinzeln = vi.fn();
        const { result } = zeige({ id: 2, eintraege: [e(1), e(2)], laedt: false }, ladeEinzeln);
        expect(result.current.eintraege.map((x) => x.id)).toEqual([1, 2]);
        expect(ladeEinzeln).not.toHaveBeenCalled();
    });

    it('wartet auf die erste Seite und holt den fehlenden Eintrag dann einmal einzeln nach oben', async () => {
        const ladeEinzeln = vi.fn(async (id: number) => e(id, 'älter'));
        const { result, rerender } = zeige({ id: 90, eintraege: [], laedt: true }, ladeEinzeln);
        expect(ladeEinzeln).not.toHaveBeenCalled();

        rerender({ id: 90, eintraege: [e(1), e(2)], laedt: false });
        await waitFor(() => expect(result.current.eintraege.map((x) => x.id)).toEqual([90, 1, 2]));
        expect(ladeEinzeln).toHaveBeenCalledTimes(1);
        expect(ladeEinzeln.mock.calls[0][0]).toBe(90);

        // „Mehr laden“ bringt ihn erneut: kein Doppel, kein zweiter Abruf
        rerender({ id: 90, eintraege: [e(1), e(2), e(90)], laedt: false });
        expect(result.current.eintraege.map((x) => x.id)).toEqual([90, 1, 2]);
        expect(ladeEinzeln).toHaveBeenCalledTimes(1);
    });

    it('nimmt den nachgeladenen Eintrag weg, sobald die Hervorhebung aus der Adresse fällt', async () => {
        const { result, rerender } = zeige({ id: 90, eintraege: [e(1)], laedt: false }, async (id) => e(id));
        await waitFor(() => expect(result.current.eintraege).toHaveLength(2));

        rerender({ id: null, eintraege: [e(1)], laedt: false });
        expect(result.current.eintraege.map((x) => x.id)).toEqual([1]);
    });

    it('meldet einen nicht gefundenen Eintrag als Toast und lässt die Liste wie sie ist', async () => {
        const { result } = zeige({ id: 90, eintraege: [e(1)], laedt: false },
            async () => { throw new Error('Der Anruf wurde nicht gefunden.'); });

        expect(await screen.findByText('Der Anruf wurde nicht gefunden.')).toBeInTheDocument();
        expect(result.current.eintraege.map((x) => x.id)).toEqual([1]);
    });

    it('tauscht den nachgeladenen Eintrag beim Ersetzen mit aus (z. B. nach Zuordnen)', async () => {
        const { result, ersetze } = zeige({ id: 90, eintraege: [e(1)], laedt: false }, async (id) => e(id, 'alt'));
        await waitFor(() => expect(result.current.eintraege).toHaveLength(2));

        act(() => result.current.ersetze(e(90, 'neu')));
        expect(result.current.eintraege[0].text).toBe('neu');
        expect(ersetze).toHaveBeenCalledWith(e(90, 'neu'));
    });

    it('übernimmt einen Eintrag, der nicht passt, nicht und meldet nur das Verwerfen', async () => {
        const onVerworfen = vi.fn();
        const ersetze = vi.fn();
        const { result } = renderHook(
            () => useHervorgehobenerEintrag(90, { eintraege: [e(1)], laedt: false, fehler: null, ersetze }, async (id) => e(id, 'fremd'),
                { passt: (x) => x.text !== 'fremd', onVerworfen }),
            { wrapper: huelle },
        );
        await waitFor(() => expect(onVerworfen).toHaveBeenCalledTimes(1));
        expect(result.current.eintraege.map((x) => x.id)).toEqual([1]);
        expect(result.current.oben).toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('liefert den nachgeladenen Eintrag zusätzlich einzeln (für eigene Zeitleisten)', async () => {
        const { result } = zeige({ id: 90, eintraege: [e(1)], laedt: false }, async (id) => e(id, 'älter'));
        await waitFor(() => expect(result.current.oben).toEqual(e(90, 'älter')));
    });
});
