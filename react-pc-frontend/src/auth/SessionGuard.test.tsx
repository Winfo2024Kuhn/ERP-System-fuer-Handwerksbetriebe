import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { SessionGuard } from './SessionGuard';

const { auth, toast } = vi.hoisted(() => ({
    auth: {
        user: { id: 1, displayName: 'Max Mustermann' } as unknown,
        logout: vi.fn(async () => undefined),
        refreshMe: vi.fn(async () => null),
    },
    toast: { warning: vi.fn(), error: vi.fn(), success: vi.fn() },
}));
vi.mock('./AuthContext', () => ({ useAuth: () => auth }));
vi.mock('../components/ui/toast', () => ({ useToast: () => toast }));

afterEach(() => vi.clearAllMocks());

function LoginStand() {
    const location = useLocation();
    const state = location.state as { from?: string; sessionExpired?: boolean } | null;
    return <p data-testid="login">{`${state?.from ?? ''}|${String(state?.sessionExpired)}`}</p>;
}

describe('SessionGuard: abgelaufene Sitzung', () => {
    it('schickt auf die Anmeldung und merkt sich die Seite samt Query', async () => {
        render(
            <MemoryRouter initialEntries={['/kalender?date=2026-09-30']}>
                <SessionGuard />
                <Routes>
                    <Route path="/login" element={<LoginStand />} />
                    <Route path="*" element={<p>Seite</p>} />
                </Routes>
            </MemoryRouter>,
        );
        await act(async () => { window.dispatchEvent(new Event('auth:session-expired')); });
        await waitFor(() => expect(screen.getByTestId('login').textContent).toBe('/kalender?date=2026-09-30|true'));
        expect(auth.logout).toHaveBeenCalled();
        expect(toast.warning).toHaveBeenCalledWith('Deine Sitzung ist abgelaufen. Bitte melde dich neu an.');
    });
});
