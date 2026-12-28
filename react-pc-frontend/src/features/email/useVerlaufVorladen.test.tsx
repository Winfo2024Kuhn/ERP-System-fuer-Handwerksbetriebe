import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useVerlaufVorladen, VORLADEN_NACH_MS } from './useVerlaufVorladen';

const fetchMock = vi.fn(() => new Promise<Response>(() => {}));
function Zeile({ id }: { id: number }) {
    return <button type="button" {...useVerlaufVorladen(id)}>Mail {id}</button>;
}
const warte = (ms: number) => act(() => { vi.advanceTimersByTime(ms); });

describe('useVerlaufVorladen', () => {
    beforeEach(() => { vi.useFakeTimers(); vi.stubGlobal('fetch', fetchMock); });
    afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals(); });

    it('lädt vor, sobald der Zeiger auf der Zeile ruht', () => {
        render(<Zeile id={7} />);
        fireEvent.mouseEnter(screen.getByRole('button'));
        warte(VORLADEN_NACH_MS - 1);
        expect(fetchMock).not.toHaveBeenCalled();
        warte(1);
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/7/thread');
    });

    it('lädt nicht vor, solange sich der Zeiger bewegt oder nur drüberfährt', () => {
        render(<Zeile id={7} />);
        const zeile = screen.getByRole('button');
        fireEvent.mouseEnter(zeile);
        for (let i = 0; i < 5; i++) { warte(VORLADEN_NACH_MS / 2); fireEvent.mouseMove(zeile); }
        fireEvent.mouseLeave(zeile);
        warte(1000);
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('lädt bei Tastaturfokus vor, beim schnellen Durchtabben nicht', () => {
        render(<><Zeile id={7} /><Zeile id={8} /></>);
        const [erste, zweite] = screen.getAllByRole('button');
        act(() => erste.focus());
        warte(20);
        act(() => zweite.focus());
        warte(VORLADEN_NACH_MS);
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/8/thread');
    });

    it('lädt nichts mehr, wenn die Zeile inzwischen weg ist', () => {
        const { unmount } = render(<Zeile id={7} />);
        fireEvent.mouseEnter(screen.getByRole('button'));
        unmount();
        warte(1000);
        expect(fetchMock).not.toHaveBeenCalled();
    });
});
