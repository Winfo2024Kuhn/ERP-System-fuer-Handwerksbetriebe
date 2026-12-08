import { render, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from './AuthContext';

afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

describe('AuthProvider – kein Anmelde-Code der Handy-App im Browser-Speicher', () => {
    it('speichert keinen loginToken und entfernt einen alten, auch wenn der Server nicht antwortet', async () => {
        localStorage.setItem('frontendUserSelection', JSON.stringify({ id: 1, displayName: 'Max Mustermann', loginToken: 'alt' }));
        vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
        render(<AuthProvider><div /></AuthProvider>);
        await waitFor(() => expect(localStorage.getItem('frontendUserSelection') ?? '').not.toContain('loginToken'));
    });

    it('übernimmt vom Server nur die Mitarbeiter-ID', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
            id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: [], admin: false,
            requiresInitialSetup: false, kiAktiv: false, mitarbeiter: { id: 7, loginToken: 'vom-alten-server' },
        }))));
        render(<AuthProvider><div /></AuthProvider>);
        await waitFor(() => expect(localStorage.getItem('frontendUserSelection')).toContain('"mitarbeiterId":7'));
        expect(localStorage.getItem('frontendUserSelection')).not.toContain('loginToken');
        expect(localStorage.getItem('frontendUserSelection')).not.toContain('vom-alten-server');
    });
});
