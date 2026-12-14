import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import type { InitialEntry } from 'react-router-dom';
import LoginPage from './LoginPage';

const { auth, toast } = vi.hoisted(() => ({
    auth: {
        login: vi.fn(),
        register: vi.fn(),
        isAuthenticated: false,
        user: null as null | { admin: boolean; requiresInitialSetup: boolean },
        loading: false,
    },
    toast: { error: vi.fn(), success: vi.fn() },
}));
vi.mock('../auth/AuthContext', () => ({ useAuth: () => auth }));
vi.mock('../components/ui/toast', () => ({ useToast: () => toast }));

afterEach(() => {
    vi.unstubAllGlobals();
    vi.clearAllMocks();
    auth.isAuthenticated = false;
    auth.user = null;
});

function stubStatus(antwort: () => Promise<Partial<Response>>) {
    const fetchMock = vi.fn(async () => antwort());
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

const zeige = () => render(<MemoryRouter><LoginPage /></MemoryRouter>);

describe('Anmeldeseite: „Konto anlegen“ nur beim allerersten Benutzer', () => {
    it('zeigt nur das Anmelden, sobald es Benutzer gibt', async () => {
        const fetchMock = stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true, setupRequired: false }) }));
        zeige();
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/auth/bootstrap-status'));
        expect(screen.getByRole('button', { name: /Anmelden/ })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Konto anlegen/ })).not.toBeInTheDocument();
    });

    it('bietet „Konto anlegen“ an, solange noch kein Benutzer existiert', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: false, setupRequired: true }) }));
        auth.register.mockResolvedValue({ success: true });
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: /Konto anlegen/ }));
        expect(screen.getByRole('button', { name: /Konto erstellen/ })).toBeInTheDocument();
    });

    it('blendet „Konto anlegen“ nach dem ersten Konto aus', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: false, setupRequired: true }) }));
        auth.register.mockResolvedValue({ success: true });
        const { container } = zeige();
        fireEvent.click(await screen.findByRole('button', { name: /Konto anlegen/ }));
        const felder = container.querySelectorAll('input');
        fireEvent.change(felder[0], { target: { value: 'Max Mustermann' } });
        fireEvent.change(felder[1], { target: { value: 'max.mustermann' } });
        fireEvent.change(felder[2], { target: { value: 'geheim-genug' } });
        fireEvent.click(screen.getByRole('button', { name: /Konto erstellen/ }));
        await waitFor(() => expect(toast.success).toHaveBeenCalled());
        expect(screen.queryByRole('button', { name: /Konto anlegen/ })).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Anmelden/ })).toBeInTheDocument();
    });

    it('zeigt nur das Anmelden, wenn der Status nicht geladen werden kann', async () => {
        const fetchMock = stubStatus(async () => { throw new TypeError('Failed to fetch'); });
        zeige();
        await waitFor(() => expect(fetchMock).toHaveBeenCalled());
        expect(screen.getByRole('button', { name: /Anmelden/ })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Konto anlegen/ })).not.toBeInTheDocument();
    });

    it('zeigt nur das Anmelden bei einer Fehlerantwort', async () => {
        stubStatus(async () => ({ ok: false, status: 500, json: async () => ({}) }));
        zeige();
        await waitFor(() => expect(screen.getByRole('button', { name: /Anmelden/ })).toBeInTheDocument());
        expect(screen.queryByRole('button', { name: /Konto anlegen/ })).not.toBeInTheDocument();
    });
});

function Ziel() {
    const location = useLocation();
    return <p data-testid="ziel">{location.pathname + location.search}</p>;
}

function zeigeMitZiel(eintrag: InitialEntry) {
    return render(
        <MemoryRouter initialEntries={[eintrag]}>
            <Routes>
                <Route path="/login" element={<LoginPage />} />
                <Route path="*" element={<Ziel />} />
            </Routes>
        </MemoryRouter>,
    );
}

async function anmelden() {
    auth.login.mockImplementation(async () => {
        auth.isAuthenticated = true;
        auth.user = { admin: false, requiresInitialSetup: false };
        return { success: true };
    });
    const felder = document.querySelectorAll('input');
    fireEvent.change(felder[0], { target: { value: 'max.mustermann' } });
    fireEvent.change(felder[1], { target: { value: 'geheim-genug' } });
    fireEvent.click(screen.getByRole('button', { name: /Anmelden/ }));
    return screen.findByTestId('ziel');
}

describe('Anmeldeseite: Rücksprung nach dem Anmelden', () => {
    it('landet nach dem Anmelden auf der Seite aus „weiter“', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        zeigeMitZiel('/login?weiter=%2Fkalender%3Fmonat%3D2026-12');
        expect((await anmelden()).textContent).toBe('/kalender?monat=2026-12');
    });

    it('verwirft ein fremdes Ziel aus „weiter“ und öffnet die Projekte', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        zeigeMitZiel('/login?weiter=%2F%2Fevil.example');
        expect((await anmelden()).textContent).toBe('/projekte');
    });

    it('ohne Ziel geht es zu den Projekten', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        zeigeMitZiel('/login');
        expect((await anmelden()).textContent).toBe('/projekte');
    });

    it('das Ziel aus der App (state.from) hat Vorrang vor „weiter“', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        zeigeMitZiel({ pathname: '/login', search: '?weiter=%2Fkalender', state: { from: '/kunden?kundeId=7' } });
        expect((await anmelden()).textContent).toBe('/kunden?kundeId=7');
    });

    it('ein unsicheres state.from fällt auf „weiter“ zurück', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        zeigeMitZiel({ pathname: '/login', search: '?weiter=%2Fkalender', state: { from: '//evil.example' } });
        expect((await anmelden()).textContent).toBe('/kalender');
    });

    it('schon angemeldet: springt direkt auf das Ziel aus „weiter“', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        auth.isAuthenticated = true;
        auth.user = { admin: false, requiresInitialSetup: false };
        zeigeMitZiel('/login?weiter=%2Fkalender');
        expect((await screen.findByTestId('ziel')).textContent).toBe('/kalender');
    });

    it('Ersteinrichtung geht vor: Admin ohne Einrichtung landet im Onboarding', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        auth.isAuthenticated = true;
        auth.user = { admin: true, requiresInitialSetup: true };
        zeigeMitZiel('/login?weiter=%2Fkalender');
        expect((await screen.findByTestId('ziel')).textContent).toBe('/onboarding');
    });

    it('zeigt das Ziel nirgends auf der Seite an', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        const { container } = zeigeMitZiel('/login?weiter=%2Fkalender');
        await screen.findByRole('button', { name: /Anmelden/ });
        expect(container.textContent).not.toContain('kalender');
    });
});

describe('Anmeldeseite: Texte duzen', () => {
    it('spricht den Nutzer mit „du“ an, auch bei abgelaufener Sitzung', async () => {
        stubStatus(async () => ({ ok: true, json: async () => ({ hasLoginUsers: true }) }));
        const { container } = zeigeMitZiel({ pathname: '/login', state: { sessionExpired: true } });
        await screen.findByRole('button', { name: /Anmelden/ });
        expect(screen.getByText('Melde dich mit deinem Benutzer an.')).toBeInTheDocument();
        expect(screen.getByText('Deine Sitzung ist abgelaufen. Bitte melde dich neu an.')).toBeInTheDocument();
        expect(container.textContent).not.toMatch(/\b(Sie|Ihre?[nmrs]?)\b/);
    });
});
