import { act, render } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useNachladenAmEnde } from './useNachladenAmEnde';

/** Beobachter, den der Test selbst auslöst. */
class Beobachter {
    static alle: Beobachter[] = [];
    ziele: Element[] = [];
    melden: IntersectionObserverCallback;
    constructor(melden: IntersectionObserverCallback) { this.melden = melden; Beobachter.alle.push(this); }
    observe(ziel: Element) { this.ziele.push(ziel); }
    disconnect() { this.ziele = []; }
    sichtbar(isIntersecting: boolean) {
        act(() => this.melden([{ isIntersecting } as IntersectionObserverEntry], this as unknown as IntersectionObserver));
    }
}
const aktive = () => Beobachter.alle.filter(b => b.ziele.length > 0);

function Liste({ nachladen, automatisch = true, stand = '1' }: { nachladen: () => void; automatisch?: boolean; stand?: string }) {
    const ende = useNachladenAmEnde(nachladen, automatisch, stand);
    return <div ref={ende} data-testid="ende" />;
}

describe('useNachladenAmEnde', () => {
    const original = window.IntersectionObserver;
    beforeEach(() => {
        Beobachter.alle = [];
        window.IntersectionObserver = Beobachter as unknown as typeof IntersectionObserver;
    });
    afterEach(() => { window.IntersectionObserver = original; });

    it('lädt nach, sobald das Listenende in Sicht kommt, vorher nicht', () => {
        const nachladen = vi.fn();
        const { getByTestId } = render(<Liste nachladen={nachladen} />);
        expect(aktive()).toHaveLength(1);
        expect(aktive()[0].ziele).toEqual([getByTestId('ende')]);
        aktive()[0].sichtbar(false);
        expect(nachladen).not.toHaveBeenCalled();
        aktive()[0].sichtbar(true);
        expect(nachladen).toHaveBeenCalledTimes(1);
    });

    it('beobachtet nichts, wenn nicht automatisch geladen werden soll', () => {
        const nachladen = vi.fn();
        const { rerender } = render(<Liste nachladen={nachladen} automatisch={false} />);
        expect(Beobachter.alle).toHaveLength(0);
        rerender(<Liste nachladen={nachladen} />);
        rerender(<Liste nachladen={nachladen} automatisch={false} />);
        expect(aktive()).toHaveLength(0);
    });

    it('beobachtet nach geändertem Stand neu, damit ein weiter sichtbares Ende wieder meldet', () => {
        const nachladen = vi.fn();
        const { rerender, unmount } = render(<Liste nachladen={nachladen} stand="50" />);
        const erster = aktive()[0];
        rerender(<Liste nachladen={nachladen} stand="50" />);
        expect(aktive()).toEqual([erster]);
        rerender(<Liste nachladen={nachladen} stand="100" />);
        expect(aktive()).toHaveLength(1);
        expect(aktive()[0]).not.toBe(erster);
        aktive()[0].sichtbar(true);
        expect(nachladen).toHaveBeenCalledTimes(1);
        unmount();
        expect(aktive()).toHaveLength(0);
    });
});
