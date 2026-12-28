import { act, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { gemerkterVerlauf, holeVerlauf } from '../features/email/verlaufVorrat';
import { AuthProvider, useAuth } from './AuthContext';

/** Gemerkte Mail-Verläufe gehören dem angemeldeten Benutzer: Nach einem Wechsel darf nichts übrig sein. */
let konto: { id: number } | null = null;
let auth: ReturnType<typeof useAuth>;
function Merker() {
    const wert = useAuth();
    // eslint-disable-next-line react-hooks/globals -- reicht den Kontext an den Test weiter
    auth = wert;
    return null;
}

const antwort = (body: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(body), { status }));

beforeEach(async () => {
    konto = { id: 1 };
    vi.stubGlobal('fetch', vi.fn((url: string) => {
        if (url === '/api/auth/me') return konto ? antwort({ ...konto, displayName: 'Max Mustermann', roles: [] }) : antwort({}, 401);
        if (url.endsWith('/thread')) return antwort({ rootEmailId: 7, focusedEmailId: 7, emails: [] });
        return antwort({});
    }));
    render(<AuthProvider><Merker /></AuthProvider>);
    await waitFor(() => expect(auth.user?.id).toBe(1));
    await holeVerlauf(7);
    expect(gemerkterVerlauf(7)).not.toBeNull();
});
afterEach(() => { vi.unstubAllGlobals(); });

describe('Verlaufs-Vorrat und Anmeldung', () => {
    it('ist nach dem Abmelden leer', async () => {
        await act(() => auth.logout());
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it('ist nach einem Benutzerwechsel leer', async () => {
        konto = { id: 2 };
        await act(() => auth.login('erika', 'geheim'));
        expect(auth.user?.id).toBe(2);
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it('ist leer, wenn die Anmeldeprüfung niemanden mehr findet', async () => {
        konto = null;
        await act(() => auth.refreshMe());
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it('bleibt, wenn derselbe Benutzer nur erneut bestätigt wird', async () => {
        await act(() => auth.refreshMe());
        expect(gemerkterVerlauf(7)).not.toBeNull();
    });
});
