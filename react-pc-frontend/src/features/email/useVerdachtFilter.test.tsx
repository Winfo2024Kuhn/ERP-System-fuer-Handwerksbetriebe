import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { useVerdachtFilter } from './useVerdachtFilter';
import type { FolderType } from './emailCenterModel';

function mitAdresse(start: string) {
    const ort = { aktuell: '' };
    function Adresse() {
        const location = useLocation();
        ort.aktuell = `${location.pathname}${location.search}`;
        return null;
    }
    const wrapper = ({ children }: { children: ReactNode }) => (
        <MemoryRouter initialEntries={[start]}><Adresse />{children}</MemoryRouter>
    );
    return { wrapper, ort };
}

describe('useVerdachtFilter – Filter „Vielleicht Spam“ in der Adresse', () => {
    it('liest den Filter aus der Adresse, nur im Posteingang', () => {
        const { wrapper } = mitAdresse('/emails/inbox?verdacht=true');
        const { result, rerender } = renderHook(({ ordner }: { ordner: FolderType }) => useVerdachtFilter(ordner),
            { wrapper, initialProps: { ordner: 'inbox' } });
        expect(result.current.aktiv).toBe(true);
        rerender({ ordner: 'spam' });
        expect(result.current.aktiv).toBe(false);
    });

    it('schaltet ein und wieder aus und behält die geöffnete Mail in der Adresse', () => {
        const { wrapper, ort } = mitAdresse('/emails/inbox/5');
        const { result } = renderHook(() => useVerdachtFilter('inbox'), { wrapper });
        act(() => result.current.setzen(true));
        expect(ort.aktuell).toBe('/emails/inbox/5?verdacht=true');
        expect(result.current.aktiv).toBe(true);
        act(() => result.current.setzen(false));
        expect(ort.aktuell).toBe('/emails/inbox/5');
        expect(result.current.aktiv).toBe(false);
    });
});
