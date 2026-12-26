import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

/** Die echte Routentabelle aus App.tsx: „Lange Krankheit“ öffnet nur ein Admin. Dummy-Daten (DSGVO). */
vi.mock('./components/layout/MainLayout', async () => {
    const { Outlet } = await import('react-router-dom');
    return { MainLayout: () => <Outlet /> };
});
vi.mock('./pages/Langzeitkrankmeldungen', () => ({ default: () => <p>Seite Lange Krankheit</p> }));
vi.mock('./pages/ProjektEditor', () => ({ default: () => <p>Projektliste</p> }));

async function oeffneLangeKrankheit(admin: boolean) {
    vi.resetModules();
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({
        id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: admin ? ['ADMIN'] : ['USER'], admin, requiresInitialSetup: false,
    }), { status: 200, headers: { 'Content-Type': 'application/json' } })));
    window.history.replaceState(null, '', '/langzeitkrankmeldungen');
    const { default: App } = await import('./App');
    render(<App />);
}

describe('Route /langzeitkrankmeldungen', () => {
    afterEach(() => { cleanup(); vi.unstubAllGlobals(); window.history.replaceState(null, '', '/'); });

    it('zeigt Admins die Seite', async () => {
        await oeffneLangeKrankheit(true);
        expect(await screen.findByText('Seite Lange Krankheit')).toBeInTheDocument();
    });

    it('schickt alle anderen zu den Projekten', async () => {
        await oeffneLangeKrankheit(false);
        expect(await screen.findByText('Projektliste')).toBeInTheDocument();
        await waitFor(() => expect(window.location.pathname).toBe('/projekte'));
        expect(screen.queryByText('Seite Lange Krankheit')).toBeNull();
    });
});
