import { act, render, renderHook, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { useVerdachtFilter } from './useVerdachtFilter';
import { VerdachtFilterKnopf, VerdachtFilterLeiste } from './VerdachtFilter';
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

describe('VerdachtFilterKnopf und VerdachtFilterLeiste', () => {
    it('schaltet über den Knopf den Filter ein', async () => {
        const onAn = vi.fn();
        render(<VerdachtFilterKnopf onAn={onAn} />);
        const knopf = screen.getByRole('button', { name: 'Nur „Vielleicht Spam“ zeigen' });
        expect(knopf).not.toHaveAttribute('aria-pressed');
        expect(knopf).toHaveTextContent('Vielleicht Spam');
        await userEvent.click(knopf);
        expect(onAn).toHaveBeenCalled();
    });

    it('sagt bei aktivem Filter, was gezeigt wird, und führt zurück zu allen E-Mails', async () => {
        const onAus = vi.fn();
        render(<VerdachtFilterLeiste onAus={onAus} />);
        expect(screen.getByRole('status')).toHaveTextContent('Nur E-Mails mit „Vielleicht Spam“');
        await userEvent.click(screen.getByRole('button', { name: 'Alle E-Mails zeigen' }));
        expect(onAus).toHaveBeenCalled();
    });
});
