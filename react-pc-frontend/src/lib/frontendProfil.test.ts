import { afterEach, describe, expect, it, vi } from 'vitest';
import { aktuellesFrontendProfil, entferneAltenAnmeldeCode } from './frontendProfil';

afterEach(() => { localStorage.clear(); });

describe('entferneAltenAnmeldeCode', () => {
    it('nimmt einen früher gespeicherten Anmelde-Code aus dem Profil und lässt den Rest stehen', () => {
        localStorage.setItem('frontendUserSelection', JSON.stringify({ id: 3, displayName: 'Max Mustermann', loginToken: 'alt', mitarbeiterId: 7 }));
        entferneAltenAnmeldeCode();
        expect(JSON.parse(localStorage.getItem('frontendUserSelection')!)).toEqual({ id: 3, displayName: 'Max Mustermann', mitarbeiterId: 7 });
    });

    it('lässt Profile ohne Code, leere und kaputte Einträge unverändert', () => {
        entferneAltenAnmeldeCode();
        expect(localStorage.getItem('frontendUserSelection')).toBeNull();
        localStorage.setItem('frontendUserSelection', '{"id":3}');
        entferneAltenAnmeldeCode();
        expect(localStorage.getItem('frontendUserSelection')).toBe('{"id":3}');
        localStorage.setItem('frontendUserSelection', '{kaputt');
        entferneAltenAnmeldeCode();
        expect(localStorage.getItem('frontendUserSelection')).toBe('{kaputt');
    });
});

afterEach(() => { vi.restoreAllMocks(); });

describe('aktuellesFrontendProfil', () => {
    it('liest das Frontend-Profil nur, wenn es gültig ist', () => {
        expect(aktuellesFrontendProfil()).toBeNull();
        localStorage.setItem('frontendUserSelection', JSON.stringify({ id: 3, displayName: 'Max Mustermann' }));
        expect(aktuellesFrontendProfil()).toEqual({ id: 3, displayName: 'Max Mustermann' });
        localStorage.setItem('frontendUserSelection', '{kaputt');
        vi.spyOn(console, 'warn').mockImplementation(() => {});
        expect(aktuellesFrontendProfil()).toBeNull();
    });
});
