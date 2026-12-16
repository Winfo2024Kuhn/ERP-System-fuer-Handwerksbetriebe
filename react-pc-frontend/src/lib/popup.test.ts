import { describe, expect, it } from 'vitest';
import { POPUP_BLOCKIERT } from './popup';

describe('POPUP_BLOCKIERT', () => {
    it('sagt, was passiert ist und was zu tun ist, ohne Gedankenstrich', () => {
        expect(POPUP_BLOCKIERT).toBe('Der Browser hat das neue Fenster blockiert. Bitte Pop-ups für dieses Programm erlauben.');
    });
});
