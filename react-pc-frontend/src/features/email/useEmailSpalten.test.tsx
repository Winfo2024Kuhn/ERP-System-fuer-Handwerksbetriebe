import { act, renderHook } from '@testing-library/react';
import type { PointerEvent as ReactPointerEvent } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import { useEmailSpalten } from './useEmailSpalten';

const druck = (clientX: number) => ({ preventDefault: () => {}, clientX }) as unknown as ReactPointerEvent;

describe('useEmailSpalten', () => {
    afterEach(() => localStorage.clear());

    it('nimmt gemerkte Breiten, verwirft unsinnige und klappt die Ordnerleiste auf 56 px ein', () => {
        localStorage.setItem('email_center_sidebar_width', '300');
        localStorage.setItem('email_center_list_width', '9999');
        const { result } = renderHook(() => useEmailSpalten(2000));
        expect(result.current.ordnerBreite).toBe(300);
        expect(result.current.listenBreite).toBe(380);

        act(() => result.current.ordnerUmschalten());
        expect(result.current.eingeklappt).toBe(true);
        expect(result.current.ordnerBreite).toBe(56);
        expect(localStorage.getItem('email_center_sidebar_collapsed')).toBe('true');
    });

    it('lässt dem Lesebereich auf schmalen Fenstern Platz', () => {
        localStorage.setItem('email_center_list_width', '700');
        const { result } = renderHook(() => useEmailSpalten(1100));
        expect(result.current.ordnerBreite).toBe(220);
        expect(result.current.listenBreite).toBe(412);
    });

    it('zieht die Liste breiter, merkt es sich und begrenzt auf 700 px', () => {
        const { result } = renderHook(() => useEmailSpalten(2400));
        act(() => result.current.listeZiehen(druck(500)));
        expect(result.current.ziehtListe).toBe(true);
        act(() => { window.dispatchEvent(new MouseEvent('pointermove', { clientX: 1000 })); });
        act(() => { window.dispatchEvent(new MouseEvent('pointerup')); });
        expect(result.current.listenBreite).toBe(700);
        expect(result.current.ziehtListe).toBe(false);
        expect(localStorage.getItem('email_center_list_width')).toBe('700');
    });
});
