import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderHook } from '@testing-library/react';
import { useEscapeSchliessen } from './useEscapeSchliessen';

function escape() {
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', cancelable: true }));
}

describe('useEscapeSchliessen', () => {
    afterEach(() => { document.body.innerHTML = ''; });

    it('schließt bei Escape, wenn keine Rückfrage offen ist', () => {
        const onClose = vi.fn();
        renderHook(() => useEscapeSchliessen(onClose));
        escape();
        expect(onClose).toHaveBeenCalledTimes(1);
    });

    it('bleibt offen, solange eine modale Rückfrage darüber liegt', () => {
        const onClose = vi.fn();
        const rueckfrage = document.createElement('div');
        rueckfrage.setAttribute('role', 'dialog');
        rueckfrage.setAttribute('aria-modal', 'true');
        document.body.appendChild(rueckfrage);
        renderHook(() => useEscapeSchliessen(onClose));
        escape();
        expect(onClose).not.toHaveBeenCalled();
    });

    it('reagiert nicht auf andere Tasten', () => {
        const onClose = vi.fn();
        renderHook(() => useEscapeSchliessen(onClose));
        window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
        expect(onClose).not.toHaveBeenCalled();
    });
});
